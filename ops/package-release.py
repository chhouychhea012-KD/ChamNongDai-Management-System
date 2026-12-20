"""Build and verify a source and executable distribution using an isolated Maven checkout."""
import hashlib
import shutil
import subprocess
import tempfile
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile


ROOT = Path(__file__).resolve().parents[1]
TOP_FILES = ("pom.xml", "README.md", "compose.yaml", ".env.example", ".gitignore", ".gitattributes")
SOURCE_DIRS = ("src", "db", "ops", "docs")
TARGET = ROOT / "target"


def copy_source(root, stage):
    for name in TOP_FILES:
        shutil.copy2(root / name, stage / name)
    for name in SOURCE_DIRS:
        shutil.copytree(root / name, stage / name,
                        ignore=shutil.ignore_patterns("__pycache__", "*.pyc", "*.log"))


def archive_verified_build(stage, output):
    jar, = (stage / "target").glob("*.jar")
    entrypoint = "BOOT-INF/classes/com/assignment/chamnongdai/ChamNongDaiApplication.class"
    with ZipFile(jar) as binary:
        if binary.testzip() or entrypoint not in binary.namelist():
            raise ValueError("The application archive failed verification.")
    digest = hashlib.sha256(jar.read_bytes()).hexdigest()
    manifest = stage / "SHA256SUMS"
    manifest.write_text(f"{digest}  target/{jar.name}\n", encoding="ascii")
    files = [stage / name for name in TOP_FILES] + [jar, manifest]
    for name in SOURCE_DIRS:
        files.extend(path for path in (stage / name).rglob("*")
                     if path.is_file() and "__pycache__" not in path.parts and path.suffix != ".pyc")
    output.parent.mkdir(exist_ok=True, parents=True)
    with tempfile.TemporaryDirectory(prefix="verified-", dir=output.parent) as temp:
        archive = Path(temp) / output.name
        with ZipFile(archive, "w", ZIP_DEFLATED, compresslevel=6) as bundle:
            for path in sorted(files):
                bundle.write(path, path.relative_to(stage).as_posix())
        with ZipFile(archive) as bundle:
            if bundle.testzip() or hashlib.sha256(bundle.read("target/" + jar.name)).hexdigest() != digest:
                raise ValueError("The distribution archive failed verification.")
        shutil.copy2(jar, Path(temp) / jar.name)
        (Path(temp) / jar.name).replace(output.parent / jar.name)
        archive.replace(output)
    print(f"{jar.name} SHA-256 {digest}")
    print(f"Verified {len(files)} files in {output}", flush=True)


def package():
    TARGET.mkdir(exist_ok=True)
    maven = shutil.which("mvn")
    if not maven:
        raise SystemExit("Maven is required to build the release.")
    with tempfile.TemporaryDirectory(prefix="release-build-", dir=TARGET) as temp:
        stage = Path(temp)
        copy_source(ROOT, stage)
        with (TARGET / "packaged-release.log").open("w") as log:
            subprocess.run([maven, "--offline", "clean", "verify"], cwd=stage, stdout=log,
                           stderr=subprocess.STDOUT, check=True)
        archive_verified_build(stage, TARGET / "ChamNongDai-MVP.zip")


if __name__ == "__main__":
    package()
