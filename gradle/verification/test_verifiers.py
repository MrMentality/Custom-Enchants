"""Synthetic positive and negative fixtures; these are not Minecraft GameTest runs."""

import contextlib
import io
import os
import json
from pathlib import Path
import tempfile
import unittest
import warnings
import xml.etree.ElementTree as ET
import zipfile

from verify import ENTRYPOINTS, MIXINS, OWNER_URL, REQUIRED, VerificationError, load_expected_ids, verify_gametest, verify_release


DIR = Path(__file__).parent
PROJECT = DIR.parent.parent


from verify import FAMILY_121, REQUIRED_121_DATA, SWORD_FIELDS_12111, expected_sword_selector

class GameTestVerifierTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.report = Path(self.temp.name) / "results.xml"
        self.ids = load_expected_ids(DIR / "gametest-expected.txt")

    def fixture(self):
        root = ET.Element("testsuite")
        suite = ET.SubElement(root, "testsuite", timestamp="2026-12-29T00:00:00.012345678Z", time="4.25")
        for name in sorted(self.ids):
            ET.SubElement(suite, "testcase", name=name, classname="fabric-gametest-api-v1:empty", time="0.05")
        return root, suite

    def write(self, root):
        ET.ElementTree(root).write(self.report, encoding="utf-8", xml_declaration=True)

    def verify(self, tree):
        self.write(tree)
        with contextlib.redirect_stdout(io.StringIO()):
            verify_gametest(self.report, self.ids)

    def test_exact_complete_game_test_report_passes(self):
        root, _ = self.fixture()
        self.verify(root)

    def test_order_does_not_matter(self):
        root, suite = self.fixture()
        suite[:] = reversed(list(suite))
        self.verify(root)

    def test_missing_case_rejected(self):
        root, suite = self.fixture()
        suite.remove(suite[0])
        with self.assertRaisesRegex(VerificationError, "missing=1"):
            self.verify(root)

    def test_additional_case_rejected(self):
        root, suite = self.fixture()
        ET.SubElement(suite, "testcase", name="unexpected", classname="empty", time="0")
        with self.assertRaisesRegex(VerificationError, "unexpected=1"):
            self.verify(root)

    def test_duplicate_rejected_even_with_same_total(self):
        root, suite = self.fixture()
        suite[1].set("name", suite[0].get("name"))
        with self.assertRaisesRegex(VerificationError, "missing=1.*duplicate=1"):
            self.verify(root)

    def test_failure_error_skipped_or_unknown_child_rejected(self):
        for tag in ("failure", "error", "skipped", "unknown"):
            with self.subTest(tag=tag):
                root, suite = self.fixture()
                ET.SubElement(suite[0], tag)
                with self.assertRaisesRegex(VerificationError, "failed/skipped=1"):
                    self.verify(root)

    def test_malformed_xml_rejected(self):
        self.report.write_text("<testsuite><testsuite>")
        with self.assertRaisesRegex(VerificationError, "Malformed"):
            verify_gametest(self.report, self.ids)

    def test_bad_inventory_rejected(self):
        inventory = self.report.with_name("expected.txt")
        for content in ("", "x\nx\n", "bad id\n"):
            with self.subTest(content=content):
                inventory.write_text(content)
                with self.assertRaises(VerificationError):
                    load_expected_ids(inventory)

    def test_missing_report_rejected(self):
        with self.assertRaisesRegex(VerificationError, "Missing"):
            verify_gametest(self.report, self.ids)

    def test_empty_suite_rejected(self):
        root, suite = self.fixture()
        suite[:] = []
        with self.assertRaisesRegex(VerificationError, "present=0"):
            self.verify(root)

    def test_case_without_id_rejected(self):
        root, suite = self.fixture()
        del suite[0].attrib["name"]
        with self.assertRaisesRegex(VerificationError, "name"):
            self.verify(root)

    def test_bad_duration_rejected(self):
        root, suite = self.fixture()
        suite[0].set("time", "NaN")
        with self.assertRaisesRegex(VerificationError, "duration"):
            self.verify(root)

    def test_nested_or_wrong_shape_rejected(self):
        root, suite = self.fixture()
        with self.assertRaisesRegex(VerificationError, "shape"):
            self.verify(suite)
        suite.append(ET.Element("testsuite"))
        with self.assertRaisesRegex(VerificationError, "Unexpected element"):
            self.verify(root)

    def test_nonzero_suite_failure_count_rejected(self):
        root, suite = self.fixture()
        suite.set("failures", "1")
        with self.assertRaisesRegex(VerificationError, "Inconsistent"):
            self.verify(root)

    def test_dtd_rejected(self):
        self.report.write_text('<!DOCTYPE testsuite><testsuite/>')
        with self.assertRaisesRegex(VerificationError, "DTD"):
            verify_gametest(self.report, self.ids)


class ReleaseVerifierTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.properties = Path(os.environ.get("CE_TARGET_PROPERTIES", str(PROJECT / "gradle.properties")))
        self.props = dict(line.split("=", 1) for line in self.properties.read_text().splitlines()
                          if "=" in line and not line.startswith("#"))
        self.license = PROJECT / "LICENSE"
        self.mc = self.props["minecraft_version"]
        self.java = 17 if self.mc in {"1.20.1", "1.20.2", "1.20.3", "1.20.4"} else 21
        suffix = "-" + self.props["archive_minecraft_suffix"] if "archive_minecraft_suffix" in self.props else ""
        self.jar = self.root / ("custom-enchants-" + self.props["mod_version"] + suffix + ".jar")
        self.mod = {
            "schemaVersion": 1, "id": "custom-enchants", "version": self.props["mod_version"],
            "name": "Mentalitys | Custom Enchantments", "description": "Fixture Minecraft " + self.mc,
            "environment": "*", "authors": ["MrMentality"], "license": "GPL-3.0-only",
            "contact": {"sources": OWNER_URL, "issues": OWNER_URL + "/issues"},
            "icon": "assets/custom-enchants/icon.png", "entrypoints": ENTRYPOINTS, "mixins": MIXINS,
            "depends": {
                "minecraft": self.props.get("minecraft_requirement", "~" + self.mc), "java": ">=" + str(self.java),
                "fabricloader": ">=" + self.props["loader_version"],
                "fabric-api": ">=" + self.props["fabric_api_version"],
                "cloth-config": ">=" + self.props["cloth_config_version"],
            },
            "suggests": {"modmenu": ">=" + self.props["modmenu_version"]},
        }
        self.entries = {key: b"fixture" for key in REQUIRED}
        if self.mc in FAMILY_121:
            for name in REQUIRED_121_DATA:
                resource_root = "src/compat/v12111/main/resources" if self.mc == "1.21.11" and name in SWORD_FIELDS_12111 else "src/main/resources"
                self.entries[name] = (PROJECT / resource_root / name).read_bytes()
        self.entries["LICENSE_custom-enchants"] = self.license.read_bytes()
        for name in ("custom-enchants.mixins.json", "custom-enchants.client.mixins.json"):
            self.entries[name] = json.dumps({"compatibilityLevel": f"JAVA_{self.java}"}).encode()
        self.entries["com/mentality/customenchants/FixtureHelper.class"] = b"\xca\xfe\xba\xbe\x00\x00" + (self.java + 44).to_bytes(2, "big")
        for classes in ENTRYPOINTS.values():
            for cls in classes:
                self.entries[cls.replace(".", "/") + ".class"] = b"\xca\xfe\xba\xbe\x00\x00" + (self.java + 44).to_bytes(2, "big")

    def write(self, metadata=None):
        self.entries["fabric.mod.json"] = json.dumps(self.mod).encode() if metadata is None else metadata
        with zipfile.ZipFile(self.jar, "w") as archive:
            for name, data in self.entries.items():
                archive.writestr(name, data)

    def verify(self):
        with contextlib.redirect_stdout(io.StringIO()):
            verify_release(self.jar, self.properties, self.license)

    def test_valid_fixture_passes(self):
        self.write()
        self.verify()

    def test_wrong_target_sword_selector_rejected(self):
        if self.mc not in FAMILY_121:
            self.skipTest("Only the data-driven family has these selectors")
        for name, field in SWORD_FIELDS_12111.items():
            with self.subTest(name=name):
                original = self.entries[name]
                data = json.loads(original)
                data[field] = expected_sword_selector("1.21.10" if self.mc == "1.21.11" else "1.21.11")
                self.entries[name] = json.dumps(data).encode()
                self.write()
                with self.assertRaisesRegex(VerificationError, "Wrong target sword selector"):
                    self.verify()
                self.entries[name] = original

    def test_fabric_metadata_values_must_match(self):
        for key, bad in (("authors", ["mentality"]), ("license", "CC0-1.0"),
                         ("contact", {"sources": "https://github.com/old/Custom-Enchants"}),
                         ("version", "${version}"), ("id", "custom-enchants-testmod"),
                         ("depends", {}), ("mixins", ["custom-enchants.client.mixins.json"])):
            with self.subTest(key=key):
                original = self.mod[key]
                self.mod[key] = bad
                self.write()
                with self.assertRaisesRegex(VerificationError, "metadata mismatch: " + key):
                    self.verify()
                self.mod[key] = original

    def test_duplicate_json_key_rejected(self):
        self.write(b'{"id":"custom-enchants","id":"other"}')
        with self.assertRaisesRegex(VerificationError, "Duplicate JSON"):
            self.verify()

    def test_required_entry_missing(self):
        self.entries.pop("custom-enchants.mixins.json")
        self.write()
        with self.assertRaisesRegex(VerificationError, "missing entries"):
            self.verify()

    def test_missing_production_class_rejected(self):
        self.entries.pop(ENTRYPOINTS["main"][0].replace(".", "/") + ".class")
        self.write()
        with self.assertRaisesRegex(VerificationError, "Missing main entrypoint"):
            self.verify()

    def test_wrong_class_target_rejected(self):
        self.entries[ENTRYPOINTS["main"][0].replace(".", "/") + ".class"] = b"\xca\xfe\xba\xbe\x00\x00\x00\x00"
        self.write()
        with self.assertRaisesRegex(VerificationError, "Java class version"):
            self.verify()

    def test_missing_data_driven_definition_rejected(self):
        if self.mc not in FAMILY_121: self.skipTest("Only data-driven family targets")
        self.entries.pop("data/custom-enchants/enchantment/double_jump.json")
        self.write()
        with self.assertRaisesRegex(VerificationError, "missing entries"):
            self.verify()

    def test_invalid_packaged_data_driven_definition_rejected(self):
        if self.mc not in FAMILY_121: self.skipTest("Only data-driven family targets")
        self.entries["data/custom-enchants/enchantment/double_jump.json"] = b"[]"
        self.write()
        with self.assertRaisesRegex(VerificationError, "Invalid data-driven registry resource"):
            self.verify()

    def test_wrong_non_entrypoint_class_target_rejected(self):
        self.entries["com/mentality/customenchants/FixtureHelper.class"] = b"\xca\xfe\xba\xbe\x00\x00\x00\x00"
        self.write()
        with self.assertRaisesRegex(VerificationError, "Java class version"):
            self.verify()

    def test_wrong_mixin_compatibility_rejected(self):
        self.entries["custom-enchants.client.mixins.json"] = json.dumps({"compatibilityLevel": "JAVA_8"}).encode()
        self.write()
        with self.assertRaisesRegex(VerificationError, "Wrong mixin Java compatibility level"):
            self.verify()

    def test_wrong_in_archive_license_rejected(self):
        self.entries["LICENSE_custom-enchants"] = b"wrong license"
        self.write()
        with self.assertRaisesRegex(VerificationError, "Packaged LICENSE"):
            self.verify()

    def test_wrong_artifact_filename_rejected(self):
        self.jar = self.root / "source.jar"
        self.write()
        with self.assertRaisesRegex(VerificationError, "remapped release"):
            self.verify()

    def test_forbidden_entries_rejected(self):
        for name in ("/absolute", "../parent", "x/../y", "C:/bad", "x\\bad",
                     "docs/guide.txt", "foo/Test.java", "data/custom-enchants-testmod/structure.snbt",
                     "com/mentality/customenchants/gametest/Test.class"):
            with self.subTest(name=name):
                self.entries[name] = b"bad"
                self.write()
                with self.assertRaisesRegex(VerificationError, "Unsafe|Forbidden"):
                    self.verify()
                del self.entries[name]

    def test_duplicate_zip_entry_rejected(self):
        self.write()
        with warnings.catch_warnings():
            warnings.simplefilter("ignore", UserWarning)
            with zipfile.ZipFile(self.jar, "a") as archive:
                archive.writestr("fabric.mod.json", b"{}")
        with self.assertRaisesRegex(VerificationError, "Duplicate ZIP"):
            self.verify()


if __name__ == "__main__":
    unittest.main()
