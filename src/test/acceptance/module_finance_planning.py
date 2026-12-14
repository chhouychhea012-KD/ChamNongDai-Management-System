"""Exercise the native event planning, accounting, cash and review screens in an isolated ceremony."""
from datetime import date,timedelta
from io import BytesIO
from uuid import uuid4
from zipfile import ZipFile
from bs4 import BeautifulSoup


def exercise_module_finance_planning(base,owner,finance,cashier,form,scalar):
    demo=scalar("SELECT min(id) FROM wedding WHERE name='ChamNongDai Demo Wedding'")
    path=f"/events/{demo}"
    marker=uuid4().hex[:10]
    cashier_id=scalar("SELECT id FROM app_user WHERE email='cashier@example.test'")
    today=date.today(); day=today.isoformat()
    title="Ceremony setup "+marker
    form(owner,path+"/tasks/milestones",dict(name=title,due=day,owner=cashier_id))
    milestone=scalar("SELECT id FROM task_milestone WHERE event_id=%s AND name=%s",demo,title)
    form(owner,path+f"/tasks/milestones/{milestone}/schedule",dict(start=day))
    task_name="Count stands "+marker
    form(owner,path+"/tasks",dict(title=task_name,details="Check installation",assignee=cashier_id,due=day,
                                  priority="HIGH",milestone=milestone,start=day))
    task=scalar("SELECT id FROM plan_task WHERE event_id=%s AND title=%s",demo,task_name)
    form(cashier,path+"/tasks/status",dict(task=task,status="IN_PROGRESS"))
    form(cashier,path+"/tasks/comment",dict(task=task,body="<b>Counted</b>"))
    for period,days in (("DAY",1),("WEEK",7),("MONTH",None)):
        response=cashier.get(base+path+"/tasks",params=dict(period=period,date=day,state="IN_PROGRESS"),timeout=10)
        assert response.status_code==200,(period,response.status_code)
        page=BeautifulSoup(response.content,"html.parser")
        rendered=page.select("#task-calendar > li")
        assert len(rendered)==days if days else 28<=len(rendered)<=31
        assert page.select_one(f'#task-calendar a[href="#task-{task}"]') and "&lt;b&gt;Counted&lt;/b&gt;" in response.text
    form(cashier,path+"/tasks/status",dict(task=task,status="DONE"))
    form(cashier,path+f"/tasks/milestones/{milestone}/complete",dict(complete="true"))
    form(owner,path+"/planning/vendors",dict(name="Equipment "+marker,category="Other",contact="012345678",address="Hall",notes="Setup"))
    vendor=scalar("SELECT id FROM plan_vendor WHERE event_id=%s AND name=%s",demo,"Equipment "+marker)
    form(owner,path+"/planning/quotes",dict(vendor=vendor,scope="Install lamps",currency="USD",amount="15",
                                           validUntil=(today+timedelta(days=4)).isoformat(),terms="Deliver at noon"))
    quote=scalar("SELECT id FROM vendor_quote WHERE event_id=%s AND vendor_id=%s",demo,vendor)
    form(owner,path+"/planning/quotes/select",dict(quote=quote,reason="Includes installation",contract="Signed "+marker))
    form(owner,path+f"/planning/quotes/{quote}/contract",dict(signed=day,deposit="3"))
    form(owner,path+f"/planning/quotes/{quote}/expense",dict(due=day))
    form(owner,path+f"/planning/quotes/{quote}/expense",dict(due=day))
    assert scalar("SELECT count(*) FROM plan_expense WHERE source_quote=%s",quote)==1
    expense=scalar("SELECT id FROM plan_expense WHERE source_quote=%s",quote)
    form(owner,path+"/planning/expenses/state",dict(expense=expense,next="PENDING"))
    response=finance.get(base+"/reviews",params=dict(mode="ELIGIBLE",event=demo,type="EXPENSE",start=day,end=day),timeout=10)
    assert response.status_code==200 and f'/reviews/{demo}/EXPENSE/{expense}' in response.text
    detail=finance.get(base+f"/reviews/{demo}/EXPENSE/{expense}",timeout=10)
    assert detail.status_code==200 and "Equipment "+marker in detail.text
    assert cashier.get(base+f"/reviews/{demo}/EXPENSE/{expense}",timeout=10).status_code==403
    original_expense=expense
    detail_path=f"/reviews/{demo}/EXPENSE/{expense}"
    assert f"{detail_path}/changes" in detail.text
    form(finance,detail_path+"/changes",dict(reason="Provide corrected installation notes"))
    maker_view=owner.get(base+detail_path,timeout=10)
    assert maker_view.status_code==200 and "Provide corrected installation notes" in maker_view.text and "/revise-planning" in maker_view.text
    form(owner,detail_path+"/revise-planning",dict(amount="15",explanation="Confirmed setup at noon"))
    expense=scalar("SELECT s.revised_id FROM review_change_submission s JOIN review_change_request c ON c.id=s.change_id WHERE c.event_id=%s AND c.kind='EXPENSE' AND c.original_id=%s",demo,original_expense)
    assert expense!=original_expense and scalar("SELECT count(*) FROM plan_expense WHERE source_quote=%s AND status='PENDING'",quote)==1
    fresh=finance.get(base+f"/reviews/{demo}/EXPENSE/{expense}",timeout=10)
    assert fresh.status_code==200 and "Confirmed setup at noon" in fresh.text
    form(finance,path+"/planning/review",dict(type="expense",id=expense,approve="true",note="Contract checked"))
    expense_page=owner.get(base+path+"/planning/expenses",params=dict(status="APPROVED",category="Other",vendor=vendor,start=day,end=day),timeout=10)
    assert expense_page.status_code==200 and "Equipment "+marker in expense_page.text
    for endpoint in ("/cash/history","/bank","/bank/qr","/reports/catalog?report=EXCEPTIONS","/reports/catalog?report=CONTRACTS"):
        response=owner.get(base+path+endpoint,timeout=10);assert response.status_code==200,(endpoint,response.status_code)
    output=finance.get(base+path+"/cash/history/workbook",params=dict(status="CLOSED",cashier=cashier_id),timeout=10)
    assert output.status_code==200 and "xl/worksheets/sheet2.xml" in ZipFile(BytesIO(output.content)).namelist()
    print("PASS native task calendar, personal Kanban, escaped comments, milestones, contract expense idempotency, typed review privacy, filtered expenses and cash history workbook",flush=True)
