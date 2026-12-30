#!/usr/bin/env python3
"""Owner-authorized single Modrinth upload of an already published GitHub JAR."""
import hashlib
import json
import os
import pathlib
import re
import runpy
import secrets
import sys
import tempfile
import urllib.error
import urllib.parse
import urllib.request
import zipfile

from release_draft import (ROOT, REPO, OWNER, MAX_BYTES, Refused, GitHub,
                           HttpsRedirect, NoRedirect, exact_owner_tag, git_bytes, require, sha256)

PROJECT = "NJPtH6f5"
SLUG = "mentalitys-custom-enchants"
TITLE = "Mentalitys | Custom Enchants"
MR_API = "https://api.modrinth.com/v2"
MC_TARGETS = {"1.20.1": ("3.3/1.20.1", 17), "1.21.1": ("3.3/1.21.1", 21), "1.21.11": ("main", 21)}
# Immutable owner-published 3.3.0 GitHub release identities. Future versions require exact owner inputs and new reviewed notes.
PINS_330 = {
    "1.20.1": ("4908958df50fbf164221b955d712d8d8dfecb8ca", "fcddfad603e7fa91bbdfd81bb3999720cd12e063d156539c93d2592875859bb8"),
    "1.21.1": ("c730f09c6fc4307bad91ba423c774e9a66efa5ee", "02d50a20b95c4b1e557f46e4a960619723047de0727f82a4d83843b64bdca3a6"),
    "1.21.11": ("8a6d3dfd72590442c2aff3d83d854b533f27e71c", "4bd47047260645144f66b91a4f19a6b85bb62a703e03376678ed7b2ddacdfd74"),
}
DEPS = (("P7dR8mSH", "fabric-api", "required"), ("9s6osm5g", "cloth-config", "required"), ("mOgUt4GM", "modmenu", "optional"))


def plan(env):
    require(env.get("GITHUB_REPOSITORY") == REPO and env.get("GITHUB_EVENT_NAME") == "workflow_dispatch"
            and env.get("GITHUB_REF") == "refs/heads/main", "Use this repository's central main workflow")
    require(env.get("GITHUB_ACTOR") == OWNER and env.get("TRIGGERING_ACTOR") == OWNER
            and env.get("OWNER_APPROVED") == "true", "Explicit repository owner approval required")
    mc, version, commit, digest = [env.get(k, "") for k in ("RELEASE_MC", "RELEASE_VERSION", "EXPECTED_COMMIT", "EXPECTED_JAR_SHA256")]
    require(mc in MC_TARGETS, "Unsupported Minecraft version")
    require(bool(re.fullmatch(r"(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)", version)), "Invalid stable version")
    require(bool(re.fullmatch(r"[0-9a-f]{40}", commit)) and bool(re.fullmatch(r"[0-9a-f]{64}", digest)), "Invalid approved commit or JAR digest")
    if version == "3.3.0":
        require((commit, digest) == PINS_330[mc], "3.3.0 GitHub release identity does not match the approved published artifact")
    branch, java = MC_TARGETS[mc]
    suffix = "" if mc == "1.20.1" else f"-mc{mc}"
    return dict(mc=mc, java=java, branch=branch, version=version, sha=commit, digest=digest,
                tag=f"v{version}{suffix}", number=f"{version}{suffix}", jar=f"custom-enchants-{version}{suffix}.jar")


def published_assets(gh, p):
    # The published release tag is authoritative. Never use target_commitish or a moving branch tip.
    exact_owner_tag(gh, p)
    release = gh.get("/releases/tags/" + urllib.parse.quote(p["tag"], safe=""))
    require(release.get("tag_name") == p["tag"] and release.get("draft") is False
            and release.get("prerelease") is False and release.get("published_at") and isinstance(release.get("id"), int),
            "Exact stable GitHub release must already be published")
    assets = release.get("assets", [])
    selected = []
    for name in (p["jar"], "SHA256SUMS"):
        matches = [a for a in assets if a.get("name") == name]
        require(len(matches) == 1, f"Missing or ambiguous GitHub release asset: {name}")
        a = matches[0]
        expected_url = f"https://github.com/{REPO}/releases/download/{p['tag']}/{name}"
        require(a.get("browser_download_url") == expected_url and a.get("state") == "uploaded"
                and type(a.get("id")) is int and type(a.get("size")) is int and 0 < a["size"] <= MAX_BYTES
                and bool(re.fullmatch(r"sha256:[0-9a-f]{64}", a.get("digest") or "")), "Invalid GitHub release asset metadata")
        selected.append({k:a[k] for k in ("name", "id", "size", "digest", "browser_download_url")})
    require(selected[0]["digest"] == "sha256:" + p["digest"], "GitHub JAR metadata does not match approved SHA-256")
    return release["id"], selected


def download_asset(asset):
    # Public GitHub release URLs only; authentication never goes to CDN redirects.
    try:
        with urllib.request.build_opener(HttpsRedirect()).open(asset["browser_download_url"], timeout=60) as response:
            data = response.read(MAX_BYTES + 1)
    except (urllib.error.URLError, TimeoutError):
        raise Refused("Public GitHub asset download failed") from None
    require(len(data) == asset["size"] and "sha256:" + sha256(data) == asset["digest"], "GitHub release asset bytes/digest mismatch")
    return data


def verify_checksum(p, jar, sums):
    require(0 < len(jar) <= MAX_BYTES and sha256(jar) == p["digest"], "JAR does not match approved SHA-256")
    require(sums == f"{p['digest']}  {p['jar']}\n".encode("ascii"), "Exact GitHub SHA256SUMS record does not match the JAR")


def verify_jar(p, data, directory):
    # Only read data from the exact selected tag commit; execute the trusted main verifier only.
    trusted = ROOT / ".github/scripts/legacy-trusted/verify.py"
    require(git_bytes(p["sha"], "gradle/verification/verify.py") == trusted.read_bytes(), "Target release verifier differs from trusted main; review required")
    verifier = runpy.run_path(str(trusted))
    props, lic, jar = directory / "gradle.properties", directory / "LICENSE", directory / p["jar"]
    props.write_bytes(git_bytes(p["sha"], "gradle.properties"))
    lic.write_bytes(git_bytes(p["sha"], "LICENSE"))
    jar.write_bytes(data)
    try:
        v = verifier["gradle_properties"](props)
        require(v.get("mod_version") == p["version"] and v.get("minecraft_version") == p["mc"], "Tagged source version or Minecraft mismatch")
        verifier["verify_release"](jar, props, lic)
    except verifier["VerificationError"] as error:
        raise Refused(f"JAR verification failed: {error}") from None
    return jar


def reviewed_changelog(p):
    # Explicit, player-facing release notes reviewed on trusted main. Never use GitHub draft/CI prose as the Modrinth changelog.
    path = ROOT / ".github/scripts/modrinth-notes" / p["version"] / (p["mc"] + ".md")
    require(path.is_file() and not path.is_symlink(), "Missing reviewed English Modrinth notes for this exact version and Minecraft")
    text = path.read_text(encoding="utf-8").strip()
    require(0 < len(text) <= 12000, "Empty or oversized Modrinth changelog")
    return text


class Modrinth:
    def __init__(self, token):
        require(bool(token), "Missing MODRINTH_TOKEN secret")
        self.token = token
        self.opener = urllib.request.build_opener(NoRedirect())

    def request(self, path, *, data=None, content_type=None):
        headers = {"Authorization": self.token, "Accept": "application/json", "User-Agent": "MrMentality/Custom-Enchants-GitHub-release"}
        if content_type:
            headers["Content-Type"] = content_type
        req = urllib.request.Request(MR_API + path, data=data, headers=headers,
                                     method="POST" if data is not None else "GET")
        try:
            with self.opener.open(req, timeout=90) as response:
                return json.load(response)
        except urllib.error.HTTPError as error:
            raise Refused(f"Modrinth API HTTP {error.code}; if upload was attempted, inspect Modrinth before rerunning") from None
        except (urllib.error.URLError, TimeoutError, ValueError):
            raise Refused("Modrinth request failed; if upload was attempted, inspect Modrinth before rerunning") from None

    def get(self, path):
        return self.request(path)

    def create_version(self, metadata, jar, data):
        # Exactly one multipart POST; never retry an uncertain create or overwrite/delete versions.
        boundary = "ce-" + secrets.token_hex(24)
        marker = ("--" + boundary).encode("ascii")
        body = (marker + b'\r\nContent-Disposition: form-data; name="data"\r\nContent-Type: application/json\r\n\r\n'
                + json.dumps(metadata, ensure_ascii=False).encode("utf-8") + b"\r\n" + marker
                + f'\r\nContent-Disposition: form-data; name="jar"; filename="{jar}"\r\nContent-Type: application/java-archive\r\n\r\n'.encode("ascii")
                + data + b"\r\n" + marker + b"--\r\n")
        return self.request("/version", data=body, content_type=f"multipart/form-data; boundary={boundary}")


def destination(mr, p, jar):
    project = mr.get("/project/" + PROJECT)
    require(project.get("id") == PROJECT and project.get("slug") == SLUG and project.get("title") == TITLE
            and project.get("project_type") == "mod" and project.get("status") == "approved"
            and project.get("source_url") == f"https://github.com/{REPO}" and project.get("license", {}).get("id") == "GPL-3.0-only"
            and project.get("loaders") == ["fabric"] and p["mc"] in project.get("game_versions", [])
            and project.get("client_side") == "required" and project.get("server_side") == "required",
            "Modrinth destination identity or compatibility mismatch")
    for ident, slug, _ in DEPS:
        dep = mr.get("/project/" + ident)
        require(dep.get("id") == ident and dep.get("slug") == slug and dep.get("project_type") == "mod"
                and "fabric" in dep.get("loaders", []) and p["mc"] in dep.get("game_versions", []), f"Dependency identity/compatibility mismatch: {slug}")
    versions = mr.get("/project/" + PROJECT + "/version?include_changelog=false")
    require(isinstance(versions, list), "Unexpected project version list")
    require(not any(v.get("version_number") == p["number"] for v in versions), "Modrinth version already exists; refusing overwrite")
    sha1, sha512 = hashlib.sha1(jar).hexdigest(), hashlib.sha512(jar).hexdigest()
    require(not any(f.get("hashes", {}).get("sha1") == sha1 or f.get("hashes", {}).get("sha512") == sha512
                    for v in versions for f in v.get("files", [])), "These JAR bytes are already uploaded to this Modrinth project")


def payload(p, notes):
    return {"project_id": PROJECT, "name": f"{TITLE} {p['version']}", "version_number": p["number"], "changelog": notes,
            "dependencies": [{"project_id": i, "dependency_type": kind} for i, _, kind in DEPS],
            "game_versions": [p["mc"]], "loaders": ["fabric"], "version_type": "release", "featured": False,
            "status": "listed", "file_parts": ["jar"], "primary_file": "jar"}


def verify_created(p, result, data, notes, expected_id=None):
    version_id = result.get("id", "")
    require(isinstance(version_id, str) and bool(re.fullmatch(r"[A-Za-z0-9]{8}", version_id))
            and (expected_id is None or version_id == expected_id) and result.get("project_id") == PROJECT and result.get("version_number") == p["number"]
            and result.get("name") == f"{TITLE} {p['version']}" and result.get("game_versions") == [p["mc"]]
            and result.get("loaders") == ["fabric"] and result.get("version_type") == "release"
            and result.get("status") == "listed" and result.get("featured") is False
            and isinstance(result.get("changelog"), str) and result["changelog"].strip() == notes.strip(),
            "Unexpected Modrinth created version or changelog; inspect before retrying")
    deps = sorted((d.get("project_id"), d.get("dependency_type"), d.get("version_id"), d.get("file_name")) for d in result.get("dependencies", []))
    require(deps == sorted((i, kind, None, None) for i, _, kind in DEPS), "Created dependency metadata mismatch; inspect Modrinth")
    files = result.get("files", [])
    require(len(files) == 1, "Unexpected created version files; inspect Modrinth")
    f = files[0]
    require(f.get("filename") == p["jar"] and f.get("primary") is True and f.get("size") == len(data)
            and f.get("hashes", {}).get("sha1") == hashlib.sha1(data).hexdigest()
            and f.get("hashes", {}).get("sha512") == hashlib.sha512(data).hexdigest(), "Uploaded Modrinth bytes differ; inspect before retrying")
    return version_id


def main():
    try:
        p = plan(os.environ)
        notes = reviewed_changelog(p)
        gh = GitHub(os.environ.get("GH_TOKEN"))
        mr = Modrinth(os.environ.get("MODRINTH_TOKEN"))
        release_id, assets = published_assets(gh, p)
        data, sums = [download_asset(a) for a in assets]
        verify_checksum(p, data, sums)
        with tempfile.TemporaryDirectory(prefix="ce-modrinth-") as temp:
            verify_jar(p, data, pathlib.Path(temp))
        require(published_assets(gh, p) == (release_id, assets), "Published release changed during verification")
        destination(mr, p, data)
        result = mr.create_version(payload(p, notes), p["jar"], data)
        version_id = verify_created(p, result, data, notes)
        # Read back the exact created version; never repeat POST if verification fails.
        stored = mr.get("/version/" + version_id)
        verify_created(p, stored, data, notes, expected_id=version_id)
        print(f"Verified Modrinth release {p['number']}: https://modrinth.com/mod/{SLUG}/version/{version_id}")
    except (Refused, OSError, ValueError, UnicodeError, zipfile.BadZipFile, RuntimeError) as error:
        print(f"Modrinth release stopped: {error}. If an upload was attempted, inspect Modrinth before rerunning.", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    # The standalone release workflow is retired. Keep importable legacy
    # helpers for the family release guard and historical offline fixtures.
    print("Standalone publication is retired; use the owner family workflows on main.", file=sys.stderr)
    sys.exit(1)
