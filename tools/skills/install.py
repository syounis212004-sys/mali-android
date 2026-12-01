#!/usr/bin/env python3
"""Pinned development-only skill installer; never executes upstream scripts."""
import argparse, json, pathlib, shutil, subprocess, tempfile
ROOT = pathlib.Path(__file__).resolve().parents[2]
DEST = ROOT / ".agents/skills"
LOCK = json.loads((ROOT / "skills/skills.lock.json").read_text())
def entries(public):
    return [s for s in LOCK["sources"] if not (public and s.get("localOnly"))]
def expected(public):
    return sorted({b.split("/")[0] for s in entries(public) for a,b in s["paths"]})
def check(public):
    stamp = DEST / ".installed.json"
    if not stamp.is_file(): raise SystemExit("Missing installation manifest")
    installed = json.loads(stamp.read_text())
    for source in entries(public):
        if installed.get(source["repo"]) != source["sha"]: raise SystemExit("Wrong or missing pin: "+source["repo"])
    for name in expected(public):
        if not (DEST/name/"SKILL.md").is_file(): raise SystemExit("Missing skill: "+name)
    print("Verified", len(expected(public)), "pinned upstream skills (presence and manifest only)")
def install(public):
    DEST.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory() as work:
        work=pathlib.Path(work)
        stage=work/"stage"; stage.mkdir()
        licenses=stage/"licenses"; licenses.mkdir()
        for i,source in enumerate(entries(public)):
            repo=source["repo"]; sha=source["sha"]; checkout=work/str(i)
            subprocess.run(["git","init","-q",str(checkout)],check=True)
            subprocess.run(["git","-C",str(checkout),"fetch","--depth=1","https://github.com/"+repo+".git",sha],check=True)
            subprocess.run(["git","-C",str(checkout),"checkout","--detach","FETCH_HEAD"],check=True)
            actual=subprocess.check_output(["git","-C",str(checkout),"rev-parse","HEAD"],text=True).strip()
            if actual!=sha: raise RuntimeError("Pin mismatch "+repo)
            for a,b in source["paths"]:
                src=checkout/a; dst=stage/b
                if not src.resolve().is_relative_to(checkout.resolve()): raise RuntimeError("Escaping skill path")
                if src.is_dir(): shutil.copytree(src,dst,dirs_exist_ok=True,symlinks=True)
                else:
                    dst.parent.mkdir(parents=True,exist_ok=True); shutil.copy2(src,dst)
            if source.get("license"): shutil.copy2(checkout/source["license"],licenses/(repo.replace("/","_")+".txt"))
        for name in expected(public):
            if not (stage/name/"SKILL.md").is_file(): raise RuntimeError("Missing "+name)
        for path in stage.rglob("*"):
            if path.is_symlink() and not path.resolve().is_relative_to(stage.resolve()): raise RuntimeError("External skill symlink: "+str(path))
        for path in stage.iterdir():
            target=DEST/path.name
            if target.exists(): shutil.rmtree(target)
            shutil.copytree(path,target,symlinks=True)
        (DEST/".installed.json").write_text(json.dumps({s["repo"]:s["sha"] for s in entries(public)},indent=2))
    for alias in (ROOT/".claude/skills",ROOT/".codex/skills"):
        alias.mkdir(parents=True,exist_ok=True)
        for p in DEST.iterdir():
            if not (p/"SKILL.md").is_file(): continue
            link=alias/p.name
            if link.is_symlink(): link.unlink()
            if not link.exists(): link.symlink_to("../../.agents/skills/"+p.name,target_is_directory=True)
    check(public)
if __name__=="__main__":
    p=argparse.ArgumentParser(); p.add_argument("--check",action="store_true"); p.add_argument("--redistributable-only",action="store_true"); args=p.parse_args()
    (check if args.check else install)(args.redistributable_only)
