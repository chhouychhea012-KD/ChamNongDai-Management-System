"""Rehearse optional feature checkout with authenticated users on a disposable PostgreSQL cluster."""
import os
from pathlib import Path
import tempfile
from urllib.parse import urlsplit
from uuid import uuid4

from bs4 import BeautifulSoup
import requests

import run
import workflow


class Checked(Exception):
    pass


def exercise(base,db,*args,**kwargs):
    def soup(response):
        return BeautifulSoup(response.content,"html.parser")
    def post(session,path,data,source="/dashboard"):
        csrf=soup(session.get(base+source)).select_one('input[name="_csrf"]')["value"]
        return session.post(base+path,data={**data,"_csrf":csrf},timeout=15)
    def ok(session,path,data,source="/dashboard"):
        response=post(session,path,data,source)
        assert response.status_code==200 and not soup(response).select_one(".alert-danger"),(path,response.status_code)
        return response
    def login(name):
        session=requests.Session()
        ok(session,"/login",dict(username=name+"@example.test",password="DemoPassword123!"),"/login")
        return session
    def scalar(query,*params):
        with db.cursor() as cursor:
            cursor.execute(query,params)
            return cursor.fetchone()[0]
    owner,superuser,admin=map(login,["owner","superadmin","admin"])
    workspace=urlsplit(ok(owner,"/workspaces",dict(name="Features",kind="FAMILY",locale="en",currency="USD")).url).path
    wid=int(workspace.split("/")[-1])
    event=urlsplit(ok(owner,"/events",dict(name="Feature event",ceremony="HOUSEWARMING",workspace=wid,host="Host",date="2027-04-02",venue="Hall",fx="4100")).url).path
    eid=int(event.split("/")[-1])
    ok(owner,workspace+"/history/contacts",dict(name="Before checkout"))
    fields=dict(code="BUSINESS",price="0",currency="USD",period="MONTH",details="Feature HTTP",
                events=10,guests=50,staff=10,exports=20,configureFeatures="true",features=["seating"])
    assert post(admin,"/admin/plans",fields,"/admin").status_code==403
    ok(superuser,"/admin/plans",fields,"/admin")
    plan=scalar("SELECT id FROM plan_version WHERE details='Feature HTTP'")
    editor=soup(superuser.get(base+f"/admin/plans?edit={plan}"))
    assert [field["value"] for field in editor.select('input[name=features][checked]')]==["seating"]
    ok(superuser,f"/admin/plans/{plan}/publish",{},"/admin")
    billing=workspace+"/billing"
    response=owner.get(base+billing+"/preview",params={"plan":plan})
    assert response.status_code==200
    quote=soup(response)
    assert "Editing access will end for" in quote.get_text() and "Invitations and RSVP" in quote.get_text()
    ok(owner,billing+"/subscribe",dict(plan=plan,requestKey=str(uuid4()),total="0",consent="true"))
    ok(owner,event+"/tables",dict(name="Enabled table",zone="Hall",capacity=4))
    assert scalar("SELECT count(*) FROM seating_table WHERE event_id=%s",eid)==1
    for path,data in [(workspace+"/history/contacts",dict(name="Denied")), (event+"/planning/vendors",dict(name="Denied",category="Venue")),
                      (event+"/invitations/draft",dict(heading="Denied",message="No new publication",venue="Hall",scheduled="2027-04-02",deadline="2027-03-01"))]:
        denied=post(owner,path,data)
        assert (denied.status_code==400 or soup(denied).select_one(".alert-danger")), (path,denied.status_code)
        assert "workspace plan" in denied.text.lower(),path
    assert scalar("SELECT count(*) FROM family_contact WHERE workspace_id=%s",wid)==1
    assert "Before checkout" in owner.get(base+workspace+"/history").text
    assert scalar("SELECT count(*) FROM invitation_draft WHERE event_id=%s",eid)==0
    print("PASS super-admin feature selection, owner checkout impact, restricted direct writes, allowed seating and existing history",flush=True)
    raise Checked


if __name__=="__main__":
    workflow.exercise=exercise
    os.environ["CHECK_RUNTIME_GRANTS"]="true"
    with tempfile.TemporaryDirectory(prefix="plan-features-") as work:
        try:
            run.run_suite(Path(work),tests="DemoDataSeederTest,LocaleCoverageTest,PlanEntitlementsTest,BillingWorkflowTest")
        except Checked:
            pass
