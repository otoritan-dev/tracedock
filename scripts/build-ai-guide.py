#!/usr/bin/env python3
"""Build the single-file AI guide packages from docs/ai-setup*.md.

The source of truth is docs/ai-setup.md (English) and docs/ai-setup.ja.md
(Japanese). This script turns each into one self-contained Markdown file in
docs/download/ that can be saved, sent by DM, or pasted into an AI assistant
without the rest of the repository:

- links to other files in the repository become absolute GitHub URLs
- screenshots become links (the AI does not need the images)
- a short note at the top says where the file came from

Usage:
    python scripts/build-ai-guide.py          # write docs/download/*
    python scripts/build-ai-guide.py --check  # exit 1 if the packages are out of date

Python 3.8+, standard library only.
"""
import pathlib
import re
import sys

REPO = "otoritan-dev/tracedock"
BLOB = f"https://github.com/{REPO}/blob/main/"
RAW = f"https://github.com/{REPO}/raw/main/"
ROOT = pathlib.Path(__file__).resolve().parent.parent
DOCS = ROOT / "docs"
OUT = DOCS / "download"

# source file -> package file
PACKAGES = {
    "ai-setup.md": "tracedock-ai-guide.md",
    "ai-setup.ja.md": "tracedock-ai-guide.ja.md",
}

NOTES = {
    "ai-setup.md": (
        "> **About this file**: the TraceDock guide for AI assistants (installing, using, troubleshooting, "
        "and getting problems to the developer) in one file. Give it to any AI assistant as it is, or send it "
        "to someone. Built from `docs/ai-setup.md` in {repo}. Latest version: {url}\n"
    ),
    "ai-setup.ja.md": (
        "> **このファイルについて**：TraceDock の AI アシスタント向けの手順書（入れ方・使い方・困った時・制作者に届ける）を "
        "1 ファイルにまとめたものです。そのまま AI アシスタントに渡すか、人に送ってください。"
        "{repo} の `docs/ai-setup.ja.md` から作成。最新版：{url}\n"
    ),
}

IMG = re.compile(r'<img src="([^"]+)" alt="([^"]*)"[^>]*>')
LINK = re.compile(r"\]\(([^)\s#]+)(#[^)\s]*)?\)")


def build(src_name: str) -> str:
    text = (DOCS / src_name).read_text(encoding="utf-8")
    image_word = "画像" if src_name.endswith(".ja.md") else "Image"

    def img(m):
        url = BLOB + "docs/" + m.group(1)
        return f"[{image_word}: {m.group(2)}]({url})"

    text = IMG.sub(img, text)

    def link(m):
        target, frag = m.group(1), m.group(2) or ""
        if re.match(r"^[a-z]+:", target):  # http:, https:, mailto: ...
            return m.group(0)
        if target in PACKAGES:  # the other language's guide -> its package
            return f"]({RAW}docs/download/{PACKAGES[target]}{frag})"
        path = (DOCS / target).resolve().relative_to(ROOT).as_posix()
        return f"]({BLOB}{path}{frag})"

    text = LINK.sub(link, text)

    # the note goes right after the title line
    title, rest = text.split("\n", 1)
    note = NOTES[src_name].format(repo=REPO, url=RAW + "docs/download/" + PACKAGES[src_name])
    return f"{title}\n\n{note}{rest}"


def main() -> int:
    check = "--check" in sys.argv[1:]
    stale = []
    OUT.mkdir(exist_ok=True)
    for src, dst in PACKAGES.items():
        out = build(src)
        path = OUT / dst
        if check:
            if not path.exists() or path.read_text(encoding="utf-8") != out:
                stale.append(path.relative_to(ROOT).as_posix())
        else:
            path.write_text(out, encoding="utf-8", newline="\n")
            print(f"wrote {path.relative_to(ROOT).as_posix()} ({len(out.encode('utf-8'))} bytes)")
    if stale:
        print("out of date (run scripts/build-ai-guide.py): " + ", ".join(stale))
        return 1
    if check:
        print("packages are up to date")
    return 0


if __name__ == "__main__":
    sys.exit(main())
