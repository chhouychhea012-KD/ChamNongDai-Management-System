"""AT-046 and AT-058. Runs only in platform.py's disposable local demo database."""
from pathlib import Path
import base64
import hashlib
import hmac
import re
import secrets
import struct
import time
import uuid
from urllib.parse import parse_qs, quote, urlsplit

import requests
from bs4 import BeautifulSoup
from psycopg2 import Error


def require(condition, message):
    if not condition:
        raise AssertionError(message)


def exercise(base, db, mailbox, demo_password, admin_password):
    require(urlsplit(base).hostname == "127.0.0.1", "Recovery acceptance requires a local fixture")
    probes = {"demo password": demo_password, "administrator password": admin_password}

    def rows(sql, params=()):
        with db.cursor() as cursor:
            cursor.execute(sql, params)
            return cursor.fetchall()

    require(rows("SELECT current_database(),current_user") == [("platform_fixture","platform_runtime")],
            "Recovery acceptance requires the isolated restricted fixture role")
    db.commit()
    db.autocommit = True
    # HTTP starts listening before the demo data ApplicationRunner finishes.
    for attempt in range(120):
        if rows("SELECT w.id FROM wedding w JOIN app_user u ON u.id=w.owner_id WHERE u.email='owner@example.test' AND w.status='ACTIVE'"):
            break
        time.sleep(.25)
    else:
        raise AssertionError("Demo event did not finish initialization")

    def post(session, path, fields, source, allowed=(200,)):
        try:
            page = session.get(base + source, timeout=10)
        except requests.RequestException:
            raise AssertionError("Fixture form could not be reached") from None
        require(page.status_code == 200, "Cannot open fixture form")
        csrf = BeautifulSoup(page.content,"html.parser").select_one('input[name="_csrf"]')["value"]
        probes["CSRF "+str(len(probes))] = csrf
        result = session.post(base + path,data={**fields,"_csrf":csrf},timeout=12)
        require(result.status_code in allowed, "Unexpected form result at "+path)
        return result

    def login(name, password):
        client=requests.Session()
        result=post(client,"/login",dict(username=name+"@example.test",password=password),"/login")
        require(urlsplit(result.url).path in ("/dashboard","/admin"),"Fixture sign-in failed")
        probes["session "+name]=client.cookies["JSESSIONID"]
        return client

    anonymous=requests.Session()
    bad_password=secrets.token_urlsafe(30)
    probes["rejected password"]=bad_password
    failed=post(anonymous,"/login",dict(username="cashier@example.test",password=bad_password),"/login")
    require(urlsplit(failed.url).query=="error","Synthetic credential rejection missing")
    post(anonymous,"/forgot-password",dict(email="cashier@example.test"),"/forgot-password")
    messages=[file.read_text(encoding="utf8") for file in Path(mailbox).glob("*.txt")]
    reset_messages=[message for message in messages if message.startswith("To: cashier@example.test\nPurpose: RESET\n")]
    require(len(reset_messages)==1,"Expected one cashier recovery message in the isolated demo mailbox")
    reset_message=reset_messages[0]
    token=parse_qs(urlsplit(reset_message.splitlines()[-1]).query)["token"][0]
    probes["reset token"]=token
    replacement=secrets.token_urlsafe(30)
    probes["replacement password"]=replacement
    result=post(anonymous,"/reset-password",dict(token=token,password=replacement,confirm=replacement),"/reset-password?token="+token)
    require(urlsplit(result.url).path=="/login","Password reset fixture did not complete")

    cashier=login("cashier",replacement)
    owner=login("owner",demo_password)
    manager=login("manager",demo_password)
    finance=login("finance",demo_password)
    admin=login("platform-fixture",admin_password)
    event_id,station=rows("""
        SELECT w.id,s.id FROM wedding w JOIN app_user u ON w.owner_id=u.id JOIN station s ON s.event_id=w.id
        WHERE u.email='owner@example.test' AND w.status='ACTIVE' AND s.enabled ORDER BY w.id,s.id LIMIT 1
        """)[0]
    event="/events/"+str(event_id)
    cashier_id,manager_id,finance_id=[rows("SELECT id FROM app_user WHERE email=%s",(name+"@example.test",))[0][0]
                                     for name in ("cashier","manager","finance")]
    guest_name="Recovery scenario "+uuid.uuid4().hex
    post(owner,event+"/guests/save",dict(name=guest_name,side="SHARED",invited=1),event+"/guests")
    guest=rows("SELECT id FROM guest WHERE event_id=%s AND name=%s",(event_id,guest_name))[0][0]
    post(cashier,event+"/cash/open",dict(station=station,usd="4",khr="0",openingSource="Fixture float"),event+"/cash")
    shift=rows("SELECT id FROM cashier_shift WHERE event_id=%s AND user_id=%s AND status='OPEN'",(event_id,cashier_id))[0][0]
    key=str(uuid.uuid4())
    post(cashier,event+"/record",dict(guest=guest,key=key,cashUsd="6"),event+"/record")
    gift=rows("SELECT id FROM gift WHERE event_id=%s AND request_key=%s",(event_id,key))[0][0]
    ledger=rows("""
        SELECT l.id FROM ledger_entry l JOIN payment p ON p.id=l.payment_id
        WHERE p.gift_id=%s AND l.currency='USD' AND l.amount=6
        """,(gift,))[0][0]
    gift_page=event+"/gifts/"+str(gift)
    sharing=post(owner,gift_page+"/share",{},gift_page)
    codes=[tag.get_text(strip=True) for tag in BeautifulSoup(sharing.content,"html.parser").select("strong")]
    shared=next(code for code in codes if re.fullmatch(r"[A-Za-z0-9_-]{43}",code))
    probes["shared receipt code"]=shared
    require("Confirmed USD" in post(anonymous,"/shared-receipt",dict(code=shared),"/shared-receipt").text,
            "Fixture receipt access failed")
    admin_detail="/admin/users/"+str(cashier_id)
    post(admin,admin_detail+"/status",dict(enabled="false",reason="Operator exercise"),admin_detail)
    require(rows("SELECT enabled FROM app_user WHERE id=%s",(cashier_id,))==[(True,)],"Normal suspension failed its open-shift guard")
    # A pre-existing disabled account with an OPEN shift is deliberately seeded in this disposable DB.
    # Leave its existing account_session untouched to exercise request-time account revocation.
    rows("UPDATE app_user SET enabled=false,lifecycle='SUSPENDED' WHERE id=%s RETURNING id",(cashier_id,))
    require(cashier.get(base+event+"/record",timeout=8,allow_redirects=False).status_code==403,"Existing cashier session retained access")
    require(urlsplit(cashier.get(base+"/profile",timeout=8).url).path=="/login","Revoked session retained profile access")
    refused=post(anonymous,"/login",dict(username="cashier@example.test",password=replacement),"/login")
    require(urlsplit(refused.url).query=="error","Suspended cashier signed in again")
    recovery=dict(shift=shift,usd="10",khr="0",reason="Independent fixture count",custodian="Fixture family treasurer")
    post(manager,event+"/cash/recovery",recovery,event+"/cash")
    request=rows("SELECT id FROM shift_recovery WHERE shift_id=%s AND status='PENDING' AND requested_by=%s",
                 (shift,manager_id))[0][0]
    decision=dict(id=request,approve="true",reason="Fixture verified count and destination")
    post(manager,event+"/cash/recovery/review",decision,event+"/cash")
    require(rows("SELECT status FROM shift_recovery WHERE id=%s",(request,))==[("PENDING",)],"Counter independently approved own recovery")
    post(finance,event+"/cash/recovery/review",decision,event+"/cash")
    require(rows("""
        SELECT s.status,s.user_id,s.reviewed_by,s.actual_usd,s.variance_usd,s.closing_custodian,
               c.counted_by,r.status,r.reviewed_by,u.enabled FROM cashier_shift s
        JOIN shift_count c ON c.shift_id=s.id JOIN shift_recovery r ON r.shift_id=s.id JOIN app_user u ON u.id=s.user_id
        WHERE s.id=%s
        """,(shift,))==[("CLOSED",cashier_id,finance_id,10,0,"Fixture family treasurer",manager_id,"APPROVED",finance_id,False)],
        "Final shift custody or historical actors differ")
    require(rows("SELECT created_by FROM gift WHERE id=%s",(gift,))==[(cashier_id,)],"Gift creator changed during recovery")
    audit=rows("SELECT id,actor_id FROM audit_log WHERE event_id=%s AND action='GIFT_RECORDED' AND detail=%s",(event_id,str(gift)))
    require(len(audit)==1 and audit[0][1]==cashier_id,"Original recorded gift audit attribution missing")
    require(rows("SELECT amount FROM ledger_entry WHERE id=%s",(ledger,))==[(6,)],"Gift posting changed during recovery")
    print("PASS AT-058 | active session and new login denied; manager count, independent finance approval, closed custody and original gift/shift/audit actors verified",flush=True)
    enroll=post(owner,"/account/mfa/begin",dict(password=demo_password),"/account/mfa")
    seed=BeautifulSoup(enroll.content,"html.parser").select_one("code").get_text(strip=True)
    probes["authenticator seed"]=seed
    mac=hmac.new(base64.b32decode(seed),struct.pack(">Q",int(time.time()//30)),hashlib.sha1).digest()
    offset=mac[-1]&15
    code=str((int.from_bytes(mac[offset:offset+4],"big") & 0x7fffffff)%1000000).zfill(6)
    enrolled=post(owner,"/account/mfa/enroll",dict(code=code),"/account/mfa")
    recovery_codes=[tag.get_text(strip=True) for tag in BeautifulSoup(enrolled.content,"html.parser").select("li code")]
    require(len(recovery_codes)==8,"Fixture MFA enrollment did not return recovery codes")
    for number,code in enumerate(recovery_codes):
        probes["MFA recovery code "+str(number)]=code
    post(owner,"/logout",{},"/profile")
    challenge=post(owner,"/login",dict(username="owner@example.test",password=demo_password),"/login")
    require(urlsplit(challenge.url).path=="/account/mfa","Expected an enrolled account challenge")
    unlocked=post(owner,"/account/mfa/challenge",dict(code=recovery_codes[0]),"/account/mfa")
    require(urlsplit(unlocked.url).path=="/dashboard","Recovery code was not exercised")
    for table,identity,assignment in (("audit_log",audit[0][0],"detail='Fixture mutation'"),("ledger_entry",ledger,"amount=amount+1")):
        require(rows("SELECT has_any_column_privilege(current_user,%s,'UPDATE'),has_table_privilege(current_user,%s,'DELETE')",
                     (table,table))==[(False,False)],"Runtime holds unexpected mutation privileges on "+table)
        for statement in ("UPDATE "+table+" SET "+assignment+" WHERE id=%s","DELETE FROM "+table+" WHERE id=%s"):
            with db.cursor() as cursor:
                try:
                    cursor.execute("BEGIN")
                    cursor.execute(statement,(identity,))
                except Error as error:
                    require(error.pgcode=="42501","Unexpected database error during append-only check")
                else:
                    raise AssertionError("Restricted runtime could mutate "+table)
                finally:
                    cursor.execute("ROLLBACK")
    return probes


def inspect_logs(path,db,probes):
    """Inspect complete stdout/stderr and stored platform/event/workspace audits without printing any probe."""
    app_log=Path(path).read_text(encoding="utf8",errors="replace")
    require("Started ChamNongDaiApplication" in app_log,"No normal application startup log available for inspection")
    with db.cursor() as cursor:
        cursor.execute("""
            SELECT row_to_json(a)::text FROM audit_log a UNION ALL
            SELECT row_to_json(w)::text FROM workspace_audit w
            """)
        records=[row[0] for row in cursor]
    audit="\n".join(records)
    require("LOGIN_FAILED" in audit and "SHIFT_RECOVERY_REVIEWED" in audit,"Missing fixture audit events")
    for label,value in probes.items():
        require(isinstance(value,str) and len(value)>=16,"Invalid secret probe category: "+label)
        for representation in {value,quote(value,safe="")}:
            require(representation not in app_log and representation not in audit,"Sensitive value detected for category: "+label)
    print("PASS AT-046 | audit/ledger UPDATE and DELETE refused by restricted role; application stdout/stderr and "
          +str(len(records))+" audit rows contained none of "+str(len(set(probes.values())))+" exercised credential/token values",flush=True)
