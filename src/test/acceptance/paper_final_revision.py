"""Run receipt-preserving paper and final-signoff revisions in one new ceremony."""
from urllib.parse import urlsplit
from uuid import uuid4
from bs4 import BeautifulSoup

def exercise_paper_final(base,owner,finance,cashier,manager,form,scalar):
    name="Revised paper "+uuid4().hex[:8]
    e=urlsplit(form(owner,"/events",dict(name=name,bride="A",groom="B",venue="Hall",date="2027-07-04",fx="4000")).url).path
    event=int(e.rsplit("/",1)[1])
    for login,role in [("cashier","CASHIER"),("finance","FINANCE"),("manager","MANAGER")]:
        form(owner,e+"/team/add",dict(email=login+"@example.test",role=role))
    identities=[scalar("SELECT id FROM app_user WHERE email=%s",who+"@example.test") for who in ("finance","manager")]
    directory=owner.get(base+e+"/approvals/policies",timeout=10)
    assert directory.ok and all("#"+str(person) in directory.text for person in identities)
    for kind,mode in [("PAPER","SEQUENTIAL"),("FINALIZATION","PARALLEL")]:
        form(owner,e+"/approvals/policies",dict(kind=kind,mode=mode,reviewers=",".join(map(str,identities))))
    form(owner,e+"/guests/import",dict(content="Received Guest\t\tSHARED\t1"))
    guest=scalar("SELECT min(id) FROM guest WHERE event_id=%s",event)
    form(owner,e+"/readiness",dict(backup="true",verification="true",evidence="Rehearsed paper controls"))
    for status in ("PREPARING","READY","ACTIVE"):
        form(owner,e+"/status",dict(next=status))
    station=scalar("SELECT min(id) FROM station WHERE event_id=%s",event)
    form(cashier,e+"/cash/open",dict(station=station,usd="0",khr="0"))
    form(cashier,e+"/paper-intake",dict(code="SLIP-001",guest=guest,usd="6",khr="0",item="",fx="4000"))
    paper=scalar("SELECT id FROM paper_intake WHERE event_id=%s",event)
    old=f"/reviews/{event}/PAPER/{paper}"
    form(finance,old+"/changes",dict(reason="Check actual amount"))
    assert "/revise-paper" in cashier.get(base+old,timeout=10).text
    form(cashier,old+"/revise-paper",dict(usd="7",khr="0",item="",fx="4000",explanation="Verified the printed slip"))
    revised=scalar("SELECT id FROM paper_intake WHERE event_id=%s AND replaces_id=%s",event,paper)
    form(finance,e+f"/paper-intake/{revised}/review",dict(decision="APPROVED",note="Checked the physical slip"))
    assert scalar("SELECT state FROM paper_intake WHERE id=%s",revised)=="PENDING"
    assert scalar("SELECT count(*) FROM gift WHERE event_id=%s",event)==0
    detail=manager.get(base+f"/reviews/{event}/PAPER/{revised}",timeout=10)
    assert detail.ok and "Checked the physical slip" in detail.text
    form(manager,e+f"/paper-intake/{revised}/review",dict(decision="APPROVED",note="Second independent check"))
    for _ in range(2): form(cashier,e+f"/paper-intake/{revised}/post",{})
    form(cashier,e+"/cash/close",dict(usd="7",khr="0"))
    form(owner,e+"/status",dict(next="RECONCILING"))
    initial=scalar("SELECT max(id) FROM audit_log WHERE event_id=%s AND action='WEDDING_STATUS'",event)
    old=f"/reviews/{event}/FINALIZATION/{initial}"
    form(finance,old+"/changes",dict(reason="Add closing explanation"))
    assert "/revise-final" in owner.get(base+old,timeout=10).text
    form(owner,old+"/revise-final",dict(explanation="Checked signed count against paper"))
    report=finance.get(base+e+"/reports",timeout=10)
    signoff=BeautifulSoup(report.content,"html.parser").find("form",action=e+"/reports/review")
    assert report.ok and signoff is not None
    versions={field:signoff.select_one(f'input[name={field}]')["value"] for field in ["request","auditCutoff","ledgerCutoff"]}
    assert int(versions["request"])!=initial
    form(manager,e+"/reports/review",versions)
    assert scalar("SELECT count(*) FROM event_final_report WHERE event_id=%s",event)==0
    form(finance,e+"/reports/review",versions)
    form(owner,e+"/status",dict(next="COMPLETED"))
    assert scalar("SELECT usd FROM event_final_report WHERE event_id=%s",event)==7
    assert scalar("SELECT count(*) FROM ledger_entry WHERE event_id=%s",event)==1
    print("PASS linked paper and final revisions, sequential/parallel scoped policy forms, one signed receipt and only final sign-off at versioned cutoffs",flush=True)
