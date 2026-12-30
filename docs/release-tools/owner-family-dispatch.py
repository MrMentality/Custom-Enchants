#!/usr/bin/env python3
"""Owner-operated sequential family release dispatch. Never choose an ambiguous latest run."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys

REPO = "MrMentality/Custom-Enchants"
API = f"repos/{REPO}"
API_VERSION = "2026-03-10"  # GitHub dispatch API returns the precise workflow_run_id.
FAMILIES = {
    "1.20": tuple(f"1.20.{p}" for p in range(1, 7)),
    "1.21": ("1.21", *(f"1.21.{p}" for p in range(1, 12))),
}
LEGACY_330 = frozenset(("1.20.1", "1.21.1", "1.21.11"))
HEX40 = re.compile(r"[0-9a-f]{40}")
HEX64 = re.compile(r"[0-9a-f]{64}")
SEMVER = re.compile(r"(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})\.(0|[1-9][0-9]{0,8})")


class Stop(RuntimeError):
    pass


def require(condition: bool, reason: str) -> None:
    if not condition:
        raise Stop(reason)


def stable_version(version: str) -> str:
    require(SEMVER.fullmatch(version) is not None, "Use an exact stable X.Y.Z version.")
    require(tuple(map(int, version.split("."))) >= (3, 3, 0), "Versions before 3.3.0 are not supported.")
    return version


def targets(family: str, version: str) -> tuple[str, ...]:
    stable_version(version)
    require(family in FAMILIES, "Family must be 1.20 or 1.21.")
    return tuple(mc for mc in FAMILIES[family] if version != "3.3.0" or mc not in LEGACY_330)


def jar_name(version: str, mc: str) -> str:
    return f"custom-enchants-{version}{'' if mc == '1.20.1' else '-mc' + mc}.jar"


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def gh_api(endpoint: str, *, payload: dict | None = None):
    command = ["gh", "api", "-H", f"X-GitHub-Api-Version: {API_VERSION}",
               "-H", "Accept: application/vnd.github+json"]
    data = None
    if payload is not None:
        command.extend(("--method", "POST", "--input", "-"))
        data = json.dumps(payload)
    command.append(endpoint)
    try:
        response = subprocess.run(command, input=data, text=True, capture_output=True, check=True)
    except (OSError, subprocess.CalledProcessError) as exc:
        # Never blindly retry a POST: GitHub may have accepted it before the local failure.
        action = "Dispatch may have been accepted; inspect Actions before another attempt." if payload is not None else "Inspect the authenticated gh session and API response."
        raise Stop(f"GitHub API request failed. {action}") from exc
    try:
        return json.loads(response.stdout)
    except json.JSONDecodeError as exc:
        reason = "Dispatch returned no unambiguous exact run ID; inspect Actions before another attempt." if payload is not None else "GitHub API response was not JSON."
        raise Stop(reason) from exc


def exact_commit(value: str) -> str:
    require(HEX40.fullmatch(value) is not None, "Provide a lowercase exact 40-character commit SHA.")
    return value


def family_tag(family: str, version: str) -> str:
    return f"v{version}-family-{family}"


def verify_tag(tag: str, commit: str) -> None:
    ref = gh_api(f"{API}/git/ref/tags/{tag}")
    require(ref.get("ref") == f"refs/tags/{tag}", "Unexpected Git tag reference.")
    obj = ref.get("object", {})
    seen: set[str] = set()
    for _ in range(8):
        sha = obj.get("sha", "")
        require(isinstance(sha, str) and HEX40.fullmatch(sha) is not None and sha not in seen,
                "Invalid or repeated Git tag object.")
        if obj.get("type") == "commit":
            require(sha == commit, "Published family tag does not resolve to the approved commit.")
            return
        require(obj.get("type") == "tag", "Family tag is not a commit or annotated tag.")
        seen.add(sha)
        resolved = gh_api(f"{API}/git/tags/{sha}")
        require(resolved.get("sha") == sha, "Annotated tag object mismatch.")
        obj = resolved.get("object", {})
    raise Stop("Annotated family tag nesting is too deep.")


def verify_draft_inputs(family: str, version: str, commit: str, ci_run_id: int) -> None:
    branch = f"mc/{family}"
    ref = gh_api(f"{API}/git/ref/heads/{branch}")
    require(ref.get("ref") == f"refs/heads/{branch}" and ref.get("object", {}).get("type") == "commit"
            and ref["object"].get("sha") == commit, "Family branch HEAD differs from the exact approved commit.")
    verify_tag(family_tag(family, version), commit)
    run = gh_api(f"{API}/actions/runs/{ci_run_id}")
    require(run.get("id") == ci_run_id and run.get("head_sha") == commit and run.get("head_branch") == branch
            and run.get("head_repository", {}).get("full_name") == REPO
            and run.get("repository", {}).get("full_name") == REPO
            and run.get("path") in (".github/workflows/ci.yml", f".github/workflows/ci.yml@refs/heads/{branch}")
            and run.get("run_attempt") == 1
            and run.get("event") in ("push", "workflow_dispatch") and run.get("status") == "completed"
            and run.get("conclusion") == "success", "CI run is not successful for the exact trusted family commit.")


def verify_publish_assets(directory: Path, family: str, version: str, commit: str) -> dict[str, str]:
    selected = targets(family, version)
    names = {jar_name(version, mc): mc for mc in selected}
    expected_entries = set(names) | {"SHA256SUMS", "CI-PROVENANCE.json"}
    require(directory.is_dir(), "Download reviewed family release assets into a fresh directory first.")
    entries = {p.name for p in directory.iterdir()}
    require(entries == expected_entries, "Unexpected, missing or additional local release assets.")
    require(all((directory / n).is_file() and not (directory / n).is_symlink() for n in entries),
            "Every release asset must be a regular file, not a symlink.")
    try:
        checksum_lines = (directory / "SHA256SUMS").read_text(encoding="ascii").splitlines()
    except (OSError, UnicodeError) as exc:
        raise Stop("Invalid SHA256SUMS.") from exc
    sums: dict[str, str] = {}
    for line in checksum_lines:
        m = re.fullmatch(r"([0-9a-f]{64})  ([A-Za-z0-9._-]+\.jar)", line)
        require(m is not None, "Invalid or unsafe checksum line.")
        digest, filename = m.groups()
        require(filename in names and filename not in sums, "Unexpected or duplicate checksum file.")
        sums[filename] = digest
    require(set(sums) == set(names), "Checksum set does not equal the complete expected family JAR set.")
    require(all(sha256(directory / n) == h for n, h in sums.items()), "Local JAR SHA-256 mismatch.")
    tag = family_tag(family, version)
    verify_tag(tag, commit)
    release = gh_api(f"{API}/releases/tags/{tag}")
    require(release.get("tag_name") == tag and release.get("draft") is False and release.get("prerelease") is False,
            "Family release must already be public and stable; publish the reviewed GitHub draft first.")
    assets = release.get("assets", [])
    remote: dict[str, dict] = {}
    for asset in assets:
        name = asset.get("name")
        require(name in expected_entries and name not in remote, "Unexpected or duplicate public release asset.")
        remote[name] = asset
    require(set(remote) == expected_entries, "Public release asset inventory mismatch.")
    for name in sorted(expected_entries):
        asset = remote[name]
        require(asset.get("state") == "uploaded" and asset.get("size") == (directory / name).stat().st_size
                and asset.get("digest") == "sha256:" + sha256(directory / name),
                f"Public release asset digest/size differs from reviewed local file: {name}.")
    return {names[n]: h for n, h in sums.items()}


def dispatch_and_watch(workflow: str, inputs: dict, job_name: str) -> int:
    result = gh_api(f"{API}/actions/workflows/{workflow}/dispatches", payload={"ref": "main", "inputs": inputs})
    run_id = result.get("workflow_run_id") if isinstance(result, dict) else None
    require(type(run_id) is int and run_id > 0,
            "Dispatch has no exact run ID; inspect Actions before another attempt. Do not retry blindly.")
    print(f"Exact dispatched run: https://github.com/{REPO}/actions/runs/{run_id}", flush=True)
    try:
        subprocess.run(["gh", "run", "watch", str(run_id), "--repo", REPO, "--exit-status"], check=True)
    except (OSError, subprocess.CalledProcessError) as exc:
        raise Stop(f"Run {run_id} did not complete successfully. Inspect this run; do not retry an uncertain publication.") from exc
    run = gh_api(f"{API}/actions/runs/{run_id}")
    jobs = gh_api(f"{API}/actions/runs/{run_id}/jobs?per_page=100")
    entries = jobs.get("jobs", [])
    require(run.get("id") == run_id and run.get("event") == "workflow_dispatch" and run.get("head_branch") == "main"
            and run.get("path") in (f".github/workflows/{workflow}", f".github/workflows/{workflow}@refs/heads/main")
            and run.get("repository", {}).get("full_name") == REPO
            and run.get("head_repository", {}).get("full_name") == REPO and run.get("status") == "completed"
            and run.get("conclusion") == "success" and jobs.get("total_count") == 1 and len(entries) == 1
            and entries[0].get("name") == job_name and entries[0].get("status") == "completed"
            and entries[0].get("conclusion") == "success", f"Run {run_id} is not a successful owner-authorized job (possibly skipped).")
    return run_id


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="mode", required=True)
    draft = sub.add_parser("draft", help="Dispatch one verified family DRAFT workflow.")
    publish = sub.add_parser("publish", help="Dispatch one or all reviewed family Modrinth uploads sequentially.")
    for command in (draft, publish):
        command.add_argument("--family", choices=FAMILIES, required=True)
        command.add_argument("--version", default="3.3.0")
        command.add_argument("--commit", required=True)
        command.add_argument("--owner-approved", action="store_true", help="Explicit authorization for this remote action/selected targets.")
    draft.add_argument("--ci-run-id", required=True, type=int)
    publish.add_argument("--assets-dir", required=True, type=Path)
    choose = publish.add_mutually_exclusive_group(required=True)
    choose.add_argument("--minecraft", help="Publish one exact selected target (an existing version is refused).")
    choose.add_argument("--all", action="store_true", help="Publish every selected family target sequentially (explicit approval required).")
    args = parser.parse_args(argv)
    try:
        require(args.owner_approved, "No external action without --owner-approved.")
        version = stable_version(args.version)
        commit = exact_commit(args.commit)
        selected = targets(args.family, version)
        if args.mode == "draft":
            require(args.ci_run_id > 0, "CI run ID must be positive.")
            verify_draft_inputs(args.family, version, commit, args.ci_run_id)
            rid = dispatch_and_watch("release-family-draft.yml", {"family": args.family, "version": version,
                                    "expected_commit": commit, "ci_run_id": str(args.ci_run_id),
                                    "owner_approved": True}, "draft")
            print(f"Draft workflow {rid} succeeded. Review and publish the GitHub draft manually before Modrinth.")
            return 0
        wanted = selected if args.all else (args.minecraft,)
        require(all(mc in selected for mc in wanted), "Target is not allowed for this family and stable version.")
        hashes = verify_publish_assets(args.assets_dir, args.family, version, commit)
        for mc in wanted:
            rid = dispatch_and_watch("publish-family-modrinth.yml", {"minecraft": mc, "version": version,
                                     "expected_commit": commit, "expected_jar_sha256": hashes[mc],
                                     "owner_approved": True}, "publish")
            print(f"{mc}: exact owner workflow {rid} succeeded.", flush=True)
        return 0
    except (Stop, OSError, ValueError, KeyError, TypeError, AttributeError) as exc:
        print(f"STOP: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
