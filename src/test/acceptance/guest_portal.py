"""Guest and reception workflows against a disposable running MVC application."""
from datetime import date, timedelta
from hashlib import sha256
from io import BytesIO
from urllib.parse import parse_qs, urlsplit
from zipfile import ZipFile

import requests
from bs4 import BeautifulSoup


def exercise_guests(base,owner,reception,outsider,form,token,scalar,event,eid,gid,tls_ca=None,telegram_fixture=False):
    def page(session,path):
        response=session.get(base+path,timeout=10)
        assert response.status_code==200,(path,response.status_code)
        return BeautifulSoup(response.content,"html.parser")

    for route in ("/guests/import","/invitations","/seating","/seating/print","/attendance","/attendance/export","/groups",f"/guests/{gid}","/roles","/ledger","/payments"):
        page(owner,event+route)
        assert outsider.get(base+event+route).status_code==403
    assert reception.get(base+event+"/guests/export").status_code==403
    future=(date.today()+timedelta(days=120)).isoformat()
    draft=form(owner,event+"/invitations/draft",dict(heading="Private preview",venue="Garden",scheduled=future,
                  deadline=future,theme="GARDEN",message="Draft",hosts="Host household",startTime="17:45",accent="INDIGO"))
    editor=BeautifulSoup(draft.content,"html.parser")
    assert {r["value"] for r in editor.select('input[type=radio][name=theme]')}=={"GARDEN","CLASSIC"}
    assert editor.select_one('article.invitation-preview')["data-accent"]=="INDIGO"
    assert "17:45" in editor.select_one('article.invitation-preview').get_text(" ")
    assert scalar("SELECT count(*) FROM invitation_page WHERE event_id=%s",eid)==0
    form(owner,event+"/invitations/publish",dict(heading="Family dinner",venue="Garden",scheduled=future,
                                                deadline=future,message="Join us <for dinner>",hosts="Host household",startTime="17:45",accent="INDIGO"))
    if telegram_fixture:
        share=event+f"/invitations/{gid}/telegram"
        form(owner,share,{},error=True)
        assert scalar("SELECT count(*) FROM personal_invitation WHERE event_id=%s AND guest_id=%s",eid,gid)==0
        result=form(owner,share,dict(agreed="true"))
        link=BeautifulSoup(result.content,"html.parser").select_one('a[href^="https://t.me/"]')
        destination=urlsplit(link["href"])
        assert (destination.scheme,destination.netloc,destination.path)==("https","t.me","/share/url")
        guest_url=urlsplit(parse_qs(destination.query)["url"][0])
        assert guest_url.scheme=="https" and guest_url.netloc=="invitation.example.test"
        assert page(requests.Session(),guest_url.path).select_one('form[action$="/rsvp"]')
        assert scalar("SELECT count(*) FROM audit_log WHERE event_id=%s AND action='INVITATION_TELEGRAM_PREPARED'",eid)==1
    issued=form(owner,event+f"/invitations/{gid}/share",{})
    private_path=BeautifulSoup(issued.content,"html.parser").select_one('a[href*="/invite/"]')["href"]
    assert BeautifulSoup(issued.content,"html.parser").select_one("button#copy-invitation")
    anon=requests.Session()
    if tls_ca:
        anon.verify=tls_ca
    invalid_path=private_path[:-1]+("x" if private_path[-1]!="x" else "y")
    assert anon.get(base+invalid_path).status_code==404
    gifts_before=scalar("SELECT count(*) FROM gift WHERE event_id=%s",eid)
    invite=page(anon,private_path)
    assert invite.body["data-stationery"] == scalar("SELECT stationery FROM invitation_page WHERE event_id=%s", eid)
    assert "Family dinner" in invite.get_text() and "Join us <for dinner>" in invite.get_text()
    assert invite.body["data-accent"]=="INDIGO" and invite.select_one(".hosts").get_text()=="Host household"
    assert "17:45" in invite.select_one("time").get_text() and invite.select_one("button#download-card")
    assert len(invite.select('form[action$="/rsvp"]'))==1
    acknowledged=anon.post(base+private_path+"/received",data={"_csrf":token(anon,private_path)})
    assert acknowledged.status_code==200
    assert scalar("SELECT acknowledged_at IS NOT NULL FROM personal_invitation WHERE guest_id=%s",gid)
    assert invite.select_one('img[alt*="QR"]')["src"].startswith("data:image/png;base64,")
    checkin_code="CND-"+sha256(("check-in:"+private_path.rsplit("/",1)[1]).encode("ascii")).hexdigest()
    found=form(reception,event+"/attendance/scan",dict(code=checkin_code))
    assert f"G-{gid}" in found.text
    rsvp_path=invite.select_one('form[action$="/rsvp"]')["action"]
    fields=dict(response="ACCEPTED",people=2,note="Vegetarian")
    assert anon.post(base+rsvp_path,data=fields).status_code==403
    for _ in range(2):
        result=anon.post(base+rsvp_path,data={**fields,"_csrf":token(anon,private_path)})
        assert result.status_code==200 and "Your response has been saved" in result.text
    assert scalar("SELECT count(*) FROM rsvp_history h JOIN personal_invitation i ON i.id=h.invitation_id WHERE i.guest_id=%s",gid)==1
    assert scalar("SELECT count(*) FROM gift WHERE event_id=%s",eid)==gifts_before
    form(owner,event+f"/invitations/{gid}/revoke",{})
    assert anon.get(base+private_path).status_code==404
    form(reception,event+"/attendance/scan",dict(code=checkin_code),error=True)
    form(reception,event+"/attendance/walk-in",dict(name="Walk-in household",side="BRIDE",people=2))
    assert scalar("SELECT attended FROM guest WHERE event_id=%s AND name='Walk-in household'",eid)==2
    form(owner,event+"/relationships",dict(label="School friend"))
    relation=scalar("SELECT id FROM guest_relationship WHERE event_id=%s AND label='School friend'",eid)
    form(reception,event+f"/guests/{gid}/details",dict(alternateName="ឈ្មោះ",company="School",relationship=relation))
    form(owner,event+"/groups",dict(name="Guest party"))
    group_id=scalar("SELECT id FROM guest_group WHERE event_id=%s AND name='Guest party'",eid)
    preview=form(owner,event+"/guests/groups/preview",dict(group=group_id,selected=[gid]))
    preview_key=BeautifulSoup(preview.content,"html.parser").select_one('input[name="key"]')["value"]
    form(owner,event+"/guests/groups/commit",dict(key=preview_key))
    assert scalar("SELECT group_id FROM guest WHERE id=%s",gid)==group_id
    form(owner,event+"/tables",dict(name="Garden table",capacity=2,zone="Garden",side="BRIDE",vip="true"))
    tid=scalar("SELECT id FROM seating_table WHERE event_id=%s AND name='Garden table'",eid)
    form(reception,event+"/seating/assign",dict(guest=gid,tableId=tid,seats=2))
    form(owner,event+f"/tables/{tid}/remove",{},error=True)
    assigned=page(reception,event+"/seating")
    assert "2 of 2 seats assigned" in assigned.get_text()
    assert scalar("SELECT vip AND side='BRIDE' FROM seating_table WHERE id=%s",tid)
    assert "VIP" in page(reception,event+"/seating/print").get_text()
    unassigned=page(reception,event+"/seating?unassigned=true")
    assert not any(str(gid)==f.get("value") for f in unassigned.select('input[name=guest]'))
    quick_link=page(owner,event+"/record").select_one('a[href*="returnTo=RECORD"]')["href"]
    quick_form=page(owner,quick_link).select_one('#walk-in form')
    assert quick_form.select_one('[name="returnTo"] [selected]')["value"]=="RECORD"
    registered=form(owner,event+"/attendance/walk-in",dict(name="Recording walk-in",side="SHARED",returnTo="RECORD"))
    selected=BeautifulSoup(registered.content,"html.parser").select_one('select[name="guest"] option[selected]')
    assert selected and "Recording walk-in" in selected.get_text()
    walkin=int(selected["value"])
    assert scalar("SELECT attended FROM guest WHERE id=%s",walkin)==0
    assert scalar("SELECT count(*) FROM gift WHERE guest_id=%s",walkin)==0
    denied=reception.post(base+event+"/attendance/walk-in",data=dict(name="Unauthorized return",side="SHARED",returnTo="RECORD",_csrf=token(reception,event+"/attendance")))
    assert denied.status_code==403
    for operation,archived in (("ARCHIVE",True),("RESTORE",False)):
        review=form(owner,event+"/guests/groups/preview",dict(selected=walkin,action=operation))
        key=BeautifulSoup(review.content,"html.parser").select_one('input[name="key"]')["value"]
        form(owner,event+"/guests/groups/commit",dict(key=key))
        assert scalar("SELECT archived FROM guest WHERE id=%s",walkin)==archived

    data="side,name,phone,invited\r\nBRIDE,\"គ្រួសារ, Reception\",,1\r\n".encode()
    for filename,mime,payload in (("list.xlsx","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",data),
                                  ("guests.csv","image/png",data),("guests.csv","text/csv",bytes(250001))):
        refused=owner.post(base+event+"/guests/import/preview",data={"_csrf":token(owner,event+"/guests/import")},
                           files={"file":(filename,payload,mime)})
        assert refused.status_code==200 and BeautifulSoup(refused.content,"html.parser").select_one(".alert-danger")
    upload=owner.post(base+event+"/guests/import/preview",data={"_csrf":token(owner,event+"/guests/import")},
                      files={"file":("guests.csv",data,"text/csv")})
    assert upload.status_code==200
    job=int(urlsplit(upload.url).query.split("=")[1])
    for _ in range(2):
        form(owner,event+"/guests/import/commit",dict(job=job))
    assert scalar("SELECT created_count FROM guest_import WHERE id=%s",job)==1
    from openpyxl import Workbook,load_workbook
    workbook=Workbook()
    workbook.active.append(["name","side","invited"])
    workbook.active.append(["Spreadsheet household","SHARED",2])
    buffer=BytesIO()
    workbook.save(buffer)
    workbook_job=owner.post(base+event+"/guests/import/preview",data={"_csrf":token(owner,event+"/guests/import")},
              files={"file":("party.xlsx",buffer.getvalue(),"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")})
    assert workbook_job.status_code==200 and "Spreadsheet household" in workbook_job.text
    uploaded=int(parse_qs(urlsplit(workbook_job.url).query)["job"][0])
    form(owner,event+"/guests/import/commit",dict(job=uploaded))
    assert scalar("SELECT invited FROM guest WHERE event_id=%s AND name='Spreadsheet household'",eid)==2
    for route in ("/guests/export.xlsx","/guests/import/template.xlsx","/seating/export.xlsx"):
        binary=owner.get(base+event+route)
        assert binary.status_code==200 and "spreadsheetml" in binary.headers["Content-Type"]
        with ZipFile(BytesIO(binary.content)) as archive:
            assert "xl/worksheets/sheet1.xml" in archive.namelist()
        if route=="/seating/export.xlsx":
            seating=load_workbook(BytesIO(binary.content),data_only=True)
            assert seating.sheetnames==["Seating","Groups"]
            assert any(row[0]=="Garden table" and row[4:7]==(2,0,2) for row in seating["Seating"].values)
            assert ("Guest party",1,2) in list(seating["Groups"].values)
    download=form(owner,event+f"/invitations/{walkin}/share",{})
    print("PASS guest workflows | invitation draft and palette, personal link, RSVP, QR, walk-ins, scoped seating, rejected file types, CSV import and XLSX download",flush=True)
    return BeautifulSoup(download.content,"html.parser").select_one("#issued-invitation")["href"]
