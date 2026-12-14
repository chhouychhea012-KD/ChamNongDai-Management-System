"""Versioned corrections using two independently verified incoming transfers on one gift."""
from uuid import uuid4
from base64 import b64decode
from bs4 import BeautifulSoup


def exercise_adjustment_revision(base, owner, reviewer, form, scalar, event, gift, payment, account, other_reference):
    path=f"/events/{event}"
    def data(why):
        return dict(gift=gift,kind="CORRECTION",amount="0.25",reason=why,key=str(uuid4()),
                    direction="DECREASE",evidence="Signed count sheet")
    original=data("Review incoming amount")
    media=path+f"/files/PAYMENT/{payment}"
    files=owner.get(base+media,timeout=10)
    csrf=BeautifulSoup(files.content,"html.parser").select_one('input[name="_csrf"]')["value"]
    png=b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAIAAACQd1PeAAAADElEQVR4nGNgYGAAAAAEAAH2FzhVAAAAAElFTkSuQmCC")
    upload=owner.post(base+media,data=dict(_csrf=csrf,caption="Counter sheet"),
                      files={"file":("envelope.png",png,"image/png")},timeout=10)
    assert upload.status_code==200,upload.status_code
    attachment=str(scalar("SELECT id FROM private_image WHERE event_id=%s AND kind='PAYMENT' AND target_id=%s",event,payment))
    original["attachment"]=attachment
    original.update(payment=payment,giftVersion=2,
                    posting=scalar("SELECT max(id) FROM ledger_entry WHERE payment_id=%s",payment))
    detail=form(owner,path+"/adjustments/request",original)
    assert BeautifulSoup(detail.content,"html.parser").select_one('form[action$="/adjustments/revise"]')
    assert not BeautifulSoup(owner.get(base+media,timeout=10).content,"html.parser").select_one('form[action$="/remove"]')
    request=scalar("SELECT id FROM adjustment WHERE event_id=%s AND request_key=%s",event,original["key"])
    assert scalar("SELECT target_gift_version FROM adjustment WHERE id=%s",request)==2
    assert reviewer.get(base+path+"/files/image/"+attachment,timeout=10).status_code==200
    # Approving the second line changes the receipt without changing the first line's ledger.
    form(reviewer,path+"/bank/statement",dict(account=account,reference=other_reference,amount="3.75",date="2026-01-01"))
    other=scalar("SELECT id FROM payment WHERE gift_id=%s AND reference=%s",gift,other_reference)
    form(reviewer,path+"/payments/verify",dict(payment=other,approve="true",reason="Checked second transfer"))
    form(reviewer,path+"/adjustments/review",dict(id=request,approve="true",reason="Decision on old receipt"),error=True)
    changed=data("Updated receipt checked")
    changed.update(id=request,revisionReason="Second transfer independently confirmed",giftVersion=2,posting=original["posting"])
    form(owner,path+"/adjustments/revise",changed,error=True)
    assert scalar("SELECT status FROM adjustment WHERE id=%s",request)=="PENDING"
    changed["giftVersion"]=3
    revised=form(owner,path+"/adjustments/revise",changed)
    assert "Second transfer independently confirmed" in revised.text
    form(owner,path+"/adjustments/revise",changed)
    replacement=scalar("SELECT id FROM adjustment WHERE replaces_id=%s",request)
    assert scalar("SELECT status FROM adjustment WHERE id=%s",request)=="CANCELLED"
    decision=dict(id=replacement,approve="true",reason="Checked original and revised count")
    form(owner,path+"/adjustments/review",decision,error=True)
    form(reviewer,path+"/adjustments/review",decision)
    form(reviewer,path+"/adjustments/review",decision)
    assert scalar("SELECT count(*) FROM ledger_entry WHERE adjustment_id=%s",replacement)==1
    assert scalar("SELECT count(*) FROM ledger_entry WHERE adjustment_id=%s",request)==0
    print("PASS correction target snapshot, stale review/submission, reasoned atomic revision, self-review denial and one posting under restricted role",flush=True)
