"""Inspect the Git index or verify an exported community archive against its file manifest."""
import argparse
import hashlib
import json
import re
import subprocess
from pathlib import Path
from zipfile import ZipFile

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--candidate-zip", type=Path)
parser.add_argument("--manifest", type=Path)
options = parser.parse_args()
if bool(options.candidate_zip) != bool(options.manifest):
    parser.error("--candidate-zip and --manifest must be provided together")
errors = []
files = []
if options.candidate_zip:
    rows = json.loads(options.manifest.read_text(encoding="utf-8"))
    expected = {r["path"]: r["sha256"] for r in rows if r["disposition"] == "review"}
    if len({r["path"] for r in rows}) != len(rows) or any(r["disposition"] not in {"review", "hold-geodata"} for r in rows):
        raise SystemExit("Invalid candidate manifest")
    with ZipFile(options.candidate_zip) as archive:
        names = archive.namelist()
        if set(names) != set(expected) or len(names) != len(expected):
            raise SystemExit("Archive members do not match the reviewed file list")
        for member in archive.infolist():
            name = member.filename
            if any(part in {"", ".", ".."} for part in name.split("/")) or ":" in name or "\\" in name:
                raise SystemExit("Invalid archive path")
            if member.file_size >= 50 * 1024 * 1024:
                raise SystemExit("Oversized archive member: " + name)
            if hashlib.sha256(archive.read(name)).hexdigest() != expected[name]:
                raise SystemExit("Archive content changed: " + name)
        package = json.loads(archive.read("Wanfo-Cloud-Vue/package.json"))
        lock = json.loads(archive.read("Wanfo-Cloud-Vue/package-lock.json"))
    entries = ["archive\t" + name for name in names]
else:
    entries = subprocess.check_output(["git", "ls-files", "--stage", "-z"], cwd=root).decode("utf-8").split("\0")
    package = json.loads((root / "Wanfo-Cloud-Vue/package.json").read_text(encoding="utf-8"))
    lock = json.loads((root / "Wanfo-Cloud-Vue/package-lock.json").read_text(encoding="utf-8"))
for entry in entries:
    if not entry:
        continue
    metadata, name = entry.split("\t", 1)
    files.append(name)
    if metadata.startswith("160000 "):
        errors.append(f"Embedded Git repository: {name}")
    if re.search(r"(^|/)(\.local[^/]*|node_modules|target|dist|logs|ruoyi-nacos-config)(/|$)", name):
        errors.append(f"Local/generated content: {name}")
    if name.endswith((".jks", ".keystore", ".p12", ".pfx", ".pem", ".key", ".log", ".dump")):
        errors.append(f"Private/runtime artifact: {name}")
    if name.startswith("deploy/config/") and name.endswith(".yml") or name == "deploy/.env":
        errors.append(f"Real deployment config: {name}")
    path = root / name
    if not options.candidate_zip and path.is_file() and path.stat().st_size >= 50 * 1024 * 1024:
        errors.append(f"Oversized source file: {name}")
for required in ["万佛数据平台项目说明.md", "LICENSE", "NOTICE.md", "Wanfo-Cloud/pom.xml", "Wanfo-Cloud-Vue/package-lock.json", "docs/快速启动说明.md", "docs/部署说明.md"]:
    if required not in files:
        errors.append(f"Missing publication file: {required}")
if lock["packages"][""]["dependencies"] != package["dependencies"]:
    errors.append("Dependency lock does not match package.json")
if errors:
    raise SystemExit("\n".join(errors))
print(f"Release contents passed: {len(files)} files checked in {'candidate archive' if options.candidate_zip else 'Git index'}.")
