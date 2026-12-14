"""Compare the running admin dashboard and scoped audit exports with their PostgreSQL fixture."""
from io import BytesIO
import re
import pdfplumber
from bs4 import BeautifulSoup
from openpyxl import load_workbook


def exercise_operations(base,admin,owner,cashier,reception,query,pdf=True,pdf_file=None):
    def page(session,path,params=None):
        response=session.get(base+path,params=params,timeout=15)
        assert response.status_code==200,(path,response.status_code)
        return BeautifulSoup(response.content,"html.parser")

    dashboard=page(admin,"/admin")
    actual=[int(card.text) for card in dashboard.select("main .summary-cards article strong")]
    expected=query("""SELECT (SELECT count(*) FROM app_user WHERE enabled),
        (SELECT count(*) FROM app_user WHERE created_at>=now()-interval '7 days'),
        (SELECT count(*) FROM workspace),(SELECT count(*) FROM support_ticket WHERE status<>'RESOLVED')""")[0]
    assert actual==list(expected),(actual,expected)
    trend={li.time["datetime"]:int(li.strong.text) for li in dashboard.select(".registration-chart li")}
    for day,total in trend.items():
        assert query("SELECT count(*) FROM app_user WHERE (created_at AT TIME ZONE 'Asia/Phnom_Penh')::date=%s::date",day)[0][0]==total
    assert len(trend)==7
    states={item["data-state"]:int(item.dd.text) for item in dashboard.select(".event-state-list div")}
    assert states==dict(query("SELECT status,count(*) FROM wedding GROUP BY status"))
    directory=page(admin,"/admin/directory",{"q":"500-guest rehearsal"})
    assert "500-guest rehearsal" in directory.get_text()
    assert "500-guest rehearsal" in directory.select_one("main table").get_text()
    assert not directory.select('main a[href*="/gifts"], main a[href*="/guests"]')
    print("PASS admin dashboard totals, seven local registration dates and actual event-state counts",flush=True)

    event=query("SELECT id FROM wedding WHERE name='ChamNongDai Demo Wedding' ORDER BY id LIMIT 1")[0][0]
    path=f"/events/{event}/audit"
    action=query("SELECT action FROM audit_log WHERE event_id=%s ORDER BY id DESC LIMIT 1",event)[0][0]
    filters={"module":action.split("_")[0],"action":action}
    audit=page(owner,path,filters)
    rows=audit.select("table tbody tr")
    assert rows and all(r.select("td")[2].text==action for r in rows)
    file=owner.get(base+path+"/workbook",params=filters,timeout=20)
    assert file.status_code==200 and "no-store" in file.headers["Cache-Control"]
    workbook=load_workbook(BytesIO(file.content),read_only=True)
    records=list(workbook["Audit"].values)
    assert records[0]==("id","actor_id","action","created_at","correlation_id")
    dbrows=query("SELECT id,actor_id,action FROM audit_log WHERE event_id=%s AND action=%s ORDER BY id DESC",event,action)
    assert [tuple(r[:3]) for r in records[1:]]==dbrows
    assert query("SELECT row_count FROM event_audit_access WHERE event_id=%s AND operation='EXPORT' ORDER BY id DESC LIMIT 1",event)[0][0]==len(dbrows)
    assert cashier.get(base+path+"/workbook",timeout=10).status_code==403
    assert reception.get(base+path,timeout=10).status_code==403
    assert query("SELECT count(*) FROM event_audit_access WHERE event_id=%s AND operation='VIEW'",event)[0][0]>0
    print("PASS filtered event audit workbook matches recorded actions, masks detail, logs access and denies cashier export",flush=True)

    platform_action=query("SELECT action FROM audit_log WHERE event_id IS NULL ORDER BY id DESC LIMIT 1")[0][0]
    filters={"module":platform_action.split("_")[0],"action":platform_action}
    platform_page=page(admin,"/admin/audit",filters)
    assert all(row.select("td")[2].text==platform_action for row in platform_page.select("main tbody tr"))
    platform_file=admin.get(base+"/admin/audit/export/xlsx",params=filters,timeout=20)
    assert platform_file.status_code==200
    platform_rows=list(load_workbook(BytesIO(platform_file.content),read_only=True).active.values)
    assert "detail" not in platform_rows[0] and all(r[3]==platform_action for r in platform_rows[1:])
    if pdf:
        event=query("SELECT id FROM wedding WHERE name='500-guest rehearsal' ORDER BY id DESC LIMIT 1")[0][0]
        report=owner.get(f"{base}/events/{event}/reports/pdf",timeout=65)
        assert report.status_code==200 and report.content.startswith(b"%PDF")
        if pdf_file is not None:
            pdf_file.write_bytes(report.content)
        observed=[]
        with pdfplumber.open(BytesIO(report.content)) as document:
            count = len(document.pages)
            assert count > 1
            for number, sheet in enumerate(document.pages, 1):
                # A4 in PDF points, allowing the print engine's CSS pixel rounding.
                assert abs(sheet.width-595.28)<2 and abs(sheet.height-841.89)<2,(number,sheet.width,sheet.height)
                words = sheet.extract_words()
                text = " ".join(word["text"] for word in words)
                observed.extend(re.findall(r"\bRehearsal\s+([0-9]{3})\b",text))
                assert re.search(rf"\b{number}\s*/\s*{count}\b", text), (number, text[-120:])
                assert all(-.05 <= word["x0"] < word["x1"] <= sheet.width + .05 and
                           -.05 <= word["top"] < word["bottom"] <= sheet.height + .05
                           for word in words), number
        assert sorted(observed)==[f"{i:03d}" for i in range(500)],("report gift rows",len(observed))
        print(f"PASS 500-gift A4 report: {count} numbered pages, every extracted word inside its page",flush=True)
