"""Use a loopback-only synthetic SMS relay and verify the profile workflow through HTTP."""
import base64
from contextlib import closing
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
import json
import os
from pathlib import Path
import secrets
import tempfile
import threading
from urllib.parse import urlsplit
import uuid

import psycopg2
from profile_retention_http import document,login,post
from run import run_suite
from settings_governance import check

PAGE="/account/phone"
PHONE="+85512334455"


def verify(work,env,java,jar):
    clean={key:value for key,value in env.items() if key not in ("APP_PHONE_RELAY_URL","APP_PHONE_RELAY_TOKEN","APP_PHONE_VERIFY_KEY")}
    def disabled(base,password):
        owner=login(base,"owner",password)
        assert not document(base,owner,PAGE).main.find("form")
        post(base,owner,PAGE+"/request",dict(number=PHONE,password=password),PAGE,400)
    check(work,clean,java,jar,disabled)

    credential=secrets.token_hex(24)
    calls=[]
    class Relay(BaseHTTPRequestHandler):
        status=202
        def log_message(self,*args):
            pass
        def do_POST(self):
            if self.path!="/sms" or self.headers.get("Authorization")!="Bearer "+credential:
                self.send_error(403);return
            data=json.loads(self.rfile.read(int(self.headers["Content-Length"])))
            if self.headers.get("Idempotency-Key")!=data["request_id"]:
                self.send_error(400);return
            calls.append(data)
            self.send_response(self.status);self.send_header("Content-Length","0");self.end_headers()

    with ThreadingHTTPServer(("127.0.0.1",0),Relay) as relay,closing(psycopg2.connect(host="127.0.0.1",port=env["PGPORT"],
                   dbname="chamnongdai",user="postgres",password=env["PGPASSWORD"])) as db:
        db.autocommit=True
        def sql(statement,*args):
            with db.cursor() as cur:
                cur.execute(statement,args);return cur.fetchall() if cur.description else None
        def check_enabled(base,password):
            owner=login(base,"owner",password);parallel=login(base,"owner",password);other=login(base,"cashier",password)
            user=sql("SELECT id FROM app_user WHERE email='owner@example.test'")[0][0]
            baseline=sql("SELECT phone,phone_verified_at FROM app_user WHERE id=%s",user)
            assert document(base,owner,"/profile").select_one('a[href="/account/phone"]')
            assert owner.post(base+PAGE+"/request",data={"number":PHONE,"password":password},timeout=5).status_code==403
            post(base,owner,PAGE+"/request",dict(number=PHONE,password="incorrect"),PAGE,400)
            assert not calls
            def request(number=PHONE):
                return post(base,owner,PAGE+"/request",dict(number=number,password=password),PAGE)
            def advance():
                # Advance only fixture-created rate-window timestamps; the site still checks its authentic expiry.
                sql("UPDATE account_phone_change SET created_at=created_at-interval '2 hours' WHERE user_id=%s",user)
            def confirm(session,intent,code):
                return post(base,session,PAGE+"/confirm",dict(intent=intent,code=code),PAGE)
            def active_code():
                sent=calls[-1];parsed=uuid.UUID(sent["request_id"])
                assert sent["to"]==PHONE and sent["purpose"]=="PROFILE_PHONE_CHANGE" and sent["locale"] in ("en","km")
                assert sent["code"].isascii() and sent["code"].isdigit() and len(sent["code"])==6 and sent["expires_in_seconds"]==600
                assert str(parsed)==document(base,owner,PAGE).select_one('input[name="intent"]')["value"]
                return str(parsed),sent["code"]
            first=request("+855 (12) 334-455")
            first_id,code=active_code()
            assert code not in first.text and code not in first.url
            assert sql("SELECT length(verifier),destination_key<>verifier FROM account_phone_change WHERE id=%s",first_id)==[(64,True)]
            post(base,owner,PAGE+"/request",dict(number=PHONE,password=password),PAGE,400)
            post(base,other,PAGE+"/request",dict(number=PHONE,password=password),PAGE,400)
            assert len(calls)==1
            confirm(other,first_id,code);confirm(parallel,first_id,code)
            assert sql("SELECT failures FROM account_phone_change WHERE id=%s",first_id)==[(0,)]
            wrong="111111" if code!="111111" else "222222"
            for _ in range(5):confirm(owner,first_id,wrong)
            confirm(owner,first_id,code)
            assert sql("SELECT state,failures,verifier,destination FROM account_phone_change WHERE id=%s",first_id)==[("LOCKED",5,None,None)]
            assert sql("SELECT phone,phone_verified_at FROM app_user WHERE id=%s",user)==baseline
            advance();request();expired_id,expired_code=active_code()
            sql("UPDATE account_phone_change SET expires_at=now()-interval '1 second' WHERE id=%s",expired_id)
            confirm(owner,expired_id,expired_code)
            assert sql("SELECT phone,phone_verified_at FROM app_user WHERE id=%s",user)==baseline
            advance();request();replaced_id,replaced_code=active_code()
            advance();Relay.status=503
            failed=request()
            assert "could not be confirmed" in failed.text and not document(base,owner,PAGE).select_one('input[name="intent"]')
            assert sql("SELECT state FROM account_phone_change WHERE id=%s",replaced_id)==[("SUPERSEDED",)]
            confirm(owner,replaced_id,replaced_code)
            assert sql("SELECT phone,phone_verified_at FROM app_user WHERE id=%s",user)==baseline
            advance();Relay.status=202
            request();latest,code=active_code()
            result=confirm(owner,latest,code)
            assert urlsplit(result.url).path=="/login" and code not in result.text
            assert sql("SELECT phone,phone_verified_at IS NOT NULL FROM app_user WHERE id=%s",user)==[(PHONE,True)]
            assert sql("SELECT count(*) FROM account_session WHERE user_id=%s AND revoked_at IS NULL",user)==[(0,)]
            assert sql("SELECT state,verifier,destination FROM account_phone_change WHERE id=%s",latest)==[("USED",None,None)]
            assert parallel.get(base+"/profile",timeout=5).status_code==403
            current=login(base,"owner",password)
            confirm(current,latest,code)
            assert sql("SELECT count(*) FROM audit_log WHERE actor_id=%s AND action='PHONE_VERIFIED'",user)==[(1,)]
            post(base,other,PAGE+"/request",dict(number=PHONE,password=password),PAGE,400)
            assert len(calls)==5
            verified=document(base,current,PAGE).main.get_text()
            assert PHONE in verified and "Verified" in verified
            unchecked=dict(nameKm="",phone="+85512345670",address="",locale="en",timezone="Etc/UTC")
            post(base,current,"/profile/preferences",unchecked,"/profile",400)
            assert sql("SELECT phone FROM app_user WHERE id=%s",user)==[(PHONE,)]
            audit=" ".join(row[0] for row in sql("SELECT detail FROM audit_log WHERE actor_id=%s AND action='PHONE_VERIFIED'",user))
            assert PHONE not in audit and code not in audit
            sql("UPDATE account_phone_change SET created_at=now()-interval '4 minutes' WHERE user_id=%s",user)
            post(base,current,PAGE+"/request",dict(number="+85512345670",password=password),PAGE,400)
            assert len(calls)==5
        thread=threading.Thread(target=relay.serve_forever,daemon=True);thread.start()
        try:
            active={**clean,"APP_PHONE_RELAY_URL":f"http://127.0.0.1:{relay.server_port}/sms",
                    "APP_PHONE_RELAY_TOKEN":credential,"APP_PHONE_VERIFY_KEY":base64.b64encode(secrets.token_bytes(32)).decode()}
            check(work,active,java,jar,check_enabled)
            app_log=(work/"settings.log").read_text(errors="replace")
            assert credential not in app_log and all(call["code"] not in app_log for call in calls)
        finally:
            relay.shutdown();thread.join(timeout=5)
    print("PASS verified phone change | disabled relay, password and CSRF checks, account/session isolation, expiry, cooldown, five wrong attempts, relay failure, one-time success, verified uniqueness and revoked sessions",flush=True)


if __name__=="__main__":
    if not __debug__: raise SystemExit("Assertions must remain enabled")
    os.environ["CHECK_RUNTIME_GRANTS"]="true"
    with tempfile.TemporaryDirectory(prefix="chamnongdai-phone-") as work:
        run_suite(Path(work),tests="DemoDataSeederTest,PhoneRelayTest,LocaleCoverageTest",runtime_check=verify)
