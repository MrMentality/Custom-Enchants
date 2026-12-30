"""Offline repository-layout and documentation contracts for the central branch."""
from pathlib import Path
import re
import subprocess
import sys
import unittest
from urllib.parse import unquote, urlsplit

import family_release as fr


ROOT = Path(__file__).resolve().parents[2]


class CentralLayoutTests(unittest.TestCase):
    def test_main_contains_no_standalone_build(self):
        for name in ("src", "gradle", "gradlew", "gradlew.bat", "build.gradle", "settings.gradle",
                     "gradle.properties"):
            with self.subTest(path=name):
                self.assertFalse((ROOT / name).exists(), "Minecraft builds belong in the family branches")
        icon = ROOT / "docs/assets/custom-enchants.png"
        self.assertTrue(icon.is_file())
        self.assertEqual(icon.read_bytes()[:8], b"\x89PNG\r\n\x1a\n")

    def test_ci_keeps_identity_and_runs_central_offline_gates(self):
        workflows = ROOT / ".github/workflows"
        self.assertFalse((workflows / "release-draft.yml").exists())
        self.assertFalse((workflows / "publish-modrinth.yml").exists())
        ci = (workflows / "ci.yml").read_text(encoding="utf-8")
        self.assertRegex(ci, r"(?m)^name: CI$")
        self.assertRegex(ci, r"(?m)^  validate:$")
        self.assertIn("unittest discover -s .github/scripts -p 'test_*.py'", ci)
        self.assertIn("unittest discover -s .github/scripts/legacy-trusted -p 'test_*.py'", ci)
        for obsolete in ("./gradlew", "setup-gradle@", "setup-java@"):
            self.assertNotIn(obsolete, ci)
        dependabot = (ROOT / ".github/dependabot.yml").read_text(encoding="utf-8")
        self.assertNotIn("package-ecosystem: gradle", dependabot)
        self.assertIn('target-branch: "main"', dependabot)

    def test_family_trusted_inputs_remain_self_contained(self):
        for family, targets in fr.FAMILIES.items():
            trust = fr.TRUST / family
            expected = {"ci.yml", "verify.py", "target_config.py"} | {fr.expected_gt_file(mc) for mc in targets}
            self.assertEqual({p.name for p in trust.iterdir() if p.is_file()}, expected)
            self.assertRegex((trust / "ci.yml").read_text(encoding="utf-8"), r"(?m)^name: CI$")
            self.assertTrue((fr.NOTES / "3.3.0" / (family + ".md")).is_file())

    def test_retired_direct_standalone_entrypoints_refuse(self):
        for name in ("release_draft.py", "publish_modrinth.py"):
            with self.subTest(script=name):
                result = subprocess.run(
                    [sys.executable, "-B", str(ROOT / ".github/scripts" / name)],
                    cwd=ROOT, capture_output=True, text=True, timeout=10,
                    check=False,
                )
                self.assertEqual(result.returncode, 1)
                self.assertIn("Standalone publication is retired", result.stderr)

    def test_all_relative_document_links_and_images_exist(self):
        docs = [ROOT / "README.md", *ROOT.glob("docs/**/*.md"), *ROOT.glob(".github/**/*.md")]
        references = 0
        for path in sorted(docs):
            if not path.is_file():
                continue
            text = path.read_text(encoding="utf-8")
            # In-code illustrations are not navigation links.
            text = re.sub(r"(?ms)^```[^\n]*\n.*?^```[ \t]*$", "", text)
            for markdown, html_src in re.findall(r'\]\(([^ )]+)\)|\bsrc="([^"\n]+)"', text):
                target = markdown or html_src
                url = urlsplit(target)
                if url.scheme or target.startswith(("#", "//")):
                    continue
                linked = (path.parent / unquote(url.path)).resolve()
                references += 1
                with self.subTest(document=path.relative_to(ROOT), link=target):
                    self.assertTrue(linked.is_relative_to(ROOT), "Relative doc link escapes repository")
                    self.assertTrue(linked.exists(), "Relative doc target missing")
                    if url.fragment and linked.suffix.lower() == ".md":
                        headings = re.findall(r"(?m)^#{1,6}\s+(.+)$", linked.read_text(encoding="utf-8"))
                        slugs = {re.sub(r"[^\w -]", "", h.lower()).replace(" ", "-") for h in headings}
                        self.assertIn(unquote(url.fragment), slugs, "Markdown anchor missing")
        self.assertGreaterEqual(references, 70, "Documentation scope unexpectedly shrank")


if __name__ == "__main__":
    unittest.main()
