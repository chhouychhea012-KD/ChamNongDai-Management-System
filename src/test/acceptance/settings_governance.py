"""Exercise scoped settings through the real site, with a fresh restricted PostgreSQL login."""
from pathlib import Path
import os
import subprocess
import tempfile
import time
from urllib.parse import urlsplit

import requests
from bs4 import BeautifulSoup
from run import free_port, run_suite


def check(work, env, java, jar, verify=None):
    port = free_port()
    base = f"http://127.0.0.1:{port}"
    log_path = work / "settings.log"
    with log_path.open("w", encoding="utf-8") as log:
        proc = subprocess.Popen([str(java), "-jar", str(jar), "--spring.profiles.active=demo",
                                 "--server.address=127.0.0.1", f"--server.port={port}"],
                                env=env, stdout=log, stderr=subprocess.STDOUT)
        try:
            for _ in range(180):
                if proc.poll() is not None:
                    raise RuntimeError("Application exited")
                try:
                    if requests.get(base+"/login", timeout=1).ok:
                        break
                except requests.RequestException:
                    pass
                time.sleep(.25)
            else:
                raise RuntimeError("Application startup timed out")
            (verify or exercise)(base, env["DEMO_PASSWORD"])
        except Exception:
            log.flush()
            for line in log_path.read_text(errors="replace").splitlines():
                if "Caused by:" in line or " ERROR " in line:
                    print(line[:500], flush=True)
            raise
        finally:
            proc.terminate()
            proc.wait(timeout=20)


def exercise(base, password):
    def page(session, path):
        result = session.get(base+path, timeout=8)
        assert result.status_code == 200, (path, result.status_code)
        return BeautifulSoup(result.content, "html.parser")

    def submit(session, path, data, source, expected=200):
        token = page(session, source).select_one('input[name="_csrf"]')["value"]
        result = session.post(base+path, data={"_csrf":token, **data}, timeout=8)
        assert result.status_code == expected, (path, result.status_code, result.url)
        return result

    def login(name):
        session = requests.Session()
        res = submit(session, "/login", dict(username=name+"@example.test",password=password), "/login")
        assert urlsplit(res.url).path in ("/admin","/dashboard"), res.url
        return session

    owner, ordinary_admin, superuser, outsider = map(login, ["owner","admin","superadmin","client"])
    platform = "/admin/settings/preferences"
    master = "/admin/master-data"
    assert page(superuser,platform).select_one('a[href="/privacy-policy"]')
    assert superuser.post(base+master, data={"kind":"GROUP"}).status_code == 403
    assert ordinary_admin.get(base+master).status_code == 403
    submit(ordinary_admin,master,dict(kind="GROUP",code="BAD",en="Bad",km="សាក"),"/admin",403)
    submit(superuser,platform,dict(setting="date_style",value="DMY"),platform)
    submit(superuser,master,dict(kind="RELATION",code="M46_FRIEND",en="School friend",km="មិត្តរួមសាលា",active="true"),master)
    submit(superuser,master,dict(kind="METHOD",code="BANK",en="Bank transfer",km="ផ្ទេរប្រាក់តាមធនាគារ"),master)
    submit(superuser,master,dict(kind="CURRENCY",code="USD",en="US dollar",km="ដុល្លារ"),master)
    assert "M46_FRIEND" in page(superuser,master).main.get_text()
    workspace = urlsplit(submit(owner,"/workspaces",dict(name="Settings household",kind="FAMILY",locale="km",currency="KHR"),"/dashboard").url).path
    space_settings = workspace+"/settings"
    assert "DMY" in page(owner,space_settings).main.get_text()
    submit(owner,space_settings,dict(setting="date_style",value="MDY"),space_settings)
    event = urlsplit(submit(owner,"/events",dict(name="Settings ceremony",ceremony="HOUSEWARMING",workspace=workspace.rsplit("/",1)[1],
                           host="Host",date="2027-04-02",venue="Home",fx="4100"),"/events/new").url).path
    path = event+"/settings"
    assert "MDY" in page(owner,path).main.get_text()
    assert outsider.get(base+path).status_code == 403
    submit(outsider,path,dict(setting="number_style",value="KHMER"),"/profile",403)
    submit(owner,path,dict(setting="number_style",value="GROUPED"),path)
    submit(owner,path,dict(setting="number_style",reset="true"),path,400)
    submit(owner,path,dict(setting="number_style",reset="true",confirmed="true"),path)
    submit(owner,path+"/financial",dict(prefix="FRIEND",countReview="ALL_COUNTS"),path)
    assert "FRIEND" in page(owner,path).main.get_text()
    submit(owner,path+"/financial",dict(reset="true"),path,400)
    submit(owner,path+"/financial",dict(reset="true",confirmed="true"),path)
    submit(owner,path+"/presets",{},path)
    submit(owner,"/profile/settings",dict(setting="locale",value="en"),"/profile/settings")
    assert page(owner,path).html["lang"] == "en"
    submit(owner,"/profile/settings",dict(setting="locale",reset="true",confirmed="true"),"/profile/settings")
    assert page(owner,path).html["lang"] == "km"
    submit(owner,event+"/team/add",dict(email="finance@example.test",role="FINANCE"),path)
    submit(owner,event+"/readiness",dict(backup="true",verification="true",evidence="Local procedure"),path)
    for stage in ("PREPARING","READY","ACTIVE"):
        submit(owner,event+"/status",dict(next=stage),path)
    capture=page(owner,event+"/record").select_one("form[data-capture-form]")
    assert capture and capture.select_one('input[name="cashUsd"][readonly]') and capture.select_one('input[name="digitalUsd"][readonly]')
    assert not capture.select_one('select[name="method"] option[value="BANK"]') and capture.select_one('select[name="method"] option[value="QR"]')
    title="Reviewed synthetic privacy policy"
    submit(ordinary_admin,"/admin/content",dict(page="privacy-policy",locale="en",title=title,body="Fixture privacy terms."),"/admin/content")
    draft=next(record for record in page(superuser,"/admin/content").select("details") if title in record.get_text())
    publish=draft.select_one("form")["action"]
    assert title not in page(requests.Session(),"/privacy-policy").main.get_text()
    submit(ordinary_admin,publish,{},"/admin/content",403)
    submit(superuser,publish,{},"/admin/content")
    assert title in page(requests.Session(),"/privacy-policy").main.get_text()
    print("PASS restricted settings forms | super admin and ordinary admin, owner and outsider, inherited Khmer and four-scope formats, confirmed finance and display reset, preset adoption and revision history",flush=True)


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Assertions must remain enabled")
    os.environ["CHECK_RUNTIME_GRANTS"] = "true"
    with tempfile.TemporaryDirectory(prefix="chamnongdai-settings-") as directory:
        run_suite(Path(directory),tests="DemoDataSeederTest,ScopedSettingsTest,PlanningReviewsTest,NoticeRecoveryTest,LoginSessionsTest,RequestLimitsTest,ProfileRetentionTest,PlatformWorkflowTest",
                  runtime_check=check)
