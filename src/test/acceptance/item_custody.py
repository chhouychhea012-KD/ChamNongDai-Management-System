"""Private physical gift-custody workflow against real account sessions and database state."""
from urllib.parse import urlsplit
from uuid import uuid4
from bs4 import BeautifulSoup

def exercise_item_custody(base,owner,cashier,manager,reception,form,post,scalar):
    event=scalar("SELECT id FROM wedding WHERE name=%s ORDER BY id LIMIT 1","ChamNongDai Demo Wedding")
    scoped=f"/events/{event}"
    title="Fixture bowl "+uuid4().hex
    form(owner,scoped+"/guests/save",dict(name=title,side="SHARED",invited=1))
    guest=scalar("SELECT id FROM guest WHERE event_id=%s AND name=%s",event,title)
    gift=int(urlsplit(form(owner,scoped+"/record",dict(guest=guest,key=str(uuid4()),item=title)).url).path.rsplit("/",1)[1])
    item=scalar("SELECT id FROM gift_item WHERE gift_id=%s",gift)
    form(owner,scoped+"/items",dict(item=item,version=1,description=title,quantity=4,category="Other",currency="USD",status="STORED",reason="Counted set"))
    before=scalar("SELECT count(*) FROM gift_receipt WHERE gift_id=%s",gift)
    cashier_id=scalar("SELECT id FROM app_user WHERE email=%s","cashier@example.test")
    owner_id=scalar("SELECT owner_id FROM wedding WHERE id=%s",event)
    custody=scoped+"/items/custody"
    page=owner.get(base+custody)
    assert page.status_code==200
    controls=BeautifulSoup(page.content,"html.parser")
    row=next(f for f in controls.select('form:has(input[name=item])') if f.select_one('input[name=item]')["value"]==str(item))
    key=row.select_one('input[name=key]')["value"]
    request=dict(item=item,recipient=cashier_id,kind="HANDOVER",quantity=2,key=key,location="Cupboard",reason="Two bowls packed")
    form(owner,custody,request)
    form(owner,custody,request)
    tid=scalar("SELECT id FROM item_transfer WHERE event_id=%s AND request_key=%s",event,key)
    decision=custody+"/"+str(tid)
    assert post(owner,decision,dict(outcome="ACCEPTED")).status_code==403
    assert post(manager,decision,dict(outcome="ACCEPTED")).status_code==403
    assert reception.get(base+custody).status_code==403
    inbox=post(cashier,"/language",dict(locale="km",page=custody),custody)
    assert inbox.status_code==200 and title in inbox.text and "បញ្ជាក់ថាបានទទួលវត្ថុ" in inbox.text
    form(cashier,decision,dict(outcome="ACCEPTED"))
    form(cashier,decision,dict(outcome="ACCEPTED"))
    assert scalar("SELECT held FROM item_custody_balance WHERE item_id=%s AND holder=%s",item,cashier_id)==2
    assert scalar("SELECT custody_status FROM gift_item WHERE id=%s",item)=="PARTIAL"
    assert post(cashier,custody,dict(item=item,recipient=owner_id,key=str(uuid4()),kind="RETURN",quantity=3,reason="Excess")).status_code==400
    return_key=str(uuid4())
    form(cashier,custody,dict(item=item,recipient=owner_id,key=return_key,kind="RETURN",quantity=2,reason="Returning two bowls"))
    return_id=scalar("SELECT id FROM item_transfer WHERE event_id=%s AND request_key=%s",event,return_key)
    form(owner,custody+"/"+str(return_id),dict(outcome="ACCEPTED"))
    assert scalar("SELECT held FROM item_custody_balance WHERE item_id=%s AND holder=%s",item,owner_id)==4
    assert scalar("SELECT custody_status FROM gift_item WHERE id=%s",item)=="RETURNED"
    assert scalar("SELECT count(*) FROM ledger_entry l JOIN payment p ON l.payment_id=p.id WHERE p.gift_id=%s",gift)==0
    assert scalar("SELECT count(*) FROM gift_receipt WHERE gift_id=%s",gift)==before
    assert scalar("SELECT count(*) FROM item_history WHERE item_id=%s AND after_status IN ('PARTIAL','RETURNED')",item)==2
    record=scoped+"/record"
    page=BeautifulSoup(owner.get(base+record).content,"html.parser")
    category=next(opt["value"] for opt in page.select('select[name=itemCategory] option') if opt.get_text(strip=True)=="Household")
    capture=dict(guest=guest,key=str(uuid4()),item="Ceremony tray",itemCategory=category,itemQuantity=3,itemUnit="BOX",another="true")
    invalid=form(owner,record,{**capture,"itemQuantity":0},error=True)
    restored=BeautifulSoup(invalid.content,"html.parser")
    assert restored.select_one('input[name=item]')["value"]=="Ceremony tray" and restored.select_one('[name=itemQuantity]')["value"]=="0"
    saved=BeautifulSoup(form(owner,record,capture).content,"html.parser")
    receipt=saved.select_one('a[href*="/gifts/"]')
    assert saved.select_one('[name=q][autofocus]') and receipt
    document=owner.get(base+receipt["href"])
    detail=BeautifulSoup(document.content,"html.parser")
    assert document.status_code==200 and "Household" in detail.get_text(" ") and "Ceremony tray" in detail.get_text(" ")
    version=detail.select_one('a[href$="/receipts/1"]')["href"]
    assert "Ceremony tray (3 BOX · Household)" in owner.get(base+version).text
    corrected_gift=int(urlsplit(document.url).path.rsplit("/",1)[1])
    corrected_item=scalar("SELECT id FROM gift_item WHERE gift_id=%s",corrected_gift)
    photos=scoped+f"/files/ITEM/{corrected_item}"
    csrf=BeautifulSoup(owner.get(base+photos).content,"html.parser").select_one('input[name=_csrf]')["value"]
    import base64
    png=base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAAAAAA6fptVAAAACklEQVR4nGOoBwAAgQCA05RTSgAAAABJRU5ErkJggg==")
    image=owner.post(base+photos,data={"_csrf":csrf,"caption":"Tray condition"},files={"file":("tray.png",png,"image/png")})
    assert image.status_code==200 and "Tray condition" in image.text
    photo=scalar("SELECT id FROM private_image WHERE event_id=%s AND kind='ITEM' AND target_id=%s",event,corrected_item)
    assert owner.get(base+scoped+f"/files/image/{photo}").headers["Content-Type"]=="image/png"
    assert reception.get(base+scoped+f"/files/image/{photo}").status_code==403
    target_name="Correct household "+uuid4().hex
    form(owner,scoped+"/guests/save",dict(name=target_name,side="BRIDE",invited=2))
    target=scalar("SELECT id FROM guest WHERE event_id=%s AND name=%s",event,target_name)
    change=dict(gift=corrected_gift,version=0,key=str(uuid4()),giver=target_name,side="BRIDE",targetGuest=target,reason="Matched receipt to household")
    form(owner,scoped+"/identity/request",change)
    identity=scalar("SELECT id FROM gift_identity_request WHERE request_key=%s",change["key"])
    approval=manager.get(base+scoped+"/approvals")
    page=BeautifulSoup(approval.content,"html.parser")
    proposal=page.select_one(f'article[data-identity-request="{identity}"]')
    diagnostic=proposal.get_text(" ",strip=True) if proposal else page.get_text(" ",strip=True)[-650:]
    assert approval.status_code==200 and proposal is not None,(approval.status_code,identity,diagnostic)
    assert all(s in diagnostic for s in (f"G-{guest}",f"G-{target}",target_name)),(identity,guest,target,diagnostic)
    form(manager,scoped+"/identity/review",dict(id=identity,approve="true",reason="Original register checked"))
    assert f"/gifts/{corrected_gift}" in owner.get(base+scoped+f"/guests/{target}").text
    assert f"/gifts/{corrected_gift}\"" not in owner.get(base+scoped+f"/guests/{guest}").text
    assert scalar("SELECT guest_id FROM gift WHERE id=%s",corrected_gift)==guest
    assert scalar("SELECT items FROM gift_receipt WHERE gift_id=%s AND version=2",corrected_gift)=="Ceremony tray (3 BOX · Household)"
    old_receipt=BeautifulSoup(owner.get(base+version).content,"html.parser").select_one("article.receipt")
    assert "Superseded copy" in old_receipt.get_text(" ") and title in old_receipt.get_text(" ")
    print("PASS named physical recipient acceptance, three access denials, English/Khmer form rendering, idempotent partial transfer and full return, conserved quantities and zero money postings",flush=True)
