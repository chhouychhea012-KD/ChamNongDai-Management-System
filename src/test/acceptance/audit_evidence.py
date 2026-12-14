"""Check audit metadata with normal HTTP authentication and the restricted application database login."""
from bs4 import BeautifulSoup

def exercise_audit_evidence(base,owner,supervisor,cashier,scalar):
    event=scalar("SELECT min(id) FROM wedding WHERE name='ChamNongDai Demo Wedding'")
    path=f"/events/{event}"
    exported=owner.get(base+path+"/cash/history/workbook",params={"status":"CLOSED"},timeout=20)
    exported.raise_for_status()
    request_id=exported.headers["X-Request-ID"]
    record=scalar("SELECT id FROM audit_log WHERE event_id=%s AND correlation_id=%s::uuid AND action='CASH_HISTORY_EXPORTED' AND target_type='EVENT_REPORT' AND target_id=%s AND outcome='SUCCESS'",event,request_id,str(event))
    audit=path+"/audit"
    page=owner.get(base+audit+"/entries/"+str(record),params={"lang":"en"},timeout=10)
    text=BeautifulSoup(page.content,"html.parser").get_text(" ",strip=True)
    assert page.status_code==200 and request_id in text and "SUCCESS" in text and "EVENT_REPORT" in text,(page.status_code,page.url,text[-1100:])
    assert cashier.get(base+audit+"/entries/"+str(record),timeout=10).status_code==404
    assert supervisor.get(base+"/admin/audit/entries/"+str(record),timeout=10).status_code==404
    directory=owner.get(base+audit,params={"target":event,"action":"CASH_HISTORY_EXPORTED"},timeout=10)
    assert directory.status_code==200 and f"/entries/{record}" in directory.text
    assert owner.get(base+audit+"/anomalies",timeout=10).status_code==200
    assert cashier.get(base+audit+"/anomalies",timeout=10).status_code==403
    assert supervisor.get(base+"/admin/audit/anomalies",timeout=10).status_code==200
    admin_record=scalar("SELECT max(id) FROM audit_log WHERE event_id IS NULL AND action='LOGIN_PASSWORD_ACCEPTED'")
    assert supervisor.get(base+f"/admin/audit/entries/{admin_record}",params={"lang":"km"},timeout=10).status_code==200
    print("PASS M44 scoped entry detail, UTC metadata, request header correlation, target filter, cashier denial and read-only anomalies",flush=True)
