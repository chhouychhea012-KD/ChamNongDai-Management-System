"""Normal HTTP coverage for event navigation, ownership, role grants and immediate revocation."""
from urllib.parse import urlsplit


def exercise_role_navigation(base, db, page, post, sign, query, event, owner, manager, demo_password, other_event):
    eid = int(event.split("/")[-1])
    roles = ("OWNER", "MANAGER", "FINANCE", "CASHIER", "RECEPTION", "VIEWER", "FAMILY_MEMBER")
    managers = {"OWNER", "MANAGER"}
    reviewers = managers | {"FINANCE"}
    recorders = managers | {"CASHIER"}
    operators = reviewers | {"CASHIER"}
    everyone = set(roles)
    expected = {
        "": everyone, "/guests": everyone - {"FAMILY_MEMBER"}, "/record": recorders,
        "/paper-intake": operators, "/gifts": operators, "/cash": operators,
        "/approvals": reviewers, "/reports": reviewers, "/analytics": reviewers,
        "/team": managers, "/audit": operators, "/planning": reviewers,
        "/tasks": everyone, "/items/custody": operators,
    }
    session = {"OWNER": owner, "MANAGER": manager}
    uid = {}
    # Issue test principals in the disposable database using its generated demo credential.
    # Assign each role through the owner form before logging it in.
    for role in roles[2:]:
        email = "event-matrix-" + role.lower() + "@example.test"
        uid[role] = query("""
            INSERT INTO app_user(email,display_name,password_hash,role,enabled,verified_at)
            SELECT %s,%s,password_hash,'CLIENT',true,now() FROM app_user WHERE email='owner@example.test' RETURNING id
            """, email, "Matrix " + role)[0][0]
        db.commit()
        post(owner, event + "/team/add", {"email": email, "role": role}, event + "/team")
        session[role] = sign(email, demo_password)

    def navigation(client):
        return {urlsplit(a["href"]).path for a in page(client,event).select(".event-tabs a[href]")}

    for role in roles:
        actual = navigation(session[role])
        assert actual == {event+suffix for suffix, allowed in expected.items() if role in allowed}, (role,actual)
        for suffix, allowed in expected.items():
            result=session[role].get(base+event+suffix,timeout=12,allow_redirects=False)
            assert result.status_code==(200 if role in allowed else 403),(role,suffix,result.status_code)
        if role!="OWNER":
            post(session[role],event+"/team/add",{"email":"never-granted@example.test","role":"MANAGER"},event,allowed=(403,))
    print("PASS M05 98 primary navigation/handler checks covering every native event role and all 14 event tabs",flush=True)

    # Each event below is an independent lifecycle fixture with all seven roles.
    # The product's real dashboard and check-in handler receive the same normal forms.
    lifecycle=("DRAFT","PREPARING","READY","ACTIVE","RECONCILING","COMPLETED","ARCHIVED","CANCELLED")
    fixtures={}
    for state in lifecycle:
        seeded=query("""
            INSERT INTO wedding(owner_id,workspace_id,name,bride,groom,venue,event_date,fx,status)
            SELECT owner_id,workspace_id,%s,'A','B','Hall',event_date,fx,%s FROM wedding WHERE id=%s RETURNING id
            ""","Lifecycle matrix "+state,state,eid)[0][0]
        with db.cursor() as cursor:
            cursor.execute("INSERT INTO event_member(event_id,user_id,role) SELECT %s,user_id,role FROM event_member WHERE event_id=%s",(seeded,eid))
        people=dict(query("""
            INSERT INTO guest(event_id,name,side) SELECT %s,person,'SHARED' FROM unnest(%s::text[]) AS person
            RETURNING name,id
            """,seeded,list(roles)))
        fixtures[state]=(seeded,people)
    db.commit()
    for role,client in session.items():
        cards=page(client,"/dashboard",q="Lifecycle matrix").select(".wedding-card")
        links={c.select_one("h2").get_text(strip=True):{urlsplit(a["href"]).path for a in c.select("a[href]")} for c in cards}
        assert len(links)==len(lifecycle),(role,links.keys())
        for state,(seeded,people) in fixtures.items():
            base_event="/events/"+str(seeded)
            visible=links["Lifecycle matrix "+state]
            assert (base_event+"/record" in visible)==(role in recorders and state=="ACTIVE"),(role,state,"record")
            assert (base_event+"/guests" in visible)==(role in managers|{"RECEPTION"} and state in lifecycle[:4]),(role,state,"guests")
            allowed=role in recorders|{"RECEPTION"}
            post(client,base_event+"/guests/check-in",{"guest":people[role],"actual":1},"/dashboard",
                 allowed=(200,) if allowed else (403,))
            actual=query("SELECT attended FROM guest WHERE id=%s AND event_id=%s",people[role],seeded)[0][0]
            assert actual==int(allowed and state=="ACTIVE"),(role,state,"check-in mutation",actual)
    print("PASS M05 56 event-role/lifecycle combinations, per-card action gating and 56 real check-in submissions with durable result checks",flush=True)

    gift=query("SELECT id FROM gift WHERE event_id=%s ORDER BY id LIMIT 1",eid)[0][0]
    assert session["CASHIER"].get(base+event+"/gifts/"+str(gift)).status_code in (403,404)
    assert manager.get(base+event+"/gifts/"+str(gift)).status_code==200
    # The same gift ID cannot be read through a different, accessible event.
    assert manager.get(base+other_event+"/gifts/"+str(gift)).status_code in (400,403,404)
    viewer=session["VIEWER"]
    role_page=event+"/roles"
    post(owner,role_page,{"name":"Matrix report scope","grants":["gift.read.all","report.read","report.export"]},role_page)
    read_role=query("SELECT id FROM event_read_role WHERE event_id=%s AND name='Matrix report scope'",eid)[0][0]
    post(owner,role_page+"/assign",{"member":uid["VIEWER"],"role":read_role},role_page)
    for suffix in ("/gifts","/reports","/analytics"):
        assert event+suffix in navigation(viewer) and viewer.get(base+event+suffix).status_code==200
    assert viewer.get(base+event+"/reports/csv").status_code==200
    post(owner,event+"/team/remove",{"user":uid["VIEWER"]},event+"/team")
    for suffix in ("","/reports","/analytics","/reports/csv","/gifts/"+str(gift)):
        assert viewer.get(base+event+suffix).status_code==403,(suffix,"revocation")
    assert not page(viewer,"/dashboard").select_one(f'a[href="{event}"]')
    print("PASS M05 valid read/export grant, foreign gift and cashier ownership boundaries, and in-session account-to-event revocation",flush=True)
