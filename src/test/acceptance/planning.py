"""Exercise workspace boundaries, voluntary family history, planning approvals and task dependencies."""
from decimal import Decimal
from io import BytesIO
from urllib.parse import urlsplit
from xml.etree import ElementTree
from zipfile import ZipFile
from bs4 import BeautifulSoup


def exercise_planning(base, owner, finance, reception, outsider, post, form, scalar, event, eid):
    workspace = urlsplit(form(owner, "/workspaces", dict(name="Family rehearsal", kind="FAMILY",
                             locale="km", currency="KHR")).url).path
    wid = int(workspace.rsplit("/",1)[1])
    assert outsider.get(base + workspace).status_code == 403
    assert outsider.get(base + workspace + "/history").status_code == 403
    assert owner.get(base + "/events/new", params={"workspace": wid}).status_code == 200
    ceremony = urlsplit(form(owner, "/events", dict(name="Housewarming", ceremony="HOUSEWARMING",
                        workspace=wid, host="Host", date="2027-04-02", venue="Home", fx="4100",groupDefaults="true",
                        start="2027-04-02T08:00",end="2027-04-02T12:00",expected="30",address="Test lane")).url).path
    ceremony_id=int(ceremony.rsplit("/",1)[1])
    from workspace_members import exercise_members
    exercise_members(base,owner,reception,outsider,post,form,scalar,workspace,wid,ceremony)
    assert scalar("SELECT base_currency FROM wedding WHERE id=%s",ceremony_id)=="KHR"
    assert scalar("SELECT count(*) FROM guest_group WHERE event_id=%s",ceremony_id)==2
    assert "Housewarming" in owner.get(base + ceremony).text
    form(owner,ceremony+"/edit",dict(name="Housewarming",venue="Home",date="2027-04-03",fx="4100"))
    assert scalar("SELECT (ceremony_start AT TIME ZONE 'Asia/Phnom_Penh')::timestamp = timestamp '2027-04-03 08:00' AND ceremony_end-ceremony_start=interval '4 hours' FROM wedding WHERE id=%s",ceremony_id)
    dashboard=owner.get(base+"/dashboard",params=dict(workspace=wid,type="HOUSEWARMING",view="list",start="2027-01-01",end="2027-12-31"))
    def event_links(response):
        assert response.status_code == 200
        return {link["href"] for link in BeautifulSoup(response.content,"html.parser").select('a[href]')}
    assert ceremony in event_links(dashboard) and "Original USD" in dashboard.text
    assert "Original USD" not in reception.get(base+"/dashboard").text
    assert ceremony not in event_links(outsider.get(base+"/dashboard",params=dict(workspace=wid)))
    assert "Housewarming" in owner.get(base + workspace).text
    assert post(owner, workspace + "/archive", {}).status_code == 400
    history = workspace + "/history"
    form(owner, history + "/contacts", dict(name="Rehearsal contact", relationship="Family"))
    contact = scalar("SELECT id FROM family_contact WHERE workspace_id=%s", wid)
    for direction in ("HISTORICAL","OUTGOING"):
        form(owner, history + "/entries", dict(contact=contact, direction=direction, occasion="Prior ceremony",
             date="2020-01-01", currency="KHR", amount="10000", method="CASH", provenance="Family paper book"))
    assert scalar("SELECT count(*) FROM historical_gift WHERE workspace_id=%s",wid) == 2
    assert scalar("SELECT count(*) FROM ledger_entry WHERE event_id=%s",eid) == 0
    plan = event + "/planning"
    assert reception.get(base + plan).status_code == 403
    form(owner, plan + "/vendors", dict(name="Test caterer", category="Catering"))
    vendor = scalar("SELECT id FROM plan_vendor WHERE event_id=%s",eid)
    form(owner, plan + "/budgets", dict(category="Catering",currency="USD",amount="100",reason="Initial allocation"))
    budget = scalar("SELECT id FROM budget_allocation WHERE event_id=%s",eid)
    filters=dict(event=eid,type="BUDGET",mode="ELIGIBLE")
    from bs4 import BeautifulSoup as Html
    def review_rows(session,params):
        result=session.get(base+"/reviews",params=params)
        assert result.status_code==200,(result.status_code,result.url)
        return Html(result.content,"html.parser").select("main section.panel li")
    assert len(review_rows(finance,filters))==1
    # Restrict the dashboard to the same event by its persisted name.
    event_name=scalar("SELECT name FROM wedding WHERE id=%s",eid)
    scoped=finance.get(base+"/dashboard",params={"q":event_name})
    assert int(Html(scoped.content,"html.parser").select_one("#eligible-review-count").get_text())==1
    assert not review_rows(outsider,filters)
    assert not review_rows(owner,filters)
    assert len(review_rows(owner,{**filters,"mode":"MINE"}))==1
    decision = dict(type="budget",id=budget,approve="true")
    assert post(owner,plan+"/review",decision).status_code==403
    form(finance,plan+"/review",decision)
    form(owner,plan+"/expenses",dict(category="Catering",description="Meal deposit",vendor=vendor,
                                    amount="65",currency="USD",due="2027-03-01"))
    expense = scalar("SELECT id FROM plan_expense WHERE event_id=%s",eid)
    form(finance,plan+"/review",dict(type="expense",id=expense,approve="true"))
    payment = dict(expense=expense,amount="30",method="CASH",reference="vendor-receipt-1")
    form(finance,plan+"/payments",payment)
    form(finance,plan+"/payments",payment)
    assert scalar("SELECT sum(amount) FROM expense_payment WHERE expense_id=%s",expense)==30
    assert post(finance,plan+"/payments",{**payment,"amount":"50","reference":"vendor-receipt-2"}).status_code==400
    assert scalar("SELECT count(*) FROM ledger_entry WHERE event_id=%s",eid)==0
    workbook=owner.get(base+plan+"/budget-workbook")
    assert workbook.status_code==200
    with ZipFile(BytesIO(workbook.content)) as archive:
        sheet=ElementTree.fromstring(archive.read("xl/worksheets/sheet1.xml"))
        rows=[[ "".join(cell.itertext()) for cell in row ] for row in sheet.findall(".//{*}row")]
        catering,=[dict(zip(rows[0],row)) for row in rows[1:] if row[:2]==["Catering","USD"]]
        assert [Decimal(catering[key]) for key in ("planned","committed","paid")]==[100,65,30]
    assignee=scalar("SELECT id FROM app_user WHERE email='reception@example.test'")
    tasks=event+"/tasks"
    fields=dict(assignee=assignee,due="2027-03-01",priority="NORMAL")
    form(owner,tasks,{**fields,"title":"Prepare name cards"})
    first=scalar("SELECT id FROM plan_task WHERE event_id=%s",eid)
    form(owner,tasks,{**fields,"title":"Set tables","prerequisite":first})
    second=scalar("SELECT max(id) FROM plan_task WHERE event_id=%s",eid)
    assert post(reception,tasks+"/status",dict(task=second,status="DONE")).status_code==400
    assert post(owner,f"{tasks}/{first}/edit",{**fields,"title":"Prepare cards","prerequisite":second}).status_code==400
    assert post(owner,f"{tasks}/{first}/archive",{}).status_code==400
    form(owner,f"{tasks}/{second}/edit",{**fields,"title":"Set tables","start":"2027-02-27","prerequisite":first})
    form(reception,f"{tasks}/{first}/checklist",dict(label="Count stationery"))
    item=scalar("SELECT id FROM task_check WHERE task_id=%s",first)
    assert post(reception,tasks+"/status",dict(task=first,status="DONE")).status_code==400
    form(reception,f"{tasks}/{first}/checklist",dict(item=item,done="true"))
    form(reception,tasks+"/status",dict(task=first,status="DONE"))
    form(reception,tasks+"/status",dict(task=second,status="DONE"))
    assert "assigned to you" in reception.get(base+"/notifications").text
    notice=scalar("SELECT max(id) FROM user_notice WHERE recipient=%s",assignee)
    assert post(outsider,f"/notifications/{notice}",dict(action="READ")).status_code==400
    form(reception,f"/notifications/{notice}",dict(action="READ"))
    # A selected quotation and its delivery never create an expense payment.
    form(owner,plan+"/quotes",dict(vendor=vendor,scope="Deliver meals",currency="USD",amount="42",
                                   validUntil="2035-05-10",terms="On delivery"))
    quote=scalar("SELECT max(id) FROM vendor_quote WHERE event_id=%s",eid)
    form(owner,plan+"/quotes/select",dict(quote=quote,reason="Matches order",contract="Test contract"))
    form(owner,plan+"/category",dict(name="Venue rehearsal"))
    form(owner,plan+"/policy",dict(block="true"))
    assert post(finance,plan+"/policy",dict(block="false")).status_code==403
    form(owner,f"{plan}/quotes/{quote}/contract",dict(signed="2027-01-01",deposit="10"))
    form(owner,f"{plan}/quotes/{quote}/deliverables",dict(description="Meal tasting",due="2027-02-01"))
    deliverable=scalar("SELECT id FROM contract_deliverable WHERE quote_id=%s",quote)
    form(owner,f"{plan}/quotes/{quote}/deliverables",dict(id=deliverable,evidence="Tasting accepted"))
    form(owner,plan+"/quotes/accept",dict(quote=quote,evidence="Received at venue"))
    assert scalar("SELECT count(*) FROM expense_payment WHERE expense_id=%s",expense)==1
    form(owner,tasks+"/milestones",dict(name="Reception ready",due="2027-03-01",owner=assignee))
    form(reception,tasks+"/comment",dict(task=first,body="Cards prepared"))
    assert "Cards prepared" in owner.get(base+tasks).text
    form(owner,event+"/setup/profile",dict(brideKm="សុភា",groomKm="ដារ៉ា",parents="Family",story="Private ceremony story"))
    schedule=dict(staff=assignee,station=scalar("SELECT min(id) FROM station WHERE event_id=%s",eid),
                  start="2027-03-01T09:00",end="2027-03-01T12:00",notes="Guest reception")
    form(owner,event+"/setup/schedule",schedule)
    assert post(owner,event+"/setup/schedule",schedule).status_code==400
    assert "Staff schedule" in reception.get(base+"/calendar",params={"date":"2027-03-01","period":"DAY"}).text
    import struct
    import zlib
    file_path=event+"/files/EXPENSE/"+str(expense)
    def image_post(payload,content_type,name="invoice.png"):
        csrf=BeautifulSoup(owner.get(base+file_path).content,"html.parser").select_one('input[name="_csrf"]')["value"]
        return owner.post(base+file_path,data={"_csrf":csrf,"caption":"Example invoice"},
                          files={"file":(name,payload,content_type)},timeout=10)
    def chunk(kind,data):
        return struct.pack(">I",len(data))+kind+data+struct.pack(">I",zlib.crc32(kind+data))
    fixture=(bytes.fromhex("89504e470d0a1a0a")+chunk(b"IHDR",struct.pack(">2I5B",1,1,8,2,0,0,0))
             +chunk(b"IDAT",zlib.compress(bytes([0,255,255,255])))+chunk(b"IEND",b""))
    assert image_post(b"not an image","image/png").status_code==400
    assert image_post(fixture,"image/jpeg").status_code==400
    assert image_post(fixture,"image/png","documents/invoice.png").status_code==400
    assert image_post(bytes(3*1024*1024+1),"image/png").status_code in (400,413)
    uploaded=image_post(fixture,"image/png")
    assert uploaded.status_code==200,uploaded.status_code
    obj=scalar("SELECT id FROM private_image WHERE event_id=%s AND target_id=%s",eid,expense)
    assert finance.get(base+event+"/files/image/"+str(obj)).headers["Content-Type"]=="image/png"
    assert reception.get(base+event+"/files/image/"+str(obj)).status_code==403
    assert outsider.get(base+event+"/files/image/"+str(obj)).status_code==403
    assert owner.get(base+event+"/analytics").status_code==200
    assert reception.get(base+event+"/analytics").status_code==403
    returned=dict(expense=expense,amount="10",reference="return-1",reason="Unused meals")
    form(finance,plan+"/returns",returned)
    form(finance,plan+"/returns",returned)
    assert scalar("SELECT sum(amount) FROM expense_net_payment WHERE expense_id=%s",expense)==20
    assert owner.get(base+plan+"/export",params={"status":"PARTIALLY_PAID"}).content.startswith(b"PK")
    form(owner,history+"/contacts",dict(name="Alternate contact"))
    alias=scalar("SELECT max(id) FROM family_contact WHERE workspace_id=%s",wid)
    form(owner,history+"/contacts/link",dict(alias=alias,canonical=contact,reason="Family confirmed identity"))
    form(owner,history+"/contacts/link",dict(alias=alias,reason="Different relatives"))
    form(owner,history+"/reminders",dict(contact=contact,occasion="Anniversary",day="2035-01-01"))
    paper=("contact,direction,occasion,date,currency,amount,method,source\n"
           +f"{contact},HISTORICAL,Prior birthday,2020-01-01,USD,10,CASH,Book 2\n")
    for _ in range(2):
        csrf=BeautifulSoup(owner.get(base+history).content,"html.parser").select_one('input[name="_csrf"]')["value"]
        response=owner.post(base+history+"/import",data={"_csrf":csrf},files={"file":("book.csv",paper,"text/csv")},timeout=10)
        assert response.status_code==200,(response.status_code,BeautifulSoup(response.content,"html.parser").get_text(" ",strip=True)[-400:])
    assert scalar("SELECT count(*) FROM historical_gift WHERE workspace_id=%s",wid)==3
    old=scalar("SELECT id FROM historical_gift WHERE workspace_id=%s AND direction='OUTGOING'",wid)
    outgoing = paper.replace("HISTORICAL,Prior birthday","OUTGOING,Family visit")
    csrf=BeautifulSoup(owner.get(base+history).content,"html.parser").select_one('input[name="_csrf"]')["value"]
    imported=owner.post(base+history+"/import",data={"_csrf":csrf},files={"file":("outgoing.csv",outgoing,"text/csv")},timeout=10)
    assert imported.status_code==200
    assert scalar("SELECT count(*) FROM historical_gift WHERE workspace_id=%s AND direction='OUTGOING' AND occasion='Family visit'",wid)==1
    assert scalar("SELECT count(*) FROM ledger_entry WHERE event_id=%s",eid)==0

    edits=dict(contact=contact,direction="OUTGOING",occasion="Family celebration",date="2020-03-02",currency="KHR",
               amount="15000",method="BANK",provenance="Reviewed family book",ceremony="HOUSEWARMING",notes="Private",reason="Fixed date")
    form(owner,f"{history}/entries/{old}/revise",edits)
    assert "Prior ceremony" in owner.get(base+f"{history}/entries/{old}/versions").text
    assert outsider.get(base+f"{history}/entries/{old}/versions").status_code==403
    filter_params=dict(person=contact,type="HOUSEWARMING",start="2020-01-01",end="2020-12-31",method="BANK")
    assert "Family celebration" in owner.get(base+history,params=filter_params).text
    assert owner.get(base+history+"/export",params=filter_params).content.startswith(b"PK")
    assert owner.get(base+history+"/export",params={"currency":"USD","year":2020}).content.startswith(b"PK")
    form(owner,event+"/setup/settings",dict(usd="true",khr="true",currency="KHR",locale="en",expected="100"))
    copied=urlsplit(form(owner,event+"/duplicate",dict(name="Copy rehearsal",date="2027-05-02")).url).path
    copy_id=int(copied.rsplit("/",1)[1])
    assert scalar("SELECT base_currency FROM wedding WHERE id=%s",copy_id)=="KHR"
    assert scalar("SELECT count(*) FROM plan_expense WHERE event_id=%s",copy_id)==0
    print("PASS expense returns, history merge/split and import replay, analytics scope, schedule and configuration-only copy",flush=True)
    print("PASS private image validation, staff schedules, calendars, vendor selection, delivery and task discussions",flush=True)
    print("PASS workspace isolation, non-wedding setup, private history, independent budgets, partial payments, dependent tasks and scoped notifications",flush=True)
