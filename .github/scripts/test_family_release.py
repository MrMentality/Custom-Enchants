"""Offline-only guard tests: all GitHub/Modrinth requests and writes are fake."""
from __future__ import annotations

import contextlib
import copy
import hashlib
import io
import json
from pathlib import Path
import runpy
import tempfile
import unittest
from unittest.mock import patch
import xml.etree.ElementTree as ET
import zipfile

import family_release as fr

SHA = "a" * 40
RUN = 987654321
FIXED_PINS = {"P7dR8mSH": "0.123.4", "9s6osm5g": "20.1.2", "mOgUt4GM": "16.2.3"}
AUTH = {"GITHUB_REPOSITORY": fr.REPO, "GITHUB_EVENT_NAME": "workflow_dispatch",
        "GITHUB_REF": "refs/heads/main", "GITHUB_ACTOR": fr.OWNER,
        "TRIGGERING_ACTOR": fr.OWNER, "OWNER_APPROVED": "true", "RELEASE_VERSION": "3.3.0",
        "EXPECTED_COMMIT": SHA, "CI_RUN_ID": str(RUN), "RELEASE_FAMILY": "1.20"}


def env(**kwargs):
    return AUTH | kwargs


def datazip(files):
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in files.items():
            z.writestr(name, data)
    return out.getvalue()


def compact(obj):
    return json.dumps(obj).encode()


def gt_xml(ids):
    root = ET.Element("testsuite")
    suite = ET.SubElement(root, "testsuite", timestamp="2026-12-30T00:00:00Z", time="1")
    for name in ids:
        ET.SubElement(suite, "testcase", name=name, classname="synthetic", time="0.001")
    return ET.tostring(root)


def evidence(ids, **override):
    files = {
        "test-results/test/TEST-example.xml": b'<testsuite tests="1" failures="0" errors="0" skipped="0"><testcase name="example" classname="example" time="0.1"/></testsuite>',
        fr.GT_PATH: gt_xml(ids),
        fr.SMOKE_PATH: b"Mentalitys | Custom Enchantments initialized!\nYou need to agree to the EULA\n",
    }
    files.update(override)
    return datazip(files)


class Fixture:
    """Synthetic JARs pass metadata verification only; not executable mod binaries."""
    def __init__(self, p):
        self.p = p
        tv = fr.TRUST / p["family"]
        self.verify = runpy.run_path(str(tv / "verify.py"))
        self.files = {fr.WORKFLOW: (tv / "ci.yml").read_bytes()}
        for name in ("verify.py", "target_config.py", *sorted({fr.expected_gt_file(m) for m in p["targets"]})):
            self.files["gradle/verification/" + name] = (tv / name).read_bytes()
        default = "1.20.1" if p["family"] == "1.20" else "1.21.1"
        props = {"minecraft_version": default, "minecraft_requirement": default,
                 "compat_profile": self.profile(default), "java_version": str(fr.java_for(default)),
                 "loader_version": "0.19.3", "fabric_api_version": FIXED_PINS["P7dR8mSH"],
                 "cloth_config_version": FIXED_PINS["9s6osm5g"], "modmenu_version": FIXED_PINS["mOgUt4GM"],
                 "mod_version": p["version"], "archives_base_name": "custom-enchants"}
        if default == "1.21.1":
            props["archive_minecraft_suffix"] = "mc1.21.1"
        self.files["gradle.properties"] = self.props_bytes(props)
        self.files["LICENSE"] = b"synthetic tested license fixture only"
        manifest = self.manifest(default)
        manifest["version"] = "${version}"
        self.files["src/main/resources/fabric.mod.json"] = compact(manifest)
        self.files["src/testmod/resources/fabric.mod.json"] = compact({"depends": {"minecraft": default}, "entrypoints": {"fabric-gametest": []}})
        for side, name in (("main", "custom-enchants.mixins.json"), ("client", "custom-enchants.client.mixins.json")):
            self.files[f"src/{side}/resources/{name}"] = compact({"compatibilityLevel": f"JAVA_{fr.java_for(default)}"})
        self.defs = {}
        if p["family"] == "1.21":
            for name in self.verify["REQUIRED_121_DATA"]:
                field = self.verify["SWORD_FIELDS_12111"].get(name)
                obj = {field: "#minecraft:enchantable/sword"} if field else {}
                self.defs[name] = obj
                if field:
                    self.files["src/main/resources/" + name] = compact(obj)
                    self.files["src/compat/v12111/main/resources/" + name] = compact({field: "#minecraft:swords"})
        self.jars = {}
        self.evidence = {}
        for mc in p["targets"]:
            if mc != default:
                props = {"minecraft_version": mc, "minecraft_requirement": mc,
                         "compat_profile": self.profile(mc), "java_version": str(fr.java_for(mc)),
                         "loader_version": "0.19.3", "fabric_api_version": FIXED_PINS["P7dR8mSH"],
                         "cloth_config_version": FIXED_PINS["9s6osm5g"], "modmenu_version": FIXED_PINS["mOgUt4GM"],
                         "archive_minecraft_suffix": "mc" + mc}
                self.files[f"gradle/targets/{mc}.properties"] = self.props_bytes(props)
            self.jars[mc] = self.jar(mc)
            ids = [line for line in (tv / fr.expected_gt_file(mc)).read_text().splitlines()
                   if line and not line.startswith("#")]
            self.evidence[mc] = evidence(ids)

    @staticmethod
    def props_bytes(props):
        return "".join(f"{k}={v}\n" for k,v in props.items()).encode()

    @staticmethod
    def profile(mc):
        if mc == "1.20.1": return "v1201"
        if mc in fr.FAMILIES["1.20"][1:4]: return "v1202"
        if mc in fr.FAMILIES["1.20"][-2:]: return "v1205"
        if mc in ("1.21", "1.21.1"): return "v1211"
        if mc in ("1.21.2", "1.21.3", "1.21.4"): return "v1212"
        if mc == "1.21.5": return "v1215"
        if mc in ("1.21.6", "1.21.7", "1.21.8"): return "v1216"
        if mc in ("1.21.9", "1.21.10"): return "v1219"
        if mc == "1.21.11": return "v12111"
        raise AssertionError(mc)

    def manifest(self, mc):
        return {"schemaVersion": 1, "id": "custom-enchants", "version": self.p["version"],
                "name": "Mentalitys | Custom Enchantments", "environment": "*",
                "description": f"synthetic fixture for Minecraft {mc}", "authors": [fr.OWNER],
                "license": "GPL-3.0-only", "contact": {"sources": f"https://github.com/{fr.REPO}",
                "issues": f"https://github.com/{fr.REPO}/issues"}, "icon": "assets/custom-enchants/icon.png",
                "entrypoints": self.verify["ENTRYPOINTS"], "mixins": self.verify["MIXINS"],
                "depends": {"minecraft": mc, "java": ">=" + str(fr.java_for(mc)),
                            "fabricloader": ">=0.19.3", "fabric-api": ">=" + FIXED_PINS["P7dR8mSH"],
                            "cloth-config": ">=" + FIXED_PINS["9s6osm5g"]},
                "suggests": {"modmenu": ">=" + FIXED_PINS["mOgUt4GM"]}}

    def jar(self, mc):
        files = {name: b"synthetic fixture" for name in self.verify["REQUIRED"]}
        files["fabric.mod.json"] = compact(self.manifest(mc))
        files["LICENSE_custom-enchants"] = self.files["LICENSE"]
        for name in ("custom-enchants.mixins.json", "custom-enchants.client.mixins.json"):
            files[name] = compact({"compatibilityLevel": f"JAVA_{fr.java_for(mc)}"})
        for classes in self.verify["ENTRYPOINTS"].values():
            for cls in classes:
                files[cls.replace(".", "/") + ".class"] = b"\xca\xfe\xba\xbe\x00\x00" + (fr.java_for(mc)+44).to_bytes(2,"big")
        for name, obj in self.defs.items():
            obj = dict(obj)
            if mc == "1.21.11" and name in self.verify["SWORD_FIELDS_12111"]:
                obj[self.verify["SWORD_FIELDS_12111"][name]] = "#minecraft:swords"
            files[name] = compact(obj)
        return datazip(files)

    def source(self, commit, name):
        assert commit == self.p["sha"]
        if name not in self.files:
            raise fr.Refused("Missing synthetic source blob")
        return self.files[name]


class FakeGH:
    def __init__(self, p, fixture):
        self.p = p
        self.workflow = {"path": fr.WORKFLOW, "id": 13}
        self.run = {"workflow_id": 13, "path": fr.WORKFLOW + "@refs/heads/" + p["branch"],
                    "id": RUN, "event": "push", "status": "completed", "conclusion": "success",
                    "head_sha": SHA, "head_branch": p["branch"], "run_attempt": 1,
                    "repository": {"full_name": fr.REPO}, "head_repository": {"full_name": fr.REPO}}
        self.jobs = []
        self.artifacts = []
        self.data = {}
        for n, mc in enumerate(p["targets"]):
            self.jobs.append({"name": f"validate ({mc})", "id": n+1, "head_sha": SHA,
                              "status": "completed", "conclusion": "success",
                              "steps": [{"name": s, "status": "completed", "conclusion": "success"}
                                        for s in sorted(fr.REQUIRED_STEPS)]})
            jar_name, ev_name = fr.artifact_names(p)[mc]
            for i, name, data in ((100+2*n, jar_name, datazip({fr.jar_name(p["version"], mc): fixture.jars[mc]})),
                                  (101+2*n, ev_name, fixture.evidence[mc])):
                self.data[i] = data
                self.artifacts.append({"id": i, "name": name, "size_in_bytes": len(data),
                                       "digest": "sha256:" + fr.sha256(data), "expired": False,
                                       "workflow_run": {"id": RUN, "head_sha": SHA, "head_branch": p["branch"]}})
        self.releases = [{"tag_name": tag} for tag in fr.LEGACY_TAGS_330]
        self.tag = SHA
        self.branch = SHA
        self.release = None
        self.downloads = []
        self.asset_bytes = {}

    def get(self, path):
        if path == "/actions/workflows/ci.yml": return copy.deepcopy(self.workflow)
        if path == f"/actions/runs/{RUN}": return copy.deepcopy(self.run)
        if path.startswith("/branches/"):
            return {"name": self.p["branch"], "commit": {"sha": self.branch}}
        if path.startswith("/git/ref/tags/"):
            if self.tag is None: raise fr.ApiError(404)
            return {"ref": "refs/tags/" + self.p["tag"], "object": {"type": "commit", "sha": self.tag}}
        if path.startswith("/releases/tags/"):
            return copy.deepcopy(self.release)
        raise AssertionError(path)

    def pages(self, path, key=None):
        if path.endswith("/jobs"): return copy.deepcopy(self.jobs)
        if path.endswith("/artifacts"): return copy.deepcopy(self.artifacts)
        if path == "/releases": return copy.deepcopy(self.releases)
        raise AssertionError(path)

    def download(self, ident):
        self.downloads.append(ident)
        return self.data[ident]

    def set_release(self, assets, *, draft=False):
        self.asset_bytes = {x.name: x.read_bytes() for x in assets.iterdir()}
        self.release = {"id": 99, "tag_name": self.p["tag"], "draft": draft, "prerelease": False,
                        "published_at": None if draft else "2026-12-30T00:00:00Z",
                        "assets": [{"id": n+1000, "name": name, "size": len(data), "state": "uploaded",
                                    "digest": "sha256:" + fr.sha256(data),
                                    "browser_download_url": f"https://github.com/{fr.REPO}/releases/download/{self.p['tag']}/{name}"}
                                   for n,(name,data) in enumerate(sorted(self.asset_bytes.items()))]}
        self.releases.append(self.release)

    def public_download(self, a):
        return self.asset_bytes[a["name"]]


class FakeMR:
    def __init__(self, mc):
        self.mc = mc
        self.project = {"id": fr.PROJECT, "slug": fr.SLUG, "title": fr.TITLE,
                        "project_type": "mod", "status": "approved",
                        "source_url": f"https://github.com/{fr.REPO}",
                        "license": {"id": "GPL-3.0-only"}, "loaders": ["fabric"],
                        "game_versions": ["1.20.1", "1.21.1", "1.21.11"],
                        "client_side": "required", "server_side": "required"}
        self.tags = [{"version": mc, "version_type": "release"}]
        self.deps = {i: {"id": i, "slug": s, "project_type": "mod",
                         "loaders": ["fabric"], "game_versions": [mc]} for i,s,k in fr.DEPS}
        self.pins = {i: [{"project_id": i, "version_number": FIXED_PINS[i] + ("+fabric" if i=="9s6osm5g" else ""),
                          "status": "listed", "loaders": ["fabric"], "game_versions": [mc]}] for i,s,k in fr.DEPS}
        self.versions = [{"version_number": "3.3.0", "game_versions": ["1.20.1"], "files": []},
                         {"version_number": "3.3.0-mc1.21.1", "game_versions": ["1.21.1"], "files": []},
                         {"version_number": "3.3.0-mc1.21.11", "game_versions": ["1.21.11"], "files": []}]
        self.posts = []
        self.result = None

    def get(self, path):
        if path == "/project/" + fr.PROJECT: return self.project
        if path == "/tag/game_version": return self.tags
        if path == "/project/" + fr.PROJECT + "/version?include_changelog=false": return self.versions
        if path == "/version/Fake1234": return self.result
        for ident in self.deps:
            if path == "/project/" + ident: return self.deps[ident]
            if path.startswith("/project/" + ident + "/version?"): return self.pins[ident]
        raise AssertionError(path)

    def create_version(self, metadata, jar, data):
        self.posts.append((metadata, jar, data))
        self.result = metadata | {"id": "Fake1234",
            "files": [{"filename": jar, "primary": True, "size": len(data),
                       "hashes": {"sha1": hashlib.sha1(data).hexdigest(),
                                  "sha512": hashlib.sha512(data).hexdigest()}}]}
        return self.result


class GuardTests(unittest.TestCase):
    def setUp(self):
        self.p = fr.plan(AUTH, "draft")
        self.fixture = Fixture(self.p)
        self.gh = FakeGH(self.p, self.fixture)

    def fail(self, f, *args, **kwargs):
        with self.assertRaises((fr.Refused, ValueError, zipfile.BadZipFile)):
            f(*args, **kwargs)

    def test_owner_and_version_gate_legacy_preservation_and_future_scope(self):
        for key, value in (("GITHUB_ACTOR", "someone"), ("TRIGGERING_ACTOR", "someone"),
                           ("GITHUB_REF", "refs/heads/mc/1.20"), ("GITHUB_EVENT_NAME", "push"),
                           ("OWNER_APPROVED", "false"), ("RELEASE_VERSION", "3.2.99"),
                           ("RELEASE_VERSION", "3.3.0-beta"), ("EXPECTED_COMMIT", "abc")):
            self.fail(fr.plan, env(**{key:value}), "draft")
        self.assertEqual(len(self.p["targets"]), 6)
        self.assertEqual(len(self.p["publishable"]), 5)
        p = fr.plan(env(RELEASE_FAMILY="1.21"), "draft")
        self.assertEqual(len(p["targets"]), 12)
        self.assertEqual(len(p["publishable"]), 10)
        for mc in fr.PRESERVED_330:
            self.fail(fr.plan, env(RELEASE_MC=mc, EXPECTED_JAR_SHA256="1"*64), "publish")
        future=fr.plan(env(RELEASE_VERSION="3.4.0", RELEASE_FAMILY="1.21"), "draft")
        self.assertEqual(future["publishable"], fr.FAMILIES["1.21"])
        self.assertEqual(future["tag"], "v3.4.0-family-1.21")
        self.fail(fr.reviewed_notes, future)
        self.assertNotEqual(self.p["tag"], "v3.3.0")

    def test_full_ci_missing_preserved_job_rerun_wrong_head_and_failed_gate(self):
        self.assertEqual(len(fr.validated_run(self.gh, self.p)), 6)
        original = copy.deepcopy(self.gh.jobs)
        self.gh.jobs.pop(0)
        self.fail(fr.validated_run, self.gh, self.p)
        self.gh.jobs = original
        self.gh.jobs[0]["steps"][0]["conclusion"] = "skipped"
        self.fail(fr.validated_run, self.gh, self.p)
        self.gh.jobs[0]["steps"][0]["conclusion"] = "success"
        self.gh.run["run_attempt"] = 2
        self.fail(fr.validated_run, self.gh, self.p)
        self.gh.run["run_attempt"] = 1
        self.gh.run["head_sha"] = "b"*40
        self.fail(fr.validated_run, self.gh, self.p)

    def test_exact_artifacts_reject_duplicate_missing_expired_and_digest(self):
        original = copy.deepcopy(self.gh.artifacts)
        a = fr.exact_artifacts(self.gh, self.p)
        self.assertEqual(len(a), 12)
        self.gh.artifacts.pop()
        self.fail(fr.exact_artifacts, self.gh, self.p)
        self.gh.artifacts = copy.deepcopy(original)
        self.gh.artifacts[-1] = self.gh.artifacts[0]
        self.fail(fr.exact_artifacts, self.gh, self.p)
        self.gh.artifacts = copy.deepcopy(original)
        self.gh.artifacts[0]["expired"] = True
        self.fail(fr.exact_artifacts, self.gh, self.p)
        self.gh.artifacts = copy.deepcopy(original)
        self.gh.data[100] = b"tampered"
        self.fail(fr.artifact_zip, self.gh, a[original[0]["name"]])

    def test_bad_zip_and_bad_unit_evidence_fail_closed(self):
        name = fr.jar_name("3.3.0", "1.20.2")
        self.fail(fr.extract_jar, datazip({"../"+name:b"bad"}), name)
        self.fail(fr.extract_jar, datazip({name:b"bad","extra":b"x"}), name)
        self.fail(fr.extract_jar, datazip({name:b"bad"}), name)
        raw = b'<testsuite tests="1" failures="0" errors="0" skipped="0"><testcase name="a" classname="c" time="0"><failure/></testcase></testsuite>'
        self.fail(fr.strict_units, raw)
        self.fail(fr.strict_units, raw.replace(b"<failure/>", b"<skipped/>"))
        self.fail(fr.strict_units, raw.replace(b'<failure/>', b'').replace(b'tests="1"', b'tests="2"'))
        self.fail(fr.evidence_files, datazip({fr.GT_PATH:b"<test/>", fr.SMOKE_PATH:b"EULA"}))

    def test_reviewed_source_changed_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            self.fixture.files[fr.WORKFLOW] = b"unreviewed CI"
            self.fail(fr.trusted_source, self.p, Path(tmp), source=self.fixture.source)

    def test_legacy_release_is_not_family_collision_but_existing_family_or_wrong_tag_fail(self):
        fr.tag_and_destination(self.gh, self.p, must_exist=True)
        self.gh.tag = "b"*40
        self.fail(fr.tag_and_destination, self.gh, self.p, must_exist=True)
        self.gh.tag = None
        fr.tag_and_destination(self.gh, self.p, must_exist=False)
        self.fail(fr.tag_and_destination, self.gh, self.p, must_exist=True)
        self.gh.tag = SHA
        self.gh.releases.append({"tag_name":self.p["tag"]})
        self.fail(fr.tag_and_destination, self.gh, self.p, must_exist=True)

    def test_both_complete_families_exact_local_output_and_ci_only_legacy(self):
        for family in fr.FAMILIES:
            p = fr.plan(env(RELEASE_FAMILY=family), "draft")
            fx = Fixture(p); gh = FakeGH(p, fx)
            with tempfile.TemporaryDirectory() as tmp, contextlib.redirect_stdout(io.StringIO()):
                assets, notes = fr.prepare_family(gh, p, Path(tmp), source=fx.source)
                self.assertEqual({x.name for x in assets.iterdir()}, fr.published_names(p))
                self.assertEqual(len(gh.downloads), 2*len(p["targets"]))
                self.assertEqual(len(gh.releases), 3)  # preserved public releases untouched
                rows = json.loads((assets/fr.PROVENANCE_NAME).read_text())["targets"]
                self.assertEqual([x["minecraft"] for x in rows], list(p["targets"]))
                self.assertEqual(sum(r["publish"] for r in rows), len(p["publishable"]))
                self.assertTrue(all(r["junit"] == 1 and r["gametests"] > 0 for r in rows))
                self.assertEqual((assets/fr.SUMS_NAME).read_bytes(), fr.sums_bytes(rows))
                self.assertIn(SHA, notes.read_text())
                # Future GitHub write is intercepted below; test checks exact draft-only command.
                def fake_create(cmd, **kwargs):
                    self.assertIn("--draft", cmd)
                    self.assertIn("--verify-tag", cmd)
                    self.assertIn("--latest=false", cmd)
                    self.assertNotIn("--clobber", cmd)
                    self.assertEqual(cmd[3], p["tag"])
                    gh.set_release(assets, draft=True)
                    return type("Result", (), {"returncode":0})()
                with patch.object(fr.subprocess, "run", side_effect=fake_create) as call:
                    fr.create_draft(gh, p, assets, notes)
                    self.assertEqual(call.call_count, 1)
                self.assertTrue(gh.release["draft"])

    def test_existing_draft_untagged_recovery_is_read_only(self):
        with tempfile.TemporaryDirectory() as tmp, contextlib.redirect_stdout(io.StringIO()):
            root = Path(tmp)
            old = root / "old"; old.mkdir()
            assets, _ = fr.prepare_family(self.gh, self.p, old, source=self.fixture.source)
            self.gh.set_release(assets, draft=True)
            for asset in self.gh.release["assets"]:
                asset["browser_download_url"] = asset["browser_download_url"].replace(
                    self.p["tag"], "untagged-44064d8552ec4bfd36ab")
            recovery = root / "recovery"; recovery.mkdir()
            with patch.object(fr, "create_draft") as call:
                fr.draft_family(self.gh, self.p, recovery, source=self.fixture.source)
                call.assert_not_called()
            self.assertEqual(len(self.gh.downloads), 4 * len(self.p["targets"]))
            self.assertEqual(len(self.gh.releases), 4)

            # Same valid URL, but mismatching digest: never publish/recreate.
            self.gh.release["assets"][0]["digest"] = "sha256:" + "0" * 64
            wrong = root / "wrong"; wrong.mkdir()
            with patch.object(fr, "create_draft") as call:
                self.fail(fr.draft_family, self.gh, self.p, wrong, source=self.fixture.source)
                call.assert_not_called()

    def test_draft_url_validation_and_public_strictness(self):
        with tempfile.TemporaryDirectory() as tmp, contextlib.redirect_stdout(io.StringIO()):
            assets, _ = fr.prepare_family(self.gh, self.p, Path(tmp), source=self.fixture.source)
            self.gh.set_release(assets, draft=True)
            original = copy.deepcopy(self.gh.release)
            for asset in original["assets"]:
                asset["browser_download_url"] = asset["browser_download_url"].replace(
                    self.p["tag"], "untagged-44064d8552ec4bfd36ab")
            fr.asset_index(self.p, original, draft=True)
            for transform in (
                lambda u: u.replace("github.com", "example.com"),
                lambda u: u.replace("untagged-44064d8552ec4bfd36ab", "untagged-" + "6"*20),
                lambda u: u + "?extra=1",
                lambda u: u.replace("untagged-44064d8552ec4bfd36ab", "v3.3.0-family-1.21"),
            ):
                bad = copy.deepcopy(original)
                bad["assets"][0]["browser_download_url"] = transform(bad["assets"][0]["browser_download_url"])
                self.fail(fr.asset_index, self.p, bad, draft=True)
            public = copy.deepcopy(original)
            public["draft"] = False
            public["published_at"] = "2026-12-30T00:00:00Z"
            self.fail(fr.asset_index, self.p, public, draft=False)
            self.gh.release["draft"] = False
            with patch.object(fr, "create_draft") as call:
                self.fail(fr.draft_family, self.gh, self.p, Path(tmp), source=self.fixture.source)
                call.assert_not_called()

    def test_native_gate_missing_exact_case_rejected(self):
        mc = "1.20.1"
        tv = fr.TRUST / "1.20" / fr.expected_gt_file(mc)
        ids = [line for line in tv.read_text().splitlines() if line and not line.startswith("#")]
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp) / "source"
            fr.trusted_source(self.p, root, source=self.fixture.source)
            self.fail(fr.verify_jar_and_evidence, self.p, mc, self.fixture.jars[mc], evidence(ids[:-1]), root)

    def test_public_release_exact_one_post_and_readback_no_retry(self):
        p = self.p
        with tempfile.TemporaryDirectory() as tmp, contextlib.redirect_stdout(io.StringIO()):
            root = Path(tmp)
            assets, notes = fr.prepare_family(self.gh, p, root, source=self.fixture.source)
            self.gh.set_release(assets)
            mc = "1.20.2"
            upload = fr.plan(env(RELEASE_MC=mc, EXPECTED_JAR_SHA256=fr.sha256(self.fixture.jars[mc])), "publish")
            mr = FakeMR(mc)
            # New target absent from project.game_versions is the correct starting state.
            self.assertNotIn(mc, mr.project["game_versions"])
            pre = root / "pre"; pre.mkdir()
            fr.upload_one(self.gh, mr, upload, pre, write=False, source=self.fixture.source, downloader=self.gh.public_download)
            self.assertEqual(mr.posts, [])
            pub = root / "pub"; pub.mkdir()
            fr.upload_one(self.gh, mr, upload, pub, write=True, source=self.fixture.source, downloader=self.gh.public_download)
            self.assertEqual(len(mr.posts), 1)
            meta, name, bytes_ = mr.posts[0]
            self.assertEqual(meta["game_versions"], [mc])
            self.assertEqual(meta["project_id"], fr.PROJECT)
            self.assertEqual(meta["environment"], "client_and_server")
            self.assertEqual(meta["version_number"], "3.3.0-mc1.20.2")
            self.assertEqual(name, fr.jar_name("3.3.0",mc))
            self.assertEqual(bytes_, self.fixture.jars[mc])
            self.assertEqual({(d["project_id"],d["dependency_type"]) for d in meta["dependencies"]}, {(i,k) for i,s,k in fr.DEPS})
            # Uncertain upload is not automatically repeated.
            fail = root / "uncertain"; fail.mkdir()
            with patch.object(mr, "create_version", side_effect=fr.Refused("uncertain")) as call:
                self.fail(fr.upload_one, self.gh, mr, upload, fail, write=True, source=self.fixture.source, downloader=self.gh.public_download)
                self.assertEqual(call.call_count,1)
            self.gh.release["draft"] = True
            refuse = root / "draft"; refuse.mkdir()
            self.fail(fr.upload_one, self.gh, mr, upload, refuse, write=True, source=self.fixture.source, downloader=self.gh.public_download)
            self.assertEqual(len(mr.posts),1)

    def test_modrinth_environment_mismatch_stops_after_single_create(self):
        mc = "1.20.2"
        jar = self.fixture.jars[mc]
        p = fr.plan(env(RELEASE_MC=mc, EXPECTED_JAR_SHA256=fr.sha256(jar)), "publish")
        mr = FakeMR(mc)
        original = mr.create_version
        def wrong_environment(metadata, filename, data):
            self.assertEqual(metadata["environment"], "client_and_server")
            result = original(metadata, filename, data)
            result["environment"] = "client_only"
            return result
        with tempfile.TemporaryDirectory() as tmp, \
                patch.object(fr, "verify_public_jar", return_value=(jar, (99, {}), FIXED_PINS)), \
                patch.object(fr, "public_release", return_value=(99, {})), \
                patch.object(mr, "create_version", side_effect=wrong_environment) as call:
            self.fail(fr.upload_one, self.gh, mr, p, Path(tmp), write=True)
            self.assertEqual(call.call_count, 1)
            self.assertEqual(len(mr.posts), 1)

    def test_public_asset_forgery_even_with_matching_sums_and_approved_hash_is_not_ci(self):
        # Even if a public asset, its checksums, and an owner's entered SHA agree,
        # the uploaded bytes must still be the original retained CI JAR.
        p = self.p
        with tempfile.TemporaryDirectory() as tmp, contextlib.redirect_stdout(io.StringIO()):
            root = Path(tmp)
            assets, notes = fr.prepare_family(self.gh, p, root, source=self.fixture.source)
            mc = "1.20.2"
            name = fr.jar_name(p["version"], mc)
            with zipfile.ZipFile(io.BytesIO(self.fixture.jars[mc])) as z:
                changed = {n: z.read(n) for n in z.namelist()}
            changed["assets/custom-enchants/extra-review-fixture.txt"] = b"not original CI bytes"
            forged = datazip(changed)
            (assets/name).write_bytes(forged)
            provenance = json.loads((assets/fr.PROVENANCE_NAME).read_text())
            row = next(r for r in provenance["targets"] if r["minecraft"] == mc)
            row["jar_sha256"] = fr.sha256(forged)
            row["jar_size"] = len(forged)
            (assets/fr.PROVENANCE_NAME).write_bytes(compact(provenance))
            (assets/fr.SUMS_NAME).write_bytes(fr.sums_bytes(provenance["targets"]))
            self.gh.set_release(assets)
            upload = fr.plan(env(RELEASE_MC=mc, EXPECTED_JAR_SHA256=fr.sha256(forged)), "publish")
            mr = FakeMR(mc)
            out = root / "forged"; out.mkdir()
            self.fail(fr.upload_one, self.gh, mr, upload, out, write=True,
                      source=self.fixture.source, downloader=self.gh.public_download)
            self.assertEqual(mr.posts, [])

    def test_missing_legacy_ci_artifact_and_stale_branch_refuse_before_download(self):
        self.gh.artifacts.pop(0)
        with tempfile.TemporaryDirectory() as tmp:
            self.fail(fr.prepare_family, self.gh, self.p, Path(tmp), source=self.fixture.source)
            self.assertEqual(self.gh.downloads, [])
        self.gh = FakeGH(self.p, self.fixture)
        self.gh.branch = "b" * 40
        with tempfile.TemporaryDirectory() as tmp:
            self.fail(fr.prepare_family, self.gh, self.p, Path(tmp), source=self.fixture.source)
            self.assertEqual(self.gh.downloads, [])

    def test_wrong_immutable_source_version_refused(self):
        self.fixture.files["gradle.properties"] = self.fixture.files["gradle.properties"].replace(
            b"mod_version=3.3.0", b"mod_version=3.3.1")
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp) / "source"
            fr.trusted_source(self.p, root, source=self.fixture.source)
            self.fail(fr.properties_for, self.p, "1.20.2", root)

    def test_modrinth_global_tag_exact_pin_duplicate_numbers_and_hashes(self):
        mc = "1.20.2"
        jar = self.fixture.jars[mc]
        p = fr.plan(env(RELEASE_MC=mc, EXPECTED_JAR_SHA256=fr.sha256(jar)), "publish")
        mr = FakeMR(mc)
        fr.modrinth_destination(mr, p, jar, FIXED_PINS)
        mr.tags[0]["version_type"] = "snapshot"
        self.fail(fr.modrinth_destination, mr, p, jar, FIXED_PINS)
        mr.tags[0]["version_type"] = "release"
        mr.pins["P7dR8mSH"][0]["version_number"] = "wrong"
        self.fail(fr.modrinth_destination, mr, p, jar, FIXED_PINS)
        mr.pins["P7dR8mSH"][0]["version_number"] = FIXED_PINS["P7dR8mSH"]
        mr.versions.append({"version_number": p["number"], "files": [], "game_versions": [mc]})
        self.fail(fr.modrinth_destination, mr, p, jar, FIXED_PINS)
        mr.versions[-1] = {"version_number": "other", "files":[{"hashes":{"sha512":hashlib.sha512(jar).hexdigest()}}]}
        self.fail(fr.modrinth_destination, mr, p, jar, FIXED_PINS)
        self.assertEqual(mr.posts, [])


if __name__ == "__main__":
    unittest.main()
