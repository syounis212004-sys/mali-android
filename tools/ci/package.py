"""Package tracked sources; optionally include verified redistributable skills."""
import argparse, pathlib, subprocess, zipfile
root=pathlib.Path(__file__).resolve().parents[2]
p=argparse.ArgumentParser();p.add_argument("--with-skills",action="store_true");p.add_argument("--output",default="dist/Mali-V1.zip");a=p.parse_args()
out=root/a.output;out.parent.mkdir(parents=True,exist_ok=True)
paths=set(subprocess.check_output(["git","ls-files","-z"],cwd=root).decode().split("\0"))-{""}
if a.with_skills:
    subprocess.run(["python3","tools/skills/install.py","--check","--redistributable-only"],cwd=root,check=True)
    import json
    lock=json.loads((root/"skills/skills.lock.json").read_text())
    names={b.split("/")[0] for s in lock["sources"] if not s.get("localOnly") for _,b in s["paths"]}|{"licenses",".installed.json"}
    for n in names:
        x=root/".agents/skills"/n
        for f in ([x] if x.is_file() else x.rglob("*")):
            if f.is_file() and not f.is_symlink(): paths.add(f.relative_to(root).as_posix())
with zipfile.ZipFile(out,"w",zipfile.ZIP_DEFLATED) as z:
    for name in sorted(paths):
        f=root/name
        if f.is_file() and not f.is_symlink():
            if any(part in {".git",".gradle","build",".venv-graphify"} for part in f.relative_to(root).parts) or f.suffix.lower() in {".jks",".keystore",".db",".apk",".aab",".p12",".zip"} or f.name in {"local.properties",".env"}: continue
            z.write(f,name)
with zipfile.ZipFile(out) as z: assert z.testzip() is None
print(out)
