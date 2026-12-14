"""Run against a fresh local cluster. Requires PostgreSQL tools, Java, Maven and Chrome."""
import os
import argparse
import re
import runpy
import secrets
import shutil
import socket
import subprocess
import tempfile
import time
import xml.etree.ElementTree as ElementTree
from pathlib import Path

import requests

import sys


ROOT = Path(__file__).resolve().parents[3]


def free_port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def release_evidence(build):
    results = [ElementTree.parse(file).getroot() for file in (build / "target/surefire-reports").glob("TEST-*.xml")]
    totals = {key: sum(int(report.attrib[key]) for report in results)
              for key in ("tests", "failures", "errors", "skipped")}
    if not totals["tests"] or any(totals[key] for key in ("failures", "errors", "skipped")):
        raise RuntimeError("Release requires a fully exercised Java suite")
    contract = next((match.group(0) for report in results for node in report.iter("system-out")
                     if (match := re.search(r"MVC access contract: [^\r\n]+", node.text or ""))), None)
    if not contract:
        raise RuntimeError("Missing route access results")
    counts = (build / "docs/IMPLEMENTATION-STATUS.md").read_text(encoding="utf8")
    feature_totals = re.search(r"Of 335 numbered features, [^.]+\.", counts).group(0)
    summary = (
        "## Verified acceptance release\n\n"
        f"The packaged application passed {totals['tests']} Java tests with zero failures, errors or skips. "
        "The full local workflow ran with the restricted database login and passed all 34 numbered acceptance cases, "
        "the additional HTTP and Chromium checks, the PDF and large report tests, and the executable restore check. "
        "The same JAR refused a production startup without an MFA key and required real authenticator challenges "
        "for the Admin and Super Admin over local TLS.\n\n"
        f"{feature_totals}\n\n"
        f"{contract.replace(';', ',')}. Each registered method is compared to the [route inventory](ROUTES.md). "
        "The [feature register](FEATURE-TRACEABILITY.md) records individual outcomes. The [acceptance reconciliation](ACCEPTANCE-FOLLOWUP.md) and [provider and venue checklist](acceptance/PROVIDER-AND-VENUE.md) describe the open work.\n\n"
        "Run `python src/test/acceptance/run.py --release` with `PG_BIN` set and "
        "`CHECK_RUNTIME_GRANTS=true`, `RUN_LARGE_REPORT_TEST=true`, `RUN_PDF_TESTS=true`. "
        "The archive contains the executable and source copied at the start of the same verification run.\n\n"
    )
    doc = build / "docs/RELEASE-VERIFICATION.md"
    original = doc.read_text(encoding="utf8")
    original = re.sub(r"^## Verified (?:security|acceptance) release\n.*?(?=^## )", "", original, flags=re.M | re.S)
    start = original.index("## ")
    doc.write_text(original[:start] + summary + original[start:], encoding="utf8")


def inspect_restored_app(work, java, jar, env, port, db):
    from bs4 import BeautifulSoup
    import hashlib

    with db.cursor() as cursor:
        cursor.execute("""
            SELECT p.event_id,p.id,p.sha256,u.email FROM private_image p JOIN wedding w ON w.id=p.event_id
            JOIN app_user u ON u.id=w.owner_id WHERE p.kind='EXPENSE' AND p.removed_at IS NULL
            AND u.email='owner@example.test' ORDER BY p.id DESC LIMIT 1
            """)
        image=cursor.fetchone()
        assert image,"Missing restored fixture expense attachment"
    bind=free_port()
    base=f"http://127.0.0.1:{bind}"
    restored_env=dict(env,DB_URL=f"jdbc:postgresql://127.0.0.1:{port}/acceptance_restore",SPRING_FLYWAY_ENABLED="false")
    with (work/"restored-application.log").open("w") as log:
        app=subprocess.Popen([str(java),"-jar",str(jar),"--server.address=127.0.0.1",f"--server.port={bind}"],
            env=restored_env,stdout=log,stderr=subprocess.STDOUT,cwd=work)
        try:
            for _ in range(180):
                if app.poll() is not None:raise RuntimeError("Restored application failed startup")
                try:
                    if requests.get(base+"/login",timeout=1).ok:break
                except requests.RequestException:pass
                time.sleep(.25)
            else:raise RuntimeError("Restored application startup timed out")
            resource=f"{base}/events/{image[0]}/files/image/{image[1]}"
            for email,expected in ((image[3],200),("reception@example.test",403)):
                with requests.Session() as session:
                    login=BeautifulSoup(session.get(base+"/login",timeout=5).content,"html.parser")
                    session.post(base+"/login",data={"username":email,"password":"DemoPassword123!",
                        "_csrf":login.select_one('[name="_csrf"]')["value"]},timeout=10)
                    response=session.get(resource,timeout=10)
                    assert response.status_code==expected,(email,response.status_code)
                    if expected==200:assert hashlib.sha256(response.content).hexdigest()==image[2]
        finally:
            app.terminate()
            app.wait(timeout=20)
    print("PASS restored executable | owner retrieved a matching private attachment; reception was denied",flush=True)


def run_suite(work, java_only=False, tests=None, release=False, runtime_check=None):
    pg = Path(os.environ["PG_BIN"])
    port = free_port()
    app_password = secrets.token_hex(20)
    admin_password = secrets.token_hex(20)
    password_file = work / "init.key"
    password_file.write_text(admin_password, encoding="ascii")
    data = work / "pgdata"
    env = dict(os.environ, PGHOST="127.0.0.1", PGPORT=str(port), PGUSER="postgres",
               PGPASSWORD=admin_password, APP_DB_PASSWORD=app_password,
               DB_URL=f"jdbc:postgresql://127.0.0.1:{port}/chamnongdai",
               DB_USER="chamnongdai", DB_PASSWORD=app_password, RUN_DB_TESTS="true",
               RUN_DEMO_SEED_TESTS="true", RUN_DISPOSABLE_FAULT_TESTS="true", SUPER_ADMIN_EMAIL="", SUPER_ADMIN_PASSWORD="",
               DEMO_PASSWORD="DemoPassword123!", COOKIE_SECURE="false", APP_NOTICE_RELAY_CHANNELS="",
               APP_NOTICE_RELAY_URL="", APP_NOTICE_RELAY_TOKEN="", APP_PHONE_RELAY_URL="",
               APP_PHONE_RELAY_TOKEN="",APP_PHONE_VERIFY_KEY="",SMTP_HOST="")
    if release:
        env["REPORT_PARITY_ONLY"] = "true"

    def command(*args, **options):
        return subprocess.run([str(x) for x in args], check=True, env=env, **options)

    command(pg / "initdb", "-D", data, "-U", "postgres", "--auth=scram-sha-256",
            "--encoding=UTF8", "--locale=C", f"--pwfile={password_file}")
    password_file.unlink()
    command(pg / "pg_ctl", "-D", data, "-l", work / "postgres.log", "-o", f"-h 127.0.0.1 -p {port}", "-w", "start")
    try:
        command(pg / "createdb", "chamnongdai")
        command(pg / "psql", "-X", "-v", "ON_ERROR_STOP=1", "-d", "chamnongdai",
                "-f", ROOT / "db/init-app-role.sql")
        # A clean build in a copy preserves pre-existing files in the developer's target directory.
        build = work / "build"
        build.mkdir()
        distribution = runpy.run_path(str(ROOT / "ops/package-release.py"))
        distribution["copy_source"](ROOT, build)
        if release:
            command(sys.executable,"-X","utf8",build/"src/test/acceptance/template_contract.py",cwd=build)
        selection = [f"-Dtest={tests}"] if tests else []
        command(shutil.which("mvn"), "--offline", *selection, "clean", "verify", cwd=build)
        if java_only:
            return
        # Exercise the same snapshot that Maven packaged, including modules imported inside workflows.
        sys.path.insert(0,str(build / "src/test/acceptance"))
        from workflow import exercise
        from browser import check_browser
        if os.environ.get("CHECK_RUNTIME_GRANTS") == "true":
            from psycopg2 import connect
            runtime_password = secrets.token_hex(20)
            with connect(host="127.0.0.1", port=port, dbname="chamnongdai",
                         user="postgres", password=admin_password) as admin, admin.cursor() as cursor:
                cursor.execute("CREATE ROLE chamnongdai_runtime LOGIN PASSWORD %s", (runtime_password,))
            command(pg / "psql", "-X", "-v", "ON_ERROR_STOP=1", "-d", "chamnongdai",
                    "-v", "runtime_role=chamnongdai_runtime", "-f", build / "db/runtime-grants.sql")
            env.update(DB_USER="chamnongdai_runtime", DB_PASSWORD=runtime_password, SPRING_FLYWAY_ENABLED="false")
            print("Checking the application with the restricted runtime login", flush=True)
        app_port = free_port()
        base = f"http://127.0.0.1:{app_port}"
        jar, = (build / "target").glob("*.jar")
        # The demo test created the super admin. Exercise the documented email-only restart.
        env["SUPER_ADMIN_EMAIL"] = "superadmin@example.test"
        env.update(INVITATION_TELEGRAM_SHARING="true",APP_PUBLIC_ORIGIN="https://invitation.example.test")
        with (work / "application.log").open("w") as log:
            java_info = command("java", "-XshowSettings:properties", "-version", stderr=subprocess.PIPE, text=True)
            java_home = re.search(r"(?m)^\s*java\.home = (.+)$", java_info.stderr).group(1).strip()
            java = Path(java_home) / "bin" / ("java.exe" if os.name == "nt" else "java")
            if runtime_check is not None:
                runtime_check(work,env,java,jar)
                return
            app = subprocess.Popen([str(java), "-jar", str(jar), "--spring.profiles.active=demo",
                                    "--server.address=127.0.0.1", f"--server.port={app_port}"],
                                   env=env, stdout=log, stderr=subprocess.STDOUT)
            try:
                for _ in range(180):
                    if app.poll() is not None:
                        raise RuntimeError((work / "application.log").read_text(errors="replace")[-3000:])
                    try:
                        probe = requests.get(base + "/login", timeout=1)
                        if probe.ok:
                            break
                        if probe.status_code >= 500:
                            raise RuntimeError("Login page returned " + str(probe.status_code))
                    except requests.RequestException:
                        pass
                    time.sleep(.25)
                else:
                    raise RuntimeError("Application startup timed out")
                from psycopg2 import connect
                with connect(host="127.0.0.1", port=port, dbname="chamnongdai",
                             user="chamnongdai", password=app_password) as db:
                    db.autocommit = True
                    def probe_connection():
                        return connect(host="127.0.0.1", port=port, dbname="chamnongdai",
                                       user="postgres", password=admin_password)
                    from rendered_contract import rendered_contract
                    with rendered_contract(base):
                        evidence = exercise(base, db, lambda *args: check_browser(work, base, *args),
                                            open_probe_connection=probe_connection, telegram_fixture=True)
                        if release:
                            from report_parity import exercise_report_parity
                            exercise_report_parity(base, env["DEMO_PASSWORD"], work)
                    backup = work / "wedding.dump"
                    # Hold one snapshot for both pg_dump and the source-side comparisons while workers remain online.
                    db.commit()
                    db.autocommit=False
                    db.set_session(isolation_level="REPEATABLE READ",readonly=True)
                    with db.cursor() as snapshot_cursor:
                        snapshot_cursor.execute("SELECT pg_export_snapshot(),statement_timestamp()")
                        snapshot,snapshot_time=snapshot_cursor.fetchone()
                    command(pg / "pg_dump", "-Fc", "--snapshot", snapshot, "-f", backup, "chamnongdai")
                    # Commit a synthetic marker after the dump to measure the recovery point at a known incident time.
                    marker = "RESTORE_REHEARSAL_" + secrets.token_hex(8)
                    with connect(host="127.0.0.1", port=port, dbname="chamnongdai",
                                 user="chamnongdai", password=app_password) as marker_conn:
                        with marker_conn.cursor() as cur:
                            cur.execute("""INSERT INTO audit_log(actor_id,action,detail)
                                SELECT id,%s,'Post-snapshot recovery marker' FROM app_user
                                WHERE email='owner@example.test' RETURNING id""", (marker,))
                            assert cur.fetchone()
                        marker_conn.commit()
                        with marker_conn.cursor() as cur:
                            cur.execute("SELECT clock_timestamp()")
                            simulated_incident=cur.fetchone()[0]
                    command(pg / "createdb", "-O", "chamnongdai", "acceptance_restore")
                    restore_started = time.monotonic()
                    command(pg / "pg_restore", "--exit-on-error", "-d", "acceptance_restore", backup)
                    with connect(host="127.0.0.1", port=port, dbname="acceptance_restore",
                                 user="chamnongdai", password=app_password) as restored:
                        from psycopg2 import sql

                        def contents(conn):
                            with conn.cursor() as cur:
                                cur.execute("SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY 1")
                                counts = {}
                                for (table,) in cur.fetchall():
                                    cur.execute(sql.SQL("SELECT count(*) FROM {}").format(sql.Identifier(table)))
                                    counts[table] = cur.fetchone()[0]
                                cur.execute("SELECT event_id,currency,sum(amount) FROM ledger_entry GROUP BY 1,2 ORDER BY 1,2")
                                ledgers=cur.fetchall()
                                cur.execute("SELECT id,sha256,sha256(content) FROM private_image ORDER BY id")
                                images=cur.fetchall()
                                assert all(digest==bytes(computed).hex() for _,digest,computed in images)
                                return counts, ledgers, images
                        assert contents(db) == contents(restored)
                        with restored.cursor() as cur:
                            cur.execute("SELECT count(*) FROM audit_log WHERE action=%s",(marker,))
                            assert cur.fetchone()==(0,)
                        age=(simulated_incident-snapshot_time).total_seconds()
                        assert age>=0
                        print(f"PASS restore point | fixture snapshot was {age:.2f}s old at simulated incident; the later committed marker was absent",flush=True)
                        inspect_restored_app(work,java,jar,env,port,restored)
                    print(f"PASS restore | fixture restore and verification took {time.monotonic()-restore_started:.2f}s, private image hashes matched",flush=True)
                    evidence.add(34)
                    assert evidence == set(range(1, 35)), sorted(set(range(1, 35)) - evidence)
                    print("PASS 34 | restore matched every public table count and each event/currency ledger total")
                    print("PASS all 34 numbered acceptance cases", flush=True)
                    sensitive = [app_password, admin_password, "DemoPassword123!"]
                    if os.environ.get("CHECK_RUNTIME_GRANTS") == "true":
                        sensitive.append(runtime_password)
                    for name in ("application.log", "restored-application.log", "postgres.log"):
                        contents = (work / name).read_bytes()
                        if any(value.encode("utf8") in contents for value in sensitive):
                            raise AssertionError("Fixture credential present in " + name)
                    print("PASS log hygiene | application, restored server and database logs excluded fixture login and database passwords", flush=True)
                    if release:
                        from production_mfa import verify as verify_privileged_mfa
                        tls_work = work / "production-security"
                        tls_work.mkdir()
                        verify_privileged_mfa(tls_work, env, java, jar)
                        output = ROOT / "target" / "ChamNongDai-MVP-acceptance.zip"
                        release_evidence(build)
                        distribution["archive_verified_build"](build, output)
            except Exception:
                app_log = (work / "application.log").read_text(errors="replace")
                for line in app_log.splitlines():
                    if line.startswith("Caused by:") or " ERROR " in line:
                        print(line[:600], flush=True)
                raise
            finally:
                app.terminate()
                app.wait(timeout=20)
    finally:
        command(pg / "pg_ctl", "-D", data, "-m", "fast", "-w", "stop")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without Python optimization so assertions stay enabled")
    parser = argparse.ArgumentParser()
    parser.add_argument("--java-only", action="store_true", help="Run Maven verification against the fresh cluster, then stop.")
    parser.add_argument("--tests", help="Comma-separated Java test classes. Requires --java-only.")
    parser.add_argument("--release", action="store_true", help="Package the exact tested binary and source after all checks pass.")
    options = parser.parse_args()
    if options.tests and not options.java_only:
        parser.error("--tests requires --java-only")
    if options.release and (options.java_only or any(os.getenv(flag) != "true" for flag in
            ("CHECK_RUNTIME_GRANTS", "RUN_LARGE_REPORT_TEST", "RUN_PDF_TESTS"))):
        parser.error("--release requires the full suite and enabled runtime grant, large report and PDF checks")
    with tempfile.TemporaryDirectory(prefix="chamnongdai-uat-") as temp:
        run_suite(Path(temp), java_only=options.java_only, tests=options.tests, release=options.release)
