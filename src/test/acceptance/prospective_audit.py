"""Verify post-migration targets and sanitized journal outcomes through normal application requests."""
import time
from urllib.parse import urlsplit
from uuid import uuid4
import requests
from bs4 import BeautifulSoup


def exercise_prospective_audit(base, password, database):
    def rows(sql, *params):
        with database.cursor() as cursor:
            cursor.execute(sql, params)
            return cursor.fetchall() if cursor.description else []

    def post(session, path, fields, source="/dashboard"):
        page=session.get(base+source,timeout=12)
        page.raise_for_status()
        csrf=BeautifulSoup(page.content,"html.parser").select_one('input[name="_csrf"]')["value"]
        return session.post(base+path,data={"_csrf":csrf,**fields},allow_redirects=False,timeout=12)

    deadline=time.monotonic()+45
    while not rows("SELECT id FROM wedding WHERE name='ChamNongDai Demo Wedding'"):
        assert time.monotonic()<deadline,"seed did not finish"
        time.sleep(.25)
    demo,=rows("SELECT id FROM wedding WHERE name='ChamNongDai Demo Wedding'")[0]
    owner,cashier=requests.Session(),requests.Session()
    for name,session in (("owner",owner),("cashier",cashier)):
        signed=post(session,"/login",dict(username=name+"@example.test",password=password),"/login")
        assert signed.status_code==302 and signed.headers["Location"].endswith("/dashboard")
    owner_id,=rows("SELECT id FROM app_user WHERE email='owner@example.test'")[0]
    cashier_id,=rows("SELECT id FROM app_user WHERE email='cashier@example.test'")[0]
    secret="audit-private-"+uuid4().hex
    profile=dict(name="Audit fixture",bride="A",groom="B",venue="Venue",date="2031-06-05",fx="4100")
    created=post(owner,"/events",dict(ceremony="WEDDING",**profile),"/events/new")
    assert created.status_code==302,(created.status_code,created.text[:300])
    path=urlsplit(created.headers["Location"]).path
    event=int(path.split("/")[-1])

    for reason,expected in (("Contract rate review","Contract rate review"),("token="+secret,"[redacted]")):
        response=post(owner,path+"/edit",dict(**{**profile,"fx":"4200"},auditReason=reason))
        assert response.status_code==302
        found=rows("""SELECT id,target_type,target_id,actor_id,before_state,after_state,change_reason,outcome
            FROM audit_log WHERE event_id=%s AND action='WEDDING_UPDATED' AND correlation_id=%s::uuid""",event,response.headers["X-Request-ID"])
        entry,typ,target,actor,before,after,why,outcome=found[0]
        assert (typ,target,actor,why,outcome)==("EVENT",str(event),owner_id,expected,"SUCCESS")
        assert set(before)==set(after)=={"rate","status"} and after["rate"]==4200
        if expected!="[redacted]": assert before["rate"]==4100
        audit=owner.get(base+path+"/audit",params={"target":event,"action":"WEDDING_UPDATED"},timeout=10)
        assert audit.ok and f"/entries/{entry}" in audit.text
        detail=owner.get(base+path+f"/audit/entries/{entry}",timeout=10)
        assert detail.ok and response.headers["X-Request-ID"] in detail.text and expected in detail.text and secret not in detail.text

    guest=dict(name="Protected guest "+secret,phone="012349978",side="SHARED",invited="3")
    saved=post(owner,path+"/guests/save",guest)
    assert saved.status_code==302
    guest_id,=rows("SELECT id FROM guest WHERE event_id=%s AND name=%s",event,guest["name"])[0]
    assert rows("SELECT target_id,after_state FROM audit_log WHERE correlation_id=%s::uuid AND action='GUEST_SAVED'",saved.headers["X-Request-ID"])==[(str(guest_id),dict(side="SHARED",group_id=None,invited=3))]
    duplicate=post(owner,path+"/guests/save",dict(**guest,duplicate="true",duplicateReason="token="+secret))
    assert duplicate.status_code==302
    assert rows("SELECT target_type,change_reason,detail FROM audit_log WHERE action='GUEST_DUPLICATE_OVERRIDE' AND correlation_id=%s::uuid",duplicate.headers["X-Request-ID"])==[("GUEST","[redacted]","Duplicate override confirmed")]

    group=post(owner,path+"/groups",{"name":secret})
    group_id,=rows("SELECT id FROM guest_group WHERE event_id=%s AND name=%s",event,secret)[0]
    assert rows("SELECT target_type,target_id FROM audit_log WHERE correlation_id=%s::uuid",group.headers["X-Request-ID"])==[("GUEST_GROUP",str(group_id))]
    form=dict(email="ignored@example.test",role="OWNER",actor=owner_id,reason="token="+secret)
    member_denied=post(cashier,f"/events/{demo}/team/add",form)
    assert member_denied.status_code==403
    assert rows("SELECT event_id,actor_id,target_type,target_id,outcome FROM audit_log WHERE action='ACCESS_DENIED' AND correlation_id=%s::uuid",member_denied.headers["X-Request-ID"])==[(demo,cashier_id,"EVENT",str(demo),"DENIED")]
    outside=post(cashier,path+"/team/add",form)
    assert outside.status_code==403
    assert rows("SELECT event_id,actor_id,target_type,outcome FROM audit_log WHERE action='ACCESS_DENIED' AND correlation_id=%s::uuid",outside.headers["X-Request-ID"])==[(None,cashier_id,"PERMISSION","DENIED")]
    bad_csrf=cashier.post(base+f"/events/{demo}/team/add",data=form,timeout=10)
    assert bad_csrf.status_code==403
    assert rows("SELECT event_id,target_id,outcome FROM audit_log WHERE action='ACCESS_DENIED' AND correlation_id=%s::uuid",bad_csrf.headers["X-Request-ID"])==[(None,"SecurityFilterChain","DENIED")]

    space,=rows("SELECT id FROM workspace WHERE kind='PERSONAL' AND owner_id=%s",owner_id)[0]
    rows("INSERT INTO workspace_member(workspace_id,user_id,role) VALUES(%s,%s,'MEMBER') ON CONFLICT(workspace_id,user_id) DO UPDATE SET role='MEMBER'",space,cashier_id)
    database.commit()
    denied=post(cashier,f"/workspaces/{space}/profile",dict(name=secret,currency="USD",locale="en"))
    assert denied.status_code==403
    assert rows("SELECT actor_id,target_type,target_id,outcome FROM workspace_audit WHERE workspace_id=%s AND correlation_id=%s::uuid AND action='ACCESS_DENIED'",space,denied.headers["X-Request-ID"])==[(cashier_id,"WORKSPACE",space,"DENIED")]
    assert rows("""SELECT count(*) FROM (SELECT to_jsonb(a)::text value FROM audit_log a
                UNION ALL SELECT to_jsonb(w)::text FROM workspace_audit w) journal WHERE value LIKE %s""","%"+secret+"%")==[(0,)]
    print("PASS M44 prospective audit: original/new rate, entered/redacted reasons, directory and detail; guest snapshots and real group/guest IDs; event, workspace, foreign-scope and CSRF denials bound to their HTTP correlation and authenticated actor; private sentinel absent from both journals",flush=True)
