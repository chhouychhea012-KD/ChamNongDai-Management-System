"""Compare issued report files with the structured records visible to each audit scope."""
import csv
import io
import time
import xml.etree.ElementTree as ET
from datetime import date
from uuid import uuid4
from zipfile import ZipFile
from bs4 import BeautifulSoup


def exercise_export_audit(base, owner, superuser, reception, form, scalar, pdf=False):
    event=scalar("SELECT id FROM wedding WHERE name='ChamNongDai Demo Wedding' ORDER BY id LIMIT 1")
    actor=scalar("SELECT id FROM app_user WHERE email='owner@example.test'")
    space=scalar("SELECT workspace_id FROM wedding WHERE id=%s",event)
    root=f"/events/{event}"
    def entries(data,fmt,first=False):
        if fmt=="CSV":
            return sum(1 for row in csv.reader(io.StringIO(data.decode("utf-8-sig"))))-1
        with ZipFile(io.BytesIO(data)) as book:
            sheets=[s for s in book.namelist() if s.startswith("xl/worksheets/sheet") and s.endswith(".xml")]
            return sum(len(ET.fromstring(book.read(s)).findall(".//{*}sheetData/{*}row"))-1 for s in (sheets[:1] if first else sheets))
    def issue(path,report,fmt,filters,domain="event",session=owner,expected=None,first=False):
        table="workspace_audit" if domain=="workspace" else "audit_log"
        marker=scalar(f"SELECT coalesce(max(id),0) FROM {table}")
        response=session.get(base+path,params=filters,timeout=50)
        assert response.status_code==200,(path,response.status_code)
        assert "attachment" in response.headers.get("Content-Disposition",""),path
        scope="workspace_id=%s" if domain=="workspace" else "event_id=%s" if domain=="event" else "event_id IS NULL"
        scope_args=[space] if domain=="workspace" else [event] if domain=="event" else []
        who=actor if session is owner else scalar("SELECT id FROM app_user WHERE email='superadmin@example.test'")
        record=scalar(f"SELECT detail::jsonb FROM {table} WHERE id>%s AND actor_id=%s AND {scope} AND created_at IS NOT NULL ORDER BY id DESC LIMIT 1",
                      marker,who,*scope_args)
        if fmt=="PDF":
            assert response.content.startswith(b"%PDF")
            size=expected
        else:
            size=entries(response.content,fmt,first)
            if expected is not None:assert size==expected,(path,size,expected)
        assert record["report"]==report and record["format"]==fmt and record["rowCount"]==size,(path,record,size)
        assert all(str(record["filters"].get(k))==str(v) for k,v in filters.items()),(path,record,filters)
        return record

    criteria=dict(q="Audit delimiter, = & /",side="SHARED",currency="KHR",method="CASH",status="CONFIRMED",groupName="Audit group",
                  station=scalar("SELECT min(id) FROM station WHERE event_id=%s",event),cashier=actor,
                  **{"from":"2020-01-01","through":"2030-12-31","sort":"OLDEST"})
    for fmt in ("CSV","XLSX"):
        issue(root+"/reports/"+fmt.lower(),"GIFT_BOOK",fmt,criteria,first=True)
    if pdf:issue(root+"/reports/pdf","GIFT_BOOK","PDF",criteria,expected=0)
    assert reception.get(base+root+"/reports/csv",timeout=10).status_code==403
    guests=dict(q="",side="SHARED",group=1,stateCode="ACTIVE",sort="ATTENDANCE")
    issue(root+"/guests/export","GUEST_DIRECTORY","CSV",guests)
    issue(root+"/guests/export.xlsx","GUEST_DIRECTORY","XLSX",guests)
    for suffix,fmt in (("","CSV"),(".xlsx","XLSX")):
        issue(root+"/guests/import/template"+suffix,"GUEST_IMPORT_TEMPLATE",fmt,{})
        issue(root+"/seating/export"+suffix,"SEATING",fmt,{})
    import_page=owner.get(base+root+"/guests/import",timeout=10)
    token=BeautifulSoup(import_page.content,"html.parser").select_one('input[name="_csrf"]')["value"]
    preview=owner.post(base+root+"/guests/import/preview",data={"_csrf":token},
                       files={"file":("audit.csv",b"name,phone,side,invited,group\r\nTest,,INVALID,1,\r\n","text/csv")},timeout=10)
    assert preview.status_code==200 and "?job=" in preview.url,preview.url
    job=int(preview.url.split("?job=",1)[1])
    errors=issue(root+f"/guests/import/{job}/errors","GUEST_IMPORT_ERRORS","CSV",{},expected=1)
    assert errors["filters"]["job"]==job
    issue(root+"/attendance/export","ATTENDANCE","CSV",dict(side="SHARED",staff=actor,group=1,date=date.today().isoformat()))
    issue(root+"/reports/catalog/workbook","OPERATIONS","XLSX",dict(report="CLOSING"))
    issue(root+"/bank/reconciliation.xlsx","BANK_RECONCILIATION","XLSX",{})
    issue(root+"/planning/budget-workbook","BUDGET","XLSX",{})
    issue(root+"/planning/export","EXPENSES","XLSX",dict(status="DRAFT",category="ALL",vendor=1,start="2020-01-01",end="2030-12-31"))
    issue(f"/workspaces/{space}/history/export","FAMILY_HISTORY","XLSX",dict(q="Audit & family",direction="OUTGOING",currency="KHR",
          method="CASH",type="WEDDING",person=1,year=2026,start="2020-01-01",end="2030-12-31"),domain="workspace")
    for fmt in ("CSV","XLSX"):
        issue("/admin/users/export/"+fmt.lower(),"PLATFORM_USERS",fmt,dict(q="superadmin@example.test",role="SUPER_ADMIN",status="ACTIVE",sort="email"),
              domain="platform",session=superuser,expected=1)
        issue("/admin/audit/export/"+fmt.lower(),"PLATFORM_AUDIT",fmt,dict(q="USER_DIRECTORY_EXPORTED"),domain="platform",session=superuser)

    key=str(uuid4())
    form(owner,root+"/reports/exports",dict(key=key,**criteria))
    for _ in range(60):
        if scalar("SELECT status FROM report_export_job WHERE id=%s",key)=="READY":break
        time.sleep(.5)
    assert scalar("SELECT status FROM report_export_job WHERE id=%s",key)=="READY"
    record=issue(root+"/reports/exports/"+key,"QUEUED_GIFT_BOOK","XLSX",{},first=True)
    assert all(str(record["filters"][k])==str(v) for k,v in criteria.items())
    assert reception.get(base+root+"/reports/exports/"+key,timeout=10).status_code==403
    if pdf:
        giver="Receipt audit "+uuid4().hex
        form(owner,root+"/guests/save",dict(name=giver,side="SHARED",invited=1))
        guest=scalar("SELECT id FROM guest WHERE event_id=%s AND name=%s",event,giver)
        form(owner,root+"/record",dict(guest=guest,key=str(uuid4()),item="Report audit receipt"))
        gift=scalar("SELECT max(id) FROM gift WHERE event_id=%s",event)
        receipt=issue(root+f"/gifts/{gift}/receipts/1/download","GIFT_RECEIPT","PDF",dict(paper="A4"),expected=1)
        assert receipt["filters"]["gift"]==gift and receipt["filters"]["version"]==1
    print("PASS structured report audit matches native exports, selected filter values, signed-in actors, fresh grants and document row counts",flush=True)
