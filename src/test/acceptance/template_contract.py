"""Check every Thymeleaf template against the MVC route and named-fragment contracts."""
import argparse
from collections import Counter, defaultdict
from functools import lru_cache
from pathlib import Path
import re

from bs4 import BeautifulSoup

ROOT = Path(__file__).resolve().parents[3]
TEMPLATES = ROOT / "src/main/resources/templates"
STATIC = ROOT / "src/main/resources/static"
URL_ATTRS = ("th:href", "href", "th:action", "action", "th:formaction", "formaction", "th:src", "src")
FRAGMENT = re.compile(r"~\{([\w/-]+)\s*::\s*([\w-]+)")
ROUTE_ROW = re.compile(r"^\| (GET|POST) \| `([^`]+)`", re.M)


def route_pattern(path):
    pieces = re.split(r"(\{[^{}]+\})", path)
    return re.compile("".join(r"[^/]+" if part.startswith("{") else re.escape(part) for part in pieces))


@lru_cache(maxsize=None)
def static_asset_exists(destination):
    """Resolve both literal and parameterised static asset references.

    Thymeleaf commonly builds a URL such as ``/images/flags/{code}.svg``.
    The old check treated the placeholder as a literal filename, so valid
    bundled assets were reported as missing.  Match placeholders against the
    actual files under ``static`` instead.
    """
    relative = destination.lstrip("/")
    literal = STATIC / relative
    if literal.is_file():
        return True
    if "{" not in relative:
        return False
    pieces = re.split(r"(\{[^{}]+\})", relative)
    pattern = re.compile("^" + "".join(r"[^/]+" if part.startswith("{") else re.escape(part)
                                          for part in pieces) + "$")
    return any(pattern.fullmatch(path.relative_to(STATIC).as_posix())
               for path in STATIC.rglob("*") if path.is_file())


def link_expressions(value):
    """Read each @{...}, including variables inside a path or its query parameters."""
    pos = 0
    while (start := value.find("@{", pos)) >= 0:
        depth = 1
        end = start + 2
        while end < len(value) and depth:
            depth += (value[end] == "{") - (value[end] == "}")
            end += 1
        if depth:
            raise ValueError("Unbalanced Thymeleaf link expression: "+value)
        yield value[start+2:end-1]
        pos = end


def view_index(write=False):
    docs = ROOT / "docs"
    routes = defaultdict(list)
    for method,path in ROUTE_ROW.findall((docs/"ROUTES.md").read_text(encoding="utf8")):
        routes[method].append(route_pattern(path))
    trees = {p.relative_to(TEMPLATES).with_suffix("").as_posix():
             BeautifulSoup(p.read_text(encoding="utf8"),"html.parser") for p in sorted(TEMPLATES.rglob("*.html"))}
    java = {p: p.read_text(encoding="utf8") for p in (ROOT/"src/main/java").rglob("*.java")}
    fragments = {name:{tag["th:fragment"].split("(")[0] for tag in tree.find_all(attrs={"th:fragment":True})}
                 for name,tree in trees.items()}
    included = defaultdict(set)
    stats = defaultdict(Counter)
    errors = []
    ids = {element.get("id") for tree in trees.values() for element in tree.find_all(id=True)}

    for name,tree in trees.items():
        for el in tree.find_all(True):
            for attr in ("th:replace","th:insert"):
                if attr not in el.attrs: continue
                expression = el[attr]
                match = FRAGMENT.search(expression)
                if match:
                    target,fragment = match.groups()
                    if fragment not in fragments.get(target,set()): errors.append(f"{name}: missing fragment {target}::{fragment}")
                    included[target].add(name)
                elif not (name in ("fragments/layout", "fragments/auth-layout") and expression=="${content}"):
                    errors.append(f"{name}: unresolved fragment {expression}")
                stats[name]["includes"] += 1
            if el.name=="form":
                stats[name]["forms"] += 1
                if el.get("method","get").lower()=="post" and not el.get("th:action"):
                    errors.append(f"{name}: POST form has no Spring action for CSRF")
                if not (el.get("th:action") or el.get("action")): stats[name]["context"] += 1
            if el.name=="a" and not (el.get("href") or el.get("th:href")):
                errors.append(f"{name}: anchor has no destination")
            for attr in URL_ATTRS:
                if attr not in el.attrs: continue
                value=el[attr]
                method="GET"
                if attr.endswith("action"):
                    form=el if el.name=="form" else el.find_parent("form")
                    if form is None: errors.append(f"{name}: form action outside a form"); continue
                    method=(el.get("formmethod") or form.get("method","get")).upper()
                expressions=list(link_expressions(value)) or [value]
                for url in expressions:
                    if url.startswith("/"):
                        path = url.split("(",1)[0].split("?",1)[0].split("#",1)[0]
                        paths = [path]
                        if path=="/{path}" and el.get("th:each"):
                            paths = ["/"+slug for slug in re.findall(r"'([a-z/-]+)'",el["th:each"])]
                            if not paths: errors.append(f"{name}: no concrete footer destinations")
                        for destination in paths:
                            if not any(r.fullmatch(destination) for r in routes[method]) and not (
                                    method=="GET" and static_asset_exists(destination)):
                                errors.append(f"{name}: no {method} handler or asset for {destination}")
                            stats[name]["routes"] += 1
                    elif url.startswith("#"):
                        if url[1:] not in ids: errors.append(f"{name}: missing page anchor {url}")
                        stats[name]["anchors"] += 1
                    elif url.startswith(("https://","mailto:","tel:")):
                        stats[name]["external"] += 1
                    elif "${" in url:
                        stats[name]["context"] += 1
                    else:
                        errors.append(f"{name}: unsupported destination {url}")

    rows = []
    for name in trees:
        controllers=sorted(p.stem for p,source in java.items() if '"'+name+'"' in source)
        if included[name]:
            owner="Included by " + ", ".join(f"`{p}`" for p in sorted(included[name])[:4])
            if len(included[name])>4: owner+=f" and {len(included[name])-4} more views"
            kind="Fragment"
        else:
            kind="Page"
            owner=", ".join(f"`{p}`" for p in controllers)
            if name in ("error/404","error/500"): owner="Spring Boot HTTP error resolution"
            if not owner: errors.append(f"{name}: neither rendered by a handler nor included by a view")
        file=f"../src/main/resources/templates/{name}.html"
        counts=stats[name]
        rows.append(f"| [{name}]({file}) | {kind} | {owner} | {counts['forms']} | {counts['routes']} | {counts['context']} |")
    if errors: raise AssertionError("\n".join(errors))
    totals=Counter()
    for count in stats.values(): totals.update(count)
    pages=sum(not included[k] for k in trees)
    summary=(f"{len(trees)} template files, {pages} page templates, {len(trees)-pages} shared fragments, "
             f"{totals['includes']} fragment inclusions, {totals['forms']} forms, "
             f"{totals['routes']} method-and-path or asset references, {totals['context']} context-dependent references")
    print("Template contract: "+summary,flush=True)
    if write:
        (docs/"TEMPLATE-COVERAGE.md").write_text("\n".join([
            "# Website template and handler inventory","",summary+".","",
            "Every file below has a handler or an including template. A role or workflow state can gate access to its controls. The route checks match GET and POST separately; asset references resolve to bundled files. Context-dependent references include current-page filters, chart drill-downs, invitation QR images, and form targets supplied by the controller. The restricted-role HTTP and browser suites exercise the rendered destinations and mutations. The owner column records the controller or parent view that renders each file.","",
            "| Template | Kind | Rendered through | Forms | Method/path or asset references | Context-dependent |",
            "|---|---|---|---:|---:|---:|",*rows,""]),encoding="utf8")


if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("--write",action="store_true")
    view_index(parser.parse_args().write)
