"""Exercise public pages and platform workflows on a disposable, empty installation."""
from pathlib import Path
from datetime import datetime,timedelta,timezone
import os
import base64
import hashlib
import hmac
import struct
import re
import secrets
import shutil
import socket
import subprocess
import tempfile
import time
from urllib.parse import urlsplit
import requests
from bs4 import BeautifulSoup

ROOT = Path(__file__).resolve().parents[3]


def port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def verify(base, admin_password, demo_password):
    anon, admin = requests.Session(), requests.Session()
    def page(session, route):
        result = session.get(base + route, timeout=8)
        assert result.ok, (route, result.status_code)
        return BeautifulSoup(result.content, "html.parser")

    def post(session, route, data, source):
        form = page(session, source)
        csrf = form.select_one('input[name="_csrf"]')["value"]
        result = session.post(base + route, data={**data, "_csrf": csrf}, timeout=8)
        assert result.ok, (route, result.status_code)
        return result

    for route in ("/","/login","/register","/about","/help","/features","/faq","/pricing","/contact",
                  "/terms","/privacy-policy","/reset-password","/forgot-password","/resend-verification","/verify-email"):
        assert page(anon,route).select_one("main h1"), route
    assert not page(anon,"/pricing").select_one("main form")
    post(anon,"/language",{"locale":"km","page":"/help"},"/help")
    assert page(anon,"/help").html["lang"]=="km"
    post(anon,"/language",{"locale":"en","page":"/contact"},"/contact")
    post(anon,"/contact",dict(name="Visitor",email="visitor@example.test",subject="Integration fixture",message="Help with preparations."),"/contact")
    assert anon.post(base+"/contact", data={"name":"No token"}).status_code==403
    result=post(admin,"/login",dict(username="platform-fixture@example.test",password=admin_password),"/login")
    assert urlsplit(result.url).path=="/admin", result.url
    for route in ("/admin","/admin/directory","/admin/audit","/admin/content","/admin/support","/admin/plans","/admin/billing","/admin/settings","/admin/health","/profile","/account/mfa"):
        assert page(admin,route).select_one("main")
    assert page(admin,"/admin/health").select_one("#backup-status").get_text()=="Current backup receipt"
    support=page(admin,"/admin/support").select_one('main a[href^="/admin/support/"]')["href"]
    post(admin,support,dict(status="RESOLVED",note="Answered",assign="true"),support)
    assert "Answered" in page(admin,support).get_text()
    post(admin,"/admin/content",dict(page="terms",locale="en",title="Fixture terms",body="Synthetic acceptance text."),"/admin/content")
    publish=page(admin,"/admin/content").select_one('form[action$="/publish"]')["action"]
    post(admin,publish,{},"/admin/content")
    assert "Fixture terms" in page(anon,"/terms").get_text()
    terms=page(anon,"/register").select_one("[name=terms]")["value"]
    register=dict(name="Registrant",email="registered@example.test",password="RestrictedFixture123!",confirm="RestrictedFixture123!")
    assert "accept the current terms" in post(anon,"/register",register,"/register").text
    post(anon,"/register",{**register,"terms":terms,"role":"SUPER_ADMIN"},"/register")
    assert urlsplit(post(anon,"/login",dict(username=register["email"],password=register["password"]),"/login").url).path=="/dashboard"
    assert anon.get(base+"/admin").status_code==403
    post(anon,"/profile/preferences",dict(nameKm="សុខ",address="Test",locale="km",timezone="Asia/Phnom_Penh"),"/profile")
    assert page(anon,"/profile").html["lang"]=="km"
    post(admin,"/admin/plans",dict(code="FREE",price="0",currency="USD",period="MONTH",details="Fixture free plan",events=1,guests=20,staff=3,exports=2),"/admin/plans")
    publish=page(admin,"/admin/plans").select_one('form[action$="/publish"]')["action"]
    post(admin,publish,{},"/admin/plans")
    assert "Fixture free plan" in page(anon,"/pricing").get_text()
    assert admin.get(base+"/admin/users/export/xlsx").content.startswith(b"PK")
    assert "registered@example.test" in admin.get(base+"/admin/users/export/csv").text
    post(admin,"/admin/settings",dict(key="brand",value="Platform Fixture"),"/admin/settings")
    assert page(anon,"/").select_one(".brand strong").get_text()=="Platform Fixture"
    post(admin,"/admin/settings",dict(key="brand",reset="true",confirmed="true"),"/admin/settings")
    # The just-created client only owns its personal workspace.
    listing=page(anon,"/workspaces")
    target=next(a["href"] for a in listing.select("main a[href]") if re.fullmatch(r"/workspaces/\d+",a["href"]))
    billing=target+"/billing"
    plan=page(anon,billing).select_one("select[name=plan] option")["value"]
    preview=billing+"/preview?plan="+plan
    quoted=page(anon,preview)
    form=quoted.select_one('form[action$="/subscribe"]')
    payload={field["name"]:field["value"] for field in form.select('input[type=hidden]') if field["name"]!="_csrf"}
    result=post(anon,form["action"],{**payload,"consent":"true"},preview)
    assert "INV-" in result.text
    invoice_page=BeautifulSoup(result.content,"html.parser")
    assert invoice_page.select_one("#plan-version").get_text()=="v"+plan
    pdf=invoice_page.select_one('a[href$="/pdf"]')
    if pdf:
        from io import BytesIO
        from pypdf import PdfReader
        content=anon.get(base+pdf["href"],timeout=55).content
        assert re.search(r"Plan version\s*v"+re.escape(plan)+r"(?!\d)","\n".join(p.extract_text() for p in PdfReader(BytesIO(content)).pages))
    assert admin.get(result.url).status_code==403, ("invoice privacy",admin.get(result.url).status_code)
    avatar=base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAEklEQVR4nGPcIhLFwMDAxAAGAA4cASb58E6TAAAAAElFTkSuQmCC")
    csrf=page(anon,"/profile").select_one('input[name="_csrf"]')["value"]
    upload=anon.post(base+"/profile/avatar",data={"_csrf":csrf},files={"image":("avatar.png",avatar,"image/png")})
    assert upload.ok and anon.get(base+"/profile/avatar").content.startswith(b"\x89PNG"), upload.status_code
    post(anon,"/profile/avatar/remove",{},"/profile")
    result=post(anon,"/account/mfa/begin",dict(password=register["password"]),"/account/mfa")
    seed=BeautifulSoup(result.content,"html.parser").select_one("code").get_text()
    def otp(step):
        hashed=hmac.new(base64.b32decode(seed),struct.pack(">Q",step),hashlib.sha1).digest()
        offset=hashed[-1]&15
        return str((int.from_bytes(hashed[offset:offset+4],"big") & 0x7fffffff)%1000000).zfill(6)
    result=post(anon,"/account/mfa/enroll",dict(code=otp(int(time.time()/30)-1)),"/account/mfa")
    assert len(BeautifulSoup(result.content,"html.parser").select("li code"))==8
    post(anon,"/logout",{},"/profile")
    assert urlsplit(anon.get(base+"/notifications",timeout=8).url).path == "/login"
    result=post(anon,"/login",dict(username=register["email"],password=register["password"]),"/login")
    assert urlsplit(result.url).path=="/account/mfa"
    result=post(anon,"/account/mfa/challenge",dict(code=otp(int(time.time()/30))),"/account/mfa")
    assert urlsplit(result.url).path=="/notifications"
    denied = requests.Session()
    csrf = page(denied,"/login").select_one('input[name="_csrf"]')["value"]
    for _ in range(4):
        reply = denied.post(base+"/login",data={"username":"unknown-auth-fixture@example.test",
            "password":"Invalid fixture password","_csrf":csrf},allow_redirects=False,timeout=8)
        assert reply.status_code == 302 and urlsplit(reply.headers["Location"]).query == "error"
    reply = denied.post(base+"/login",data={"username":"unknown-auth-fixture@example.test",
        "password":"Invalid fixture password","_csrf":csrf},timeout=8)
    assert reply.status_code == 429 and 0 < int(reply.headers["Retry-After"]) <= 5
    assert "LOGIN_FAILED" in page(admin,"/admin/audit?action=LOGIN_FAILED").get_text()
    # Both locales must preserve successful GETs, the same form field names and the same option values.
    owner, cashier, reception = requests.Session(), requests.Session(), requests.Session()
    for name,session in (("owner",owner),("cashier",cashier),("reception",reception)):
        post(session,"/login",dict(username=name+"@example.test",password=demo_password),"/login")
    event=next(a["href"] for a in page(owner,"/dashboard").select("main a[href]") if re.fullmatch(r"/events/\d+",a["href"]))
    suites=[
        (requests.Session(),["/","/about","/features","/faq","/help","/contact","/pricing","/terms","/privacy-policy","/login","/register","/forgot-password","/reset-password","/resend-verification","/verify-email","/shared-receipt"]),
        (admin,["/admin","/admin/audit","/admin/content","/admin/plans","/admin/settings","/admin/billing","/admin/health","/admin/support",support,"/admin/directory","/admin/ceremony-types"]),
        (owner,["/dashboard","/events/new","/profile","/workspaces","/calendar","/notifications","/account/mfa"]+[event+x for x in ("","/team","/record","/gifts","/guests","/cash","/reports","/approvals","/audit","/analytics","/planning","/tasks","/attendance","/relationships","/invitations","/seating","/seating/print","/guests/import","/bank","/payments","/ledger")]),
        (cashier,[event+x for x in ("","/record","/gifts","/cash")]),
        (reception,[event+x for x in ("","/guests","/attendance","/seating")])
    ]
    checked=0
    for session,routes in suites:
        default={}
        for lang in ("en","km"):
            post(session,"/language",dict(locale=lang,page=routes[0]),routes[0])
            for route in routes:
                doc=page(session,route)
                assert doc.html["lang"]==lang,(route,lang)
                assert bool(doc.select_one("nav.admin-sidebar")) == route.startswith("/admin"), (route,lang)
                assert not re.search(r"\?\?[a-zA-Z][\w.]+",doc.get_text()),(route,lang)
                data=[(field.get("name"),[o.get("value",o.get_text(strip=True)) for o in field.select("option")]) for field in doc.select("main input[name],main select[name]")]
                if lang=="en":default[route]=data
                else: assert default[route]==data,(route,"localized form values changed")
                checked+=1
    result=post(cashier,"/language",dict(locale="km",page=event+"/record"),event+"/record")
    assert urlsplit(result.url).path==event+"/record"
    form=page(cashier,event+"/record")
    assert "កត់ចំណងដៃ" in form.get_text() and "ចំនួនប្រាក់" not in form.title.get_text()
    cash=page(cashier,event+"/cash")
    station=cash.select_one('select[name="station"] option')["value"]
    invalid=post(cashier,event+"/cash/open",dict(station=station,usd="-1",khr="0"),event+"/cash")
    error=BeautifulSoup(invalid.content,"html.parser").select_one(".alert-danger")
    assert error and re.search("[\u1780-\u17ff]",error.get_text()),"expected a Khmer cash validation message"
    print(f"PASS {checked} rendered bilingual route/role/locale combinations with stable input names and option values")
    cash=page(cashier,event+"/cash")
    receiver=next(o["value"] for o in cash.select('form[action$="/cash/close"] select[name=holder] option') if "Demo Wedding Owner" in o.get_text())
    post(cashier,event+"/cash/open",dict(station=station,usd="7",khr="0",openingSource="Family float",suppliedBy=receiver),event+"/cash")
    assert "Family float" in page(cashier,event+"/cash").get_text()
    post(cashier,event+"/cash/count-notes",{"usdNotes[5]":"1","usdNotes[1]":"2","usdOther":"0","khrOther":"0","holder":receiver,"destination":"Fixture safe"},event+"/cash")
    receipt=page(owner,event+"/cash").select_one('#closing-custody form[action$="/receive"]')
    assert receipt and not page(cashier,event+"/cash").select_one('#closing-custody form[action$="/receive"]')
    post(owner,receipt["action"],dict(received="true"),event+"/cash")
    assert not page(owner,event+"/cash").select_one('#closing-custody form[action$="/receive"]')
    print("PASS recorded opening float source, denomination close and named recipient physical handover acknowledgment",flush=True)
    post(owner,"/language",dict(locale="en",page="/events/new"),"/events/new")
    created=post(owner,"/events",dict(ceremony="WEDDING",name="Readiness HTTP fixture",bride="A",groom="B",
                 venue="Venue",date="2030-04-15",fx="4000"),"/events/new")
    draft=urlsplit(created.url).path
    assert re.fullmatch(r"/events/\d+",draft),draft
    review=page(owner,draft)
    assert review.select_one(f'a[href="{draft}#operating-procedures"]')
    assert review.select_one(f'a[href="{draft}/team"]')
    person=review.select_one('#readiness-assignment [name=assignee] option')["value"]
    assigned=post(owner,draft+"/readiness/tasks",dict(check="backup",assignee=person,due="2030-04-10"),draft)
    link=BeautifulSoup(assigned.content,"html.parser").select_one('a[href*="/tasks#task-"]')["href"]
    destination=urlsplit(link)
    assert page(owner,destination.path).find(id=destination.fragment)
    post(owner,draft+"/readiness",dict(backup="true",verification="true",evidence="Reviewed onsite"),draft)
    for lang in ("en","km"):
        post(owner,"/language",dict(locale=lang,page=draft),draft)
        history=page(owner,draft).select_one("#readiness-history")
        assert "Reviewed onsite" in history.get_text() and len(history.select("ul li"))==7
    assert cashier.get(base+draft).status_code==403
    print("PASS scoped readiness blocker links, task assignment, versioned review and bilingual history",flush=True)
    detail=next(a["href"] for a in page(admin,"/admin?q=cashier%40example.test").select("main a[href]") if re.fullmatch(r"/admin/users/\d+",a["href"]))
    result=post(admin,detail+"/role",dict(role="ADMIN",reason="Directory fixture assignment"),detail)
    assert page(admin,detail).select_one('form[action$="/grants"]')
    post(cashier,"/login",dict(username="cashier@example.test",password=demo_password),"/login")
    assert cashier.get(base+"/admin/users/export/csv").status_code==403
    post(admin,detail+"/grants",dict(key="directory.export",granted="true",reason="One approved export"),detail)
    assert cashier.get(base+"/admin/users/export/csv").ok
    assert cashier.get(base+"/admin/audit").status_code==403
    post(admin,detail+"/grants",dict(key="directory.export",granted="false",reason="Finished"),detail)
    assert cashier.get(base+"/admin/users/export/csv").status_code==403
    for lang in ("en","km"):
        post(admin,"/language",dict(locale=lang,page=detail),detail)
        assert page(admin,detail).select_one("main h1") and not re.search(r"\?\?[a-zA-Z]",page(admin,detail).get_text())
    assert admin.get(base+"/admin/audit/export/xlsx").content.startswith(b"PK")
    print("PASS delegated directory access, immediate grant revocation, filtered account detail in both locales, and audit export",flush=True)
    post(admin,"/language",dict(locale="en",page="/admin"),"/admin")
    invited="revoked-fixture@example.test"
    post(admin,"/admin/users/create",dict(name="Revoke fixture",email=invited,role="ADMIN"),"/admin")
    invited_detail=next(a["href"] for a in page(admin,"/admin?q="+invited).select("main a[href]") if re.fullmatch(r"/admin/users/\d+",a["href"]))
    revoke=page(admin,invited_detail).select_one('form[action$="/invitation/revoke"]')["action"]
    post(admin,revoke,{},invited_detail)
    assert not page(admin,invited_detail).select_one('form[action$="/invitation/revoke"]')
    audit=page(admin,"/admin/audit?q=ACCOUNT_INVITATION_REVOKED")
    assert int(audit.select_one("#audit-count").get_text().rsplit(" ",1)[-1])==len(audit.select("tbody tr"))
    print("PASS pending administrator setup revocation, filtered audit count and immutable invoice version in HTML and available PDF",flush=True)
    post(admin,"/admin/plans",dict(code="PRO",price="12",currency="USD",period="MONTH",details="HTTP schedule fixture",events=2,guests=10,staff=3,exports=3),"/admin/plans")
    article=next(a for a in page(admin,"/admin/plans").select("article.subpanel") if "HTTP schedule fixture" in a.get_text())
    publish=article.select_one("form")["action"]
    edit=article.select_one('a[href*="edit="]')["href"]
    editor=page(admin,edit).select_one('form[action="/admin/plans"]')
    assert editor.select_one('[name=price]')["value"]=="12.00"
    assert editor.select_one('[name=guests]')["value"]=="10",editor.select_one('[name=guests]')
    post(admin,"/admin/plans",dict(version=editor.select_one('[name=version]')["value"],code="PRO",price="12",currency="USD",period="MONTH",
         details="Edited HTTP schedule fixture",events=2,guests=10,staff=3,exports=3),edit)
    post(admin,publish,{},"/admin/plans")
    pro=publish.split("/")[-2]
    # The owner of this workspace already chose its zero-price plan earlier in this fixture.
    preview=billing+"/preview?plan="+pro
    chosen=page(anon,preview).select_one('form[action$="/subscribe"]')
    fields={f["name"]:f["value"] for f in chosen.select('input[type=hidden]') if f["name"]!="_csrf"}
    response=post(anon,chosen["action"],{**fields,"consent":"true"},preview)
    invoice=urlsplit(response.url).path.split("/")[-1]
    post(admin,"/admin/billing/"+invoice+"/verify",dict(reference="SYNTHETIC-HTTP",currency="USD",amount="12",confirmed="true"),"/admin/billing")
    preview=billing+"/preview?plan="+plan
    chosen=page(anon,preview).select_one('form[action$="/schedule"]')
    fields={f["name"]:f["value"] for f in chosen.select('input[type=hidden]') if f["name"]!="_csrf"}
    response=post(anon,chosen["action"],{**fields,"consent":"true"},preview)
    scheduled=urlsplit(response.url).path
    withdraw=page(anon,scheduled).select_one('form[action$="/withdraw"]')["action"]
    post(anon,withdraw,{},scheduled)
    assert not page(anon,scheduled).select_one('form[action$="/withdraw"]')
    print("PASS manual synthetic billing, confirmed term, effective-date preview and scheduled plan withdrawal over HTTP",flush=True)
    now=datetime.now(timezone(timedelta(hours=7)))
    setup=dict(start=(now-timedelta(minutes=1)).strftime("%Y-%m-%dT%H:%M"),end=(now+timedelta(minutes=20)).strftime("%Y-%m-%dT%H:%M"),
               en="Acceptance maintenance window",km="ពេលថែទាំសាកល្បង",pause="true",confirmed="true")
    post(admin,"/admin/settings/maintenance",setup,"/admin/settings")
    visitor=requests.Session()
    assert "Acceptance maintenance window" in page(visitor,"/").get_text()
    refused=post(visitor,"/register",register,"/register")
    assert "registration is paused" in refused.text
    assert page(owner,event+"/record").select_one("main")
    cancel=page(admin,"/admin/settings").select_one('form[action$="/cancel"]')["action"]
    post(admin,cancel,dict(confirmed="true"),"/admin/settings")
    assert "Acceptance maintenance window" not in page(visitor,"/").get_text()
    print("PASS public maintenance notice and registration pause, uninterrupted event screen, confirmed withdrawal",flush=True)
    planning=event+"/planning"
    options=page(owner,planning).select('input[name="reviewer"]')
    staff={option.find_parent("label").get_text(strip=True):option["value"] for option in options}
    chain=[staff["Demo MANAGER"],staff["Demo FINANCE"]]
    post(owner,planning+"/review-policy",{"mode":"SEQUENTIAL","reviewer":["",*reversed(chain)],
        "order_"+chain[0]:"1","order_"+chain[1]:"2"},planning)
    label="HTTP named planning review"
    post(owner,planning+"/budgets",dict(category="Catering",amount="40",currency="USD",reason=label),planning)
    reviewers={}
    for username in ("manager","finance"):
        reviewers[username]=requests.Session()
        post(reviewers[username],"/login",dict(username=username+"@example.test",password=demo_password),"/login")
    def voting_form(session):
        for form in page(session,planning).select('form[action$="/planning/review"]'):
            if label in form.find_parent("article").get_text():
                return form
    assert voting_form(reviewers["finance"]) is None
    for username in ("manager","finance"):
        form=voting_form(reviewers[username])
        assert form is not None,username
        fields={k:form.select_one('input[name="'+k+'"]')["value"] for k in ("type","id")}
        post(reviewers[username],form["action"],{**fields,"approve":"true","note":"HTTP independent decision"},planning)
    assert voting_form(reviewers["finance"]) is None
    assert "HTTP independent decision" in page(owner,planning).get_text()
    print("PASS named sequential budget policy, per-reviewer forms and independent final approval over restricted HTTP")
    print("PASS account exports, settings, subscription, invoice ownership, available PDF download, MFA enrollment and login challenge")
    print("PASS public pages, Khmer locale, support intake and triage, role boundaries, private profile, policy version acceptance and plan publication", flush=True)


def main():
    pg=Path(os.environ["PG_BIN"])
    security_only = os.environ.get("SECURITY_RECOVERY_ONLY") == "true"
    audit_only = os.environ.get("PROSPECTIVE_AUDIT_ONLY") == "true"
    parity_only = os.environ.get("REPORT_PARITY_ONLY") == "true"
    feature_sweep = os.environ.get("M01_M12_ONLY") == "true"
    if (security_only or parity_only or feature_sweep or audit_only) and os.environ.get("CHECK_RUNTIME_GRANTS")!="true":
        raise ValueError("Focused platform fixtures require restricted runtime grants")
    with tempfile.TemporaryDirectory(prefix="chamnongdai-platform-") as temporary:
        work=Path(temporary)
        db_port,app_port=port(),port()
        pw=secrets.token_hex(20)
        admin=secrets.token_hex(20)
        env=dict(os.environ,PGHOST="127.0.0.1",PGPORT=str(db_port),PGPASSWORD=pw,PGUSER="postgres",
                 DB_URL=f"jdbc:postgresql://127.0.0.1:{db_port}/platform_fixture",DB_USER="postgres",DB_PASSWORD=pw,
                 DEMO_PASSWORD=secrets.token_hex(20),SUPER_ADMIN_EMAIL="platform-fixture@example.test",SUPER_ADMIN_PASSWORD=admin,RUN_DB_TESTS="true",COOKIE_SECURE="false",
                 APP_MANUAL_BILLING="true",APP_NOTICE_RELAY_CHANNELS="",APP_NOTICE_RELAY_URL="",APP_NOTICE_RELAY_TOKEN="",
                 APP_PHONE_RELAY_URL="",APP_PHONE_RELAY_TOKEN="",APP_PHONE_VERIFY_KEY="",SMTP_HOST="",MFA_ENCRYPTION_KEY=__import__("base64").b64encode(secrets.token_bytes(32)).decode())
        for key in ("SMTP_HOST","SMTP_FROM","APP_PUBLIC_ORIGIN","MFA_REQUIRE_ADMIN","SPRING_PROFILES_ACTIVE","RUN_DEMO_SEED_TESTS"):
            env.pop(key,None)
        def command(*args, **kwargs):
            return subprocess.run([str(x) for x in args],env=env,check=True,**kwargs)
        password_file=work/"pw"
        receipt=work/"backup.properties"
        receipt.write_text("completed_at="+datetime.now(timezone.utc).isoformat()+"\nsha256="+hashlib.sha256(b"synthetic encrypted archive fixture").hexdigest()+"\n",encoding="utf-8")
        env["APP_BACKUP_STATUS_PATH"]=str(receipt)
        mailbox=work/"mailbox"
        mailbox.mkdir()
        env["APP_DEV_MAIL_DIR"]=str(mailbox)
        env["APP_BACKUP_MAX_AGE_HOURS"]="24"
        password_file.write_text(pw)
        cluster=work/"pgdata"
        command(pg/"initdb","-D",cluster,"-U","postgres","--auth=scram-sha-256","--encoding=UTF8","--locale=C",f"--pwfile={password_file}",stdout=subprocess.DEVNULL)
        password_file.unlink()
        command(pg/"pg_ctl","-D",cluster,"-l",work/"postgres.log","-o",f"-h 127.0.0.1 -p {db_port}","-w","start")
        try:
            command(pg/"createdb","platform_fixture")
            build=work/"build"
            shutil.copytree(ROOT/"src",build/"src")
            shutil.copy(ROOT/"pom.xml",build/"pom.xml")
            shutil.copy(ROOT/"db"/"runtime-grants.sql",build/"runtime-grants.sql")
            tests = "LoginSessionsTest" if security_only else "PlatformWorkflowTest,RequestLimitsTest,SecondFactorTest,LoginSessionsTest,BillingWorkflowTest,LocaleCoverageTest,ReadinessWorkflowTest,AdminDelegationTest,BackupStatusTest,SimulatedProviderCallbackTest,ShiftCustodyTest,PlanningReviewsTest,ExpenseCustodyTest"
            if feature_sweep:
                tests += ",WorkspaceProductTest,DatabaseWorkflowTest,GuestOperationsTest,VerifiedLoginPolicyTest,RouteSecurityTest#requestBoundariesHoldForTheWholeMvcInventory"
            if feature_sweep and os.environ.get("M01_M12_HTTP_RECHECK")=="true":
                tests="VerifiedLoginPolicyTest"
            if audit_only:
                tests="StructuredAuditTest,PlatformWorkflowTest,GuestOperationsTest,PlanningReviewsTest,ShiftCustodyTest,WorkspaceProductTest,LocaleCoverageTest"
            command(shutil.which("mvn"),"-o","clean","package","-Dtest="+("ReportParityFixtureTest" if parity_only else tests),cwd=build)
            if os.environ.get("CHECK_RUNTIME_GRANTS")=="true":
                from psycopg2 import connect
                runtime_password=secrets.token_hex(20)
                with connect(host="127.0.0.1",port=db_port,dbname="platform_fixture",user="postgres",password=pw) as connection, connection.cursor() as cursor:
                    cursor.execute("CREATE ROLE platform_runtime LOGIN PASSWORD %s",(runtime_password,))
                command(pg/"psql","-X","-v","ON_ERROR_STOP=1","-d","platform_fixture","-v","runtime_role=platform_runtime","-f",build/"runtime-grants.sql",stdout=subprocess.DEVNULL)
                env.update(DB_USER="platform_runtime",DB_PASSWORD=runtime_password,SPRING_FLYWAY_ENABLED="false")
                print("Checking platform HTTP workflows with the restricted runtime login",flush=True)
            log=work/"app.log"
            with log.open("w") as output:
                info=command("java","-XshowSettings:properties","-version",stderr=subprocess.PIPE,text=True)
                java_home=re.search(r"(?m)^\s*java\.home = (.+)$",info.stderr).group(1).strip()
                java=Path(java_home)/"bin"/("java.exe" if os.name=="nt" else "java")
                app=subprocess.Popen([str(java),"-jar",str(next((build/"target").glob("*.jar"))),"--spring.profiles.active=demo","--server.address=127.0.0.1",f"--server.port={app_port}"],env=env,stdout=output,stderr=subprocess.STDOUT)
                try:
                    base=f"http://127.0.0.1:{app_port}"
                    for _ in range(100):
                        if app.poll() is not None: raise RuntimeError("Application exited")
                        try:
                            if requests.get(base+"/login",timeout=1).ok: break
                        except requests.RequestException: pass
                        time.sleep(.3)
                    if parity_only:
                        from report_parity import exercise_report_parity
                        exercise_report_parity(base,env["DEMO_PASSWORD"],ROOT/"target")
                    elif audit_only:
                        from prospective_audit import exercise_prospective_audit
                        with connect(host="127.0.0.1",port=db_port,dbname="platform_fixture",user="platform_runtime",password=runtime_password) as db:
                            db.autocommit=True
                            exercise_prospective_audit(base,env["DEMO_PASSWORD"],db)
                    elif security_only:
                        from security_recovery import exercise,inspect_logs
                        fixture_db=dict(host="127.0.0.1",port=db_port,dbname="platform_fixture",user="platform_runtime",password=runtime_password)
                        from contextlib import closing
                        with closing(connect(**fixture_db)) as connection:
                            probes=exercise(base,connection,mailbox,env["DEMO_PASSWORD"],admin)
                        probes.update({"database password":runtime_password,"MFA encryption key":env["MFA_ENCRYPTION_KEY"]})
                    else:
                        if not (feature_sweep and os.environ.get("M01_M12_SCOPED_HTTP")=="true"):
                            verify(base,admin,env["DEMO_PASSWORD"])
                        if feature_sweep:
                            from early_features import exercise_early_features
                            with connect(host="127.0.0.1",port=db_port,dbname="platform_fixture",user="platform_runtime",password=runtime_password) as db:
                                exercise_early_features(base,admin,env["DEMO_PASSWORD"],db,mailbox)
                except Exception:
                    if security_only:
                        raise
                    lines=log.read_text(errors="replace").splitlines()
                    print("\n".join(line for line in lines if "Caused by:" in line or " ERROR " in line)[-3500:]); raise
                finally:
                    app.terminate()
                    app.wait(timeout=25)
            if security_only:
                with closing(connect(**fixture_db)) as connection:
                    inspect_logs(log,connection,probes)
        finally:
            command(pg/"pg_ctl","-D",cluster,"-m","fast","-w","stop")

if __name__=="__main__": main()







