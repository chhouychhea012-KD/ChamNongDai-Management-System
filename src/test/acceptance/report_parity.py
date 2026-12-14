"""AT-042: compare actual HTTP artifacts to known original-currency ledger postings."""
import csv
from decimal import Decimal
import io
import re
import shutil
import subprocess
import sys
from PIL import Image
from urllib.parse import urlsplit

import requests
from bs4 import BeautifulSoup
from openpyxl import load_workbook
from pypdf import PdfReader


def money(value):
    return Decimal(str(value).replace(",","").strip())


def render_preview(file):
    image=file.with_suffix(".png")
    poppler=shutil.which("pdftoppm")
    if poppler:
        subprocess.run([poppler,"-f","1","-l","1","-singlefile","-r","115","-png",str(file),str(file.with_suffix(""))],check=True)
    else:
        # Run the rasterizer outside the acceptance script directory so its standard-library
        # platform import is independent of the project's platform.py test entry point.
        render="""import pdfplumber,sys
with pdfplumber.open(sys.argv[1]) as document:
    document.pages[0].to_image(resolution=115).save(sys.argv[2],format="PNG")
"""
        subprocess.run([sys.executable,"-c",render,str(file.resolve()),str(image.resolve())],cwd=file.parent,check=True)
    with Image.open(image) as rendered:
        assert rendered.format=="PNG" and min(rendered.size)>800
        dark,light=rendered.convert("L").getextrema()
        assert dark<100 and light>245,("blank PDF rendering",file.name)


def exercise_report_parity(base,password,target):
    def login(name):
        s=requests.Session()
        token=BeautifulSoup(s.get(base+"/login",timeout=10).content,"html.parser").select_one('[name="_csrf"]')["value"]
        r=s.post(base+"/login",data={"username":name+"@example.test","password":password,"_csrf":token},timeout=12)
        assert urlsplit(r.url).path=="/dashboard"
        return s
    owner=login("parity-owner")
    reception=login("parity-reception")
    def get(path,params=None,session=owner):
        response=session.get(base+path,params=params,timeout=55)
        assert response.status_code==200,(path,response.status_code)
        return response
    def soup(path,params=None,session=owner):
        return BeautifulSoup(get(path,params,session).content,"html.parser")
    def metrics(doc):
        return {article.small.get_text(strip=True):money(article.strong.get_text(strip=True))
                for article in doc.select("main article.metric") if article.small and article.strong}
    def dashboard_totals(params):
        doc=soup("/dashboard",params)
        values=metrics(doc)
        return doc,tuple(values[key] for key in ("Original USD","Original KHR","Confirmed USD estimate at recorded exchange rates"))
    _,overall=dashboard_totals({})
    assert overall==(money("114.75"),25000,money("120.75")),overall
    dashboard,selected=dashboard_totals({"q":"AT-042 selected ceremony","status":"ACTIVE"})
    assert selected==(money("23.75"),20000,money("28.75")),selected
    event=next(a["href"] for a in dashboard.select("main a[href]") if re.fullmatch(r"/events/\d+",a["href"]))
    names={"សុភា Alpha":(money("3.25"),5000),"រតនា Beta":(money("7.50"),7000),"សុខា Delta":(13,8000)}
    def check(scope,params,expected):
        usd=sum(a for a,b in expected.values())
        khr=sum(b for a,b in expected.values())
        equiv=usd+money(khr)/4000
        book=soup(event+"/gifts",params)
        entries={}
        for row in book.select("main table tbody tr"):
            cells=[td.get_text(strip=True) for td in row.select("td")]
            if len(cells)>4:
                entries[cells[1]]=(money(cells[3]),money(cells[4]))
        assert entries==expected,("gift book",scope,entries)
        text=book.get_text(" ",strip=True)
        summary=re.search(r"Confirmed USD ([\d.,]+) and KHR ([\d.,]+) · USD equivalent ([\d.,]+)",text)
        assert summary and tuple(map(money,summary.groups()))==(usd,khr,equiv),("gift-book totals",scope)
        c=get(event+"/reports/csv",params)
        assert "attachment" in c.headers["Content-Disposition"]
        rows=csv.DictReader(io.StringIO(c.content.decode("utf-8-sig")))
        csv_values={r["Guest"]:(money(r["USD"]),money(r["KHR"])) for r in rows}
        assert csv_values==expected,("CSV",scope,csv_values)
        workbook=load_workbook(io.BytesIO(get(event+"/reports/xlsx",params).content),data_only=True)
        sheet=workbook["Gift book"]
        assert sheet.freeze_panes=="A2" and sheet.auto_filter.ref and sheet["D2"].data_type=="n"
        metadata=dict(list(workbook["Metadata"].values)[1:])
        assert metadata["Time zone"]=="Asia/Phnom_Penh" and metadata["Event ID"]==int(event.rsplit("/",1)[1])
        rows=list(workbook["Gift book"].values)[1:]
        assert {r[1]:(money(r[3]),money(r[4])) for r in rows}==expected,("XLSX details",scope)
        s=dict(list(workbook["Summary"].values)[1:])
        assert (money(s["Net USD"]),money(s["Net KHR"]),money(s["USD equivalent"]),money(s["KHR equivalent"]))==(usd,khr,equiv,equiv*4000)
        pdf=get(event+"/reports/pdf",params)
        assert pdf.content.startswith(b"%PDF"),scope
        file=target/("at042-"+scope+".pdf")
        file.write_bytes(pdf.content)
        reader=PdfReader(io.BytesIO(pdf.content))
        assert len(reader.pages)==1
        content=reader.pages[0].extract_text(extraction_mode="layout")
        summary=re.search(r"Confirmed\s+USD\s+([\d.,]+)\s*[·]\s*KHR\s+([\d.,]+)\s*[·]\s*USD\s+equivalent\s+([\d.,]+)",content)
        assert summary and tuple(map(money,summary.groups()))==(usd,khr,equiv),("PDF totals",scope)
        for guest,(u,k) in names.items():
            tag=guest.split()[-1]
            if guest in expected:
                row=re.search(r"\b"+tag+r"\s+(?:BRIDE|GROOM)\s+([\d.,]+)\s+([\d.,]+)",content)
                assert row and tuple(map(money,row.groups()))==expected[guest],("PDF detail",scope,tag)
            else:
                assert tag not in content,("out-of-filter PDF row",scope)
        assert "Outside record" not in content and re.search(r"[\u1780-\u17ff]",content),scope
        render_preview(file)
        print(f"PASS {scope} | {len(expected)} gifts, original USD {usd}, KHR {khr}, normalized USD {equiv} across gift book, parsed CSV/XLSX and native PDF",flush=True)
    check("event",{},names)
    check("bride",{"side":"BRIDE","method":"CASH","sort":"NAME"},{name:value for name,value in names.items() if "Delta" not in name})
    for dimension in ("HOUR", "DAY", "METHOD", "SIDE", "GROUP", "STATION", "CASHIER"):
        page = soup(event+"/analytics", {"dimension":dimension, "side":"BRIDE", "currency":"KHR"})
        values = metrics(page)
        assert (values["Gifts with ledger postings"], values["Net USD"], values["Net KHR"],
                values["Estimated USD"], values["Pending payments"]) == (2, 0, 12000, 3, 0), dimension
        totals = [money(row.select("td")[3].get_text(strip=True))
                  for row in page.select("main table")[0].select("tbody tr")]
        assert sum(totals) == 12000, (dimension, totals)
        for link in page.select("main table")[0].select("tbody a[href]"):
            detail = soup(link["href"])
            amount = re.search(r"Confirmed USD ([\d.,]+) and KHR ([\d.,]+)",detail.get_text(" ",strip=True))
            assert amount and money(amount[2]) == money(link.find_parent("tr").select("td")[3].text), dimension
    future = soup(event+"/analytics", {"since":"2099-01-01T00:00"})
    assert metrics(future)["Net KHR"] == 0 and "No postings match" in future.get_text()
    empty=soup("/dashboard",{"q":"Unpopulated analytics ceremony"})
    empty_event=next(a["href"] for a in empty.select("main a[href]") if re.fullmatch(r"/events/\d+",a["href"]))
    empty_analytics=soup(empty_event+"/analytics")
    assert metrics(empty_analytics)["Gifts with ledger postings"]==0
    assert empty_analytics.select("main table")[-1].select_one("tbody tr").select("td")[-1].text=="N/A"
    print("PASS seven scoped chart breakdowns, filtered receipt drill-downs, original and converted amounts, and empty time range",flush=True)
    hidden=metrics(soup("/dashboard",{"q":"AT-042 selected ceremony"},reception))
    assert "Original USD" not in hidden and "Original KHR" not in hidden
    for suffix in ("/analytics","/gifts","/reports/csv","/reports/xlsx","/reports/pdf"):
        assert reception.get(base+event+suffix,params={"side":"BRIDE"},timeout=10).status_code==403,suffix
    print("PASS AT-042 | dashboard event filter excludes a second funded event; scoped rows, original balances, recorded-rate estimates and denied reception exports verified",flush=True)
