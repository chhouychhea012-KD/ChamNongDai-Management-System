"""Additional normal-entry-point assertions for M01–M12 in the disposable PostgreSQL platform suite."""
import base64
import re
import secrets
import time
from urllib.parse import parse_qs,urlsplit
from bs4 import BeautifulSoup
import requests


def exercise_early_features(base,admin_password,demo_password,db,mailbox):
    def query(sql,*args):
        with db.cursor() as cursor:
            cursor.execute(sql,args)
            return cursor.fetchall()
    def page(session,path,**params):
        r=session.get(base+path,params=params,timeout=12)
        assert r.status_code==200,(path,r.status_code)
        return BeautifulSoup(r.content,"html.parser")
    def post(session,path,fields,source,files=None,allowed=(200,)):
        csrf=page(session,source).select_one('[name="_csrf"]')["value"]
        r=session.post(base+path,data={**fields,"_csrf":csrf},files=files,timeout=15)
        assert r.status_code in allowed,(path,r.status_code)
        return r
    def sign(email,password):
        s=requests.Session()
        r=post(s,"/login",dict(username=email,password=password),"/login")
        assert urlsplit(r.url).path in ("/admin","/dashboard"),"Expected authenticated landing"
        return s
    public=requests.Session()
    admin=sign("platform-fixture@example.test",admin_password)
    seed_deadline=time.monotonic()+40
    while not query("SELECT id FROM wedding WHERE name='ChamNongDai Demo Wedding'"):
        if time.monotonic()>=seed_deadline:
            raise AssertionError("Demo event fixture did not finish initializing")
        time.sleep(.2)
    owner=sign("owner@example.test",demo_password)
    home=page(public,"/")
    assert home.title and home.select_one('meta[name="description"]') and home.select_one('main h1')
    assert home.select_one('main [lang="km"]') and home.select_one('main a[href="/register"]') and len(home.select("main article h2"))==3
    assert home.select_one('a[href="#page-content"]') and home.select_one('meta[name="viewport"]')
    sitemap=public.get(base+"/sitemap.xml").text
    assert "/features" in sitemap and "/workspaces" not in sitemap and "/admin" not in sitemap
    all_topics=page(public,"/faq").select(".help-topic")
    assert len(all_topics)>=4
    word=all_topics[0].h2.get_text(strip=True).split()[-1].rstrip("?")
    assert 0<len(page(public,"/faq",q=word).select(".help-topic"))<=len(all_topics)
    assert not page(public,"/help",q="never-an-existing-topic-47931").select(".help-topic")
    print("PASS M01 landing, bilingual workflow, public sitemap, searchable FAQ, navigation and document labels",flush=True)

    email="feature-sweep@example.test"; password=secrets.token_urlsafe(27)
    if not page(public,"/register").select_one('[name="terms"]'):
        post(admin,"/admin/content",dict(page="terms",locale="en",title="Fixture terms",body="Synthetic acceptance text."),"/admin/content")
        cid=query("SELECT id FROM site_content WHERE title='Fixture terms' ORDER BY id DESC LIMIT 1")[0][0]
        post(admin,"/admin/content/"+str(cid)+"/publish",{},"/admin/content")
    terms=page(public,"/register").select_one('[name="terms"]')["value"]
    fields=dict(email="  FEATURE-SWEEP@EXAMPLE.TEST  ",name="Sweep member",phone="012345678",password=password,confirm=password,
                role="SUPER_ADMIN",terms=terms)
    post(public,"/register",fields,"/register")
    post(public,"/register",fields,"/register")
    assert len(query("SELECT id FROM app_user WHERE email=%s AND role='CLIENT' AND phone='012345678'",email))==1
    actor=query("SELECT id FROM app_user WHERE email=%s",email)[0][0]
    assert query("SELECT content_id FROM policy_acceptance WHERE user_id=%s",actor)==[(int(terms),)]
    messages=[p.read_text(encoding="utf8") for p in mailbox.glob("*.txt")]
    payload=next(v for v in messages if v.startswith("To: "+email+"\nPurpose: VERIFY\n"))
    token=parse_qs(urlsplit(payload.splitlines()[-1]).query)["token"][0]
    post(public,"/resend-verification",dict(email=email),"/resend-verification")
    assert len(query("SELECT id FROM account_token WHERE user_id=%s AND purpose='VERIFY' AND digest<>%s",actor,token))==1
    post(public,"/verify-email",dict(token=token),"/verify-email")
    assert query("SELECT verified_at IS NOT NULL FROM app_user WHERE id=%s",actor)==[(True,)]
    again=post(public,"/verify-email",dict(token=token),"/verify-email")
    assert urlsplit(again.url).path=="/resend-verification"
    member=sign(email,password)
    personal=query("SELECT id FROM workspace WHERE owner_id=%s AND kind='PERSONAL'",actor)[0][0]
    assert page(member,"/dashboard").select_one('#first-event-guide a[href="/events/new"]')
    post(member,"/profile",dict(name="Revised member",target=999999),"/profile")
    post(member,"/profile/preferences",dict(nameKm="សុភា",address="Fixture address",locale="en",timezone="Asia/Phnom_Penh"),"/profile")
    post(member,"/profile/preferences",dict(nameKm="សុភា",phone="010202020",address="Fixture address",locale="en",timezone="Asia/Phnom_Penh"),"/profile",allowed=(400,))
    post(member,"/profile/presentation",dict(dates="DMY",numbers="KHMER",large="true",contrast="true",reduced="true"),"/profile")
    doc=page(member,"/profile")
    assert doc.body["data-large-text"]==doc.body["data-high-contrast"]==doc.body["data-reduced-motion"]=="true"
    assert doc.select_one('select[name="dates"] option[selected]')["value"]=="DMY"
    assert doc.select_one('select[name="numbers"] option[selected]')["value"]=="KHMER"
    assert re.search(r"\d{2}/\d{2}/\d{4}",doc.get_text()) and doc.select_one('a[href="/account/mfa"]')
    assert query("SELECT display_name,name_km,phone,postal_address FROM app_user WHERE id=%s",actor)==[("Revised member","សុភា","012345678","Fixture address")]
    post(member,"/profile/presentation",dict(dates="arbitrary",numbers="PLAIN"),"/profile",allowed=(400,))
    assert query("SELECT date_style FROM app_user WHERE id=%s",actor)==[("DMY",)]
    assert member.get(base+"/admin/directory").status_code==403
    print("PASS M02–M04 normalized registration and terms, digest/resend/replay, personal profile and presentation, security links and default role denial",flush=True)

    created=post(member,"/workspaces",dict(name="Sweep business",kind="BUSINESS",locale="km",currency="KHR",contact="Fixture desk",address="Phnom Penh"),"/workspaces")
    workspace=urlsplit(created.url).path
    assert re.fullmatch("/workspaces/[0-9]+",workspace),workspace
    wid=int(workspace.split("/")[-1]);assert wid!=personal
    logo_bytes=base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAEklEQVR4nGPcIhLFwMDAxAAGAA4cASb58E6TAAAAAElFTkSuQmCC")
    post(member,workspace+"/branding",dict(brand="Sweep Studio",business="Private business note"),workspace,
         files={"logo":("logo.png",logo_bytes,"image/png")})
    assert "Sweep Studio" in page(member,workspace).get_text() and member.get(base+workspace+"/logo").content.startswith(b"\x89PNG")
    assert owner.get(base+workspace).status_code==403 and owner.get(base+workspace+"/logo").status_code==403
    post(member,workspace+"/branding",dict(brand="Retained name",remove="true"),workspace)
    assert member.get(base+workspace+"/logo").status_code==404
    post(member,workspace+"/branding",dict(brand="Bad image"),workspace,files={"logo":("invalid.png",b"invalid","image/png")},allowed=(400,))
    assert "Retained name" in page(member,workspace).get_text()
    event_form=dict(workspace=wid,ceremony="WEDDING",name="Sweep wedding",bride="Bride",groom="Groom",venue="Hall",date="2031-02-07",fx="4000",
                    start="2031-02-07T10:00",end="2031-02-07T12:00",address="River road",expected="24",eventLocale="km",baseCurrency="KHR")
    r=post(member,"/events",event_form,"/events/new",files={"cover":("cover.png",logo_bytes,"image/png")})
    event=urlsplit(r.url).path
    assert re.fullmatch("/events/[0-9]+",event),event
    eid=int(event.rsplit("/",1)[1])
    assert query("SELECT workspace_id,owner_id,expected_people,venue_address,base_currency FROM wedding WHERE id=%s",eid)==[(wid,actor,24,"River road","KHR")]
    cover=query("SELECT cover_image::text,event_code FROM wedding WHERE id=%s",eid)[0]
    assert cover[0] and cover[1]=="CND-"+str(eid)
    cover_url=event+"/files/image/"+cover[0]
    assert member.get(base+cover_url).content.startswith(b"\x89PNG") and owner.get(base+cover_url).status_code==403
    assert page(member,event).select_one("#event-code").get_text()==cover[1]
    files=event+"/files/PROFILE/"+str(eid)
    post(member,files+"/remove",{"id":cover[0]},files)
    assert query("SELECT cover_image FROM wedding WHERE id=%s",eid)==[(None,)]
    assert member.get(base+cover_url).status_code in (400,404)
    invalid={**event_form,"name":"Invalid cover fixture"}
    post(member,"/events",invalid,"/events/new",files={"cover":("invalid.jpg",b"Invalid image","image/jpeg")})
    assert not query("SELECT id FROM wedding WHERE workspace_id=%s AND name='Invalid cover fixture'",wid)
    assert not page(member,"/dashboard").select_one("#first-event-guide")
    d=page(member,"/dashboard",workspace=wid,type="WEDDING",status="DRAFT",start="2031-02-01",end="2031-02-10",q="Sweep",view="list")
    assert d.select_one(f'a[href="{event}"]') and "07/02/2031" in d.get_text() and "០" in d.get_text()
    assert d.select_one(f'.wedding-card a[href="{event}/guests"]') and not d.select_one(f'.wedding-card a[href="{event}/record"]')
    assert not page(member,"/dashboard",workspace=wid,type="WEDDING",start="2031-03-01").select_one(f'a[href="{event}"]')
    report=page(member,workspace,event=eid).select_one("#workspace-analytics")
    assert report.select_one('[data-total="usd"]') and report.select_one('input[name=event][checked]')
    assert member.get(base+workspace,params={"event":"99999999"}).status_code==403
    for period in ("DAY","WEEK","MONTH","YEAR"):
        assert "Sweep wedding" in page(member,"/calendar",period=period,date="2031-02-07").get_text()
        assert "Sweep wedding" not in page(owner,"/calendar",period=period,date="2031-02-07").get_text()
    assert owner.get(base+event).status_code==403
    print("PASS M05–M08 scoped workspace, brand validation/removal, dashboard filters/formatting, calendar periods, event creation and analytics ID denial",flush=True)

    post(member,event+"/setup/profile",dict(brideKm="ចន្ទ",groomKm="សុខ",parents="Private fixture parents",story="Private fixture story"),event+"/setup")
    assert "Private fixture story" in page(member,event+"/setup").get_text() or query("SELECT family_story FROM wedding WHERE id=%s",eid)==[("Private fixture story",)]
    assert "Private fixture story" not in page(public,"/").get_text()
    board=page(member,event)
    assert board.select_one("#guest-preparation") and board.select_one("#readiness-assignment")
    assert page(member,event+"/team",q="not-a-member").select_one("main")
    demo=owner.get(base+"/dashboard",params={"q":"ChamNongDai Demo Wedding"})
    demopath=next(a["href"] for a in BeautifulSoup(demo.content,"html.parser").select("main a[href]") if re.fullmatch("/events/[0-9]+",a["href"]))
    assert page(owner,demopath+"/team",q="Demo CASHIER").select_one("[data-staff-activity]")
    assert not page(owner,demopath+"/team",q="not-a-member").select_one("[data-staff-activity]")
    print("PASS M10–M12 private bilingual profile, optional guest preparation, scoped staff activity and team search",flush=True)

    types="/admin/ceremony-types"
    definition=dict(code="SWEEP_MEETING",nameEn="Sweep meeting",nameKm="ប្រជុំ",active="true")
    post(admin,types,definition,types)
    post(admin,types+"/groups",dict(ceremony="SWEEP_MEETING",en="Hosts",km="ម្ចាស់ពិធី",side="SHARED",position=1,active="true"),types)
    post(admin,types+"/groups",dict(ceremony="SWEEP_MEETING",en="Bride relatives",km="ញាតិខាងកូនក្រមុំ",side="BRIDE",position=2,active="true"),types)
    post(admin,types+"/groups",dict(ceremony="SWEEP_MEETING",en="Groom relatives",km="ញាតិខាងកូនកំលោះ",side="GROOM",position=3,active="true"),types)
    post(admin,types+"/template",dict(ceremony="SWEEP_MEETING",en="Meeting coordinator",km="អ្នកសម្របសម្រួល"),types)
    for pos,(code,kind,choices) in enumerate([("TOPIC","TEXT",""),("DAY","DATE",""),("QUANTITY","NUMBER",""),("ROOM","CHOICE","A,B")],1):
        post(admin,types+"/fields",dict(ceremony="SWEEP_MEETING",code=code,label=code,kind=kind,choices=choices,position=pos,required=str(pos==1).lower()),types)
    alt=post(member,"/events",{**event_form,"ceremony":"SWEEP_MEETING","name":"Sweep meeting day","host":"Meeting host",
                              "bride":"","groom":"","groupDefaults":"true"},"/events/new")
    altpath=urlsplit(alt.url).path
    assert re.fullmatch("/events/[0-9]+",altpath)
    aid=int(altpath.rsplit("/",1)[1])
    assert query("SELECT name,name_km,side FROM guest_group WHERE event_id=%s ORDER BY display_order,id",aid)==[
        ("Hosts","ម្ចាស់ពិធី","SHARED"),("Bride relatives","ញាតិខាងកូនក្រមុំ","BRIDE"),("Groom relatives","ញាតិខាងកូនកំលោះ","GROOM")]
    setup=page(member,altpath+"/setup")
    assert setup.select_one('[name="host"]') and not setup.select_one('[name="brideKm"]')
    assert page(member,event+"/setup").select_one('[name="brideKm"]')
    defs=query("SELECT id,kind FROM ceremony_field WHERE ceremony_code='SWEEP_MEETING' ORDER BY position")
    assert query("SELECT show_invitations,show_seating,host_label_en FROM wedding WHERE id=%s",aid)==[(False,False,"Meeting coordinator")]
    assert setup.select_one('input[name="host"]').find_parent("label").get_text(strip=True) in ("Meeting coordinator","អ្នកសម្របសម្រួល")
    for disabled in ("/invitations","/seating","/seating/print"):
        assert member.get(base+altpath+disabled).status_code==403
    guest_screen=page(member,altpath+"/guests")
    assert not guest_screen.select_one('a[href$="/seating"],a[href$="/invitations"]')
    assert page(member,altpath).select_one("#readiness-required-checks > li:first-child a")
    assert [kind for _,kind in defs]==["TEXT","DATE","NUMBER","CHOICE"]
    for (field,_),value in zip(defs,["Planning","2031-02-07","1.5","B"]):
        post(member,altpath+"/setup/fields",dict(field=field,value=value),altpath+"/setup")
    post(member,altpath+"/setup/fields",dict(field=defs[-1][0],value="Outside choice"),altpath+"/setup",allowed=(400,))
    assert query("SELECT value FROM ceremony_field_value WHERE event_id=%s AND field_id=%s",aid,defs[-1][0])==[("B",)]
    assert page(member,altpath).select_one("#readiness-required-checks > li:first-child span")
    post(admin,types+"/template",dict(ceremony="SWEEP_MEETING",en="Changed label",km="កែប្រែ",seating="true",invitations="true"),types)
    assert query("SELECT show_seating,show_invitations,host_label_en FROM wedding WHERE id=%s",aid)==[(False,False,"Meeting coordinator")]
    post(admin,types,{**definition,"active":"false","nameEn":"Retired fixture type"},types)
    assert query("SELECT ceremony_label FROM wedding WHERE id=%s",aid)==[("Sweep meeting",)]
    assert not page(member,"/events/new").select_one('[value="SWEEP_MEETING"]')
    assert page(member,"/dashboard",type="SWEEP_MEETING",start="2031-02-07",end="2031-02-07").select_one(f'a[href="{altpath}"]')
    print("PASS M09 enabled type creation, default groups, host-only profile, ordered custom fields, rejected choice and historical label retention",flush=True)

    post(member,event+"/guests/save",dict(name="Story recipient",side="SHARED",invited=1),event+"/guests")
    guest=query("SELECT id FROM guest WHERE event_id=%s AND name='Story recipient'",eid)[0][0]
    invite=event+"/invitations"
    story=dict(heading="Family celebration",message="Welcome",venue="Hall",scheduled="2031-02-07",deadline="2031-02-06",theme="GARDEN")
    post(member,invite+"/draft",{**story,"publicStory":"Excerpt without consent"},invite)
    assert query("SELECT public_story FROM invitation_draft WHERE event_id=%s",eid)==[(None,)]
    excerpt="Published excerpt <strong>with permission</strong>"
    draft=post(member,invite+"/draft",{**story,"publicStory":excerpt,"storyConsent":"true"},invite)
    preview=BeautifulSoup(draft.content,"html.parser").select_one(".story-preview")
    assert preview and preview.get_text()==excerpt and preview.strong is None
    post(member,invite+"/publish",{**story,"publicStory":excerpt,"storyConsent":"true"},invite)
    shared=post(member,invite+"/"+str(guest)+"/share",{},invite)
    link=BeautifulSoup(shared.content,"html.parser").select_one('#issued-invitation')["href"]
    guest_page=page(public,link)
    assert guest_page.select_one(".public-story").get_text()==excerpt and "Private fixture story" not in guest_page.get_text()
    assert guest_page.select_one(".public-story strong") is None
    post(member,invite+"/publish",{**story,"publicStory":excerpt},invite)
    assert query("SELECT public_story FROM invitation_revision WHERE event_id=%s ORDER BY version",eid)==[(excerpt,),(None,)]
    shared=post(member,invite+"/"+str(guest)+"/share",{},invite)
    link=BeautifulSoup(shared.content,"html.parser").select_one('#issued-invitation')["href"]
    assert not page(public,link).select_one(".public-story")
    copied=post(member,event+"/duplicate",dict(name="Sweep safe duplicate",date="2031-03-07"),event)
    copyid=int(urlsplit(copied.url).path.rsplit("/",1)[1])
    assert copyid!=eid and query("SELECT theme,public_story FROM invitation_draft WHERE event_id=%s",copyid)==[("GARDEN",None)]
    for table in ("personal_invitation","invitation_page","guest","cashier_shift","gift","ledger_entry"):
        assert query("SELECT count(*) FROM "+table+" WHERE event_id=%s",copyid)==[(0,)],table
    assert query("SELECT base_currency,event_locale FROM wedding WHERE id=%s",copyid)==[("KHR","km")]
    print("PASS M08/M10 explicit story consent, escaped private preview, publication revision, withdrawal and isolated duplicate settings/template",flush=True)
    station=query("SELECT id FROM station WHERE event_id=%s ORDER BY id",eid)[0][0]
    tz_settings=event+"/settings"
    post(member,tz_settings+"/financial",dict(prefix="SWEEP",countReview="VARIANCE"),tz_settings)
    assert query("SELECT receipt_prefix,count_review FROM wedding WHERE id=%s",eid)==[("SWEEP","VARIANCE")]
    assert owner.get(base+tz_settings).status_code==403
    post(member,tz_settings,dict(setting="timezone",value="America/New_York",confirmed="true"),tz_settings)
    assert query("SELECT ceremony_timezone(%s)",eid)==[("America/New_York",)]
    assert len(page(member,event).select("#readiness-required-checks > li"))==6
    settings=dict(usd="true",khr="true",currency="KHR",locale="km",scheduledStations="true",
                  start="2031-02-07T10:00",end="2031-02-07T12:00",expected=24,address="River road")
    post(member,event+"/setup/settings",settings,event+"/setup")
    assert query("SELECT to_char(ceremony_start AT TIME ZONE 'UTC','HH24:MI') FROM wedding WHERE id=%s",eid)==[("15:00",)]
    assert "America/New_York" in page(member,event+"/setup").get_text()
    assert len(page(member,event).select("#readiness-required-checks > li"))==7
    assert page(member,event+"/setup").select_one("#staffing-gaps")
    schedule=dict(staff=actor,station=station,start="2031-02-07T10:00",end="2031-02-07T11:00",notes="Opening hour")
    post(member,event+"/setup/schedule",schedule,event+"/setup")
    assert page(member,event+"/setup").select_one("#staffing-gaps")
    post(member,event+"/setup/schedule",{**schedule,"start":"2031-02-07T10:30"},event+"/setup",allowed=(400,))
    post(member,event+"/setup/schedule",{**schedule,"start":"2031-02-07T11:00","end":"2031-02-07T12:00","notes":"Closing hour"},event+"/setup")
    assert not page(member,event+"/setup").select_one("#staffing-gaps")
    assert query("SELECT to_char(starts_at AT TIME ZONE 'UTC','HH24:MI') FROM staff_schedule WHERE event_id=%s ORDER BY starts_at",eid)==[("15:00",),("16:00",)]
    assert query("SELECT assigned_role,notes FROM staff_schedule WHERE event_id=%s ORDER BY starts_at",eid)==[("OWNER","Opening hour"),("OWNER","Closing hour")]
    assert page(member,"/dashboard",q="Sweep wedding").select("#dashboard-notifications li")
    post(member,workspace+"/archive",{},workspace,allowed=(400,))
    assert query("SELECT archived FROM workspace WHERE id=%s",wid)==[(False,)]
    empty=post(member,"/workspaces",dict(name="Archive history",kind="FAMILY",locale="en",currency="USD"),"/workspaces")
    empty_path=urlsplit(empty.url).path
    post(member,empty_path+"/archive",{},empty_path)
    assert query("SELECT archived FROM workspace WHERE id=%s",int(empty_path.split("/")[-1]))==[(True,)]
    assert owner.get(base+empty_path).status_code==403
    print("PASS M06/M11/M12 archive gate/history, applicable readiness, schedule overlap/coverage, assigned-role capture and recipient notices",flush=True)

    response=post(member,event+"/team/invite",{"email":"owner@example.test","role":"FINANCE"},event+"/team")
    code=next(s.get_text(strip=True) for s in BeautifulSoup(response.content,"html.parser").select("main strong") if re.fullmatch(r"[\w-]{43}",s.get_text(strip=True)))
    assert query("SELECT digest<>%s,expires_at>now() FROM staff_invitation WHERE event_id=%s AND email='owner@example.test'",code,eid)==[(True,True)]
    post(owner,"/staff-invitations/respond",{"code":code,"accept":"true"},"/dashboard")
    assert query("SELECT em.role FROM event_member em JOIN app_user u ON u.id=em.user_id WHERE em.event_id=%s AND u.email='owner@example.test'",eid)==[("FINANCE",)]
    assert page(owner,event).select_one('[data-side="SHARED"]')
    row=page(owner,demopath+"/team",q="Demo CASHIER")
    counts=row.select_one("[data-staff-activity]").get_text()
    did=int(demopath.split("/")[-1])
    expected=query("""SELECT (SELECT count(*) FROM plan_task t WHERE t.event_id=%s AND t.assignee=u.id AND NOT t.archived),
                  (SELECT count(*) FROM cashier_shift c WHERE c.event_id=%s AND c.user_id=u.id),
                  (SELECT count(*) FROM gift g WHERE g.event_id=%s AND g.created_by=u.id)
                  FROM app_user u WHERE u.email='cashier@example.test'""",did,did,did)[0]
    assert tuple(map(int,re.findall(r"\d+",counts)))==expected,(expected,counts)
    for side,n in (("BRIDE",2),("GROOM",3)):
        post(member,event+"/guests/save",dict(name="Side fixture "+side,side=side,invited=n),event+"/guests")
    totals={r["data-side"]:tuple(int(r.select_one('[data-total="'+k+'"]').get_text()) for k in ("invited","attended","usd","khr")) for r in page(member,event).select("tr[data-side]")}
    assert totals=={"BRIDE":(2,0,0,0),"GROOM":(3,0,0,0),"SHARED":(1,0,0,0)},totals
    print("PASS M10/M12 three stable family-side buckets, scoped team contribution counts and verified event staff invitation",flush=True)

    escaped="Published policy with literal <strong>markup</strong>"
    post(admin,"/admin/content",dict(page="privacy-policy",locale="en",title="Scope acceptance fixture",body=escaped),"/admin/content")
    assert escaped not in page(public,"/privacy-policy").get_text()
    cid=query("SELECT id FROM site_content WHERE title='Scope acceptance fixture' ORDER BY id DESC LIMIT 1")[0][0]
    post(admin,"/admin/content/"+str(cid)+"/publish",{},"/admin/content")
    published=page(public,"/privacy-policy")
    assert escaped in published.get_text() and not any(t.get_text()=="markup" for t in published.select("strong"))
    print("PASS M01 unpublished document isolation and escaped publication",flush=True)
    # Exercise populated event and workspace summaries through operator entry points.
    from decimal import Decimal
    from uuid import uuid4
    post(member,event+"/setup/settings",{**settings,"scheduledStations":"false"},event+"/setup")
    post(member,event+"/readiness",dict(backup="true",verification="true",evidence="Both procedures rehearsed"),event)
    for stage in ("PREPARING","READY","ACTIVE"):
        post(member,event+"/status",dict(next=stage),event)
    assert query("SELECT status FROM wedding WHERE id=%s",eid)==[("ACTIVE",)]
    post(member,event+"/cash/open",dict(station=station,usd=0,khr=0),event+"/cash")
    amounts={"BRIDE":("cashUsd",12,1),"GROOM":("cashKhr",16000,2),"SHARED":("cashUsd",7,1)}
    for side,(currency,amount,attended) in amounts.items():
        person=query("SELECT id FROM guest WHERE event_id=%s AND side=%s",eid,side)[0][0]
        post(member,event+"/guests/check-in",dict(guest=person,actual=attended),event+"/guests")
        r=post(member,event+"/record",{"guest":person,"key":str(uuid4()),currency:amount},event+"/record")
        assert re.fullmatch(re.escape(event)+r"/gifts/\d+",urlsplit(r.url).path),(side,urlsplit(r.url).path)
    values={r["data-side"]:tuple(Decimal(r.select_one('[data-total="'+k+'"]').get_text()) for k in ("invited","attended","usd","khr")) for r in page(member,event).select("tr[data-side]")}
    assert values=={"BRIDE":(2,1,12,0),"GROOM":(3,2,0,16000),"SHARED":(1,1,7,0)},values
    def financial_summary(events):
        node=page(member,workspace,event=events).select_one("#workspace-analytics")
        return tuple(Decimal(node.select_one('[data-total="'+k+'"]').get_text().replace(",","")) for k in ("usd","khr","equivalent"))
    assert financial_summary([eid,aid])==(19,16000,23) and financial_summary([aid])==(0,0,0)
    post(member,event+"/cash/close",dict(usd=19,khr=16000),event+"/cash")
    print("PASS M06/M10 posted USD/KHR, historical conversion, filtered two-event summary and checked-in attendance by all three sides",flush=True)

    post(member,event+"/tasks/milestones",dict(name="Sweep midpoint",due="2031-02-08",owner=actor),event+"/tasks")
    post(member,event+"/planning/budgets",dict(category="Catering",currency="USD",amount="25",reason="Table setup"),event+"/planning")
    maker=page(member,"/dashboard",q="Sweep wedding")
    reviewer=page(owner,"/dashboard",q="Sweep wedding")
    assert "Sweep midpoint" in maker.get_text() and "Sweep midpoint" not in reviewer.get_text()
    assert maker.select_one("#dashboard-notifications li") and not maker.select_one("#eligible-review-count")
    assert reviewer.select_one("#eligible-review-count").get_text()=="1"
    assert maker.select_one(f'.wedding-card a[href="{event}/record"]') and reviewer.select_one(f'.wedding-card a[href="{event}/record"]') is None
    assert maker.select_one('.wedding-card a[href^="/reviews"]') is None
    pending_link=reviewer.select_one('.wedding-card a[href^="/reviews"]')["href"]
    assert parse_qs(urlsplit(pending_link).query)=={"event":[str(eid)],"mode":["ELIGIBLE"]}
    assert page(owner,pending_link).select("main section.panel li")
    print("PASS M07 role-scoped review quick action, eligible count, own milestones and station notifications",flush=True)

    recipient=query("SELECT id FROM app_user WHERE email='owner@example.test'")[0][0]
    proposal={"recipient":recipient,"password":password,"reason":"Newly appointed event owner"}
    post(member,event+"/team/ownership",{**proposal,"password":"fixture-invalid"},event+"/team",allowed=(400,))
    assert not query("SELECT id FROM event_owner_transfer WHERE event_id=%s",eid)
    post(member,event+"/team/ownership",proposal,event+"/team")
    transfer=query("SELECT id FROM event_owner_transfer WHERE event_id=%s AND status='PENDING'",eid)[0][0]
    endpoint=event+"/ownership/"+str(transfer)
    assert page(owner,event).select_one('#pending-ownership [value="ACCEPTED"]')
    post(member,endpoint,{"action":"ACCEPTED","password":password},event,allowed=(403,))
    post(owner,endpoint,{"action":"ACCEPTED","password":"fixture-invalid"},event,allowed=(400,))
    assert query("SELECT owner_id FROM wedding WHERE id=%s",eid)==[(actor,)]
    post(owner,endpoint,{"action":"DECLINED"},event)
    assert query("SELECT status FROM event_owner_transfer WHERE id=%s",transfer)==[("DECLINED",)]
    post(member,event+"/team/ownership",proposal,event+"/team")
    transfer=query("SELECT id FROM event_owner_transfer WHERE event_id=%s AND status='PENDING'",eid)[0][0]
    endpoint=event+"/ownership/"+str(transfer)
    count=query("SELECT count(*) FROM gift WHERE event_id=%s AND created_by=%s",eid,actor)
    post(owner,endpoint,{"action":"ACCEPTED","password":demo_password},event)
    assert query("SELECT owner_id FROM wedding WHERE id=%s",eid)==[(recipient,)]
    assert query("SELECT role FROM event_member WHERE event_id=%s AND user_id=%s",eid,actor)==[("MANAGER",)]
    assert query("SELECT count(*) FROM gift WHERE event_id=%s AND created_by=%s",eid,actor)==count==[(3,)]
    assert query("SELECT count(*) FROM audit_log WHERE event_id=%s AND actor_id=%s AND action='EVENT_OWNER_ACCEPTED'",eid,recipient)==[(1,)]
    post(owner,endpoint,{"action":"ACCEPTED","password":demo_password},event,allowed=(400,))
    assert not page(member,event+"/team").select_one('form[action$="/team/ownership"]')
    print("PASS M05/M12 two-party event ownership consent, fresh credentials, rejection of unauthorized approval, prior manager and historical actors",flush=True)
    from early_permissions import exercise_role_navigation
    exercise_role_navigation(base,db,page,post,sign,query,event,owner,member,demo_password,"/events/"+str(copyid))

    # Populate only the disposable database for deterministic page-boundary reads.
    # These accounts cannot sign in and their generated names and email orders differ.
    team_rows=query("""INSERT INTO app_user(email,display_name,password_hash,role,enabled,verified_at)
        SELECT 'page-sweep-'||lpad((53-i)::text,2,'0')||'@example.test',
               'Page Sweep '||lpad(i::text,2,'0'),'no-test-login','CLIENT',true,now()
        FROM generate_series(1,52) AS n(i) RETURNING id,display_name,email""")
    with db.cursor() as cursor:
        cursor.executemany("INSERT INTO event_member(event_id,user_id,role) VALUES(%s,%s,'VIEWER')",[(eid,r[0]) for r in team_rows])
    paging_events=query("""INSERT INTO wedding(owner_id,workspace_id,name,bride,groom,venue,event_date,fx)
        SELECT %s,%s,'Page ceremony '||lpad(i::text,2,'0'),'B','G','Hall','2031-04-07',4000
        FROM generate_series(1,26) AS n(i) RETURNING id""",actor,wid)
    db.commit()
    for sort,ordering in (("name",lambda r:r[1]),("email",lambda r:r[2]),("oldest",lambda r:r[0]),("newest",lambda r:-r[0])):
        expected_ids=[r[0] for r in sorted(team_rows,key=ordering)]
        observed=[]
        for n in (1,2,3):
            found=page(admin,"/admin",q="Page Sweep",role="CLIENT",status="ACTIVE",sort=sort,page=n)
            observed.extend(int(a["href"].split("/")[-1]) for a in found.select("tbody tr td > a[href]") if re.fullmatch(r"/admin/users/\d+",a["href"]))
        assert observed==expected_ids,(sort,len(observed))
    members=[]
    for n in (1,2):
        found=page(owner,event+"/team",q="Page Sweep",page=n)
        members.extend(t.find_previous("small").get_text(strip=True) for t in found.select("[data-staff-activity]"))
    assert members==[r[2] for r in sorted(team_rows,key=lambda r:r[1])],len(members)
    filters=dict(q="Page ceremony",type="WEDDING",status="DRAFT",workspace=wid,start="2031-04-07",end="2031-04-07",view="list")
    expected_ids=sorted([r[0] for r in paging_events],reverse=True)
    first=page(member,"/dashboard",**filters)
    next_href=next(a["href"] for a in first.select('nav a[href]') if "page=2" in a["href"])
    assert all(parse_qs(urlsplit(next_href).query).get(k)==[str(v)] for k,v in filters.items())
    second=page(member,next_href)
    ids=[int(a["href"].split("/")[-1]) for doc in (first,second) for a in doc.select(".wedding-card a[href]") if re.fullmatch(r"/events/\d+",a["href"])]
    assert ids==expected_ids,(len(ids),len(expected_ids))
    print("PASS M04/M07/M12 deterministic directory name/email/date sort across 52 records, two-page team, and 26-event retained dashboard filters",flush=True)

    assert all(code.startswith("SWEEP") for (code,) in query("SELECT receipt_code FROM gift_receipt WHERE event_id=%s",eid))
    previous=query("SELECT event_name FROM gift_receipt WHERE event_id=%s ORDER BY gift_id,version",eid)
    assert previous and all(n=="Sweep wedding" for (n,) in previous)
    post(owner,event+"/edit",dict(name="Sweep wedding revised",bride="Bride",groom="Groom",venue="New event hall",date="2031-02-07",fx=4000),event)
    assert query("SELECT name FROM wedding WHERE id=%s",eid)==[("Sweep wedding revised",)]
    assert query("SELECT event_name FROM gift_receipt WHERE event_id=%s ORDER BY gift_id,version",eid)==previous
    print("PASS M08 venue timezone conversion in setup/scheduling and immutable original receipt identity after event rename",flush=True)

    # Recreate a migrated, completed event whose financial review outlived the event lifecycle.
    # The earlier normal HTTP flow supplied the real gifts, sources, currencies and evidence.
    with db.cursor() as cursor:
        cursor.execute("UPDATE wedding SET status=CASE WHEN id=%s THEN 'COMPLETED' ELSE 'CANCELLED' END WHERE workspace_id=%s",(eid,wid))
    db.commit()
    post(member,workspace+"/archive",{},workspace,allowed=(400,))
    assert query("SELECT archived FROM workspace WHERE id=%s",wid)==[(False,)]
    assert query("SELECT count(*) FROM gift WHERE event_id=%s",eid)==[(3,)]
    print("PASS M06 unresolved post-close financial review blocks workspace archival without losing gifts",flush=True)
    # Restore the fixture's operable state so the independent reviewer can settle the budget normally.
    with db.cursor() as cursor:
        cursor.execute("UPDATE wedding SET status='ACTIVE' WHERE id=%s",(eid,))
    db.commit()
    budget=query("SELECT id FROM budget_allocation WHERE event_id=%s AND status='PENDING'",eid)[0][0]
    post(owner,event+"/planning/review",dict(type="budget",id=budget,approve="true"),event+"/planning")
    assert query("SELECT status FROM budget_allocation WHERE id=%s",budget)==[("APPROVED",)]
    with db.cursor() as cursor:
        cursor.execute("UPDATE wedding SET status='COMPLETED' WHERE id=%s",(eid,))
    db.commit()
    post(member,workspace+"/archive",{},workspace)
    assert query("SELECT archived FROM workspace WHERE id=%s",wid)==[(True,)]
    history=member.get(base+event+"/reports/csv",timeout=10)
    assert history.status_code==200 and "attachment" in history.headers.get("Content-Disposition","")
    assert "Side fixture BRIDE" in history.content.decode("utf-8-sig") and "Story recipient" in history.content.decode("utf-8-sig")
    assert owner.get(base+workspace).status_code==403
    print("PASS M06 independent settlement, retained authorized historical CSV and continuing workspace privacy after successful archive",flush=True)
