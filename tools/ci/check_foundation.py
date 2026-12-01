import json, pathlib, re
root=pathlib.Path(__file__).resolve().parents[2]
for p in ["AGENTS.md","CLAUDE.md","GEMINI.md","skills/README.md","docs/PROJECT_MEMORY.md",".github/workflows/ci.yml","tools/skills/install.py"]:
    assert (root/p).is_file(),p
lock=json.loads((root/"skills/skills.lock.json").read_text())
assert len(lock["sources"])==9
for s in lock["sources"]: assert re.fullmatch("[0-9a-f]{40}",s["sha"]),s
for p in (root/".agents/skills").glob("mali-*/SKILL.md"): assert p.read_text().startswith("---\nname:")
assert len(list((root/".agents/skills").glob("mali-*/SKILL.md")))==5
assert (root/"docs/superpowers/specs/2026-12-01-mali-design.md").stat().st_size>20000
assert (root/"docs/superpowers/plans/2026-12-01-mali-roadmap.md").stat().st_size>8000
print("Foundation structure verified; Android source/APK not tested by this check.")
