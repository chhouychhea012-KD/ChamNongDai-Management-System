"""Verify on a fresh, isolated PostgreSQL cluster. Never targets the installed database."""
from pathlib import Path
import json
import os
import runpy
import shutil
import subprocess
import tempfile
import time
import requests

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "target/database-compatibility"


def browser_check(work, env, java, jar):
    helper = runpy.run_path(str(ROOT / "src/test/acceptance/run.py"))
    port = helper["free_port"]()
    base = f"http://127.0.0.1:{port}"
    fixture = json.loads((OUTPUT / "browser-fixture.json").read_text(encoding="utf8"))
    child_env = dict(env, APP_MEMORY_ROOT=str(work / "private-memories"),
                     MEMORY_UI_BASE=base, MEMORY_UI_EMAIL=fixture["email"],
                     MEMORY_UI_PASSWORD=fixture["password"], MEMORY_UI_EVENT=str(fixture["event"]),
                     MEMORY_UI_OUTPUT=str(OUTPUT / "browser"))
    with (OUTPUT / "memory-server.log").open("w", encoding="utf8") as log:
        app = subprocess.Popen([str(java), "-jar", str(jar), "--spring.profiles.active=default",
                                "--server.address=127.0.0.1", f"--server.port={port}"],
                               cwd=work, env=child_env, stdout=log, stderr=subprocess.STDOUT)
        try:
            for _ in range(200):
                if app.poll() is not None:
                    raise RuntimeError("Isolated memory server failed startup; inspect target/database-compatibility/memory-server.log")
                try:
                    if requests.get(base + "/login", timeout=1).status_code == 200:
                        break
                except requests.RequestException:
                    pass
                time.sleep(.2)
            else:
                raise RuntimeError("Isolated memory server startup timed out")
            subprocess.run([shutil.which("node"), str(ROOT / "src/test/acceptance/memory_ui.mjs")],
                           cwd=ROOT, env=child_env, check=True, timeout=180)
        finally:
            app.terminate()
            app.wait(timeout=20)
    print("PASS isolated application startup and database-backed memories UI", flush=True)


if __name__ == "__main__":
    OUTPUT.mkdir(parents=True, exist_ok=True)
    os.environ.setdefault("PG_BIN", r"C:\Program Files\PostgreSQL\18\bin")
    os.environ["SCHEMA_CATALOG_OUTPUT"] = str(OUTPUT / "schema-catalog.json")
    os.environ["MEMORY_BROWSER_FIXTURE"] = str(OUTPUT / "browser-fixture.json")
    suite = runpy.run_path(str(ROOT / "src/test/acceptance/run.py"))
    # The existing runner generates fresh role passwords and a free test port, copies
    # source without .env, executes Flyway and stops only its own temporary cluster.
    with tempfile.TemporaryDirectory(prefix="database-ui-", dir=ROOT / "target") as directory:
        suite["run_suite"](Path(directory), runtime_check=browser_check)
