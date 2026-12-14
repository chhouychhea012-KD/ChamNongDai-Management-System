"""Business and MVC assertions for run.py's newly created local fixture."""
import csv
from contextlib import closing
from decimal import Decimal
import http.client
import io
import ssl
import threading
import time
import uuid
from concurrent.futures import ThreadPoolExecutor
from urllib.parse import urlencode, urlsplit

import psycopg2
import requests
from bs4 import BeautifulSoup


def exercise(base, db, browser, *, open_probe_connection=None, tls_ca=None, telegram_fixture=False, privileged_mfa=None):
    passed = set()
    if open_probe_connection is None:
        def open_probe_connection():
            return psycopg2.connect(db.dsn, password=db.info.password)

    def mark(number, detail):
        passed.add(number)
        print(f"PASS {number:02} | {detail}", flush=True)

    def query(statement, *params):
        with db.cursor() as cur:
            cur.execute(statement, params)
            return cur.fetchall()

    def scalar(statement, *params):
        return query(statement, *params)[0][0]

    def soup(response):
        return BeautifulSoup(response.content, "html.parser")

    def token(session, path):
        response = session.get(base + path, timeout=10)
        assert response.status_code == 200
        return soup(response).select_one('input[name="_csrf"]')["value"]

    def post(session, path, values, source="/dashboard", **opts):
        return session.post(base + path, data={**values, "_csrf": token(session, source)},
                            timeout=15, **opts)

    def form(session, path, values, source="/dashboard", error=False):
        response = post(session, path, values, source)
        assert response.status_code == 200, (path, response.status_code)
        alert = soup(response).select_one(".alert-danger")
        assert bool(alert) == error, (path, alert, response.url)
        return response

    password = "DemoPassword123!"

    def login(name):
        session = requests.Session()
        response = post(session, "/login", dict(username=name + "@example.test", password=password), "/login")
        expected = "/admin" if name in ("admin", "superadmin") else "/dashboard"
        if expected=="/admin" and privileged_mfa is not None:
            response=privileged_mfa.complete(session,name,password,response)
        assert urlsplit(response.url).path == expected, response.url
        return session

    assert query("SELECT rolsuper,rolcreatedb,rolcreaterole FROM pg_roles WHERE rolname=current_user") == [(False, False, False)]
    anon = requests.Session()
    person = dict(name="Acceptance Client", email="acceptance@example.test", password=password, confirm=password)
    form(anon, "/register", person, "/register")
    form(anon, "/register", person, "/register", error=True)
    form(anon, "/register", {**person, "email":"short@example.test", "password":"short", "confirm":"short"},
         "/register", error=True)
    assert query("SELECT email FROM app_user WHERE email IN (%s,%s)", person["email"], "short@example.test") == [(person["email"],)]
    mark(1, "valid registration persisted once, duplicate and short password rejected")

    client = login("acceptance")
    assert urlsplit(anon.get(base + "/dashboard").url).path == "/login"
    client.get(base + "/logout")
    assert urlsplit(client.get(base + "/dashboard").url).path == "/dashboard"
    form(client, "/logout", {})
    assert urlsplit(client.get(base + "/dashboard").url).path == "/login"
    mark(2, "login established a session, GET preserved it and POST logout invalidated it")

    client = login("acceptance")
    assert client.get(base + "/admin").status_code == 403
    mark(3, "client denied platform administration")
    admin, cashier, finance, reception, owner = map(login, ["admin", "cashier", "finance", "reception", "owner"])
    aid = scalar("SELECT id FROM app_user WHERE email=%s", person["email"])
    super_id = scalar("SELECT id FROM app_user WHERE role='SUPER_ADMIN' LIMIT 1")
    assert post(admin, "/admin/users/create", {**person, "email":"new-admin@example.test", "role":"ADMIN"}).status_code == 403
    assert post(admin, f"/admin/users/{super_id}/status", dict(enabled="false",reason="Fixture status review")).status_code == 403
    assert scalar("SELECT enabled FROM app_user WHERE id=%s", super_id)
    assert not scalar("SELECT count(*) FROM app_user WHERE email='new-admin@example.test'")
    mark(4, "both prohibited administrator actions denied with unchanged accounts")

    csrf = token(client, "/profile")
    form(admin, f"/admin/users/{aid}/status", dict(enabled="false",reason="Fixture status review"))
    assert client.get(base + "/dashboard", allow_redirects=False).status_code == 403
    for path in ("/profile", "/events/new"):
        redirect = client.get(base + path, allow_redirects=False)
        assert redirect.status_code == 302 and urlsplit(redirect.headers["Location"]).path == "/login"
    assert client.post(base + "/profile", data=dict(name="Unwanted change", _csrf=csrf)).status_code == 403
    assert scalar("SELECT display_name FROM app_user WHERE id=%s", aid) == person["name"]
    form(admin, f"/admin/users/{aid}/status", dict(enabled="true",reason="Fixture status review"))
    redirect = client.get(base + "/dashboard", allow_redirects=False)
    assert redirect.status_code == 302 and urlsplit(redirect.headers["Location"]).path == "/login"
    client = login("acceptance")
    mark(5, "existing session denied protected pages and profile update after disablement")

    event_fields = dict(name="Acceptance wedding", bride="A", groom="B", venue="Hall", date="2027-03-01", fx="4000")
    event = urlsplit(form(owner, "/events", event_fields).url).path
    eid = int(event.split("/")[-1])

    def action(session, suffix, fields, **opts):
        return form(session, event + suffix, fields, **opts)

    def state():
        return scalar("SELECT status FROM wedding WHERE id=%s", eid)

    for private in (event, "/admin"):
        response = requests.get(base + private, allow_redirects=False, verify=tls_ca or True, timeout=10)
        assert response.status_code in (302,303) and urlsplit(response.headers["Location"]).path == "/login"
        assert event_fields["name"] not in response.text
    assert client.get(base + event).status_code == 403
    assert post(client, event + "/edit", {**event_fields, "name":"Other wedding"}).status_code == 403
    assert scalar("SELECT name FROM wedding WHERE id=%s", eid) == event_fields["name"]
    mark(6, "unassigned client's wedding read and change denied")

    for name in ("cashier", "finance", "reception"):
        action(owner, "/team/add", dict(email=name + "@example.test", role=name.upper()))
    assert all(reception.get(base + event + suffix).status_code == 403 for suffix in ("/gifts", "/reports"))
    mark(7, "reception role denied the gift book and reports")
    from route_permissions import verify_permissions
    verify_permissions(base, login, post, form, scalar, event, eid, owner, admin, client)


    from planning import exercise_planning
    exercise_planning(base, owner, finance, reception, client, post, form, scalar, event, eid)

    assert state() == "DRAFT"
    station = scalar("SELECT id FROM station WHERE event_id=%s", eid)
    action(owner,"/readiness",dict(backup="true",verification="true",evidence="Rehearsed emergency procedure"))
    for stage in ("PREPARING", "READY", "ACTIVE"):
        action(owner, "/status", dict(next=stage))
    assert state() == "ACTIVE"
    mark(8, "new wedding had the default station and transitioned from draft to active")

    directory=owner.get(base+event+"/stations/manage")
    assert directory.status_code==200 and "Main reception" in directory.text
    assert reception.get(base+event+"/stations/manage").status_code==403
    action(owner,"/rates",dict(fx=5300,effective="2040-05-01T09:00",source="Fixture scheduled rate"))
    future_rate=scalar("SELECT id FROM event_rate_history WHERE event_id=%s AND source='Fixture scheduled rate'",eid)
    action(owner,f"/rates/{future_rate}/cancel",dict(reason="Fixture cancellation"))
    assert "Fixture cancellation" in owner.get(base+event+"/rates").text
    print("PASS station directory access and future exchange-rate cancellation through MVC",flush=True)

    bank_accounts = {}
    for currency in ("USD", "KHR"):
        action(owner, "/bank/accounts", dict(bankName="Fixture bank", identifier=uuid.uuid4().hex, currency=currency))
        account = scalar("SELECT id FROM receiving_account WHERE event_id=%s AND currency=%s", eid, currency)
        action(finance, f"/bank/accounts/{account}/verify", {})
        bank_accounts[currency] = account
    def statement(reference, amount, currency="USD"):
        action(finance, "/bank/statement", dict(account=bank_accounts[currency], reference=reference,
               amount=amount, date="2026-01-01"))

    guest = dict(name="=Guest", phone="", side="SHARED", invited=2)
    action(owner, "/guests/save", guest)
    rejected = action(owner, "/guests/save", guest, error=True)
    assert "duplicate" in soup(rejected).select_one(".alert-danger").get_text().lower()
    action(owner, "/guests/save", {**guest, "duplicate":"true","duplicateReason":"Separate household sharing a name"})
    guests = query("SELECT id FROM guest WHERE event_id=%s ORDER BY id", eid)
    assert len(guests) == 2
    gid = guests[0][0]
    first = {**guest, "name":"Family phone one", "phone":"012 345 678"}
    second = {**guest, "name":"Family phone two", "phone":"012-345-678"}
    action(owner, "/guests/save", first)
    action(owner, "/guests/save", second, error=True)
    action(owner, "/guests/save", {**second,"duplicate":"true","duplicateReason":"Verified different relative using family phone"})
    assert scalar("SELECT count(*) FROM guest WHERE event_id=%s AND name IN (%s,%s)",eid,first["name"],second["name"]) == 2
    mark(9, "duplicate warning displayed and explicit override created the second entry")
    action(owner, "/guests/import", dict(content="Rollback guest\t\tBRIDE\t1\nmalformed"), error=True)
    assert not scalar("SELECT count(*) FROM guest WHERE event_id=%s AND name='Rollback guest'", eid)
    mark(10, "invalid second TSV row rolled back the first")
    action(reception, "/guests/check-in", dict(guest=gid, actual=2))
    assert scalar("SELECT attended FROM guest WHERE id=%s", gid) == 2
    assert not scalar("SELECT count(*) FROM gift WHERE event_id=%s", eid)
    mark(11, "two people checked in with zero gifts")
    from guest_portal import exercise_guests
    invitation_card=exercise_guests(base,owner,reception,client,form,token,scalar,event,eid,gid,tls_ca,telegram_fixture)
    literal_name = "O'Neil <em>Family</em> & Guests"
    action(owner, "/guests/save", {**guest, "name": literal_name})
    search = reception.get(base + event + "/guests", params={"q": literal_name}, timeout=10)
    assert search.ok
    result_table = soup(search).select_one("main table")
    assert literal_name in result_table.get_text(" ", strip=True) and result_table.find("em") is None
    assert first["name"] not in result_table.get_text(" ", strip=True)
    assert reception.get(base + event + "/guests", params={"q": "x"*161}, timeout=10).status_code == 400
    print("PASS directory inputs | quoted and markup-like guest text round-tripped as literal text through parameterized search and escaped HTML", flush=True)

    def record(**values):
        return dict(guest=gid, key=str(uuid.uuid4()), **values)

    def count(table):
        assert table in {"gift", "ledger_entry", "payment", "cash_movement", "cashier_shift"}
        return scalar(f"SELECT count(*) FROM {table} WHERE event_id=%s", eid)

    def total(currency):
        return scalar("SELECT coalesce(sum(amount),0) FROM ledger_entry WHERE event_id=%s AND currency=%s", eid, currency)

    action(cashier, "/record", record(cashUsd=1), error=True)
    assert count("gift") == count("ledger_entry") == 0
    mark(12, "cash without a shift left no gift or posting")

    def together(first, second):
        gate = threading.Barrier(2)
        def invoke(fn):
            gate.wait(timeout=10)
            return fn()
        with ThreadPoolExecutor(max_workers=2) as pool:
            futures = [pool.submit(invoke, fn) for fn in (first, second)]
            return [job.result(timeout=25) for job in futures]

    def wait_for_blocked_query(blocker, fragment):
        with closing(open_probe_connection()) as observer:
            observer.autocommit = True
            with observer.cursor() as cursor:
                for _ in range(150):
                    cursor.execute("SELECT EXISTS (SELECT FROM pg_stat_activity WHERE %s=ANY(pg_blocking_pids(pid)) AND query ILIKE %s)",
                                   (blocker, "%" + fragment + "%"))
                    if cursor.fetchone()[0]:
                        return
                    time.sleep(.05)
        raise AssertionError("Timed out waiting for " + fragment)

    # Queue a disable before a shift open on the same account row. Hold the lock
    # until both requests arrive so this tests the race independent of CPU timing.
    shift = dict(station=station, usd=0, khr=0)
    cashier_id = scalar("SELECT id FROM app_user WHERE email='cashier@example.test'")
    disable_path = f"/admin/users/{cashier_id}/status"
    with closing(open_probe_connection()) as locker, ThreadPoolExecutor(2) as pool:
        with locker.cursor() as cursor:
            cursor.execute("SELECT id FROM app_user WHERE id=%s FOR UPDATE", (cashier_id,))
            blocker = locker.get_backend_pid()
            try:
                disabling = pool.submit(post, admin, disable_path, dict(enabled="false",reason="Fixture status review"))
                wait_for_blocked_query(blocker, "FROM app_user WHERE id=")
                opening = pool.submit(post, cashier, event + "/cash/open", shift)
                # PostgreSQL may queue the second waiter behind the first waiter's PID.
                for _ in range(150):
                    with locker.cursor() as monitor:
                        monitor.execute("SELECT pg_stat_clear_snapshot()")
                        monitor.execute("SELECT EXISTS (SELECT FROM pg_stat_activity WHERE wait_event_type='Lock' AND query LIKE 'SELECT id FROM app_user WHERE id=%' AND query LIKE '%enabled FOR UPDATE%')")
                        if monitor.fetchone()[0]:
                            break
                    time.sleep(.05)
                else:
                    raise AssertionError("Shift opening never rechecked account status under lock")
            finally:
                locker.commit()
            assert disabling.result().status_code == 200 and opening.result().status_code == 403
    assert count("cashier_shift") == 0
    form(admin, disable_path, dict(enabled="true",reason="Fixture status review"))
    cashier = login("cashier")
    print("PASS regression | queued account disablement and shift opening left no stranded shift", flush=True)

    # The cashier and the owner contend for the same event station.
    results = together(lambda: post(cashier, event + "/cash/open", shift),
                       lambda: post(owner, event + "/cash/open", shift))
    assert sum(soup(r).select_one(".alert-danger") is None for r in results) == 1
    holder = scalar("SELECT u.email FROM cashier_shift s JOIN app_user u ON u.id=s.user_id WHERE s.event_id=%s", eid)
    if holder.startswith("owner@"):
        action(owner, "/cash/close", dict(usd=0, khr=0))
        action(cashier, "/cash/open", shift)
    action_result = form(admin, f"/admin/users/{cashier_id}/status", dict(enabled="false",reason="Fixture status review"), error=True)
    assert "Close active shifts" in action_result.text
    print("PASS additional | concurrent shift openings produced one winner", flush=True)

    mixed = record(cashUsd=50, cashKhr=100000, digitalUsd=20, method="BANK", refUsd="mixed")
    receipt = urlsplit(action(cashier, "/record", mixed).url).path
    gift_id = int(receipt.split("/")[-1])
    shared=action(owner,"/gifts/"+str(gift_id)+"/share",{})
    code_node=next(node for node in soup(shared).select("strong") if len(node.get_text(strip=True))==43)
    code=code_node.get_text(strip=True)
    guest_access=requests.Session()
    acknowledgement=post(guest_access,"/shared-receipt",dict(code=code),"/shared-receipt")
    assert acknowledgement.status_code==200 and "Confirmed USD" in acknowledgement.text
    assert "Bank reference" not in acknowledgement.text and "Correction" not in acknowledgement.text
    action(owner,"/gifts/"+str(gift_id)+"/share/revoke",{})
    assert post(guest_access,"/shared-receipt",dict(code=code),"/shared-receipt").status_code==400
    print("PASS scoped, revocable receipt version",flush=True)
    def active_balance():
        return query("SELECT expected_usd,expected_khr FROM cashier_shift_balance WHERE event_id=%s AND status='OPEN'", eid)[0]
    assert (total("USD"), total("KHR")) == active_balance() == (50, 100000)
    mark(13, "USD 50 and KHR 100000 appeared once in both ledger and expected cash")
    original_receipt = base + event + f"/gifts/{gift_id}/receipts/1"
    assert soup(owner.get(original_receipt)).select_one(".receipt")["data-stationery"] == "ruled"
    form(login("superadmin"), "/admin/settings", {"key": "stationery", "value": "classic"})
    assert soup(owner.get(original_receipt)).select_one(".receipt")["data-stationery"] == "ruled"
    for path in ("/dashboard", event, event + "/guests"):
        response = reception.get(base + path, params={"lang": "en"}, timeout=10)
        assert response.ok
        markup = str(soup(response).select_one("main"))
        assert all(value not in markup for value in ("Accounting rate", "Original USD", "Original KHR", "100000", "100,000", "data-fx="))
    attendance = reception.get(base + event + "/attendance/export", timeout=10)
    assert attendance.ok
    header = next(csv.reader(io.StringIO(attendance.content.decode("utf-8-sig"))))
    assert header == ["guest", "side", "group", "staff", "recorded", "previous", "actual"]
    for report in ("/reports/csv", "/reports/xlsx", "/reports/pdf", "/analytics"):
        assert reception.get(base + event + report, timeout=10).status_code == 403
    print("PASS reception privacy | operational pages, chart data and the attendance download excluded money, financial reports were denied", flush=True)
    assert urlsplit(action(cashier, "/record", mixed).url).path == receipt
    assert (count("gift"), count("payment"), count("ledger_entry")) == (1, 3, 2)
    mark(14, "same UUID returned the original gift without duplicate financial rows")

    peer = login("cashier")
    def bank(s):
        return post(s, event + "/record", record(digitalUsd=7, method="QR", refUsd="simultaneous"))
    results = together(lambda: bank(cashier), lambda: bank(peer))
    assert all(r.status_code == 200 for r in results)
    assert sum(soup(r).select_one(".alert-danger") is None for r in results) == 1
    assert (count("gift"), count("payment")) == (2, 4)
    mark(15, "two concurrent duplicate references produced one gift, one payment and one rejection")
    for invalid in ("1.5", "-1", "1000000000000"):
        action(cashier, "/record", record(cashKhr=invalid), error=True)
    assert count("gift") == 2 and count("ledger_entry") == 2
    mark(16, "fractional, negative and excessive KHR all rejected")

    assert scalar("SELECT count(*) FROM payment WHERE event_id=%s AND status='PENDING'", eid) == 2
    assert (total("USD"), total("KHR")) == (50, 100000)
    mark(17, "two pending digital payments excluded from confirmed income")
    bank_id = scalar("SELECT id FROM payment WHERE event_id=%s AND reference='mixed'", eid)
    statement("mixed", 20)
    verify = dict(payment=bank_id, approve="true", reason="Matched fixture bank statement")
    action(finance, "/payments/verify", verify)
    action(finance, "/payments/verify", verify)
    assert total("USD") == 70 and count("ledger_entry") == 3
    mark(18, "first digital approval posted once and repeat approval returned the same decision")
    action(owner, "/edit", {**event_fields, "fx":"5000"})
    assert scalar("SELECT bool_and(fx=4000) FROM payment WHERE event_id=%s", eid)
    after_rate = record(digitalKhr=5000, method="QR", refKhr="new-rate")
    action(cashier, "/record", after_rate)
    assert scalar("SELECT fx FROM payment WHERE event_id=%s AND reference='new-rate'", eid) == 5000
    mark(19, "old payments retained 4000 and a new payment captured 5000")
    cash_id = scalar("SELECT id FROM payment WHERE gift_id=%s AND method='CASH' AND currency='USD'", gift_id)
    adjust = dict(gift=gift_id, payment=cash_id, kind="CORRECTION", direction="DECREASE", amount=10,
                  reason="internal variance investigation")
    action(owner, "/adjustments/request", adjust)
    adj_id = scalar("SELECT id FROM adjustment WHERE payment_id=%s", cash_id)
    review = dict(id=adj_id, approve="true", reason="Confirmed incorrect entry")
    action(owner, "/adjustments/review", review, error=True)
    assert total("USD") == 70
    action(finance, "/adjustments/review", review)
    action(finance, "/adjustments/review", review)
    assert total("USD") == 60 and active_balance() == (40, 100000)
    mark(20, "independent reviewer posted exactly one USD -10 correction")
    action(cashier, "/adjustments/request", {**adjust, "kind":"REFUND", "amount":41}, error=True)
    assert scalar("SELECT count(*) FROM adjustment WHERE payment_id=%s", cash_id) == 1
    mark(21, "refund above the remaining USD 40 produced no request")

    action(cashier, "/cash/handover", dict(currency="USD", amount=20, recipient="Central custodian"))
    handover = scalar("SELECT id FROM handover WHERE event_id=%s", eid)
    assert active_balance() == (40, 100000)
    action(cashier, "/cash/close", dict(usd=40, khr=100000), error=True)
    assert scalar("SELECT count(*) FROM cashier_shift WHERE event_id=%s AND status='OPEN'", eid) == 1
    mark(23, "pending handover blocked shift closure")
    action(finance, "/cash/handover/review", dict(id=handover, approve="true"))
    assert active_balance() == (20, 100000) and total("USD") == 60
    mark(22, "approved USD 20 handover reduced expected cash only")

    giver_name = "អ្នកចងដៃថ្មី"
    walk_in = action(cashier, "/record/guest", dict(name=giver_name, side="BRIDE"))
    walk_in_id = scalar("SELECT id FROM guest WHERE event_id=%s AND name=%s", eid, giver_name)
    assert soup(walk_in).select_one('select[name="guest"] option[selected]')["value"] == str(walk_in_id)
    assert query("SELECT invited,attended FROM guest WHERE id=%s", walk_in_id) == [(0,0)]
    action(cashier, "/record/guest", dict(name=giver_name, side="BRIDE"), error=True)
    assert scalar("SELECT count(*) FROM guest WHERE event_id=%s AND name=%s", eid, giver_name) == 1
    assert post(reception, event + "/record/guest", dict(name="Rejected giver",side="GROOM")).status_code == 403
    item = {**record(item='@Rice cooker, "large"'), "guest":walk_in_id}
    fields = {**item, "_csrf":token(cashier, event + "/record")}
    # Close after sending the complete request, before reading any HTTP response.
    url = urlsplit(base)
    if url.scheme == "https":
        conn = http.client.HTTPSConnection(url.hostname, url.port, timeout=10,
                                           context=ssl.create_default_context(cafile=tls_ca))
    else:
        conn = http.client.HTTPConnection(url.hostname, url.port, timeout=10)
    conn.request("POST", event + "/record", urlencode(fields), headers={
        "Content-Type":"application/x-www-form-urlencoded",
        "Cookie":"JSESSIONID=" + cashier.cookies["JSESSIONID"]})
    conn.close()
    for _ in range(100):
        if scalar("SELECT count(*) FROM gift WHERE event_id=%s AND request_key=%s", eid, item["key"]):
            break
        time.sleep(.05)
    else:
        raise AssertionError("Disconnected request did not commit")
    before = count("gift")
    item_path = urlsplit(action(cashier, "/record", item).url).path
    assert count("gift") == before and item_path in cashier.get(base + event + "/gifts").text
    next_form = action(cashier, "/record", {**item, "another":"true"})
    assert urlsplit(next_form.url).path == event + "/record"
    next_page = soup(next_form)
    assert next_page.select_one('input[name="key"]')["value"] != item["key"]
    assert next_page.select_one('input[name="q"][autofocus]') and next_page.find("a",href=item_path)
    assert count("gift") == before
    mark(33, "response lost after POST, replay returned one existing gift visible in the gift book")
    replay=post(cashier,event+"/record",item,headers={"X-Capture-Navigation":"1"})
    assert replay.status_code==204 and replay.headers["X-Capture-Location"]==item_path
    assert count("gift")==before

    before_print = (count("gift"), count("ledger_entry"))
    for paper in ("A5","80mm"):
        response=owner.get(base + receipt + "/receipts/1/download", params={"paper":paper})
        assert response.status_code==200 and response.content.startswith(b"%PDF-") and "no-store" in response.headers["Cache-Control"]
    browser(owner, event, receipt, item_path, admin, invitation_card)
    assert before_print == (count("gift"), count("ledger_entry"))
    mark(29, "two receipt PDFs preserved gift and ledger counts and excluded staff history")
    assert scalar("SELECT count(*) FROM guest WHERE event_id=%s AND name=%s", eid, "សុខ ដារ៉ា") == 1
    mark(32, "Chromium exercised live controls at 375/768/1440 and saved a Khmer guest name")

    shift_id = scalar("SELECT id FROM cashier_shift WHERE event_id=%s AND status='OPEN'", eid)
    action(cashier, "/cash/close", dict(usd=19, khr=100000, reason=""), error=True)
    action(cashier, "/cash/count-notes", {"usdNotes[10]":1, "usdNotes[5]":1, "usdNotes[1]":4,
           "khrNotes[50000]":2, "usdOther":"0", "khrOther":"0", "reason":"One dollar short"})
    assert query("SELECT usd_notes->>'1',khr_notes->>'50000',actual_usd FROM shift_count WHERE shift_id=%s",shift_id)[0] == ("4","2",19)
    assert query("SELECT status,variance_usd FROM cashier_shift WHERE id=%s", shift_id)[0] == ("REVIEW",-1)
    assert post(cashier, event + "/cash/variance/review", dict(id=shift_id)).status_code == 403
    count_id=scalar("SELECT max(id) FROM shift_count WHERE shift_id=%s",shift_id)
    attachment_path=event+f"/files/VARIANCE/{count_id}"
    history=soup(cashier.get(base+event+"/cash")).find("a",href=attachment_path)
    assert history and "Shortage" in history.find_parent("tr").get_text()
    image=query("SELECT content,media_type FROM private_image WHERE event_id=%s AND kind='EXPENSE' LIMIT 1",eid)[0]
    def attach_variance():
        return cashier.post(base+attachment_path,data={"_csrf":token(cashier,event+"/cash"),"caption":"Count sheet"},
                            files={"file":("count.png",bytes(image[0]),image[1])},timeout=10)
    assert attach_variance().status_code==200
    variance_image=scalar("SELECT id FROM private_image WHERE event_id=%s AND target_id=%s AND kind='VARIANCE'",eid,count_id)
    download=event+"/files/image/"+str(variance_image)
    assert finance.get(base+download).status_code==200 and reception.get(base+download).status_code==403
    assert post(cashier,attachment_path+"/remove",{"id":str(variance_image)}).status_code==403
    action(finance, "/cash/variance/review", dict(id=shift_id))
    assert scalar("SELECT status FROM cashier_shift WHERE id=%s", shift_id) == "CLOSED"
    assert attach_variance().status_code==403 and finance.get(base+download).status_code==200
    mark(24, "shortage required a reason, entered review and was closed by a different reviewer")

    # A report pauses at its gift/item read while a real approval commits.
    # Its headline, method totals and individual gift must all retain the older snapshot.
    pending_qr = scalar("SELECT id FROM payment WHERE event_id=%s AND reference='simultaneous'", eid)
    statement("simultaneous", 7)
    old_usd = total("USD")
    with closing(open_probe_connection()) as locker, ThreadPoolExecutor(1) as pool:
        with locker.cursor() as cursor:
            cursor.execute("LOCK TABLE gift_item IN ACCESS EXCLUSIVE MODE")
            report = pool.submit(owner.get, base + event + "/reports", timeout=20)
            try:
                wait_for_blocked_query(locker.get_backend_pid(), "string_agg")
                action(finance, "/payments/verify", dict(payment=pending_qr, approve="true", reason="Verified fixture transfer"))
            finally:
                locker.commit()
        report_page = soup(report.result())
    tables = report_page.select("main table")
    method_usd = sum(Decimal(row.select("td")[2].get_text()) for row in tables[0].select("tbody tr")
                     if row.select("td")[1].get_text() == "USD")
    rows_usd = sum(Decimal(row.select("td")[3].get_text()) for row in tables[1].select("tbody tr"))
    assert Decimal(report_page.select_one("main .metric strong").get_text()) == method_usd == rows_usd == old_usd
    assert total("USD") == old_usd + 7
    print("PASS regression | concurrent approval did not split the report across snapshots", flush=True)

    action(owner, "/cash/open", shift)
    other_owner = login("owner")
    prior = total("USD")
    close_result, gift_result = together(
        lambda: post(owner, event + "/cash/close", dict(usd=0, khr=0)),
        lambda: post(other_owner, event + "/record", record(cashUsd=3)))
    successes = [soup(r).select_one(".alert-danger") is None for r in (close_result, gift_result)]
    assert all(r.status_code == 200 for r in (close_result, gift_result)) and sum(successes) == 1
    if successes[1]:
        action(owner, "/cash/close", dict(usd=3, khr=0))
    assert total("USD") == prior + (3 if successes[1] else 0)
    print("PASS additional | shift closure and concurrent cash gift maintained consistent balances", flush=True)

    action(owner, "/status", dict(next="RECONCILING"))
    before = count("gift")
    action(cashier, "/record", record(item="Too late"), error=True)
    assert count("gift") == before
    mark(25, "new gift rejected during reconciliation")
    action(owner, "/status", dict(next="COMPLETED"), error=True)
    assert state() == "RECONCILING"
    mark(26, "unresolved payments blocked completion even with all shifts closed")
    for (pending,) in query("SELECT id FROM payment WHERE event_id=%s AND status='PENDING'", eid):
        action(finance, "/payments/verify", dict(payment=pending, approve="false", reason="No matching fixture transfer"))
    action(finance, "/reports/review", {})
    action(owner, "/status", dict(next="COMPLETED"))
    assert state() == "COMPLETED"
    action(owner, "/edit", {**event_fields, "name":"Late edit"}, error=True)
    action(owner, "/status", dict(next="ARCHIVED"), error=True)
    assert state() == "COMPLETED"
    action(owner, "/status", dict(next="ARCHIVED",reason="Reports accepted by family"))
    assert scalar("SELECT count(*) FROM audit_log WHERE event_id=%s AND action='WEDDING_STATUS' AND detail LIKE %s",eid,"%Reports accepted by family")==1
    action(owner, "/edit", {**event_fields, "name":"Late edit"}, error=True)
    assert state() == "ARCHIVED" and scalar("SELECT name FROM wedding WHERE id=%s", eid) == event_fields["name"]
    mark(27, "completed and archived, with edits rejected in both states")

    exported = owner.get(base + event + "/reports/csv")
    rows = list(csv.DictReader(io.StringIO(exported.content.decode("utf-8-sig"))))
    assert {row["Guest"] for row in rows} == {"'=Guest", giver_name}
    assert any(row["Items"] == "'" + item["item"] for row in rows)
    assert (sum(Decimal(row["USD"]) for row in rows), sum(Decimal(row["KHR"]) for row in rows)) == (total("USD"), total("KHR"))
    mark(28, "CSV escaped formula-leading names and item text and matched both ledger totals")
    from zipfile import ZipFile
    spreadsheet = owner.get(base + event + "/reports/xlsx",timeout=20)
    assert spreadsheet.status_code == 200
    with ZipFile(io.BytesIO(spreadsheet.content)) as archive:
        assert "xl/worksheets/sheet1.xml" in archive.namelist()
    if tls_ca is None:
        pdf = owner.get(base + event + "/reports/pdf",timeout=45)
        assert pdf.status_code == 200 and pdf.content.startswith(b"%PDF")
    filters = dict(method="CASH", currency="KHR", side="SHARED", q=str(gift_id), station=station)
    filtered_page = owner.get(base + event + "/reports", params=filters, timeout=20)
    assert filtered_page.status_code == 200, filtered_page.status_code
    filtered_dom = soup(filtered_page)
    filtered_csv_link = next(a["href"] for a in filtered_dom.select("main a[href]") if "/reports/csv" in a["href"])
    filtered_rows = list(csv.DictReader(io.StringIO(owner.get(base + filtered_csv_link).content.decode("utf-8-sig"))))
    assert len(filtered_rows) == 1 and Decimal(filtered_rows[0]["KHR"]) == 100000 and Decimal(filtered_rows[0]["USD"]) == 0
    filtered_book = owner.get(base + event + "/gifts", params=filters)
    assert filtered_book.status_code == 200 and str(gift_id) in filtered_book.text
    print("PASS matched report, gift book and CSV with original currency, station, side and giver filters", flush=True)
    bank_download=owner.get(base+event+"/bank/reconciliation.xlsx")
    assert bank_download.status_code==200 and bank_download.content.startswith(b"PK") and "no-store" in bank_download.headers["Cache-Control"]
    with ZipFile(io.BytesIO(bank_download.content)) as bank_workbook:
        assert "xl/worksheets/sheet2.xml" in bank_workbook.namelist()
    assert cashier.get(base+event+"/bank/reconciliation.xlsx").status_code==403
    print("PASS native financial report exports",flush=True)

    assert post(owner, receipt + "/delete", {}).status_code in (403,404,405)
    assert scalar("SELECT count(*) FROM gift WHERE id=%s",gift_id)==1
    entry = scalar("SELECT min(id) FROM ledger_entry WHERE event_id=%s", eid)
    for statement in ["UPDATE ledger_entry SET amount=amount WHERE id=%s", "DELETE FROM ledger_entry WHERE id=%s"]:
        try:
            with db.cursor() as cur:
                cur.execute(statement, (entry,))
        except psycopg2.errors.RaiseException as exc:
            assert "Append-only" in str(exc)
            db.rollback()
        else:
            raise AssertionError("Ledger trigger allowed mutation")
    assert scalar("SELECT count(*) FROM ledger_entry WHERE id=%s", entry) == 1
    mark(30, "database triggers rejected update and delete of a synthetic ledger row")

    response = owner.post(base + "/profile", data=dict(name="Missing token"))
    assert response.status_code == 403 and not scalar("SELECT count(*) FROM app_user WHERE display_name='Missing token'")
    mark(31, "missing CSRF token rejected with HTTP 403 and unchanged name")
    # A bounded rehearsal with real form posts, one shift and station per staff member.
    bulk_event = urlsplit(form(owner, "/events", {**event_fields, "name":"500-guest rehearsal"}).url).path
    bulk_id = int(bulk_event.rsplit("/", 1)[1])
    staff = [(owner, "owner"), (cashier, "cashier"), (finance, "finance"), (reception, "reception")]
    for _, name in staff[1:]:
        form(owner, bulk_event + "/team/add", dict(email=name + "@example.test", role="CASHIER"))
        form(owner, bulk_event + "/stations", dict(name="Desk " + name))
    lines = [f"Rehearsal {i:03d}\t\tSHARED\t1" for i in range(500)]
    form(owner, bulk_event + "/guests/import", dict(content="\n".join(lines)))
    form(owner, bulk_event + "/team/add", dict(email="manager@example.test", role="MANAGER"))
    form(owner,bulk_event+"/readiness",dict(backup="true",verification="true",evidence="Rehearsed emergency procedure"))
    for stage in ("PREPARING", "READY", "ACTIVE"):
        form(owner, bulk_event + "/status", dict(next=stage))
    guest_ids = [row[0] for row in query("SELECT id FROM guest WHERE event_id=%s ORDER BY id", bulk_id)]
    stations = query("SELECT id FROM station WHERE event_id=%s ORDER BY id", bulk_id)
    assert len(guest_ids) == 500 and len(stations) == 4
    for (session, _), (desk,) in zip(staff, stations):
        form(session, bulk_event + "/cash/open", dict(station=desk, usd=0, khr=0))

    def record_batch(session, batch):
        csrf = token(session, bulk_event + "/record")
        for guest_id in batch:
            response = session.post(base + bulk_event + "/record",
                                    data=dict(guest=guest_id, key=str(uuid.uuid4()), cashUsd=1, _csrf=csrf),
                                    allow_redirects=False, timeout=15)
            assert response.status_code in (302, 303) and "/gifts/" in response.headers["Location"]

    start = time.monotonic()
    with ThreadPoolExecutor(4) as pool:
        batches = [pool.submit(record_batch, session, guest_ids[i::4]) for i, (session, _) in enumerate(staff)]
        for job in batches:
            job.result()
    seconds = time.monotonic() - start
    assert scalar("SELECT count(*) FROM gift WHERE event_id=%s", bulk_id) == 500
    assert query("SELECT count(*),sum(amount) FROM ledger_entry WHERE event_id=%s", bulk_id) == [(500, 500)]
    assert query("SELECT expected_usd FROM cashier_shift_balance WHERE event_id=%s", bulk_id) == [(125,)] * 4
    by_guest = dict(query("SELECT guest_id,id FROM gift WHERE event_id=%s", bulk_id))
    own_detail = base + bulk_event + "/gifts/" + str(by_guest[guest_ids[1]])
    other_detail = base + bulk_event + "/gifts/" + str(by_guest[guest_ids[2]])
    assert cashier.get(own_detail, timeout=10).status_code == 200
    receipt_history = bulk_event + "/cash/shifts/"
    cashier_shift = scalar("SELECT id FROM cashier_shift WHERE station_id=%s AND event_id=%s", stations[1][0], bulk_id)
    other_shift = scalar("SELECT id FROM cashier_shift WHERE station_id=%s AND event_id=%s", stations[2][0], bulk_id)
    own_shift_page = receipt_history + str(cashier_shift) + "/receipts"
    original_gifts = set()
    for page, expected in ((1, 50), (2, 50), (3, 25)):
        listing = cashier.get(base + own_shift_page, params={"page": page}, timeout=10)
        assert listing.ok
        page_ids = {int(a.get_text(strip=True)) for a in soup(listing).select("tbody a[href$='/receipts/1']")}
        assert len(page_ids) == expected
        original_gifts.update(page_ids)
    assert original_gifts == {by_guest[guest] for guest in guest_ids[1::4]}
    other_shift_page = base + receipt_history + str(other_shift) + "/receipts"
    assert cashier.get(other_shift_page, timeout=10).status_code == 404
    assert owner.get(other_shift_page, timeout=10).status_code == 200
    assert cashier.get(other_detail + "/receipts/1/download", timeout=10).status_code == 404
    for path in (other_detail,
                 *(base + bulk_event + "/reports/" + fmt for fmt in ("csv", "xlsx", "pdf"))):
        assert cashier.get(path, timeout=10).status_code == 403, path
    print("PASS cashier scope | own gift visible, another cashier's gift and receipt and all bulk financial exports denied", flush=True)
    form(owner, bulk_event + "/status", dict(next="RECONCILING"))
    form(owner, bulk_event + "/status", dict(next="COMPLETED"), error=True)
    overview = owner.get(base + bulk_event, params={"lang": "en"}, timeout=10)
    gates = soup(overview).get_text(" ", strip=True)
    assert overview.ok and "Unclosed shifts: 4" in gates and "Payments: 0" in gates
    assert scalar("SELECT status FROM wedding WHERE id=%s", bulk_id) == "RECONCILING"
    for session, _ in staff:
        form(session, bulk_event + "/cash/close", dict(usd=125, khr=0))
    form(login("manager"), bulk_event + "/reports/review", {})
    form(owner, bulk_event + "/status", dict(next="COMPLETED"))
    print(f"PASS rehearsal | 500 gifts, four simultaneous cashiers, USD 500 reconciled in four shifts; posting took {seconds:.1f}s", flush=True)
    from multi_transfer import exercise_multi_transfer
    exercise_multi_transfer(base,owner,finance,form,scalar)
    from item_custody import exercise_item_custody
    exercise_item_custody(base,owner,cashier,login("manager"),reception,form,post,scalar)
    from export_audit import exercise_export_audit
    exercise_export_audit(base,owner,login("superadmin"),reception,form,scalar,pdf=tls_ca is None)
    from operations_acceptance import exercise_operations
    exercise_operations(base,login("superadmin"),owner,cashier,reception,query,pdf=tls_ca is None)
    from module_finance_planning import exercise_module_finance_planning
    exercise_module_finance_planning(base,owner,finance,cashier,form,scalar)
    from audit_evidence import exercise_audit_evidence
    exercise_audit_evidence(base,owner,login("superadmin"),cashier,scalar)
    from paper_final_revision import exercise_paper_final
    exercise_paper_final(base,owner,finance,cashier,login("manager"),form,scalar)
    return passed
