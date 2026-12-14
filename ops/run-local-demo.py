"""Run a loopback-only demo with a fresh PostgreSQL cluster and synthetic accounts."""
import argparse
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]


def pg_binary(name):
    suffix = ".exe" if os.name == "nt" else ""
    if os.environ.get("PG_BIN"):
        return str(Path(os.environ["PG_BIN"]) / (name + suffix))
    discovered = shutil.which(name)
    if discovered:
        return discovered
    for major in (18, 17):
        candidate = Path(f"C:/Program Files/PostgreSQL/{major}/bin") / (name + suffix)
        if candidate.is_file():
            return str(candidate)
    raise SystemExit("Set PG_BIN to the installed PostgreSQL bin directory.")


def main(port):
    jar = ROOT / "target/chamnongdai-1.0.0-SNAPSHOT.jar"
    if not jar.is_file():
        raise SystemExit("Run mvn package from the project directory first.")
    # Fail before creating a database if the requested HTTP port is in use.
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", port))
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", 0))
        db_port = probe.getsockname()[1]
    with tempfile.TemporaryDirectory(prefix="chamnongdai-local-demo-") as work:
        directory = Path(work)
        data = directory / "pgdata"
        secret = secrets.token_urlsafe(32)
        env = dict(os.environ, PGHOST="127.0.0.1", PGPORT=str(db_port), PGUSER="postgres",
                   PGPASSWORD=secret, APP_DB_PASSWORD=secrets.token_urlsafe(32))
        def pg(name, *args):
            subprocess.run([pg_binary(name), *map(str, args)], check=True, env=env)
        pwfile = directory / "init.key"
        pwfile.write_text(secret, encoding="ascii")
        pg("initdb", "-D", data, "-U", "postgres", "--auth=scram-sha-256",
           "--encoding=UTF8", "--locale=C", f"--pwfile={pwfile}")
        pwfile.unlink()
        pg("pg_ctl", "-D", data, "-l", directory / "postgres.log", "-o", f"-h 127.0.0.1 -p {db_port}", "-w", "start")
        try:
            pg("createdb", "chamnongdai")
            pg("psql", "-X", "-v", "ON_ERROR_STOP=1", "-d", "chamnongdai", "-f", ROOT / "db/init-app-role.sql")
            # Keep the isolated demo independent of local bootstrap and provider credentials.
            app_env = {k: v for k, v in os.environ.items() if k in {"PATH", "Path", "JAVA_HOME", "SystemRoot",
                       "SYSTEMROOT", "TEMP", "TMP", "HOME", "USERPROFILE", "LOCALAPPDATA", "PROGRAMFILES", "ProgramFiles"}}
            app_env.update(DB_URL=f"jdbc:postgresql://127.0.0.1:{db_port}/chamnongdai",
                           DB_USER="chamnongdai", DB_PASSWORD=env["APP_DB_PASSWORD"],
                           DEMO_PASSWORD=os.environ.get("DEMO_PASSWORD", "DemoPassword123!"))
            print(f"Demo address: http://127.0.0.1:{port}/login", flush=True)
            demo_jar = directory / jar.name
            shutil.copy2(jar, demo_jar)
            subprocess.run(["java", "-jar", str(demo_jar), "--spring.profiles.active=demo",
                            "--spring.config.location=classpath:/", "--server.address=127.0.0.1",
                            f"--server.port={port}"], cwd=directory, env=app_env, check=True)
        finally:
            pg("pg_ctl", "-D", data, "-m", "fast", "-w", "stop")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--port", type=int, default=8090)
    options = parser.parse_args()
    try:
        main(options.port)
    except KeyboardInterrupt:
        pass
