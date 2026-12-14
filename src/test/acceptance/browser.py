"""Headless Chromium checks on the disposable application's pages."""
import base64
import io
import json
import os
import shutil
import subprocess
import time

import requests
from pypdf import PdfReader
from websockets.sync.client import connect


def check_browser(work, base, session, event, receipt, item_path, admin, invitation_card, *, certificate_pin=None):
    chrome = (os.environ.get("CHROME_BIN") or shutil.which("google-chrome")
              or r"C:\Program Files\Google\Chrome\Application\chrome.exe")
    profile = work / "chrome-profile"
    trust = [f"--ignore-certificate-errors-spki-list={certificate_pin}"] if certificate_pin else []
    proc = subprocess.Popen([chrome, *trust, "--headless", "--disable-gpu", "--no-first-run",
                             "--disable-background-networking", "--remote-debugging-port=0",
                             f"--user-data-dir={profile}", "about:blank"],
                            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    try:
        portfile = profile / "DevToolsActivePort"
        for _ in range(100):
            if portfile.exists():
                break
            time.sleep(.1)
        port = portfile.read_text().splitlines()[0]
        endpoint = requests.get(f"http://127.0.0.1:{port}/json/list", timeout=5).json()[0]["webSocketDebuggerUrl"]
        with connect(endpoint, max_size=8_000_000) as ws:
            seq = 0

            def call(method, **params):
                nonlocal seq
                seq += 1
                ws.send(json.dumps(dict(id=seq, method=method, params=params)))
                while True:
                    result = json.loads(ws.recv(timeout=30))
                    if result.get("id") == seq:
                        assert "error" not in result, result
                        return result["result"]

            def js(expr):
                result = call("Runtime.evaluate", expression=expr, returnByValue=True)
                assert "exceptionDetails" not in result, result
                return result["result"].get("value")

            def wait(expr):
                for _ in range(150):
                    if js(expr):
                        return
                    time.sleep(.1)
                raise AssertionError(expr)

            def visit(path):
                call("Page.navigate", url=base + path)
                wait("location.pathname === " + json.dumps(path) +
                     " && document.readyState==='complete' && !!document.querySelector('main')")

            def pdf_text():
                pdf = base64.b64decode(call("Page.printToPDF", displayHeaderFooter=False)["data"])
                return "\n".join(page.extract_text() for page in PdfReader(io.BytesIO(pdf)).pages)

            call("Network.enable")
            from bs4 import BeautifulSoup
            download_dir=work/"guest-card-download"
            download_dir.mkdir(exist_ok=True)
            call("Browser.setDownloadBehavior",behavior="allow",downloadPath=str(download_dir))
            visit(invitation_card)
            call("Emulation.setDeviceMetricsOverride",width=375,height=900,deviceScaleFactor=1,mobile=False)
            assert js("document.documentElement.scrollWidth <= innerWidth + 1")
            js("document.querySelector('#download-card').click()")
            card=download_dir/"invitation.html"
            for _ in range(60):
                if card.exists():
                    break
                time.sleep(.1)
            assert card.exists(),"Invitation card was not downloaded"
            card_text=card.read_text(encoding="utf-8")
            document=BeautifulSoup(card_text,"html.parser")
            assert document.h1.get_text()=="Family dinner" and "Host household" in document.body.get_text()
            assert "Recording walk-in" in document.select_one(".salutation").get_text()
            assert "17:45" in document.body.get_text() and "Join us <for dinner>" in document.body.get_text()
            assert not document.select("script,form,img[src],a[href]") and invitation_card not in card_text
            print("PASS mobile invitation downloaded a self-contained printable card with escaped text and no private link",flush=True)
            call("Network.setCookie", name="JSESSIONID", value=session.cookies["JSESSIONID"], url=base)
            visit(event+"/invitations")
            js("document.querySelector('form[action$=\"/share\"] button').click()")
            wait("document.readyState==='complete' && !!document.querySelector('#copy-invitation')")
            call("Browser.grantPermissions",origin=base,permissions=["clipboardReadWrite","clipboardSanitizedWrite"])
            js("document.querySelector('#copy-invitation').click()")
            wait("document.querySelector('#copy-status').textContent.length>0 || !!document.querySelector('input[readonly][aria-label]')")
            if js("document.querySelector('#copy-status').textContent.length>0"):
                result=call("Runtime.evaluate",expression="navigator.clipboard.readText().then(url=>url===document.querySelector('#issued-invitation').href)",awaitPromise=True,returnByValue=True)
                assert result["result"]["value"] is True
            else:
                assert js("document.activeElement.value === document.querySelector('#issued-invitation').href")
            for width in (375, 768, 1440):
                call("Emulation.setDeviceMetricsOverride", width=width, height=900, deviceScaleFactor=1, mobile=False)
                for path in ("/dashboard", event, event + "/guests", event + "/seating", event + "/team", event + "/record",
                             event + "/cash", event + "/approvals", event + "/reports", receipt):
                    visit(path)
                    if js("document.documentElement.scrollWidth > innerWidth + 1"):
                        overflow=js("""Array.from(document.querySelectorAll('main *'))
                            .filter(el => !el.closest('.table-responsive') && el.getBoundingClientRect().right > innerWidth+1)
                            .slice(0,12).map(el => [el.tagName,el.className,el.name || '',Math.ceil(el.getBoundingClientRect().right)])""")
                        raise AssertionError((width,path,"page overflow",overflow))
                    assert js("getComputedStyle(document.querySelector('main h1, main h2')).fontSize !== '0px'")
                    bad = js("""Array.from(document.querySelectorAll('main input,main select,main button'))
                        .filter(el => el.getClientRects().length && !el.closest('.table-responsive,details'))
                        .filter(el => {const r=el.getBoundingClientRect();return r.left< -1 || r.right>innerWidth+1 || r.width<1})
                        .map(el=>el.name || el.textContent.trim())""")
                    assert not bad, (width, path, bad)
                if width == 375:
                    visit(event + "/seating")
                    js("document.querySelector('form select[name=tableId]').focus()")
                    call("Input.dispatchKeyEvent",type="keyDown",key="Tab",code="Tab",windowsVirtualKeyCode=9)
                    call("Input.dispatchKeyEvent",type="keyUp",key="Tab",code="Tab",windowsVirtualKeyCode=9)
                    assert js("document.activeElement.name === 'seats'")
                visit(event + "/record")
                js("""for(const [field,value] of Object.entries({cashUsd:3.75,digitalUsd:7.25,cashKhr:1000,digitalKhr:6000})) {
                    const input=document.querySelector('[name="'+field+'"]'); input.value=value;
                    input.dispatchEvent(new Event('input',{bubbles:true})); }""")
                assert js("document.querySelector('#preview-totalUsd').textContent") == "11.00"
                assert js("document.querySelector('#preview-totalKhr').textContent") == "7000"
                assert js("document.querySelector('#preview-digitalUsd').textContent") == "7.25"
                if width == 375:
                    js("document.querySelector('#add-payment-line').click()")
                    js("const extra=document.querySelector('[data-payment-line] input[name=lineAmount]');extra.value='2.75';extra.dispatchEvent(new Event('input',{bubbles:true}))")
                    assert js("document.querySelector('#preview-digitalUsd').textContent") == "10.00"
                    assert js("document.querySelector('#preview-totalUsd').textContent") == "13.75"
                    assert js("document.documentElement.scrollWidth <= innerWidth + 1")
                    js("document.querySelector('[data-remove-line]').click()")
                    assert js("document.querySelector('#preview-digitalUsd').textContent") == "7.25"
                    capture="document.querySelector('form[data-capture-form]')"
                    request_key=js(capture+".elements.key.value")
                    call("Network.emulateNetworkConditions",offline=True,latency=0,downloadThroughput=0,uploadThroughput=0)
                    try:
                        js(capture+".dispatchEvent(new SubmitEvent('submit',{bubbles:true,cancelable:true,submitter:"+capture+".querySelector('button[type=submit]')}))")
                        wait(capture+".querySelector('[data-capture-status]').textContent==="+capture+".dataset.retry")
                        assert js(capture+".elements.key.value")==request_key
                    finally:
                        call("Network.emulateNetworkConditions",offline=False,latency=0,downloadThroughput=-1,uploadThroughput=-1)
                    visit(event + "/guests")
                    js("document.querySelector('input[name=name]').focus()")
                    call("Input.insertText", text="សុខ ដារ៉ា")
                    assert js("document.querySelector('input[name=name]').value") == "សុខ ដារ៉ា"
                    js("document.querySelector('input[name=name]').form.requestSubmit()")
                    wait("document.querySelector('main table')?.innerText.includes('សុខ ដារ៉ា')")
                    js("document.querySelector('#guest-directory [name=q]').focus()")
                    call("Input.insertText", text="សុខ ដារ៉ា")
                    js("document.querySelector('#guest-directory [name=q]').form.requestSubmit()")
                    wait("location.search.includes('q=') && document.querySelector('.guest-name')?.textContent === 'សុខ ដារ៉ា'")
                    assert js("document.querySelectorAll('.guest-name').length") == 1
                    js("document.querySelector('#guest-directory a[href*=\"edit=\"]').click()")
                    wait("location.hash === '#guest-editor' && document.querySelector('#guest-editor [name=name]')?.value === 'សុខ ដារ៉ា'")
            visit(receipt)
            assert js("document.body.innerText.includes('internal variance investigation')")
            # Exercise the product button, then render the same page using Chromium's print engine.
            js("window.uatPrintCalls=0; window.print=()=>window.uatPrintCalls++")
            for attempt in (1, 2):
                js("document.querySelector('[data-print]').click()")
                assert js("window.uatPrintCalls") == attempt
                text = pdf_text()
                # Chromium can split words and labels into multiple text runs when printing a responsive card.
                normalized="".join(text.casefold().split())
                assert "=guest" in normalized and "confirmednetusd" in normalized, repr(text[:700])
                for private_text in ("internal variance investigation","Immutable ledger","Correction and refund history"):
                    assert "".join(private_text.casefold().split()) not in normalized
            for path in (item_path, event + "/reports"):
                visit(path)
                assert "Rice cooker" in pdf_text()
            call("Network.setCookie", name="JSESSIONID", value=admin.cookies["JSESSIONID"], url=base)
            for width in (375, 768, 1440):
                call("Emulation.setDeviceMetricsOverride", width=width, height=900, deviceScaleFactor=1, mobile=False)
                visit("/admin")
                wait("document.querySelectorAll('.registration-chart li').length === 7")
                assert js("document.documentElement.scrollWidth <= innerWidth + 1"), width
                bars = js("""Array.from(document.querySelectorAll('.registration-chart li'), li =>
                    [Number(li.querySelector('strong').textContent), Number(li.querySelector('rect').getAttribute('height'))])""")
                peak = max(1, max(count for count, _ in bars))
                assert all(abs(height - 100 * count / peak) < .01 for count, height in bars), bars
            print("PASS redesign pilot | admin chart and widths; mobile Khmer guest search and edit", flush=True)
            call("Browser.close")
    finally:
        try:
            proc.wait(timeout=5)
        except subprocess.TimeoutExpired:
            proc.terminate()
            proc.wait(timeout=5)
