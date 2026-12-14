"""Rehearse the release backup script using a disposable PostgreSQL cluster and an ephemeral encryption key."""
import hashlib
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import tempfile
import time

ROOT = Path(__file__).resolve().parents[3]


def rehearse(work):
    pg = Path(os.environ["PG_BIN"])
    bash = os.environ.get("BASH_BIN") or shutil.which("bash")
    if not bash:
        raise RuntimeError("Provide Bash and GnuPG on this host")
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    gpg_home = work / "keyring"
    gpg_home.mkdir(mode=0o700)
    dest = work / "encrypted"
    dest.mkdir(mode=0o700)
    env = dict(os.environ, PGHOST="127.0.0.1", PGPORT=str(port), PGUSER="postgres",
               PGDATABASE="backup_fixture", PGPASSWORD=secrets.token_urlsafe(32),
               BACKUP_DIR=dest.as_posix(), GNUPGHOME=gpg_home.as_posix(), PATH=str(pg)+os.pathsep+os.environ["PATH"])
    def command(*args, **kwargs):
        return subprocess.run([str(a) for a in args], cwd=ROOT, env=env, check=True, **kwargs)
    def shell(script, **kwargs):
        return command(bash, "-c", script, **kwargs)
    if os.name=="nt":
        for name in ("GNUPGHOME","BACKUP_DIR"):
            env[name]=shell('cygpath -u "$'+name+'"',capture_output=True,text=True).stdout.strip()
    password=work/"init.key"
    password.write_text(env["PGPASSWORD"],encoding="ascii")
    data=work/"pgdata"
    command(pg/"initdb","-D",data,"-U","postgres","--auth=scram-sha-256","--encoding=UTF8","--locale=C",f"--pwfile={password}")
    password.unlink()
    command(pg/"pg_ctl","-D",data,"-l",work/"pg.log","-o",f"-h 127.0.0.1 -p {port}","-w","start")
    try:
        command(pg/"createdb","backup_fixture")
        command(pg/"psql","-X","-v","ON_ERROR_STOP=1","-c",
                "CREATE TABLE posting(currency text, amount numeric, image bytea); "
                "INSERT INTO posting VALUES('USD',50,decode('89abcd','hex')),('KHR',100000,decode('1234','hex'));")
        shell("gpg --batch --pinentry-mode loopback --passphrase '' --quick-generate-key 'Backup fixture <backup@example.test>' rsa2048 encrypt 1d")
        keys=shell("gpg --batch --with-colons --list-keys",capture_output=True,text=True).stdout
        env["BACKUP_RECIPIENT"]=next(line.split(":")[9] for line in keys.splitlines() if line.startswith("fpr:"))
        env["APP_BACKUP_STATUS_PATH"]=env["BACKUP_DIR"]+"/last-success.properties"
        shell("bash ops/backup-postgres.sh")
        archive,=dest.glob("*.dump.pgp")
        digest=archive.with_name(archive.name+".sha256").read_text(encoding="utf8").split()[0]
        assert hashlib.sha256(archive.read_bytes()).hexdigest()==digest
        status=(dest/"last-success.properties").read_text(encoding="ascii").splitlines()
        assert status[0].startswith("completed_at=") and status[1]=="sha256="+digest
        command(pg/"createdb","restored_fixture")
        started=time.monotonic()
        env["ARCHIVE_FILE"]=archive.as_posix()
        if os.name=="nt":
            env["ARCHIVE_FILE"]=shell('cygpath -u "$ARCHIVE_FILE"',capture_output=True,text=True).stdout.strip()
        shell('set -o pipefail; gpg --batch --no-tty --decrypt "$ARCHIVE_FILE" | pg_restore --exit-on-error -d restored_fixture')
        query="SELECT currency,sum(amount),encode(sha256(image),'hex') FROM posting GROUP BY currency,image ORDER BY currency"
        original=command(pg/"psql","-X","-At","-d","backup_fixture","-c",query,capture_output=True).stdout
        restored=command(pg/"psql","-X","-At","-d","restored_fixture","-c",query,capture_output=True).stdout
        assert restored==original and b"100000" in restored
        print(f"PASS encrypted backup and isolated restore: checksum, original currency totals and image hashes; {time.monotonic()-started:.2f}s")
    finally:
        subprocess.run([bash,"-c","gpgconf --kill all"],env=env,cwd=ROOT,check=False)
        command(pg/"pg_ctl","-D",data,"-m","fast","-w","stop")


if __name__ == "__main__":
    with tempfile.TemporaryDirectory(prefix="ceremony-backup-drill-") as fixture:
        rehearse(Path(fixture))
