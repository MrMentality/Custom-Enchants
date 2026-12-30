#!/usr/bin/env python3
"""Stage only a checksum-verified family snapshot, with an alternate-index dry run."""
from __future__ import annotations

import hashlib
import os
from pathlib import Path, PurePosixPath
import re
import subprocess
import sys
import tempfile


class Stop(RuntimeError):
    pass


def require(condition: bool, message: str) -> None:
    if not condition:
        raise Stop(message)


def git(*args: str, data: bytes | None = None, env: dict | None = None) -> bytes:
    return subprocess.check_output(["git", *args], input=data, stderr=None, env=env)


def names(raw: bytes) -> set[str]:
    return set(raw.decode("utf-8").rstrip("\0").split("\0")) - {""}


def manifest(path: Path, root: Path) -> dict[str, str]:
    result = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        m = re.fullmatch(r"([0-9a-f]{64})  (?:\./)?(.+)", line)
        require(m is not None, "Invalid source checksum manifest line.")
        digest, name = m.groups()
        p = PurePosixPath(name)
        require(not p.is_absolute() and not any(x in ("", ".", "..", ".git") for x in name.split("/")),
                f"Unsafe manifest path: {name}")
        require(name not in result, f"Duplicate manifest path: {name}")
        source = root / name
        require(source.is_file() and not source.is_symlink() and source.resolve().is_relative_to(root),
                f"Missing or unsafe source file: {name}")
        require(hashlib.sha256(source.read_bytes()).hexdigest() == digest, f"Source mismatch: {name}")
        result[name] = digest
    require(bool(result), "Empty source manifest.")
    return result


def stage(expected: set[str], tracked: set[str], root: Path, env: dict | None = None) -> str:
    removed = tracked - expected
    for name in sorted(removed):
        path = root / name
        require(not path.exists() and not path.is_symlink(), f"Unexpected tracked path (preserved): {name}")
    paths = sorted(expected | removed)
    git("--literal-pathspecs", "add", "--all", "--pathspec-from-file=-", "--pathspec-file-nul",
        data=("\0".join(paths) + "\0").encode(), env=env)
    require(names(git("ls-files", "-z", env=env)) == expected, "Git index inventory differs from manifest.")
    return git("write-tree", env=env).decode().strip()


def main(argv: list[str] | None = None) -> int:
    args = sys.argv[1:] if argv is None else argv
    try:
        require(len(args) == 2, "Usage: owner-family-stage.py MANIFEST EXPECTED_TREE")
        checksum_file, expected_tree = Path(args[0]), args[1]
        require(re.fullmatch(r"[0-9a-f]{40}", expected_tree) is not None, "Invalid expected source tree.")
        require(not os.environ.get("GIT_INDEX_FILE"), "Unset GIT_INDEX_FILE before staging.")
        root = Path(git("rev-parse", "--show-toplevel").decode().strip()).resolve()
        require(Path.cwd().resolve() == root, "Run from repository root.")
        require(not git("ls-files", "--unmerged", "-z"), "Unmerged paths are preserved; resolve them first.")
        expected = manifest(checksum_file, root)
        head_names = names(git("ls-tree", "-r", "--name-only", "-z", "HEAD"))
        tracked = names(git("ls-files", "-z"))
        for name in sorted((head_names | tracked) - expected.keys()):
            p = root / name
            require(not p.exists() and not p.is_symlink(), f"Unexpected tracked path (preserved): {name}")
        # Verify the exact git tree (including executable bits) without changing the existing index.
        with tempfile.TemporaryDirectory(prefix="ce-family-index-") as directory:
            env = dict(os.environ, GIT_INDEX_FILE=str(Path(directory) / "index"))
            git("read-tree", "HEAD", env=env)
            actual = stage(set(expected), head_names, root, env)
            require(actual == expected_tree, f"Dry-run source tree {actual} != validated tree {expected_tree}. Existing index unchanged.")
        require(manifest(checksum_file, root) == expected, "Source changed after dry run; existing index unchanged.")
        require(names(git("ls-files", "-z")) == tracked, "Index inventory changed during dry run; stop.")
        actual = stage(set(expected), tracked, root)
        require(actual == expected_tree, f"Staged tree {actual} != validated tree {expected_tree}; inspect index, do not commit.")
        print("VERIFIED FAMILY SOURCE TREE:", actual)
        return 0
    except (Stop, OSError, UnicodeError, subprocess.SubprocessError) as exc:
        print(f"STOP: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
