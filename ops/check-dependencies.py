"""Check the Maven runtime inventory and bundled Bootstrap stylesheet against OSV."""
from datetime import datetime,timezone
import json
from pathlib import Path
import re
import sys
from urllib.error import URLError
from urllib.request import Request,urlopen

ROOT=Path(__file__).resolve().parents[1]


def packages(inventory):
    result=set()
    for raw in inventory.read_text(encoding="utf8").splitlines():
        line=raw.strip().split(" -- ",1)[0]
        if not line or line=="The following files have been resolved:":
            continue
        fields=line.split(":")
        if len(fields) not in (5,6) or fields[2]!="jar" or fields[-1] not in ("runtime","compile"):
            raise ValueError("Unrecognized Maven dependency entry")
        result.add(("Maven",fields[0]+":"+fields[1],fields[-2]))
    if not result:
        raise ValueError("Empty Maven dependency inventory")
    for css in (ROOT/"src/main/resources/static/vendor").glob("bootstrap-*.min.css"):
        version=re.fullmatch(r"bootstrap-([\d.]+)\.min\.css",css.name)
        if not version:
            raise ValueError("Unrecognized Bootstrap version")
        result.add(("npm","bootstrap",version[1]))
    return sorted(result)


def check(inventory):
    libraries=packages(inventory)
    queries=[{"package":{"ecosystem":ecosystem,"name":name},"version":version} for ecosystem,name,version in libraries]
    request=Request("https://api.osv.dev/v1/querybatch",data=json.dumps({"queries":queries}).encode(),
                    headers={"Content-Type":"application/json","User-Agent":"ChamNongDai-dependency-check"})
    with urlopen(request,timeout=30) as response:
        results=json.load(response)["results"]
    if len(results)!=len(libraries):
        raise RuntimeError("Incomplete advisory response")
    affected=0
    for (ecosystem,name,version),result in zip(libraries,results):
        ids=[issue["id"] for issue in result.get("vulns",[])]
        if ids:
            affected+=1
            print(ecosystem,name,version,", ".join(ids))
    print(f"{datetime.now(timezone.utc).isoformat()} · {len(libraries)} package versions checked · {affected} with matching OSV advisories")
    return int(affected>0)


if __name__=="__main__":
    try:
        sys.exit(check(Path(sys.argv[1]) if len(sys.argv)>1 else ROOT/"target/resolved-runtime-dependencies.txt"))
    except (OSError,URLError,ValueError,KeyError,RuntimeError) as error:
        print("Advisory check incomplete:",error,file=sys.stderr)
        sys.exit(2)
