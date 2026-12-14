"""Validate actual navigation URLs, CSRF forms and static assets from restricted-role responses."""
from collections import Counter, defaultdict
from contextlib import contextmanager
from pathlib import Path
from urllib.parse import unquote, urljoin, urlsplit
from unittest.mock import patch

from bs4 import BeautifulSoup
import requests
from template_contract import ROUTE_ROW, ROOT, STATIC, route_pattern


@contextmanager
def rendered_contract(base):
    patterns=defaultdict(list)
    for method,path in ROUTE_ROW.findall((ROOT/"docs/ROUTES.md").read_text(encoding="utf8")):
        patterns[method].append(route_pattern(path))
    origin=urlsplit(base).netloc
    totals=Counter()
    visited=set()
    verified=set()
    send=requests.Session.send

    def checked(session,request,**options):
        response=send(session,request,**options)
        source=urlsplit(response.url)
        if (source.netloc!=origin or response.status_code!=200 or
            "text/html" not in response.headers.get("Content-Type","")):
            return response
        # An action may return a redirect followed by the same response object.
        if getattr(response,"_checked_template_links",False):
            return response
        response._checked_template_links=True
        page=BeautifulSoup(response.content,"html.parser")
        if not page.find("html"): return response
        visited.add(source.path)
        totals["pages"]+=1
        anchors={tag["id"] for tag in page.find_all(id=True)}
        for tag in page.select("a[href], form, [formaction], img[src], script[src], link[href]"):
            attr=("formaction" if tag.has_attr("formaction") else
                  "action" if tag.name=="form" else "src" if tag.name in ("img","script") else "href")
            target=tag.get(attr,"")
            if attr=="formaction" and tag.find_parent("form") is None: raise AssertionError("Detached form action")
            form=tag if tag.name=="form" else tag.find_parent("form")
            method=(tag.get("formmethod") or (form.get("method","GET") if form and attr in ("action","formaction") else "GET")).upper()
            if method=="POST":
                assert form.select_one('input[type="hidden"][name="_csrf"][value]') is not None,("Unprotected form",source.path)
                totals["post_forms"]+=1
            if tag.name=="img" and target.startswith("data:image/"): continue
            absolute=urlsplit(urljoin(response.url,target))
            if absolute.scheme not in ("http","https","mailto","tel"): raise AssertionError(("Unsupported link scheme",source.path))
            if absolute.netloc!=origin:
                assert method=="GET",("External form action",source.path)
                continue
            if target.startswith("#") and len(target)>1:
                assert unquote(absolute.fragment) in anchors,("Missing page anchor",source.path,absolute.fragment)
            destination=unquote(absolute.path)
            key=(method,destination)
            if key not in verified:
                resolved=any(r.fullmatch(destination) for r in patterns[method])
                if not resolved and method=="GET":
                    filename=(STATIC/destination.lstrip("/")).resolve()
                    resolved=filename.is_relative_to(STATIC) and filename.is_file()
                assert resolved,("Missing local handler or asset",method,destination,"from",source.path)
                verified.add(key)
        return response

    with patch.object(requests.Session,"send",checked):
        yield
    print(f"PASS rendered UI contract | {totals['pages']} HTML responses, {len(visited)} distinct source paths, "
          f"{len(verified)} local destinations, {totals['post_forms']} POST controls with CSRF",flush=True)
