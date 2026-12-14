#!/usr/bin/env python3
"""Read, set or bump the mod version, and work out the next release version from the git tags.

The base version lives in one place: `mod_version` in gradle.properties (MAJOR.MINOR.PATCH, e.g. 1.5.0). A release
adds a channel to it:

    alpha   -> 1.5.0-alpha.1, 1.5.0-alpha.2, ...   (tag v1.5.0-alpha.2)
    beta    -> 1.5.0-beta.1,  1.5.0-beta.2,  ...   (tag v1.5.0-beta.2)
    release -> 1.5.0                               (tag v1.5.0, no number)

Alpha and beta numbers count separately and start again at 1 for every new base version. A build without a channel
is a development build: 1.5.0-dev.

Which base version the next release uses ("the base"): the highest of
  - mod_version,
  - the base of any alpha / beta line that has no full release yet (e.g. v1.6.0-beta.2 is tagged, v1.6.0 is not),
and if that base already has a full release (v1.5.0 is tagged), the next patch (1.5.1). So after 1.5.0 is released,
the next push offers 1.5.1-alpha.1 / 1.5.1-beta.1 / 1.5.1 without anyone editing mod.properties; a full release
writes the new mod_version back. Raise mod_version yourself (or use `bump`) to start a minor or major version.

    python tools/release/version.py get                    -> 1.5.0  (mod_version)
    python tools/release/version.py set 1.6.0
    python tools/release/version.py bump patch             -> 1.5.0 -> 1.5.1   (minor -> 1.6.0, major -> 2.0.0)
    python tools/release/version.py full beta 3            -> 1.5.0-beta.3
    python tools/release/version.py next beta [--bump minor] [--tags-file F]
                                                           -> 1.5.1-beta.1 (from the tags in git, or in file F)
    python tools/release/version.py plan [--bump B] [--tags-file F] [--github-output FILE]
                                                           -> JSON: the base and all three candidates
    python tools/release/version.py split 1.5.0-beta.3     -> 1.5.0 beta 3
    python tools/release/version.py parse-tag v1.5.0-beta.3 -> JSON: {"base": "1.5.0", "channel": "beta", ...}
"""
import json
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PROPS = ROOT / "gradle.properties"
BADGE_FILES = [ROOT / "README.md", ROOT / "docs" / "MARKETPLACES.md"]
SEMVER = re.compile(r"^(\d+)\.(\d+)\.(\d+)(?:-([0-9A-Za-z.-]+))?$")
BASE = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")
LINE = re.compile(r"^mod_version=(.*)$", re.M)
# shields.io static badge: .../badge/version-0.5.0-<colour>  (a "-" in the version is written "--" for shields.io)
BADGE = re.compile(r"(img\.shields\.io/badge/version-)((?:[0-9A-Za-z.]|--)+)(-[0-9a-fA-F]{6})")

CHANNELS = ("alpha", "beta", "release")
PRERELEASE = ("alpha", "beta")
# a release tag: v1.5.0, v1.5.0-alpha.2, v1.5.0-beta.3. Anything else (v0.5.0-rc1, nightly, ...) is ignored.
TAG = re.compile(r"^v(?P<base>\d+\.\d+\.\d+)(?:-(?P<channel>alpha|beta)\.(?P<number>[1-9]\d*))?$")
FULL = re.compile(r"^(?P<base>\d+\.\d+\.\d+)(?:-(?P<channel>alpha|beta|dev)(?:\.(?P<number>[1-9]\d*))?)?$")


# --------------------------------------------------------------------------------------------- mod_version itself

def get() -> str:
    m = LINE.search(PROPS.read_text(encoding="utf-8"))
    if not m:
        sys.exit("mod_version not found in gradle.properties")
    v = m.group(1).strip()
    if not SEMVER.match(v):
        sys.exit(f"mod_version '{v}' is not a MAJOR.MINOR.PATCH version")
    return v


def set_version(v: str) -> None:
    if not SEMVER.match(v):
        sys.exit(f"'{v}' is not a MAJOR.MINOR.PATCH version")
    text = PROPS.read_text(encoding="utf-8")
    PROPS.write_text(LINE.sub(f"mod_version={v}", text, count=1), encoding="utf-8")
    for f in BADGE_FILES:
        if f.exists():
            t = f.read_text(encoding="utf-8")
            f.write_text(BADGE.sub(lambda m: m.group(1) + v.replace("-", "--") + m.group(3), t), encoding="utf-8")


def bumped(v: str, part: str) -> str:
    """1.5.0 + patch -> 1.5.1, minor -> 1.6.0, major -> 2.0.0, none -> 1.5.0 (any pre-release suffix is dropped)."""
    m = SEMVER.match(v)
    if not m:
        raise ValueError(f"'{v}' is not a MAJOR.MINOR.PATCH version")
    major, minor, patch = int(m.group(1)), int(m.group(2)), int(m.group(3))
    if part == "major":
        major, minor, patch = major + 1, 0, 0
    elif part == "minor":
        minor, patch = minor + 1, 0
    elif part == "patch":
        patch += 1
    elif part not in ("none", "", None):
        raise ValueError("bump what? none, patch, minor or major")
    return f"{major}.{minor}.{patch}"


def bump(part: str) -> str:
    try:
        v = bumped(get(), part)
    except ValueError as e:
        sys.exit(str(e))
    set_version(v)
    return v


# ------------------------------------------------------------------------------------------ full versions and tags

def base_key(base: str) -> tuple[int, int, int]:
    m = BASE.match(base)
    if not m:
        raise ValueError(f"'{base}' is not a MAJOR.MINOR.PATCH version")
    return int(m.group(1)), int(m.group(2)), int(m.group(3))


def full_version(base: str, channel: str | None = None, number: int | None = None) -> str:
    """1.5.0 + beta + 3 -> 1.5.0-beta.3 ; release -> 1.5.0 ; no channel -> 1.5.0-dev (the jar name a local build gets)."""
    base_key(base)
    if channel in (None, "", "dev"):
        return f"{base}-dev"
    if channel == "release":
        return base
    if channel not in PRERELEASE:
        raise ValueError(f"unknown channel '{channel}' (alpha, beta or release)")
    if not isinstance(number, int) or number < 1:
        raise ValueError(f"{channel} needs a number of 1 or more")
    return f"{base}-{channel}.{number}"


def parse_full(version: str) -> dict:
    """'1.5.0-beta.3' -> {'base': '1.5.0', 'channel': 'beta', 'number': 3} ; '1.5.0' -> channel 'release'."""
    m = FULL.match(version.strip())
    if not m:
        raise ValueError(f"'{version}' is not a release version (2.0.0, 2.0.0-alpha.N, 1.5.0-beta.N, 1.5.0-dev)")
    ch = m.group("channel") or "release"
    if ch in PRERELEASE and not m.group("number"):
        raise ValueError(f"'{version}': {ch} needs a number")
    return {"base": m.group("base"), "channel": ch,
            "number": int(m.group("number")) if m.group("number") else None}


def parse_tag(tag: str) -> dict | None:
    """'v1.5.0-beta.3' -> {'tag', 'version', 'base', 'channel', 'number'} ; None for tags that aren't releases."""
    m = TAG.match(tag.strip())
    if not m:
        return None
    ch = m.group("channel") or "release"
    n = int(m.group("number")) if m.group("number") else None
    return {"tag": tag.strip(), "version": tag.strip()[1:], "base": m.group("base"), "channel": ch, "number": n}


def sort_key(version: str) -> tuple:
    """Semantic-version order: 1.5.0-alpha.9 < 1.5.0-beta.1 < 1.5.0 < 1.5.1-alpha.1 (dev sorts before alpha)."""
    p = parse_full(version)
    rank = {"dev": 0, "alpha": 1, "beta": 2, "release": 3}[p["channel"]]
    return base_key(p["base"]) + (rank, p["number"] or 0)


def release_tags(tags) -> list[dict]:
    """The release tags among `tags`, oldest first."""
    out = [p for p in (parse_tag(t) for t in tags) if p]
    return sorted(out, key=lambda p: sort_key(p["version"]))


def effective_base(mod_version: str, tags, bump_part: str = "none") -> str:
    """The base version the next release uses (see the top of this file)."""
    base = bumped(mod_version, bump_part)           # also drops any old-style "-beta.1" suffix from mod_version
    parsed = release_tags(tags)
    released = {p["base"] for p in parsed if p["channel"] == "release"}
    open_lines = [p["base"] for p in parsed if p["channel"] != "release" and p["base"] not in released]
    candidates = [base] + open_lines
    base = max(candidates, key=base_key)
    while base in released:
        base = bumped(base, "patch")
    return base


def next_number(base: str, channel: str, tags) -> int | None:
    """Next alpha / beta number for the base (1 when there is none yet); None for a full release."""
    if channel == "release":
        return None
    if channel not in PRERELEASE:
        raise ValueError(f"unknown channel '{channel}'")
    nums = [p["number"] for p in release_tags(tags) if p["base"] == base and p["channel"] == channel]
    return max(nums, default=0) + 1


def next_version(mod_version: str, channel: str, tags, bump_part: str = "none") -> dict:
    base = effective_base(mod_version, tags, bump_part)
    n = next_number(base, channel, tags)
    v = full_version(base, channel, n)
    return {"version": v, "tag": f"v{v}", "base": base, "channel": channel, "number": n,
            "prerelease": channel != "release", "mod_version": mod_version,
            "base_changed": base != mod_version}


def plan(mod_version: str, tags, bump_part: str = "none") -> dict:
    """Everything the workflow shows before asking which channel to publish."""
    out = {"mod_version": mod_version, "bump": bump_part or "none",
           "base": effective_base(mod_version, tags, bump_part)}
    out["base_changed"] = out["base"] != mod_version
    for ch in CHANNELS:
        nv = next_version(mod_version, ch, tags, bump_part)
        out[ch] = nv["version"]
        out[f"{ch}_number"] = nv["number"]
    rel = release_tags(tags)
    out["latest_tag"] = rel[-1]["tag"] if rel else None
    full = [p for p in rel if p["channel"] == "release"]
    out["latest_release_tag"] = full[-1]["tag"] if full else None
    return out


def git_tags() -> list[str]:
    try:
        out = subprocess.run(["git", "tag", "--list", "v*"], cwd=ROOT, check=True, capture_output=True,
                             text=True).stdout
    except (subprocess.CalledProcessError, FileNotFoundError):
        return []
    return [t for t in out.splitlines() if t.strip()]


# ------------------------------------------------------------------------------------------------------------ CLI

def _opt(args: list[str], name: str, default=None):
    if name in args:
        i = args.index(name)
        if i + 1 >= len(args):
            sys.exit(f"{name} needs a value")
        val = args[i + 1]
        del args[i:i + 2]
        return val
    return default


def _tags(args: list[str]) -> list[str]:
    f = _opt(args, "--tags-file")
    if f is None:
        return git_tags()
    return [t.strip() for t in Path(f).read_text(encoding="utf-8").splitlines() if t.strip()]


def _github_output(path: str | None, data: dict) -> None:
    if not path:
        return
    with open(path, "a", encoding="utf-8") as fh:
        for k, v in data.items():
            if isinstance(v, bool):
                v = str(v).lower()
            fh.write(f"{k}={'' if v is None else v}\n")


def main(argv: list[str]) -> None:
    args = list(argv)
    cmd = args.pop(0) if args else "get"
    try:
        if cmd == "get":
            print(get())
        elif cmd == "set" and len(args) == 1:
            set_version(args[0])
            print(get())
        elif cmd == "bump" and len(args) == 1:
            print(bump(args[0]))
        elif cmd == "full" and len(args) in (1, 2):
            print(full_version(get(), args[0], int(args[1]) if len(args) == 2 else None))
        elif cmd in ("next", "plan"):
            bump_part = _opt(args, "--bump", "none")
            out_file = _opt(args, "--github-output")
            mod_version = _opt(args, "--mod-version") or get()
            tags = _tags(args)
            if cmd == "next":
                if len(args) != 1 or args[0] not in CHANNELS:
                    sys.exit("next alpha|beta|release [--bump none|patch|minor|major] [--tags-file F]")
                data = next_version(mod_version, args[0], tags, bump_part)
                _github_output(out_file, data)
                print(data["version"])
            else:
                data = plan(mod_version, tags, bump_part)
                _github_output(out_file, data)
                print(json.dumps(data, indent=2))
        elif cmd == "split" and len(args) == 1:
            f = parse_full(args[0])
            print(f["base"], f["channel"], f["number"] or "")
        elif cmd == "parse-tag" and len(args) == 1:
            print(json.dumps(parse_tag(args[0])))
        else:
            sys.exit(__doc__)
    except ValueError as e:
        sys.exit(f"version.py: {e}")


if __name__ == "__main__":
    main(sys.argv[1:])
