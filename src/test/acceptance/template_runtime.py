"""Measure actual Thymeleaf resources read during completed local MVC responses."""
from collections import defaultdict,deque
from contextlib import closing
import os
from pathlib import Path
import re
import subprocess
import tempfile
import time
from urllib.parse import urlsplit
import psycopg2
import requests
from bs4 import BeautifulSoup
from run import ROOT,free_port,run_suite


def report(build,raw,output):
    catalog=sorted(path.relative_to(build/"src/main/resources/templates").as_posix()[:-5] for path in (build/"src/main/resources/templates").rglob("*.html"))
    found=defaultdict(list)
    if raw.exists():
        for row in raw.read_text(encoding="utf8").splitlines():
            template,view,method,route,status,role,state=row.split("\t")
            found[template].append((view,method,route,status,role,state))
    missing=[view for view in catalog if not found[view]]
    lines=["# Runtime template coverage","",f"Spring MVC and Thymeleaf completed responses using **{len(catalog)-len(missing)} of {len(catalog)}** HTML template files in the tested source snapshot.",
           "", "A test-only resolver records a template when Thymeleaf opens its resource reader. A Spring interceptor retains the observation after rendering completes. The role and event state come from the request principal or controller model. Status is the actual HTTP response status. Included fragments are attributed to their containing view. The test entry point and instrumentation are absent from the application JAR.",
           "", "| Template | Observed on | HTTP | Request role | Event state |", "|---|---|---|---|---|"]
    for name in catalog:
        entries=found[name]
        if not entries:
            lines.append(f"| `{name}.html` | Awaiting a runtime observation | — | — | — |");continue
        example=sorted(entries,key=lambda e:(e[0]!=name,int(e[3])>=400 and not name.startswith("error/"),len(e[2]),e))[0]
        view,method,route,status,role,state=example
        source=f"`{method} {route}`"+(f" via `{view}`" if view!=name else "")
        lines.append(f"| `{name}.html` | {source} | {status} | {role} | {state} |")
    lines+=["","Run `python src/test/acceptance/template_runtime.py` with `PG_BIN` set to the PostgreSQL binary directory. The fixture uses restricted application grants and role-specific sessions. It saves the complete observations under `target/template-runtime.tsv`. The server-error page uses a test-only simulated exception. No secret token, raw URL, form body, account name or private event ID is recorded."]
    output.write_text("\n".join(lines)+"\n",encoding="utf8")
    print(f"TEMPLATE COVERAGE {len(catalog)-len(missing)}/{len(catalog)}; missing {', '.join(missing)}",flush=True)
    return missing


def login(base,name,password):
    session=requests.Session()
    page=BeautifulSoup(session.get(base+"/login",timeout=8).content,"html.parser")
    token=page.select_one('input[name="_csrf"]')["value"]
    response=session.post(base+"/login",data={"username":name+"@example.test","password":password,"_csrf":token},timeout=10)
    assert urlsplit(response.url).path in ("/dashboard","/admin"),name
    return session


def crawl(base,session,start,limit=180):
    seen=set();queue=deque(start)
    while queue and len(seen)<limit:
        path=queue.popleft()
        parsed=urlsplit(path)
        if parsed.scheme or parsed.netloc or not parsed.path.startswith("/") or parsed.path.startswith("//"):continue
        if re.search(r"(?:\.(?:pdf|xlsx|csv|zip|png)|/(?:export|download|avatar|image|file|media|entries/[^/]+/content)(?:/|$))",parsed.path):continue
        if parsed.query and parsed.query not in ("archived=true","page=1"):continue
        signature=re.sub(r"(?<=/)\d+(?=/|$)","{id}",parsed.path)
        if signature in seen:continue
        seen.add(signature)
        response=session.get(base+path,timeout=12)
        if response.status_code>=500:raise AssertionError(f"Unexpected {response.status_code} at {signature}")
        if response.status_code!=200 or "text/html" not in response.headers.get("Content-Type",""):continue
        page=BeautifulSoup(response.content,"html.parser")
        queue.extend(a["href"] for a in page.select("main a[href], nav a[href], aside a[href]") if a["href"].startswith("/"))


def check(work,env,java,jar):
    build=jar.parent.parent
    raw=ROOT/"target/template-runtime.tsv"
    output=ROOT/"target/template-runtime.md"
    raw.write_text("",encoding="utf8")
    port=free_port();base=f"http://127.0.0.1:{port}"
    env={**env,"TEMPLATE_COVERAGE_OUTPUT":str(raw),"APP_AUTH_MAIL_MODE":"fixture"}
    # Only this test launch adds compiled test classes alongside the unmodified executable JAR.
    command=[str(java),"-Dloader.main=coverage.fixture.RenderCoverageMain",
        f"-Dloader.path={jar.parent/'test-classes'}","-cp",str(jar),"org.springframework.boot.loader.launch.PropertiesLauncher",
        "--spring.profiles.active=demo","--server.address=127.0.0.1",f"--server.port={port}"]
    from browser import check_browser
    from workflow import exercise
    with (work/"template-server.log").open("w",encoding="utf8") as log:
        proc=subprocess.Popen(command,env=env,stdout=log,stderr=subprocess.STDOUT)
        try:
            for _ in range(240):
                if proc.poll() is not None:raise RuntimeError("Test application exited during startup")
                try:
                    probe=requests.get(base+"/login",timeout=1)
                    if probe.ok:break
                except requests.RequestException:pass
                time.sleep(.25)
            else:raise RuntimeError("Test application failed to start")
            password=env["DEMO_PASSWORD"]
            anon=requests.Session()
            for path in ("/","/about","/features","/help","/faq","/pricing","/contact","/terms","/privacy-policy",
                         "/register","/forgot-password","/reset-password","/verify-email","/resend-verification"):
                assert anon.get(base+path,timeout=8).status_code==200,path
            initial=login(base,"owner",password)
            for path,status in (("/coverage-missing-page",404),("/__coverage__/server-error",500),("/admin/settings",403)):
                assert initial.get(base+path,headers={"Accept":"text/html"},timeout=10).status_code==status,path
            superuser=login(base,"superadmin",password)
            crawl(base,superuser,["/admin","/admin/settings/preferences","/admin/master-data","/admin/settings/retention","/admin/audit/anomalies","/admin/permissions","/admin/notification-deliveries"])
            crawl(base,initial,["/dashboard","/workspaces","/profile/settings","/account/phone","/account/mfa","/reviews","/notifications/preferences"])
            report(build,raw,output)
            with closing(psycopg2.connect(host="127.0.0.1",port=env["PGPORT"],dbname="chamnongdai",user="postgres",password=env["PGPASSWORD"])) as fixture:
                fixture.autocommit=True
                def probe_db():
                    return psycopg2.connect(host="127.0.0.1",port=env["PGPORT"],dbname="chamnongdai",user="postgres",password=env["PGPASSWORD"])
                # The acceptance suite also exercises database protections through its own non-superuser observation connection.
                with fixture.cursor() as cur:
                    cur.execute("SET ROLE chamnongdai")
                exercise(base,fixture,lambda *args:check_browser(work,base,*args),open_probe_connection=probe_db,telegram_fixture=True)
                crawl(base,superuser,["/admin","/admin/billing","/admin/support"])
                crawl(base,initial,["/dashboard","/workspaces","/reviews"])
            missing=report(build,raw,output)
            if missing:raise AssertionError(f"{len(missing)} template files still need a runtime observation")
        except Exception:
            log.flush()
            for line in (work/"template-server.log").read_text(errors="replace").splitlines():
                if "Caused by:" in line or " ERROR " in line:print(line[:360],flush=True)
            raise
        finally:
            proc.terminate();proc.wait(timeout=20)
            report(build,raw,output)


if __name__=="__main__":
    if not __debug__: raise SystemExit("Assertions must remain enabled")
    os.environ["CHECK_RUNTIME_GRANTS"]="true";os.environ["RUN_PDF_TESTS"]="true"
    with tempfile.TemporaryDirectory(prefix="chamnongdai-templates-") as directory:
        run_suite(Path(directory),tests="DemoDataSeederTest",runtime_check=check)
