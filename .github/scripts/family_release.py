#!/usr/bin/env python3
"""Owner-dispatched family release guards. Never invoke a source branch's executable code."""
from __future__ import annotations

import argparse
import hashlib
import io
import json
import math
import os
from pathlib import Path
import re
import shutil
import stat
import subprocess
import sys
import tempfile
import urllib.parse
import xml.etree.ElementTree as ET
import zipfile

from release_draft import (
    ROOT, REPO, OWNER, WORKFLOW, REQUIRED_STEPS, MAX_BYTES, Refused, ApiError,
    GitHub, current_branch, exact_owner_tag, git_bytes, require, sha256,
)
from publish_modrinth import (
    PROJECT, SLUG, TITLE, DEPS, Modrinth, download_asset, payload, verify_created,
)

SCRIPTS = Path(__file__).resolve().parent
TRUST = SCRIPTS / "family-trusted"
NOTES = SCRIPTS / "family-notes"
FAMILIES = {
    "1.20": tuple(f"1.20.{n}" for n in range(1, 7)),
    "1.21": ("1.21",) + tuple(f"1.21.{n}" for n in range(1, 12)),
}
PRESERVED_330 = frozenset({"1.20.1", "1.21.1", "1.21.11"})
LEGACY_TAGS_330 = frozenset({"v3.3.0", "v3.3.0-mc1.21.1", "v3.3.0-mc1.21.11"})
SHA1_RE = re.compile(r"[0-9a-f]{40}")
SHA256_RE = re.compile(r"[0-9a-f]{64}")
STABLE = re.compile(r"(?:0|[1-9]\d{0,8})\.(?:0|[1-9]\d{0,8})\.(?:0|[1-9]\d{0,8})")
PROVENANCE_NAME = "CI-PROVENANCE.json"
SUMS_NAME = "SHA256SUMS"
GT_PATH = "reports/gametest/results.xml"
SMOKE_PATH = "dedicated-server-smoke/logs/latest.log"
UNIT_RE = re.compile(r"test-results/test/TEST-[A-Za-z0-9_.$-]+\.xml")
MAX_FILES = 4096
MAX_XML = 4 * 1024 * 1024
MAX_LOG = 16 * 1024 * 1024
SWORD_OVERLAYS = (
    "glow_strike.json", "poison_blade.json", "sculk_bloom.json", "xp_syphon.json",
)
REQUIRED_STEPS = REQUIRED_STEPS | {
    "Checkout", "Resolve dependencies", "List release artifacts and hashes",
    "Resolve release artifact metadata",
}


def positive_int(x):
    return type(x) is int and x > 0


def stable_version(version):
    require(isinstance(version, str) and STABLE.fullmatch(version), "Invalid stable release version")
    require(tuple(map(int, version.split("."))) >= (3, 3, 0), "Earlier releases are immutable")
    return version


def authorized(env):
    require(
        env.get("GITHUB_REPOSITORY") == REPO
        and env.get("GITHUB_EVENT_NAME") == "workflow_dispatch"
        and env.get("GITHUB_REF") == "refs/heads/main",
        "Use the central main workflow in the owner repository",
    )
    require(
        env.get("GITHUB_ACTOR") == OWNER
        and env.get("TRIGGERING_ACTOR") == OWNER
        and env.get("OWNER_APPROVED") == "true",
        "Explicit owner dispatch and approval are required",
    )


def plan(env, mode):
    authorized(env)
    version = stable_version(env.get("RELEASE_VERSION", ""))
    commit = env.get("EXPECTED_COMMIT", "")
    require(SHA1_RE.fullmatch(commit), "Invalid approved source commit SHA")
    mc = env.get("RELEASE_MC", "") if mode.startswith("publish") else None
    if mc is None:
        family = env.get("RELEASE_FAMILY", "")
        require(family in FAMILIES, "Unsupported family")
        run = env.get("CI_RUN_ID", "")
        require(re.fullmatch(r"[1-9]\d{0,19}", run), "Invalid exact CI run ID")
        run = int(run)
    else:
        family = next((f for f, targets in FAMILIES.items() if mc in targets), None)
        require(family in FAMILIES, "Unsupported exact Minecraft version")
        run = None
    tag = f"v{version}-family-{family}"
    require(tag not in LEGACY_TAGS_330, "Legacy release tag is immutable")
    targets = FAMILIES[family]
    publishable = tuple(m for m in targets if version != "3.3.0" or m not in PRESERVED_330)
    p = dict(family=family, branch=f"mc/{family}", version=version, sha=commit,
             tag=tag, run=run, targets=targets, publishable=publishable)
    if mc is not None:
        require(mc in publishable, "This published legacy 3.3.0 Minecraft target must remain untouched")
        digest = env.get("EXPECTED_JAR_SHA256", "")
        require(SHA256_RE.fullmatch(digest), "Invalid approved JAR SHA-256")
        p.update(mc=mc, digest=digest, number=f"{version}-mc{mc}", jar=jar_name(version, mc))
    return p


def java_for(mc):
    return 17 if mc in FAMILIES["1.20"][:4] else 21


def jar_name(version, mc):
    return f"custom-enchants-{version}{'' if mc == '1.20.1' else '-mc' + mc}.jar"


def artifact_names(p):
    return {
        mc: (f"custom-enchants-{p['version']}-mc{mc}-java{java_for(mc)}",
             f"validation-evidence-mc{mc}")
        for mc in p["targets"]
    }


def published_names(p):
    return {jar_name(p["version"], mc) for mc in p["publishable"]} | {SUMS_NAME, PROVENANCE_NAME}


def unique_json(data):
    def pairs(items):
        result = {}
        for k, v in items:
            require(k not in result, "Duplicate JSON key")
            result[k] = v
        return result
    return json.loads(data, object_pairs_hook=pairs)


def validated_run(api, p):
    workflow = api.get("/actions/workflows/ci.yml")
    run = api.get(f"/actions/runs/{p['run']}")
    require(
        workflow.get("path") == WORKFLOW and positive_int(workflow.get("id"))
        and run.get("workflow_id") == workflow["id"]
        and run.get("path") in (WORKFLOW, WORKFLOW + "@refs/heads/" + p["branch"]),
        "Run is not this repository's CI workflow",
    )
    require(
        run.get("id") == p["run"] and run.get("event") in ("push", "workflow_dispatch")
        and run.get("status") == "completed" and run.get("conclusion") == "success"
        and run.get("head_sha") == p["sha"] and run.get("head_branch") == p["branch"]
        and run.get("repository", {}).get("full_name") == REPO
        and run.get("head_repository", {}).get("full_name") == REPO,
        "CI run is not successful for the exact approved repository, family branch and commit",
    )
    require(type(run.get("run_attempt")) is int and run["run_attempt"] == 1,
            "Use a fresh first-attempt CI run; rerun artifacts are ambiguous")
    jobs = api.pages(f"/actions/runs/{p['run']}/attempts/1/jobs", "jobs")
    expected = {f"validate ({mc})": mc for mc in p["targets"]}
    require(len(jobs) == len(expected) and {j.get("name") for j in jobs} == set(expected),
            "CI must contain exactly the full family matrix, including preserved legacy targets")
    ids = {}
    for job in jobs:
        mc = expected[job["name"]]
        require(
            job.get("status") == "completed" and job.get("conclusion") == "success"
            and job.get("head_sha") == p["sha"] and positive_int(job.get("id")),
            f"CI job failed or has wrong identity: {mc}",
        )
        steps = job.get("steps", [])
        require(isinstance(steps, list), "Unexpected CI job steps")
        for name in REQUIRED_STEPS:
            matches = [s for s in steps if s.get("name") == name]
            require(len(matches) == 1 and matches[0].get("status") == "completed"
                    and matches[0].get("conclusion") == "success",
                    f"Missing or unsuccessful CI gate: {mc} / {name}")
        ids[mc] = job["id"]
    require(len(set(ids.values())) == len(ids), "Duplicate CI job identity")
    return ids


def exact_artifacts(api, p):
    artifacts = api.pages(f"/actions/runs/{p['run']}/artifacts", "artifacts")
    expected = {name for pair in artifact_names(p).values() for name in pair}
    require(len(artifacts) == len(expected) and {a.get("name") for a in artifacts} == expected,
            "Missing, duplicate or unexpected release/evidence artifact; full successful matrix required")
    result = {}
    for a in artifacts:
        run = a.get("workflow_run") or {}
        require(
            a.get("expired") is False and positive_int(a.get("id"))
            and positive_int(a.get("size_in_bytes")) and a["size_in_bytes"] <= MAX_BYTES
            and run.get("id") == p["run"] and run.get("head_sha") == p["sha"]
            and run.get("head_branch") == p["branch"]
            and re.fullmatch(r"sha256:[0-9a-f]{64}", a.get("digest") or ""),
            f"Invalid artifact provenance, size, expiry or digest: {a.get('name')}",
        )
        # Persist only non-secret identity fields; no signed URLs or headers.
        result[a["name"]] = {k: a[k] for k in ("id", "name", "digest", "size_in_bytes")}
    require(len({x["id"] for x in result.values()}) == len(result), "Duplicate artifact ID")
    return result


def safe_zip(data, *, limit=MAX_BYTES):
    require(0 < len(data) <= limit, "Archive size outside allowed bounds")
    archive = zipfile.ZipFile(io.BytesIO(data))
    try:
        infos = archive.infolist()
        require(0 < len(infos) <= MAX_FILES, "Archive entry count outside allowed bounds")
        names = [e.filename.rstrip("/") if e.is_dir() else e.filename for e in infos]
        require(len(names) == len(set(names)), "Duplicate archive paths")
        require(sum(e.file_size for e in infos) <= limit, "Archive expansion limit exceeded")
        for e, name in zip(infos, names):
            require(
                name and not any(part in {"", ".", ".."} for part in name.split("/"))
                and not any(c in name for c in ("\\", ":", "\x00"))
                and not e.flag_bits & 1
                and stat.S_IFMT(e.external_attr >> 16) in (0, stat.S_IFREG, stat.S_IFDIR)
                and (stat.S_IFMT(e.external_attr >> 16) != stat.S_IFDIR or e.is_dir()),
                "Unsafe archive member",
            )
        return archive
    except BaseException:
        archive.close()
        raise


def artifact_zip(api, a):
    data = api.download(a["id"])
    require("sha256:" + sha256(data) == a["digest"], "Artifact ZIP digest mismatch")
    return data


def extract_jar(data, expected):
    with safe_zip(data) as archive:
        files = archive.infolist()
        require(len(files) == 1 and files[0].filename == expected and not files[0].is_dir()
                and stat.S_IFMT(files[0].external_attr >> 16) in (0, stat.S_IFREG)
                and positive_int(files[0].file_size), "Artifact must contain exactly one expected regular JAR")
        jar = archive.read(files[0])
    # Bound nested expansion before invoking the trusted original verifier.
    with safe_zip(jar):
        pass
    return jar


def strict_units(raw):
    require(0 < len(raw) <= MAX_XML and b"<!DOCTYPE" not in raw and b"<!ENTITY" not in raw,
            "Invalid JUnit XML")
    root = ET.fromstring(raw)
    require(root.tag == "testsuite", "Unexpected Gradle JUnit XML shape")
    cases = root.findall("testcase")
    for key in ("failures", "errors", "skipped"):
        require(root.get(key) == "0", "JUnit report contains failure/error/skip")
    require(root.get("tests") == str(len(cases)), "JUnit report total mismatch")
    for case in cases:
        require(bool(case.get("name")) and bool(case.get("classname"))
                and all(child.tag in ("system-out", "system-err") for child in case),
                "JUnit testcase missing identity or contains failure/error/skip")
        value = float(case.get("time", "nan"))
        require(math.isfinite(value) and value >= 0, "Invalid JUnit testcase duration")
    require(not any(x.tag in ("failure", "error", "skipped") for x in root.iter()),
            "JUnit report contains failure/error/skip")
    return len(cases)


def evidence_files(data):
    with safe_zip(data) as archive:
        files = {e.filename: e for e in archive.infolist() if not e.is_dir()}
        require(GT_PATH in files and SMOKE_PATH in files, "Missing official GameTest or dedicated smoke evidence")
        units = sorted(n for n in files if UNIT_RE.fullmatch(n))
        require(units and set(files) == set(units) | {GT_PATH, SMOKE_PATH},
                "Unexpected/missing successful evidence files")
        require(all(files[n].file_size <= MAX_XML for n in units + [GT_PATH])
                and files[SMOKE_PATH].file_size <= MAX_LOG, "Evidence file exceeds safe size")
        total = sum(strict_units(archive.read(files[n])) for n in units)
        require(total > 0, "No executed JUnit tests")
        smoke = archive.read(files[SMOKE_PATH]).decode("utf-8")
        require("Mentalitys | Custom Enchantments initialized!" in smoke
                and "You need to agree to the EULA" in smoke
                and not ("client.mixins.json" in smoke and "Env=SERVER" in smoke),
                "Dedicated initialization EULA-gate evidence invalid")
        return total, archive.read(files[GT_PATH])


def expected_gt_file(mc):
    if mc in FAMILIES["1.20"][-2:]:
        return "gametest-expected-v1205.txt"
    if mc in ("1.21.5", "1.21.6", "1.21.7", "1.21.8"):
        return "gametest-expected-v1215.txt"
    if mc in ("1.21.9", "1.21.10"):
        return "gametest-expected-v1219.txt"
    if mc == "1.21.11":
        return "gametest-expected-v12111.txt"
    return "gametest-expected.txt"


def trusted_source(p, directory, source=git_bytes):
    """Materialize immutable data and REVIEWED helper bytes; never execute Git source."""
    trusted = TRUST / p["family"]
    require(trusted.is_dir() and not trusted.is_symlink(), "Missing trusted family verifier")
    verification = directory / "gradle/verification"
    verification.mkdir(parents=True)
    for name in ("verify.py", "target_config.py", *sorted({expected_gt_file(m) for m in p["targets"]})):
        reviewed = trusted / name
        require(reviewed.is_file() and not reviewed.is_symlink(), "Missing reviewed source contract")
        data = reviewed.read_bytes()
        require(source(p["sha"], "gradle/verification/" + name) == data,
                f"Source {name} differs from reviewed family contract; review new trust bundle explicitly")
        (verification / name).write_bytes(data)
    require(source(p["sha"], WORKFLOW) == (trusted / "ci.yml").read_bytes(),
            "Source CI workflow differs from reviewed full-matrix CI")
    paths = ["gradle.properties", "LICENSE", "src/main/resources/fabric.mod.json",
             "src/testmod/resources/fabric.mod.json", "src/main/resources/custom-enchants.mixins.json",
             "src/client/resources/custom-enchants.client.mixins.json"]
    default = "1.20.1" if p["family"] == "1.20" else "1.21.1"
    paths.extend(f"gradle/targets/{mc}.properties" for mc in p["targets"] if mc != default)
    if p["family"] == "1.21":
        paths.extend(root + "/data/custom-enchants/enchantment/" + name
                     for name in SWORD_OVERLAYS
                     for root in ("src/main/resources", "src/compat/v12111/main/resources"))
    for name in paths:
        path = directory / name
        path.parent.mkdir(parents=True, exist_ok=True)
        data = source(p["sha"], name)
        require(0 < len(data) <= MAX_XML, "Missing or oversized source data")
        path.write_bytes(data)
    return verification


def run_trusted(script, *args):
    result = subprocess.run([sys.executable, "-B", str(script), *map(str, args)],
                            cwd=script.parent, capture_output=True, timeout=60, check=False)
    require(result.returncode == 0, f"Trusted {script.name} validation failed")
    return result.stdout


def properties_for(p, mc, source_root):
    verifier = source_root / "gradle/verification"
    output = source_root / "generated" / mc
    run_trusted(verifier / "target_config.py", "--target", mc, "--output", output)
    properties = output / "effective.properties"
    values = {}
    for line in properties.read_text(encoding="utf-8").splitlines():
        key, sep, value = line.partition("=")
        require(sep and key not in values, "Invalid generated target properties")
        values[key] = value
    require(values.get("mod_version") == p["version"] and values.get("archives_base_name") == "custom-enchants"
            and values.get("minecraft_version") == mc and values.get("minecraft_requirement") == mc
            and values.get("java_version") == str(java_for(mc)),
            f"Generated profile differs from approved exact release: {mc}")
    return properties


def verify_jar_and_evidence(p, mc, jar, evidence, source_root):
    target = source_root / "review" / mc
    target.mkdir(parents=True)
    properties = properties_for(p, mc, source_root)
    path = target / jar_name(p["version"], mc)
    path.write_bytes(jar)
    verifier = source_root / "gradle/verification"
    run_trusted(verifier / "verify.py", "release", path, properties, source_root / "LICENSE")
    unit_count, gt = evidence_files(evidence)
    gt_file = target / "gametest.xml"
    gt_file.write_bytes(gt)
    gt_expected = verifier / expected_gt_file(mc)
    run_trusted(verifier / "verify.py", "gametest", gt_file, gt_expected)
    expected_ids = [line for line in gt_expected.read_text(encoding="utf-8").splitlines()
                    if line.strip() and not line.lstrip().startswith("#")]
    return unit_count, len(expected_ids)


def reviewed_notes(p):
    path = NOTES / p["version"] / (p["family"] + ".md")
    require(path.is_file() and not path.is_symlink(), "Missing explicitly reviewed family notes for this version")
    text = path.read_text(encoding="utf-8").strip()
    require(0 < len(text) <= 12000, "Empty or oversized family notes")
    return text


def release_notes(p, notes):
    text = (notes + "\n\n"
            + "New release JARs (one exact Minecraft version per JAR): "
            + ", ".join(p["publishable"]) + ".\n\n")
    if p["version"] == "3.3.0":
        text += ("The previously published 3.3.0 releases remain unchanged; "
                 "the family CI also validates the existing target(s).\n\n")
    return (text + f"Source: {p['sha']} ({p['branch']})\n\n"
            + f"CI: https://github.com/{REPO}/actions/runs/{p['run']}\n\n"
            + "See SHA256SUMS for release JAR hashes and CI-PROVENANCE.json for the complete matrix validation.\n")


def matching_releases(api, p):
    return [r for r in api.pages("/releases") if r.get("tag_name") == p["tag"]]


def exact_existing_draft(api, p, expected_id=None):
    matches = matching_releases(api, p)
    require(len(matches) == 1, "Existing draft not uniquely visible")
    release = matches[0]
    require(release.get("draft") is True and release.get("prerelease") is False
            and positive_int(release.get("id"))
            and (expected_id is None or release["id"] == expected_id),
            "Existing release is not the selected draft; refusing overwrite")
    return release


def tag_and_destination(api, p, *, must_exist, existing_draft_id=None):
    try:
        exact_owner_tag(api, p)
    except ApiError as error:
        require(error.status == 404 and not must_exist, "Owner-created exact family tag is required")
    if existing_draft_id is not None:
        require(must_exist and positive_int(existing_draft_id), "Invalid existing draft recovery")
        exact_existing_draft(api, p, existing_draft_id)
    else:
        require(not matching_releases(api, p),
                "Family release or draft already exists; refusing overwrite")


def manifest_bytes(p, records):
    payload = {
        "schema": 1, "repository": REPO, "family": p["family"], "branch": p["branch"],
        "version": p["version"], "tag": p["tag"], "commit": p["sha"],
        "ci_run_id": p["run"], "ci_run_attempt": 1, "targets": records,
    }
    return (json.dumps(payload, sort_keys=True, indent=2) + "\n").encode("utf-8")


def sums_bytes(records):
    return "".join(f"{r['jar_sha256']}  {r['jar']}\n"
                   for r in sorted((x for x in records if x["publish"]), key=lambda x: x["jar"])).encode("ascii")


def prepare_family(api, p, directory, *, must_exist=True, source=git_bytes, existing_draft_id=None):
    notes = reviewed_notes(p)
    current_branch(api, p)
    jobs = validated_run(api, p)
    artifacts = exact_artifacts(api, p)
    tag_and_destination(api, p, must_exist=must_exist, existing_draft_id=existing_draft_id)
    source_root = directory / "source"
    trusted_source(p, source_root, source=source)
    release = directory / "assets"
    release.mkdir()
    records = []
    for mc in p["targets"]:
        jar_art, evidence_art = artifact_names(p)[mc]
        name = jar_name(p["version"], mc)
        jar = extract_jar(artifact_zip(api, artifacts[jar_art]), name)
        evidence = artifact_zip(api, artifacts[evidence_art])
        units, gametests = verify_jar_and_evidence(p, mc, jar, evidence, source_root)
        record = {"minecraft": mc, "java": java_for(mc), "ci_job_id": jobs[mc],
                  "jar": name, "jar_size": len(jar), "jar_sha256": sha256(jar),
                  "release_artifact": artifacts[jar_art], "validation_artifact": artifacts[evidence_art],
                  "junit": units, "gametests": gametests, "dedicated_init": "eula-gate-only",
                  "publish": mc in p["publishable"]}
        records.append(record)
        if record["publish"]:
            (release / name).write_bytes(jar)
        print(f"Verified {mc}: JUnit {units}, GameTest {gametests}; "
              f"{'new release JAR' if record['publish'] else 'CI-only legacy target'}")
    (release / SUMS_NAME).write_bytes(sums_bytes(records))
    (release / PROVENANCE_NAME).write_bytes(manifest_bytes(p, records))
    require({x.name for x in release.iterdir()} == published_names(p), "Local release asset inventory mismatch")
    notes_path = directory / "RELEASE-NOTES.md"
    notes_path.write_text(release_notes(p, notes), encoding="utf-8")
    # Recheck mutable external pointers immediately before any authorized write.
    current_branch(api, p)
    require(validated_run(api, p) == jobs and exact_artifacts(api, p) == artifacts,
            "CI evidence changed during release verification")
    tag_and_destination(api, p, must_exist=must_exist, existing_draft_id=existing_draft_id)
    return release, notes_path


def asset_index(p, release, *, draft):
    require(release.get("tag_name") == p["tag"] and release.get("draft") is draft
            and release.get("prerelease") is False and positive_int(release.get("id")),
            "Unexpected family release status or identity")
    if not draft:
        require(isinstance(release.get("published_at"), str) and bool(release["published_at"]),
                "Family GitHub Release must already be public")
    assets = release.get("assets", [])
    expected = published_names(p)
    require(isinstance(assets, list) and len(assets) == len(expected)
            and {x.get("name") for x in assets} == expected, "Exact family release asset inventory mismatch")
    result = {}
    download_refs = set()
    for a in assets:
        base = f"https://github.com/{REPO}/releases/download/"
        url = a.get("browser_download_url")
        # GitHub assigns a draft an untagged-<20 hex> download ref even when
        # tag_name already points at the verified owner-created Git tag.
        # Only drafts may use this transient ref; public URLs remain exact.
        url_pattern = re.escape(base) + r"(" + re.escape(p["tag"])
        if draft:
            url_pattern += r"|untagged-[0-9a-f]{20}"
        match = re.fullmatch(url_pattern + r")/" + re.escape(a["name"]), url or "")
        require(match is not None and a.get("state") == "uploaded"
                and positive_int(a.get("id")) and positive_int(a.get("size")) and a["size"] <= MAX_BYTES
                and re.fullmatch(r"sha256:[0-9a-f]{64}", a.get("digest") or ""),
                "Invalid family release asset state, size, digest or URL")
        download_refs.add(match.group(1))
        result[a["name"]] = {key: a[key] for key in ("id", "name", "size", "digest", "browser_download_url")}
    require(len(download_refs) == 1, "Inconsistent family release download refs")
    require(len({x["id"] for x in result.values()}) == len(result), "Duplicate release asset ID")
    return release["id"], result


def create_draft(api, p, assets, notes):
    # gh --verify-tag refuses implicit tags; --draft and --latest=false protect
    # published legacy releases. No clobber/delete/retry on uncertain operation.
    require({x.name for x in assets.iterdir()} == published_names(p), "Unexpected draft input files")
    tag_and_destination(api, p, must_exist=True)
    command = ["gh", "release", "create", p["tag"], *map(str, sorted(assets.iterdir())),
               "--repo", REPO, "--verify-tag", "--draft", "--latest=false",
               "--title", f"Custom Enchants {p['version']} — Minecraft {p['family']} family",
               "--notes-file", str(notes)]
    result = subprocess.run(command, cwd=ROOT, timeout=180, check=False, capture_output=True)
    require(result.returncode == 0, "Draft creation/upload failed; inspect GitHub before any retry")
    verify_existing_draft(api, p, assets)


def verify_existing_draft(api, p, assets, expected_id=None):
    exact_owner_tag(api, p)
    release_id, actual = asset_index(p, exact_existing_draft(api, p, expected_id), draft=True)
    for path in assets.iterdir():
        data = path.read_bytes()
        a = actual[path.name]
        require(a["size"] == len(data) and a["digest"] == "sha256:" + sha256(data),
                "Uploaded draft asset differs from validated CI-derived bytes")
    print(f"Verified GitHub family DRAFT {p['tag']} (ID {release_id}); owner publication remains manual")


def draft_family(api, p, directory, *, source=git_bytes):
    # A previous run may have created the draft before readback failed.
    # Never overwrite/re-upload: reconstruct the exact CI-derived bytes and
    # compare all metadata against the same existing draft ID, read-only.
    existing = matching_releases(api, p)
    existing_id = None
    if existing:
        release = exact_existing_draft(api, p)
        existing_id, _ = asset_index(p, release, draft=True)
        print(f"Existing draft {existing_id}: verifying only, no upload")
    assets, notes = prepare_family(api, p, directory, source=source,
                                   existing_draft_id=existing_id)
    if existing_id is None:
        create_draft(api, p, assets, notes)
    else:
        verify_existing_draft(api, p, assets, existing_id)


def public_release(api, p):
    exact_owner_tag(api, p)
    raw = api.get("/releases/tags/" + urllib.parse.quote(p["tag"], safe=""))
    return asset_index(p, raw, draft=False)


def verify_provenance(data, sums, assets, p):
    manifest = unique_json(data)
    expected_header = {"schema": 1, "repository": REPO, "family": p["family"],
                       "branch": p["branch"], "version": p["version"], "tag": p["tag"],
                       "commit": p["sha"], "ci_run_attempt": 1}
    require(isinstance(manifest, dict) and all(manifest.get(k) == v for k, v in expected_header.items())
            and set(manifest) == set(expected_header) | {"ci_run_id", "targets"}
            and positive_int(manifest.get("ci_run_id")), "Published CI provenance identity mismatch")
    rows = manifest.get("targets")
    require(isinstance(rows, list) and [r.get("minecraft") for r in rows] == list(p["targets"]),
            "Published provenance must contain complete ordered family CI matrix")
    artifacts = artifact_names(p)
    records = {}
    for r in rows:
        mc = r["minecraft"]
        require(set(r) == {"minecraft", "java", "ci_job_id", "jar", "jar_size", "jar_sha256",
                           "release_artifact", "validation_artifact", "junit", "gametests",
                           "dedicated_init", "publish"}
                and r["java"] == java_for(mc) and r["jar"] == jar_name(p["version"], mc)
                and positive_int(r["ci_job_id"]) and positive_int(r["junit"])
                and r["gametests"] == len([line for line in (TRUST / p["family"] / expected_gt_file(mc))
                                             .read_text(encoding="utf-8").splitlines()
                                             if line.strip() and not line.lstrip().startswith("#")])
                and r["dedicated_init"] == "eula-gate-only"
                and positive_int(r["jar_size"]) and r["jar_size"] <= MAX_BYTES
                and SHA256_RE.fullmatch(r["jar_sha256"])
                and type(r["publish"]) is bool and r["publish"] == (mc in p["publishable"]),
                f"Invalid published provenance target: {mc}")
        for key, name in zip(("release_artifact", "validation_artifact"), artifacts[mc]):
            a = r[key]
            require(isinstance(a, dict) and set(a) == {"id", "name", "digest", "size_in_bytes"}
                    and a["name"] == name and positive_int(a["id"])
                    and positive_int(a["size_in_bytes"]) and a["size_in_bytes"] <= MAX_BYTES
                    and re.fullmatch(r"sha256:[0-9a-f]{64}", a["digest"]),
                    f"Invalid published provenance artifact identity: {mc}")
        if r["publish"]:
            a = assets[r["jar"]]
            require(a["size"] == r["jar_size"] and a["digest"] == "sha256:" + r["jar_sha256"],
                    "Family release asset differs from recorded CI-verified JAR")
        records[mc] = r
    require(sums == sums_bytes(rows), "Exact family SHA256SUMS does not match verified release assets")
    require(records[p["mc"]]["jar_sha256"] == p["digest"],
            "Requested JAR digest differs from approved published family release")
    return manifest["ci_run_id"], records


def verify_public_jar(api, p, directory, *, source=git_bytes, downloader=download_asset):
    release_id, assets = public_release(api, p)
    # Fetch only one upload JAR and both whole-family attestations; every public
    # JAR metadata hash is checked against the exact manifest/sums.
    jar, sums, provenance = [downloader(assets[name]) for name in (p["jar"], SUMS_NAME, PROVENANCE_NAME)]
    for name, data in zip((p["jar"], SUMS_NAME, PROVENANCE_NAME), (jar, sums, provenance)):
        a = assets[name]
        require(len(data) == a["size"] and a["digest"] == "sha256:" + sha256(data),
                "Downloaded public family asset mismatch")
    require(sha256(jar) == p["digest"], "Downloaded JAR differs from explicit approved SHA-256")
    run, rows = verify_provenance(provenance, sums, assets, p)
    checked = dict(p, run=run)
    jobs = validated_run(api, checked)
    current = exact_artifacts(api, checked)
    for mc, row in rows.items():
        require(jobs[mc] == row["ci_job_id"]
                and current[row["release_artifact"]["name"]] == row["release_artifact"]
                and current[row["validation_artifact"]["name"]] == row["validation_artifact"],
                "Published CI provenance no longer matches retained original run/artifacts")
    # Do not rely on a manually editable public provenance asset alone. Verify
    # the exact retained CI artifact ZIP bytes for the selected target again,
    # and recompute its successful evidence counts before the single upload.
    row = rows[p["mc"]]
    ci_jar = extract_jar(artifact_zip(api, row["release_artifact"]), p["jar"])
    require(ci_jar == jar, "Published selected JAR differs from exact retained CI artifact")
    evidence = artifact_zip(api, row["validation_artifact"])
    source_root = directory / "source"
    trusted_source(p, source_root, source=source)
    units, gametests = verify_jar_and_evidence(p, p["mc"], jar, evidence, source_root)
    require(units == row["junit"] and gametests == row["gametests"], "Selected CI evidence differs from published provenance")
    props = source_root / "generated" / p["mc"] / "effective.properties"
    require(public_release(api, p) == (release_id, assets), "Published family release changed during verification")
    require(validated_run(api, checked) == jobs and exact_artifacts(api, checked) == current,
            "CI evidence changed during upload validation")
    values = dict(line.split("=", 1) for line in props.read_text(encoding="utf-8").splitlines())
    pins = {"P7dR8mSH": values["fabric_api_version"], "9s6osm5g": values["cloth_config_version"],
            "mOgUt4GM": values["modmenu_version"]}
    return jar, (release_id, assets), pins


def modrinth_destination(mr, p, jar, pins):
    project = mr.get("/project/" + PROJECT)
    require(project.get("id") == PROJECT and project.get("slug") == SLUG and project.get("title") == TITLE
            and project.get("project_type") == "mod" and project.get("status") == "approved"
            and project.get("source_url") == f"https://github.com/{REPO}"
            and project.get("license", {}).get("id") == "GPL-3.0-only" and project.get("loaders") == ["fabric"]
            and project.get("client_side") == "required" and project.get("server_side") == "required",
            "Modrinth destination identity mismatch")
    # New compatibility targets need not be present in the project's CURRENT
    # calculated game_versions list. They must be official stable global tags.
    tags = mr.get("/tag/game_version")
    require(isinstance(tags, list), "Unexpected official game-version tag list")
    matches = [t for t in tags if t.get("version") == p["mc"]]
    require(len(matches) == 1 and matches[0].get("version_type") == "release",
            "Requested Minecraft is not an exact official stable Modrinth game-version tag")
    for ident, slug, _ in DEPS:
        dep = mr.get("/project/" + ident)
        require(dep.get("id") == ident and dep.get("slug") == slug and dep.get("project_type") == "mod"
                and "fabric" in dep.get("loaders", []) and p["mc"] in dep.get("game_versions", []),
                f"Dependency identity/compatibility mismatch: {slug}")
        pin = pins[ident]
        require(isinstance(pin, str) and pin, "Missing verified dependency pin")
        query = urllib.parse.urlencode({"loaders": json.dumps(["fabric"]),
                                        "game_versions": json.dumps([p["mc"]]),
                                        "include_changelog": "false"})
        compatible = mr.get("/project/" + ident + "/version?" + query)
        require(isinstance(compatible, list), "Unexpected compatible dependency version list")
        # Cloth's Maven artifact pin omits the verified Modrinth +fabric suffix.
        numbers = {pin, pin + "+fabric"} if ident == "9s6osm5g" else {pin}
        selected = [v for v in compatible if v.get("version_number") in numbers
                    and v.get("project_id") == ident and v.get("status") == "listed"
                    and "fabric" in v.get("loaders", []) and p["mc"] in v.get("game_versions", [])]
        require(len(selected) == 1, f"Exact compatible dependency pin unavailable: {slug} {pin}")
    versions = mr.get("/project/" + PROJECT + "/version?include_changelog=false")
    require(isinstance(versions, list), "Unexpected project version list")
    for v in versions:
        number = v.get("version_number")
        require(number != p["number"], "Modrinth version already exists; refusing overwrite")
        require(not (isinstance(number, str) and (number == p["version"] or number.startswith(p["version"] + "-mc"))
                     and p["mc"] in v.get("game_versions", [])),
                "This Minecraft is already advertised for the same stable mod version")
        files = v.get("files", [])
        require(isinstance(files, list), "Unexpected Modrinth version file list")
        require(not any(f.get("hashes", {}).get("sha1") == hashlib.sha1(jar).hexdigest()
                        or f.get("hashes", {}).get("sha512") == hashlib.sha512(jar).hexdigest() for f in files),
                "These JAR bytes are already uploaded to this Modrinth project")


def upload_one(api, mr, p, directory, *, write, source=git_bytes, downloader=download_asset):
    notes = reviewed_notes(p) + f"\n\nThis Fabric JAR targets Minecraft {p['mc']} only."
    jar, identity, pins = verify_public_jar(api, p, directory, source=source, downloader=downloader)
    modrinth_destination(mr, p, jar, pins)
    require(public_release(api, p) == identity, "Published release changed immediately before upload")
    metadata = payload(p, notes)
    # This mod has native client and server code; do not inherit an implicit
    # environment from project-level compatibility or another version.
    metadata["environment"] = "client_and_server"
    if not write:
        print(json.dumps({"preflight": True, "jar_sha256": sha256(jar), "metadata": metadata}, indent=2))
        return
    # Exactly one explicit authorized POST to the fixed project; never retry.
    result = mr.create_version(metadata, p["jar"], jar)
    version_id = verify_created(p, result, jar, notes)
    require(result.get("environment") == metadata["environment"],
            "Unexpected created Modrinth environment; inspect before retrying")
    stored = mr.get("/version/" + version_id)
    verify_created(p, stored, jar, notes, expected_id=version_id)
    require(stored.get("environment") == metadata["environment"],
            "Unexpected stored Modrinth environment; inspect before retrying")
    print(f"Verified Modrinth version {p['number']}: https://modrinth.com/mod/{SLUG}/version/{version_id}")


def main(argv=None):
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("mode", choices=("prepare", "draft", "publish-preflight", "publish"))
    cli.add_argument("--output", type=Path, help="Fresh local review directory, only for prepare")
    args = cli.parse_args(argv)
    try:
        require((args.output is not None) == (args.mode == "prepare"),
                "Only prepare requires a fresh --output directory")
        p = plan(os.environ, args.mode)
        # Reuse the existing trusted credential-aware request clients. Tokens
        # stay in the Actions process environment/memory and are never saved.
        api = GitHub(os.environ.get("GH_TOKEN"))
        if args.mode.startswith("publish"):
            mr = Modrinth(os.environ.get("MODRINTH_TOKEN"))
            with tempfile.TemporaryDirectory(prefix="ce-family-publish-") as tmp:
                upload_one(api, mr, p, Path(tmp), write=args.mode == "publish")
        else:
            if args.output is not None:
                require(not args.output.exists(), "Review directory already exists; refusing overwrite")
            with tempfile.TemporaryDirectory(prefix="ce-family-draft-") as tmp:
                if args.mode == "draft":
                    draft_family(api, p, Path(tmp))
                else:
                    assets, notes = prepare_family(api, p, Path(tmp), must_exist=False)
                    require(not args.output.exists(), "Review directory already exists")
                    args.output.mkdir()
                    shutil.copytree(assets, args.output / "assets")
                    shutil.copy2(notes, args.output / "RELEASE-NOTES.md")
                    print(f"Verified local review bundle {args.output}; no remote mutations")
    except (Refused, OSError, ValueError, UnicodeError, KeyError, TypeError, AttributeError, ET.ParseError,
            zipfile.BadZipFile, RuntimeError, subprocess.SubprocessError) as error:
        print(f"Family release stopped: {error}. If a write was attempted, inspect the destination before retrying.",
              file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
