"""Exercise repeatable transfers through the normal MVC form in the dedicated demo ceremony."""
from urllib.parse import urlsplit
from uuid import uuid4

def exercise_multi_transfer(base,owner,reviewer,form,scalar):
    event=scalar("SELECT id FROM wedding WHERE name=%s ORDER BY id LIMIT 1","ChamNongDai Demo Wedding")
    path=f"/events/{event}"
    tag=uuid4().hex
    form(owner,path+"/guests/save",dict(name="Multi "+tag,side="SHARED",invited=1))
    guest=scalar("SELECT id FROM guest WHERE name=%s AND event_id=%s","Multi "+tag,event)
    accounts={}
    for currency in ("USD","KHR"):
        form(owner,path+"/bank/accounts",dict(bankName="Multi "+tag,identifier=tag+currency,currency=currency))
        account=scalar("SELECT id FROM receiving_account WHERE event_id=%s AND bank_name=%s AND currency=%s",event,"Multi "+tag,currency)
        form(reviewer,path+f"/bank/accounts/{account}/verify",{})
        accounts[currency]=str(account)
    page=owner.get(base+path+"/record")
    assert page.status_code==200 and 'id="add-payment-line"' in page.text and 'name="lineAmount"' in page.text
    data=dict(guest=guest,key=str(uuid4()), digitalUsd="0",digitalKhr="0",lineMethod=["BANK","QR","BANK"],
              lineCurrency=["USD","USD","KHR"],lineAmount=["2.25","3.75","8000"],
              lineAccount=[accounts["USD"],accounts["USD"],accounts["KHR"]],
              lineReference=["first,"+tag,"second-"+tag,"third-"+tag])
    detail=form(owner,path+"/record",data)
    gift=int(urlsplit(detail.url).path.rsplit("/",1)[1])
    reordered={key:(list(reversed(value)) if isinstance(value,list) else value) for key,value in data.items()}
    assert urlsplit(form(owner,path+"/record",reordered).url).path.endswith(f"/gifts/{gift}")
    assert scalar("SELECT count(*) FROM payment WHERE gift_id=%s",gift)==3
    assert scalar("SELECT count(*) FROM gift_receipt WHERE gift_id=%s",gift)==1
    assert scalar("SELECT pending_usd FROM gift_receipt WHERE gift_id=%s",gift)==6
    assert scalar("SELECT pending_khr FROM gift_receipt WHERE gift_id=%s",gift)==8000
    altered={**data,"lineAmount":["2.26","3.75","8000"]}
    rejected=form(owner,path+"/record",altered,error=True)
    assert "2.26" in rejected.text and "first,"+tag in rejected.text
    form(reviewer,path+"/bank/statement",dict(account=accounts["USD"],reference="first,"+tag,amount="2.25",date="2026-01-01"))
    payment=scalar("SELECT id FROM payment WHERE gift_id=%s AND reference=%s",gift,"first,"+tag)
    form(reviewer,path+"/payments/verify",dict(payment=payment,approve="true",reason="Checked distinct incoming line"))
    assert scalar("SELECT count(*) FROM payment WHERE gift_id=%s AND status='PENDING'",gift)==2
    assert str(scalar("SELECT usd FROM gift_receipt WHERE gift_id=%s ORDER BY version DESC LIMIT 1",gift))=="2.25"
    assert scalar("SELECT count(*) FROM ledger_entry WHERE payment_id=%s",payment)==1
    print("PASS three digital lines in one gift, CSV punctuation in reference, reordered replay, retained form after altered retry and independent verification",flush=True)
    from adjustment_revision import exercise_adjustment_revision
    exercise_adjustment_revision(base,owner,reviewer,form,scalar,event,gift,payment,accounts["USD"],"second-"+tag)
