"""Writes ui/licenses.txt: everything that is shipped or downloaded, with its licence.

Usage: licenses.py MODELS_DIR, where the downloaded models lie with their own LICENSE files.
"""
import json, pathlib, subprocess, sys

here = pathlib.Path(__file__).resolve().parent
models = pathlib.Path(sys.argv[1])
meta = json.loads(subprocess.check_output(["cargo", "metadata", "--format-version", "1"], cwd=here))
crates = sorted({(p["name"], p["version"], p.get("license") or "see its source") for p in meta["packages"] if p.get("source")})
apache = next(f for p in meta["packages"] for f in pathlib.Path(p["manifest_path"]).parent.glob("LICENSE-APACHE")
              if "APPENDIX" in f.read_text(errors="replace"))


def text(path):
    return pathlib.Path(path).read_text(encoding="utf-8", errors="replace").strip()


parts = [
    ("Borya (McFriend), the Minecraft mod, by DoNila", text(here.parents[1] / "LICENSE")),
    ("This program and the engine of the voice", text(here.parent / "LICENSE")),
    ("Memory of the cat: ideas from Agents-Core, https://github.com/IEZhu/Agents, MIT License",
     "The journal of events, facts kept apart from guesses, promises and plans follow the design of Agents-Core. No code was copied."),
    ("Speech synthesis: Supertonic 3 by Supertone, https://huggingface.co/Supertone/supertonic-3",
     "The voice of Borya is a mix of two presets with a changed pitch and pace. The use restrictions of the licence below apply to everybody "
     "who uses this program.\n\n" + text(models / "supertonic-3" / "LICENSE")),
    ("Speech recognition: GigaAM v4 by Salute Developers", text(models / "gigaam-v4" / "LICENSE")),
    ("Local models: Gemma 4 E2B by Google and Qwen3.5 2B by Alibaba Cloud, both Apache License 2.0", "The text of the licence is below."),
    ("llama.cpp, runs the local model", text(next(models.glob("llama-*")) / "LICENSE")),
    ("sherpa-onnx (Apache License 2.0) and ONNX Runtime (MIT License), run the voice", "The texts of the licences are below."),
    ("Fabric Loader and Fabric API, Apache License 2.0", "They are downloaded from their publishers during the setup."),
    ("Rust libraries inside this program", "\n".join(f"{n} {v}: {l}" for n, v, l in crates)),
    ("Apache License 2.0", text(apache)),
]
rule = "=" * 72
(here / "ui" / "licenses.txt").write_text("\n\n".join(f"{rule}\n{title}\n{rule}\n\n{body}" for title, body in parts) + "\n", encoding="utf-8")
print(len(crates), "libraries")
