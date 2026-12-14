"""Check disabled and configured profile retention on a disposable installation."""
from pathlib import Path
import os
import tempfile
from urllib.parse import urlsplit

from bs4 import BeautifulSoup
import requests
from run import run_suite
from settings_governance import check

ROOT_PAGE="/admin/settings/retention"
PHONE="099731604"
ADDRESS="Private example apartment 704"
NAME_KM="ឈ្មោះសាកល្បងឯកជន"


def document(base, session, path):
    result=session.get(base+path,timeout=8)
    assert result.status_code==200,(path,result.status_code)
    return BeautifulSoup(result.content,"html.parser")


def post(base, session, path, fields, source, expected=200):
    token=document(base,session,source).select_one('input[name="_csrf"]')["value"]
    response=session.post(base+path,data={**fields,"_csrf":token},timeout=10)
    assert response.status_code==expected,(path,response.status_code)
    return response


def login(base, username, password):
    session=requests.Session()
    result=post(base,session,"/login",dict(username=username+"@example.test",password=password),"/login")
    assert urlsplit(result.url).path in ("/dashboard","/admin")
    return session


def no_contact_leak(page):
    markup=str(page.main)
    assert all(value not in markup for value in (PHONE,ADDRESS,NAME_KM,"retention-fixture@example.test")),markup


def disabled(base, password):
    public=requests.Session()
    terms=document(base,public,"/register").select_one('input[name="terms"]')
    form=dict(name="Retention fixture",email="retention-fixture@example.test",phone=PHONE,password=password,confirm=password)
    if terms:form["terms"]=terms["value"]
    post(base,public,"/register",form,"/register")
    client=login(base,"retention-fixture",password)
    post(base,client,"/profile/preferences",dict(nameKm=NAME_KM,address=ADDRESS,locale="en",timezone="Etc/UTC"),"/profile")
    assert ADDRESS in str(document(base,client,"/profile").main)
    closed=post(base,client,"/profile/close",dict(password=password,confirm="true"),"/profile")
    assert urlsplit(closed.url).path in ("/","/login")
    privileged=login(base,"superadmin",password)
    page=document(base,privileged,ROOT_PAGE)
    assert "Configure the approved retention period" in page.main.get_text()
    assert not page.main.find("form")
    no_contact_leak(page)
    ordinary=login(base,"admin",password)
    assert ordinary.get(base+ROOT_PAGE).status_code==403
    post(base,ordinary,ROOT_PAGE+"/1",dict(confirmed="true"),"/admin",403)
    post(base,privileged,ROOT_PAGE+"/1",dict(confirmed="true"),ROOT_PAGE,400)
    print("PASS disabled profile retention | no candidate forms or private contact data, ordinary admin blocked from GET and POST",flush=True)


def enabled(base, password):
    privileged=login(base,"superadmin",password)
    ordinary=login(base,"admin",password)
    page=document(base,privileged,ROOT_PAGE)
    no_contact_leak(page)
    forms=page.main.select('form[action^="/admin/settings/retention/"]')
    assert len(forms)==1 and "local-release-review" in page.main.get_text()
    route=forms[0]["action"]
    assert forms[0].select_one('input[name="confirmed"][required]')
    post(base,ordinary,route,dict(confirmed="true"),"/admin",403)
    post(base,privileged,route,{},ROOT_PAGE,400)
    assert document(base,privileged,ROOT_PAGE).main.find("form")
    post(base,privileged,route,dict(confirmed="true"),ROOT_PAGE)
    assert not document(base,privileged,ROOT_PAGE).main.find("form")
    print("PASS enabled profile retention | reviewed account ID and closure time only, explicit super-admin approval, closed profile disappeared from candidates",flush=True)


def verify(work, env, java, jar):
    disabled_env={key:value for key,value in env.items() if key not in ("APP_CLOSED_PROFILE_DAYS","APP_CLOSED_PROFILE_POLICY")}
    check(work,disabled_env,java,jar,disabled)
    check(work,{**disabled_env,"APP_CLOSED_PROFILE_DAYS":"0","APP_CLOSED_PROFILE_POLICY":"local-release-review"},java,jar,enabled)


if __name__=="__main__":
    if not __debug__:
        raise SystemExit("Assertions must remain enabled")
    os.environ["CHECK_RUNTIME_GRANTS"]="true"
    with tempfile.TemporaryDirectory(prefix="chamnongdai-retention-") as directory:
        run_suite(Path(directory),tests="DemoDataSeederTest,ProfileRetentionTest",runtime_check=verify)
