"""Isolated PostgreSQL 17 Compose acceptance, TLS, runtime privilege and recovery checks."""
import base64
import hashlib
import os
import secrets
import shutil
import subprocess
import tempfile
import time
import uuid
from contextlib import closing
from datetime import datetime, timedelta, timezone
from pathlib import Path

import psycopg2
from psycopg2 import sql
import requests
from bs4 import BeautifulSoup
from cryptography import x509
from urllib.parse import urlsplit
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.x509.oid import ExtendedKeyUsageOID, NameOID

from browser import check_browser
from run import ROOT, free_port
from workflow import exercise
from privileged_mfa import PrivilegedMfa


def test_certificate(work):
    now = datetime.now(timezone.utc)
    ca_key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    leaf_key = rsa.generate_private_key(public_exponent=65537, key_size=2048)
    ca_name = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "Disposable wedding fixture CA")])

    def builder(subject, key):
        return (x509.CertificateBuilder().subject_name(subject).issuer_name(ca_name)
                .public_key(key.public_key()).serial_number(x509.random_serial_number())
                .not_valid_before(now - timedelta(minutes=5)).not_valid_after(now + timedelta(days=1)))

    ca = builder(ca_name, ca_key).add_extension(x509.BasicConstraints(ca=True, path_length=0), True)
    ca = ca.add_extension(x509.KeyUsage(False, False, False, False, False, True, True, False, False), True)
    ca_id = x509.SubjectKeyIdentifier.from_public_key(ca_key.public_key())
    ca = ca.add_extension(ca_id, False).sign(ca_key, hashes.SHA256())
    leaf = builder(x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, "localhost")]), leaf_key)
    leaf = (leaf.add_extension(x509.BasicConstraints(ca=False, path_length=None), True)
            .add_extension(x509.SubjectAlternativeName([x509.DNSName("localhost")]), False)
            .add_extension(x509.ExtendedKeyUsage([ExtendedKeyUsageOID.SERVER_AUTH]), False)
            .add_extension(x509.AuthorityKeyIdentifier.from_issuer_subject_key_identifier(ca_id), False)
            .sign(ca_key, hashes.SHA256()))
    tls = work / "tls"
    tls.mkdir()
    pem = serialization.Encoding.PEM
    (work / "test-ca.pem").write_bytes(ca.public_bytes(pem))
    (tls / "cert.pem").write_bytes(leaf.public_bytes(pem))
    (tls / "key.pem").write_bytes(leaf_key.private_bytes(pem, serialization.PrivateFormat.PKCS8,
                                                         serialization.NoEncryption()))
    spki = leaf_key.public_key().public_bytes(serialization.Encoding.DER,
                                              serialization.PublicFormat.SubjectPublicKeyInfo)
    return base64.b64encode(hashlib.sha256(spki).digest()).decode()


def proxy_config(port):
    return f"""
map $uri $safe_path {{
    default $uri;
    ~^/invite/ /invite/private;
}}
log_format wedding '$remote_addr "$request_method $safe_path $server_protocol" $status';
access_log /var/log/nginx/access.log wedding;
server {{
    listen 8080;
    return 308 https://localhost:{port}$request_uri;
}}
server {{
    listen 8443 ssl;
    ssl_certificate /etc/nginx/test-tls/cert.pem;
    ssl_certificate_key /etc/nginx/test-tls/key.pem;
    ssl_protocols TLSv1.2 TLSv1.3;
    location / {{
        proxy_set_header Host localhost:{port};
        proxy_set_header X-Forwarded-Host localhost:{port};
        proxy_set_header X-Forwarded-Proto https;
        proxy_set_header X-Forwarded-Port {port};
        proxy_set_header X-Forwarded-For $remote_addr;
        proxy_set_header Forwarded "";
        proxy_connect_timeout 2s;
        proxy_ignore_client_abort on;
        proxy_pass http://app:8090;
    }}
}}
"""


def verify_cookie(base):
    with requests.Session() as client:
        response = client.get(base + "/login", timeout=10)
        response.raise_for_status()
        cookie = client.cookies["JSESSIONID"]
        field = response.headers["Set-Cookie"].lower()
        assert "secure" in field and "httponly" in field and "samesite=lax" in field
        assert "max-age=" in response.headers["Strict-Transport-Security"]
        token = BeautifulSoup(response.content, "html.parser").select_one('[name="_csrf"]')["value"]
        result = client.post(base + "/login", data=dict(username="owner@example.test",
                             password="DemoPassword123!", _csrf=token), allow_redirects=False, timeout=10)
        destination = urlsplit(requests.compat.urljoin(base, result.headers.get("Location", "")))
        assert result.status_code in (302, 303) and destination.geturl() == base + "/dashboard", (
            result.status_code, destination.scheme, destination.netloc, destination.path.split(";")[0], bool(destination.query))
        assert client.cookies["JSESSIONID"] != cookie
        assert "My weddings" in client.get(base + "/dashboard", timeout=10).text
        plain = client.prepare_request(requests.Request("GET", base.replace("https:", "http:") + "/dashboard"))
        assert "JSESSIONID" not in plain.headers.get("Cookie", "")


def snapshot(connection):
    with connection.cursor() as cur:
        cur.execute("SELECT tablename FROM pg_tables WHERE schemaname='public' ORDER BY 1")
        counts = {}
        for (table,) in cur.fetchall():
            cur.execute(sql.SQL("SELECT count(*) FROM {}").format(sql.Identifier(table)))
            counts[table] = cur.fetchone()[0]
        cur.execute("SELECT event_id,currency,sum(amount) FROM ledger_entry GROUP BY 1,2 ORDER BY 1,2")
        return counts, cur.fetchall()


def run(work):
    pin = test_certificate(work)
    db_port, http, https = (free_port() for _ in range(3))
    assert len({db_port, http, https}) == 3
    base = f"https://localhost:{https}"
    (work / "nginx.conf").write_text(proxy_config(https), encoding="ascii")
    owner_pw, admin_pw, runtime_pw = (secrets.token_hex(24) for _ in range(3))
    project = "chamnongdai-uat-" + uuid.uuid4().hex[:12]
    env = dict(os.environ, DB_HOST_PORT=str(db_port), DB_ADMIN_PASSWORD=admin_pw, DB_PASSWORD=owner_pw,
               DB_USER="chamnongdai", DB_URL=f"jdbc:postgresql://127.0.0.1:{db_port}/chamnongdai",
               CHECK_HTTP_PORT=str(http), CHECK_HTTPS_PORT=str(https), CHECK_WORK=work.as_posix(),
               CHECK_RUNTIME_PASSWORD=runtime_pw, RUN_DB_TESTS="true", RUN_DEMO_SEED_TESTS="true",
               CHECK_MFA_KEY=base64.b64encode(secrets.token_bytes(32)).decode("ascii"),
               SUPER_ADMIN_EMAIL="", SUPER_ADMIN_PASSWORD="", DEMO_PASSWORD="DemoPassword123!")
    overlay = Path(__file__).with_name("compose.production-checks.yaml")
    compose_cmd = ["docker", "compose", "-p", project, "-f", str(ROOT / "compose.yaml"), "-f", str(overlay)]

    def compose(*args, **opts):
        return subprocess.run([*compose_cmd, *args], cwd=ROOT, env=env, check=True, **opts)

    def connection(user, password, database="chamnongdai"):
        return psycopg2.connect(host="127.0.0.1", port=db_port, user=user, password=password,
                                dbname=database, connect_timeout=5)

    def admin():
        return connection("postgres", admin_pw)

    def wait_ready():
        for _ in range(100):
            try:
                response = requests.get(base + "/login", timeout=3)
                if response.status_code == 200 and 'name="_csrf"' in response.text:
                    return
            except (requests.ConnectionError, requests.Timeout):
                pass
            time.sleep(.3)
        raise RuntimeError("HTTPS application readiness timed out")

    os.environ["REQUESTS_CA_BUNDLE"] = str(work / "test-ca.pem")
    compose("config", "--quiet")
    try:
        compose("up", "-d", "--wait", "--wait-timeout", "90", "db")
        with closing(admin()) as db, db.cursor() as cur:
            cur.execute("SHOW server_version")
            version = cur.fetchone()[0]
            assert version.startswith("17."), version
        print("PASS Compose | actual PostgreSQL server " + version, flush=True)

        build = work / "build"
        shutil.copytree(ROOT / "src", build / "src", ignore=shutil.ignore_patterns("__pycache__"))
        shutil.copy(ROOT / "pom.xml", build / "pom.xml")
        (build / "docs").mkdir()
        shutil.copy(ROOT / "docs/ROUTES.md", build / "docs/ROUTES.md")
        subprocess.run([shutil.which("mvn"), "--offline", "clean", "verify"], check=True, env=env, cwd=build)
        jar, = (build / "target").glob("*.jar")
        shutil.copy(jar, work / "wedding.jar")

        with closing(admin()) as db, db.cursor() as cur:
            cur.execute("CREATE ROLE chamnongdai_runtime LOGIN PASSWORD %s", (runtime_pw,))
            db.commit()
        with (ROOT / "db/runtime-grants.sql").open("rb") as grants:
            compose("exec", "-T", "db", "psql", "-X", "-U", "chamnongdai", "-d", "chamnongdai",
                    "-v", "ON_ERROR_STOP=1", "-v", "runtime_role=chamnongdai_runtime", stdin=grants)
        with closing(connection("chamnongdai_runtime", runtime_pw)) as runtime, runtime.cursor() as cur:
            cur.execute("""SELECT rolsuper,rolcreatedb,rolcreaterole,rolreplication,rolbypassrls,
                           pg_has_role(current_user,'chamnongdai','MEMBER'),
                           has_database_privilege(current_database(),'CREATE'),
                           has_schema_privilege('public','CREATE'),
                           has_table_privilege('flyway_schema_history','UPDATE')
                           FROM pg_roles WHERE rolname=current_user""")
            assert not any(cur.fetchone())
            for name in ("ledger_entry", "cash_movement", "audit_log"):
                cur.execute("""SELECT has_table_privilege(%s,'SELECT') AND has_table_privilege(%s,'INSERT'),
                               has_table_privilege(%s,'UPDATE,DELETE,TRUNCATE,TRIGGER')""", (name,) * 3)
                assert cur.fetchone() == (True, False), name
        print("PASS privileges | independent runtime login, owner-run migrations, append-only grants", flush=True)

        compose("up", "-d", "app", "proxy")
        wait_ready()
        redirect = requests.get(f"http://localhost:{http}/login", allow_redirects=False, timeout=5)
        assert redirect.status_code == 308 and redirect.headers["Location"] == base + "/login"
        verify_cookie(base)
        print("PASS HTTPS | verified certificate and hostname, HTTP redirect, HSTS, Secure/HttpOnly/SameSite session and login", flush=True)

        with closing(connection("chamnongdai", owner_pw)) as owner:
            owner.autocommit = True
            passed = exercise(base, owner, lambda *args: check_browser(work, base, *args, certificate_pin=pin),
                              open_probe_connection=admin, tls_ca=str(work / "test-ca.pem"), privileged_mfa=PrivilegedMfa(base))
            compose("exec", "-T", "db", "pg_dump", "-U", "postgres", "-Fc", "-f", "/tmp/wedding.dump", "chamnongdai")
            compose("exec", "-T", "db", "createdb", "-U", "postgres", "-O", "chamnongdai", "acceptance_restore")
            compose("exec", "-T", "db", "pg_restore", "-U", "postgres", "--exit-on-error", "-d", "acceptance_restore", "/tmp/wedding.dump")
            with closing(connection("chamnongdai", owner_pw, "acceptance_restore")) as restored:
                assert snapshot(owner) == snapshot(restored)
            passed.add(34)
            assert passed == set(range(1, 35))
            print("PASS 34 | PostgreSQL 17 dump and restore matched every table count and per-currency wedding ledger total", flush=True)

        compose("stop", "app")
        outage = requests.get(base + "/login", timeout=10)
        assert outage.status_code in (502, 504), outage.status_code
        proxy_logs = compose("logs", "--no-color", "proxy", stdout=subprocess.PIPE, text=True).stdout
        assert f'GET /login HTTP/1.1" {outage.status_code}' in proxy_logs
        updated_password = secrets.token_hex(24)
        with closing(admin()) as db, db.cursor() as cur:
            cur.execute("ALTER ROLE chamnongdai_runtime PASSWORD %s", (updated_password,))
            db.commit()
        try:
            connection("chamnongdai_runtime", runtime_pw).close()
        except psycopg2.OperationalError as exc:
            assert "password authentication failed" in str(exc)
        else:
            raise AssertionError("Retired fixture credential was accepted")
        env["CHECK_RUNTIME_PASSWORD"] = updated_password
        compose("up", "-d", "--force-recreate", "app")
        compose("restart", "proxy")
        wait_ready()
        verify_cookie(base)
        print("PASS operations | proxy probe and access log detected stopped app; replacement credential restored authenticated service and retired credential was rejected", flush=True)
        print("PASS all 34 numbered cases on PostgreSQL 17 Compose", flush=True)
    finally:
        compose("down", "--volumes", "--timeout", "5")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without Python optimization")
    with tempfile.TemporaryDirectory(prefix="chamnongdai-compose-") as folder:
        run(Path(folder))
