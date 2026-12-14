"""Exercise authorized external channels through the real form against an isolated local relay."""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from threading import Thread
import os
import tempfile
import time
from urllib.parse import parse_qs

import psycopg2
from bs4 import BeautifulSoup
from profile_retention_http import login
from run import run_suite
from settings_governance import check


def verify(work, env, java, jar):
    claims, deliveries = [], []

    class Relay(BaseHTTPRequestHandler):
        def log_message(self, *args):
            pass

        def do_POST(self):
            inputs = parse_qs(self.rfile.read(int(self.headers["Content-Length"])).decode())
            assert self.headers["Authorization"] == "Bearer local-relay-fixture"
            if self.path == "/claim":
                claims.append(inputs)
                result = "consenting-relay-alias"
            elif self.path == "/deliver":
                deliveries.append(inputs)
                result = "DELIVERED"
            else:
                self.send_error(404)
                return
            self.send_response(200)
            self.end_headers()
            self.wfile.write(result.encode())

    def website(base, password):
        session = login(base, "owner", password)
        path = base + "/notifications"
        def form():
            response = session.get(path, timeout=5)
            assert response.status_code == 200, response.status_code
            return BeautifulSoup(response.content, "html.parser")
        def submit(url, data):
            csrf = form().select_one('[name="_csrf"]')["value"]
            return session.post(url, data={**data, "_csrf": csrf}, timeout=10)
        ui = form()
        assert {option["value"] for option in ui.select('select[name="channel"] option')} == {"SMS","TELEGRAM"}
        grant = "consenting-test-provider-grant"
        endpoint = path + "/channels"
        assert submit(endpoint, {"grant":grant,"channel":"SMS"}).status_code == 400 and not claims
        assert submit(endpoint, {"grant":grant,"channel":"SMS","consent":"true"}).status_code == 200
        assert len(claims) == 1 and claims[0]["grant"] == [grant]
        with psycopg2.connect(host=env["PGHOST"],port=env["PGPORT"],user="postgres",
                              dbname="chamnongdai",password=env["PGPASSWORD"]) as db, db.cursor() as cursor:
            cursor.execute("""INSERT INTO user_notice(recipient,message,source_key)
                SELECT id,'Private financial note','relay-http' FROM app_user WHERE email='owner@example.test'""")
            db.commit()
            for _ in range(60):
                cursor.execute("SELECT status FROM external_notice_delivery d JOIN user_notice n ON n.id=d.notice_id WHERE source_key='relay-http'")
                if cursor.fetchone()==("DELIVERED",):
                    break
                time.sleep(.2)
            else:
                raise AssertionError("No confirmed external delivery")
        assert len(deliveries) == 1 and set(deliveries[0]) == {"channel","subscription","delivery_id","template","locale"}
        current = form()
        assert grant not in str(current) and "consenting-relay-alias" not in str(current)
        revoke = current.select_one('form[action$="/revoke"]')["action"]
        other = login(base, "reception", password)
        token = BeautifulSoup(other.get(path).content,"html.parser").select_one('[name="_csrf"]')["value"]
        assert other.post(base+revoke,data={"_csrf":token}).status_code in (400,403,404)
        assert submit(base+revoke,{}).status_code == 200
        assert not form().select('form[action$="/revoke"]')
        print("PASS restricted inbox forms, consent, isolated SMS delivery, masked alias, ownership and revocation",flush=True)

    with ThreadingHTTPServer(("127.0.0.1",0),Relay) as server:
        thread=Thread(target=server.serve_forever,daemon=True)
        thread.start()
        try:
            check(work, dict(env,APP_NOTICE_RELAY_URL=f"http://127.0.0.1:{server.server_port}",
                  APP_NOTICE_RELAY_TOKEN="local-relay-fixture",APP_NOTICE_RELAY_CHANNELS="SMS,TELEGRAM",
                  APP_EXTERNAL_NOTICE_POLL_MS="250"),java,jar,website)
        finally:
            server.shutdown()
            thread.join()


if __name__ == "__main__":
    os.environ["CHECK_RUNTIME_GRANTS"]="true"
    with tempfile.TemporaryDirectory(prefix="cham-notice-relay-") as work:
        run_suite(Path(work),tests="DemoDataSeederTest,ExternalNoticeTest",runtime_check=verify)
