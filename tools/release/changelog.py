#!/usr/bin/env python3
"""Prepare CHANGELOG.md and the release notes for a version.

    python tools/release/changelog.py 2.0.1 --out build/release-notes.md [--repo owner/name] [--date 2026-12-15]

Full release (2.0.1):
 1. If CHANGELOG.md already has a section for the version (`## [2.0.1]`), that section is used.
 2. Otherwise, if `## [Unreleased]` has entries, they become the version's section (dated today) and a fresh empty
    `## [Unreleased]` is left on top. CHANGELOG.md is rewritten; the release workflow commits it.
 3. Otherwise the notes are written from the git commits since the previous full release tag.

Alpha / beta (2.0.1-alpha.2, 2.0.1-beta.3): CHANGELOG.md is not changed. The notes are the [Unreleased] entries (or,
when it is empty, the commits since the previous tag of any channel), marked as a test build.

The notes (changes, requirements, link to the full diff) are written to --out as Markdown; CurseForge and the GitHub
release both use them.
"""
import argparse
import datetime as dt
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import version as versions  # noqa: E402  (tools/release/version.py)

CHANGELOG = ROOT / "CHANGELOG.md"
SECTION = re.compile(r"^## \[(?P<name>[^\]]+)\](?P<rest>[^\n]*)\n", re.M)
REQUIREMENTS = ("**Requires:** Minecraft 1.21.1 with NeoForge 21.1.90 or newer and Java 21, on the server and on "
                "every player's client. Optional: LuckPerms, BlueMap, JourneyMap.")


def sections(text: str):
    """[(name, start, body_start, end)] for every `## [name]` heading."""
    found = list(SECTION.finditer(text))
    out = []
    for i, m in enumerate(found):
        end = found[i + 1].start() if i + 1 < len(found) else len(text)
        out.append((m.group("name"), m.start(), m.end(), end))
    return out


def section_body(text: str, name: str) -> str | None:
    for n, _start, body, end in sections(text):
        if n.lower() == name.lower():
            return text[body:end].strip()
    return None


def git(*args: str) -> str:
    try:
        return subprocess.run(["git", *args], cwd=ROOT, check=True, capture_output=True, text=True).stdout
    except (subprocess.CalledProcessError, FileNotFoundError):
        return ""


def previous_tag(version: str, full_only: bool) -> str | None:
    """The newest release tag older than `version` (only full releases when full_only)."""
    key = versions.sort_key(version)
    older = [p for p in versions.release_tags(versions.git_tags())
             if versions.sort_key(p["version"]) < key and (p["channel"] == "release" or not full_only)]
    return older[-1]["tag"] if older else None


def commit_notes(since: str | None) -> str:
    rng = f"{since}..HEAD" if since else "HEAD"
    lines = []
    for subject in git("log", "--no-merges", "--format=%s", rng).splitlines():
        s = subject.strip()
        if not s or "[skip ci]" in s or s.lower().startswith("chore(release)"):
            continue
        lines.append(f"- {s}")
    return "\n".join(lines) if lines else "- Maintenance build."


def move_unreleased(text: str, version: str, date: str) -> str:
    """[Unreleased] -> [version] - date, with a new empty [Unreleased] above it."""
    for n, start, body, end in sections(text):
        if n.lower() == "unreleased":
            entries = text[body:end].strip()
            new = f"## [Unreleased]\n\n## [{version}] - {date}\n\n{entries}\n\n"
            return text[:start] + new + text[end:].lstrip("\n")
    raise ValueError("CHANGELOG.md has no ## [Unreleased] section")


def main(argv=None) -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("version")
    ap.add_argument("--out", required=True)
    ap.add_argument("--repo", default="")
    ap.add_argument("--date", default=dt.date.today().isoformat())
    a = ap.parse_args(argv)

    info = versions.parse_full(a.version)
    full = info["channel"] == "release"
    text = CHANGELOG.read_text(encoding="utf-8")
    unreleased = section_body(text, "Unreleased") or ""

    if full:
        existing = section_body(text, a.version)
        if existing:
            changes = existing
        elif unreleased:
            changes = unreleased
            CHANGELOG.write_text(move_unreleased(text, a.version, a.date), encoding="utf-8")
        else:
            changes = commit_notes(previous_tag(a.version, full_only=True))
        since = previous_tag(a.version, full_only=True)
    else:
        changes = unreleased or commit_notes(previous_tag(a.version, full_only=False))
        since = previous_tag(a.version, full_only=False)

    parts = []
    if not full:
        parts.append(f"> **Test build ({info['channel']}).** It may still have bugs: back up your world first.\n")
    parts.append(changes.strip() + "\n")
    parts.append(REQUIREMENTS + "\n")
    if a.repo and since:
        parts.append(f"**Full list of changes:** https://github.com/{a.repo}/compare/{since}...v{a.version}\n")
    Path(a.out).parent.mkdir(parents=True, exist_ok=True)
    Path(a.out).write_text("\n".join(parts), encoding="utf-8")


if __name__ == "__main__":
    main()
