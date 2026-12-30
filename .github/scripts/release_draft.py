#!/usr/bin/env python3
"""Owner-only GitHub draft release from an exact, successful existing CI artifact."""
import hashlib
import io
import json
import os
import pathlib
import posixpath
import re
import runpy
import stat
import subprocess
import sys
import tempfile
import urllib.error
import urllib.parse
import urllib.request
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
REPO = "MrMentality/Custom-Enchants"
OWNER = "MrMentality"
API = f"https://api.github.com/repos/{REPO}"
WORKFLOW = ".github/workflows/ci.yml"
BRANCHES = {"main": ("1.21.11", 21), "3.3/1.21.1": ("1.21.1", 21), "3.3/1.20.1": ("1.20.1", 17)}
MAX_BYTES = 128 * 1024 * 1024
REQUIRED_STEPS = {"Unit and contract tests", "Gradle check", "Gradle build", "Verify release JAR",
                  "Run official Fabric GameTest", "Run dedicated initialization smoke (EULA gate only)",
                  "Upload release JAR artifact", "Upload successful validation evidence"}


class Refused(Exception):
    pass


class ApiError(Refused):
    def __init__(self, status):
        self.status = status
        super().__init__(f"GitHub API HTTP {status}")


def require(condition, reason):
    if not condition:
        raise Refused(reason)


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def plan(env):
    require(env.get("GITHUB_REPOSITORY") == REPO and env.get("GITHUB_EVENT_NAME") == "workflow_dispatch"
            and env.get("GITHUB_REF") == "refs/heads/main", "Use the central main workflow in the owner repository")
    require(env.get("GITHUB_ACTOR") == OWNER and env.get("TRIGGERING_ACTOR") == OWNER
            and env.get("OWNER_APPROVED") == "true", "Owner approval is required")
    branch, version, commit, run = [env.get(k, "") for k in ("RELEASE_BRANCH", "RELEASE_VERSION", "EXPECTED_COMMIT", "CI_RUN_ID")]
    require(branch in BRANCHES, "Unsupported release branch")
    require(bool(re.fullmatch(r"(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)\.(?:0|[1-9]\d*)", version)), "Invalid stable release version")
    require(bool(re.fullmatch(r"[0-9a-f]{40}", commit)), "Invalid expected commit SHA")
    require(bool(re.fullmatch(r"[1-9]\d{0,19}", run)), "Invalid CI run ID")
    mc, java = BRANCHES[branch]
    suffix = "" if mc == "1.20.1" else f"-mc{mc}"
    return dict(branch=branch, version=version, sha=commit, run=int(run), mc=mc, java=java,
                tag=f"v{version}{suffix}", jar=f"custom-enchants-{version}{suffix}.jar",
                artifact=f"custom-enchants-{version}-mc{mc}-java{java}")


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


class HttpsRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        require(urllib.parse.urlsplit(newurl).scheme == "https", "Non-HTTPS artifact redirect")
        return super().redirect_request(req, fp, code, msg, headers, newurl)


class GitHub:
    def __init__(self, token):
        require(bool(token), "Missing GitHub workflow token")
        self.token = token
        self.opener = urllib.request.build_opener(NoRedirect())

    def get(self, path):
        req = urllib.request.Request(API + path, headers={"Authorization": f"Bearer {self.token}",
            "Accept": "application/vnd.github+json", "User-Agent": "CE-release-draft"})
        try:
            with self.opener.open(req, timeout=60) as response:
                return json.load(response)
        except urllib.error.HTTPError as error:
            raise ApiError(error.code) from None
        except (urllib.error.URLError, TimeoutError, ValueError):
            raise Refused("GitHub API read failed") from None

    def pages(self, path, key=None):
        results = []
        for page in range(1, 101):
            response = self.get(path + ("&" if "?" in path else "?") + f"per_page=100&page={page}")
            rows = response[key] if key else response
            require(isinstance(rows, list), "Unexpected GitHub pagination response")
            results.extend(rows)
            if len(rows) < 100:
                return results
        raise Refused("GitHub pagination limit exceeded")

    def download(self, artifact_id):
        # Request the exact API artifact ID. The signed storage URL is fetched
        # separately without GitHub Authorization; never print its query string.
        req = urllib.request.Request(API + f"/actions/artifacts/{artifact_id}/zip",
                                     headers={"Authorization": f"Bearer {self.token}", "User-Agent": "CE-release-draft"})
        try:
            with self.opener.open(req, timeout=60) as response:
                data = response.read(MAX_BYTES + 1)
        except urllib.error.HTTPError as error:
            require(error.code in (301, 302, 303, 307, 308), "Artifact download request failed")
            location = error.headers.get("Location", "")
            url = urllib.parse.urlsplit(location)
            require(url.scheme == "https" and url.hostname and not url.username and not url.password,
                    "Invalid signed artifact redirect")
            try:
                with urllib.request.build_opener(HttpsRedirect()).open(location, timeout=60) as response:
                    data = response.read(MAX_BYTES + 1)
            except (urllib.error.URLError, TimeoutError):
                raise Refused("Signed artifact download failed") from None
        except (urllib.error.URLError, TimeoutError):
            raise Refused("Artifact download failed") from None
        require(0 < len(data) <= MAX_BYTES, "Artifact archive exceeds safe size")
        return data


def current_branch(api, p):
    branch = api.get("/branches/" + urllib.parse.quote(p["branch"], safe=""))
    require(branch.get("name") == p["branch"] and branch.get("commit", {}).get("sha") == p["sha"],
            "Selected branch no longer points to approved commit")


def validated_run(api, p):
    workflow = api.get("/actions/workflows/ci.yml")
    run = api.get(f"/actions/runs/{p['run']}")
    require(workflow.get("path") == WORKFLOW and isinstance(workflow.get("id"), int)
            and run.get("workflow_id") == workflow["id"] and run.get("path") in (WORKFLOW, WORKFLOW + "@refs/heads/" + p["branch"]),
            "Run is not the repository CI workflow")
    require(run.get("id") == p["run"] and run.get("event") in ("push", "workflow_dispatch")
            and run.get("status") == "completed" and run.get("conclusion") == "success"
            and run.get("head_sha") == p["sha"] and run.get("head_branch") == p["branch"]
            and run.get("repository", {}).get("full_name") == REPO
            and run.get("head_repository", {}).get("full_name") == REPO,
            "CI run is not successful for the exact approved repository, branch and commit")
    attempt = run.get("run_attempt")
    require(type(attempt) is int and attempt == 1, "Use a fresh first-attempt CI run; rerun artifacts are ambiguous")
    jobs = api.pages(f"/actions/runs/{p['run']}/attempts/{attempt}/jobs", "jobs")
    valid = [j for j in jobs if j.get("name") == "validate"]
    require(len(valid) == 1, "Missing or ambiguous CI validate job")
    job = valid[0]
    require(job.get("status") == "completed" and job.get("conclusion") == "success"
            and job.get("head_sha") == p["sha"], "CI validate job did not succeed at the exact commit")
    steps = [s.get("name") for s in job.get("steps", []) if s.get("status") == "completed" and s.get("conclusion") == "success"]
    require(REQUIRED_STEPS.issubset(steps) and all(steps.count(s) == 1 for s in REQUIRED_STEPS), "Required CI gates or artifact upload missing")
    return attempt


def exact_artifact(api, p):
    artifacts = api.pages(f"/actions/runs/{p['run']}/artifacts", "artifacts")
    matches = [a for a in artifacts if a.get("name") == p["artifact"]]
    require(len(matches) == 1, "Missing or ambiguous exact CI release artifact")
    a = matches[0]
    run = a.get("workflow_run") or {}
    require(a.get("expired") is False and isinstance(a.get("id"), int) and a["id"] > 0
            and isinstance(a.get("size_in_bytes"), int) and 0 < a["size_in_bytes"] <= MAX_BYTES
            and run.get("id") == p["run"] and run.get("head_sha") == p["sha"] and run.get("head_branch") == p["branch"]
            and bool(re.fullmatch(r"sha256:[0-9a-f]{64}", a.get("digest") or "")), "Artifact provenance, size, expiry or digest invalid")
    return a


def jar_from_archive(data, artifact, p):
    require(0 < len(data) <= MAX_BYTES and "sha256:" + sha256(data) == artifact["digest"], "Artifact ZIP digest mismatch")
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        files = archive.infolist()
        require(len(files) == 1 and files[0].filename == p["jar"] and not files[0].is_dir()
                and stat.S_IFMT(files[0].external_attr >> 16) in (0, stat.S_IFREG)
                and 0 < files[0].file_size <= MAX_BYTES, "Artifact must contain exactly the expected regular JAR")
        jar = archive.read(files[0])
    require(len(jar) == files[0].file_size, "Invalid artifact JAR size")
    return jar


def git_bytes(commit, path):
    # Only read selected immutable Git objects; no checkout, hooks, scripts or build execution from target branch.
    result = subprocess.run(["git", "show", f"{commit}:{path}"], cwd=ROOT, capture_output=True, check=False)
    require(result.returncode == 0 and len(result.stdout) <= MAX_BYTES, f"Missing or oversized source file: {path}")
    return result.stdout


def validate_source_and_jar(p, jar_bytes, directory):
    trusted = ROOT / ".github/scripts/legacy-trusted/verify.py"
    require(git_bytes(p["sha"], "gradle/verification/verify.py") == trusted.read_bytes(), "Target release verifier differs from trusted main; review required")
    verifier = runpy.run_path(str(trusted))
    props = directory / "gradle.properties"
    props.write_bytes(git_bytes(p["sha"], "gradle.properties"))
    try:
        values = verifier["gradle_properties"](props)
    except verifier["VerificationError"] as error:
        raise Refused(f"Source metadata verification failed: {error}") from None
    require(values.get("mod_version") == p["version"] and values.get("minecraft_version") == p["mc"], "Requested version or Minecraft differs from source")
    license_file = directory / "LICENSE"
    license_file.write_bytes(git_bytes(p["sha"], "LICENSE"))
    jar = directory / p["jar"]
    jar.write_bytes(jar_bytes)
    try:
        verifier["verify_release"](jar, props, license_file)
    except verifier["VerificationError"] as error:
        raise Refused(f"JAR verification failed: {error}") from None
    summaries = directory / "SHA256SUMS"
    summaries.write_text(f"{sha256(jar_bytes)}  {p['jar']}\n", encoding="ascii")
    notes = []
    for suffix in ("", "_RU"):
        path = f"docs/releases/RELEASE_NOTES_{p['version']}{suffix}.md"
        text = git_bytes(p["sha"], path).decode("utf-8")
        require(text.strip(), f"Empty release notes: {path}")
        # Resolve relative links against exact source, not a mutable branch.
        def link(match):
            href = match[1]
            if href.startswith(("#", "/")) or urllib.parse.urlsplit(href).scheme:
                return match[0]
            target = posixpath.normpath(posixpath.join("docs/releases", href.split("#", 1)[0]))
            require(not target.startswith("../"), "Unsafe release-note link")
            anchor = "#" + href.split("#", 1)[1] if "#" in href else ""
            return f"](https://github.com/{REPO}/blob/{p['sha']}/{target}{anchor})"
        notes.append(re.sub(r"\]\(([^ )]+)\)", link, text))
    provenance = (f"\n\nSource: `{p['sha']}` (`{p['branch']}`)\n\n"
                  f"CI: https://github.com/{REPO}/actions/runs/{p['run']}\n\n"
                  f"SHA-256 `{sha256(jar_bytes)}`\n")
    return jar, summaries, "\n\n---\n\n".join(notes) + provenance


def exact_owner_tag(api, p):
    ref = api.get("/git/ref/tags/" + urllib.parse.quote(p["tag"], safe=""))
    require(ref.get("ref") == "refs/tags/" + p["tag"], "Owner-created tag missing or wrong")
    obj = ref.get("object", {})
    for _ in range(5):
        digest = obj.get("sha", "")
        require(bool(re.fullmatch(r"[0-9a-f]{40}", digest)), "Invalid Git tag object SHA")
        if obj.get("type") == "commit":
            require(digest == p["sha"], "Owner-created tag does not point to approved CI commit")
            return
        require(obj.get("type") == "tag", "Tag does not peel to a commit")
        tag = api.get("/git/tags/" + digest)
        require(tag.get("sha") == digest, "Unexpected annotated tag object")
        obj = tag.get("object", {})
    raise Refused("Nested tag depth exceeded")


def unused_destination(api, p):
    # Tags must be created explicitly by the owner after CI. GITHUB_TOKEN never creates tags.
    exact_owner_tag(api, p)
    require(not any(r.get("tag_name") == p["tag"] for r in api.pages("/releases")), "Release or draft already exists; refusing overwrite")


def create_draft(api, p, jar, sums, notes):
    note_file = jar.parent / "RELEASE-NOTES.md"
    note_file.write_text(notes, encoding="utf-8")
    # --verify-tag prohibits implicit tag creation. --draft never publishes the release.
    # No --clobber, no latest promotion, no retry or deletion of an uncertain draft.
    command = ["gh", "release", "create", p["tag"], str(jar), str(sums), "--repo", REPO,
               "--verify-tag", "--draft", "--latest=false",
               "--title", f"Custom Enchants {p['version']} — Minecraft {p['mc']}", "--notes-file", str(note_file)]
    result = subprocess.run(command, cwd=ROOT, check=False, timeout=120)
    require(result.returncode == 0, "Draft creation/upload failed; inspect GitHub before retrying")
    exact_owner_tag(api, p)
    matches = [r for r in api.pages("/releases") if r.get("tag_name") == p["tag"]]
    require(len(matches) == 1 and matches[0].get("draft") is True, "Final draft verification failed; inspect releases")
    release = matches[0]
    assets = release.get("assets", [])
    require(sorted(a.get("name") for a in assets) == sorted([jar.name, sums.name]), "Draft asset list mismatch; inspect draft")
    for path in (jar, sums):
        asset = next(a for a in assets if a.get("name") == path.name)
        data = path.read_bytes()
        require(asset.get("state") == "uploaded" and asset.get("size") == len(data), "Draft asset size/state mismatch")
        if asset.get("digest"):
            require(asset["digest"] == "sha256:" + sha256(data), "Draft asset digest mismatch")
    print(f"Verified GitHub draft release {p['tag']} (ID {release.get('id')}); publication remains manual")


def main():
    try:
        p = plan(os.environ)
        api = GitHub(os.environ.get("GH_TOKEN"))
        current_branch(api, p)
        attempt = validated_run(api, p)
        artifact = exact_artifact(api, p)
        unused_destination(api, p)
        jar_bytes = jar_from_archive(api.download(artifact["id"]), artifact, p)
        with tempfile.TemporaryDirectory(prefix="ce-release-") as temp:
            jar, sums, notes = validate_source_and_jar(p, jar_bytes, pathlib.Path(temp))
            current_branch(api, p)
            require(validated_run(api, p) == attempt and exact_artifact(api, p) == artifact, "CI evidence changed during validation")
            unused_destination(api, p)
            create_draft(api, p, jar, sums, notes)
    except (Refused, OSError, ValueError, UnicodeError, zipfile.BadZipFile, RuntimeError, subprocess.SubprocessError) as error:
        print(f"Release stopped: {error}. If a draft write was attempted, inspect GitHub before rerunning.", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    # The standalone release workflow is retired. Keep importable legacy
    # helpers for the family release guard and historical offline fixtures.
    print("Standalone publication is retired; use the owner family workflows on main.", file=sys.stderr)
    sys.exit(1)
