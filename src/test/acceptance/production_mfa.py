"""Exercise mandatory production MFA with the executable JAR, real TLS, and disposable PostgreSQL."""
import base64
import os
from pathlib import Path
import secrets
import subprocess
import tempfile
import time
from urllib.parse import urlsplit

import requests

from privileged_mfa import PrivilegedMfa
from production import test_certificate
from run import free_port,run_suite


def verify(work,environment,java,jar):
    test_certificate(work)
    port=free_port()
    base=f"https://localhost:{port}"
    env=dict(environment,MFA_REQUIRE_ADMIN="false",MFA_ENCRYPTION_KEY="",SPRING_PROFILES_ACTIVE="prod",
             SERVER_SSL_ENABLED="true",SERVER_SSL_CERTIFICATE=str(work/"tls/cert.pem"),
             SERVER_SSL_CERTIFICATE_PRIVATE_KEY=str(work/"tls/key.pem"),COOKIE_SECURE="true")
    assert env["DB_USER"]=="chamnongdai_runtime"
    args=[str(java),"-jar",str(jar),"--server.address=127.0.0.1",f"--server.port={port}"]
    invalid=subprocess.run(args,env=env,cwd=work,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,timeout=60)
    assert invalid.returncode!=0 and b"Configure a 32-byte base64 MFA encryption key" in invalid.stdout
    print("PASS prod refused startup without an encryption key even with MFA_REQUIRE_ADMIN=false",flush=True)
    env["MFA_ENCRYPTION_KEY"]=base64.b64encode(secrets.token_bytes(32)).decode("ascii")
    with (work/"production-mfa.log").open("w") as log:
        server=subprocess.Popen(args,env=env,cwd=work,stdout=log,stderr=subprocess.STDOUT)
        try:
            ca=str(work/"test-ca.pem")
            for _ in range(180):
                if server.poll() is not None:
                    raise RuntimeError("Production MFA fixture did not start")
                try:
                    if requests.get(base+"/login",verify=ca,timeout=1).status_code==200:break
                except requests.ConnectionError:pass
                time.sleep(.25)
            else:raise RuntimeError("Production MFA fixture was not ready")
            factors=PrivilegedMfa(base)
            for user in ("owner","admin","superadmin"):
                with requests.Session() as session:
                    session.verify=ca
                    password="DemoPassword123!"
                    login=factors.post(session,session.get(base+"/login",timeout=10),"/login",
                                       dict(username=user+"@example.test",password=password))
                    if user=="owner":
                        assert urlsplit(login.url).path=="/dashboard"
                    else:
                        factors.complete(session,user,password,login)
                        print("PASS prod privileged sign-in",user,"blocked before enrollment and after bad challenge, then granted after authenticator verification",flush=True)
        finally:
            server.terminate()
            server.wait(timeout=20)


if __name__=="__main__":
    os.environ["CHECK_RUNTIME_GRANTS"]="true"
    with tempfile.TemporaryDirectory(prefix="prod-mfa-") as tmp:
        run_suite(Path(tmp),tests="DemoDataSeederTest",runtime_check=verify)
