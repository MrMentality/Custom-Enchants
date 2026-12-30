"""All exact target profiles use one resolver and preserve the reviewed baseline."""
import hashlib
import json
from pathlib import Path
import tempfile
import unittest
from target_config import ROOT, TARGETS, NEWER_TARGETS, POST_DATA_CHANGE_TARGETS, VALUE_STORAGE_TARGETS, LATE_TARGETS, FINAL_TARGETS, generate, resolve, manifest_bytes, resource_overrides
from verify import VerificationError, gradle_properties, load_expected_ids, SWORD_FIELDS_12111

class TargetConfigTests(unittest.TestCase):
    def test_default_manifest_identity_and_exact_gate(self):
        p = resolve('1.21.1')
        original = (ROOT / 'src/main/resources/fabric.mod.json').read_text()
        self.assertEqual(manifest_bytes('1.21.1', p), original.replace('${version}', p['mod_version']).encode())
        self.assertEqual(p['archive_minecraft_suffix'], 'mc1.21.1')
        self.assertEqual(p['fabric_api_version'], '0.116.15+1.21.1')
        self.assertEqual(p['cloth_config_version'], '15.0.140')
        self.assertEqual(p['loader_version'], '0.19.3')
        self.assertEqual(p['modmenu_version'], '11.0.4')
    def test_each_exact_manifest(self):
        for target in TARGETS:
            with self.subTest(target=target), tempfile.TemporaryDirectory() as temp:
                output = Path(temp)
                p = generate(target, output)
                self.assertEqual(gradle_properties(output / 'effective.properties'), p)
                main = json.loads((output / 'main/fabric.mod.json').read_text())
                testmod = json.loads((output / 'testmod/fabric.mod.json').read_text())
                self.assertEqual(main['id'], 'custom-enchants')
                self.assertEqual(main['authors'], ['MrMentality'])
                self.assertEqual(main['version'], p['mod_version'])
                self.assertEqual(main['environment'], '*')
                for data in (main, testmod):
                    self.assertEqual(data['depends']['minecraft'], target)
                    self.assertEqual(data['depends']['fabricloader'], '>=' + p['loader_version'])
                    self.assertEqual(data['depends']['fabric-api'], '>=' + p['fabric_api_version'])
                self.assertEqual(p['java_version'], '21')
                self.assertEqual(p['compat_profile'], 'v12111' if target in FINAL_TARGETS else 'v1219' if target in LATE_TARGETS else 'v1216' if target in VALUE_STORAGE_TARGETS else 'v1215' if target in POST_DATA_CHANGE_TARGETS else 'v1212' if target in NEWER_TARGETS else 'v1211')
                self.assertEqual(main['depends']['java'], '>=' + p['java_version'])
                for side, name in (('main','custom-enchants.mixins.json'),('client','custom-enchants.client.mixins.json')):
                    mixins = json.loads((output / side / name).read_text())
                    self.assertEqual(mixins['compatibilityLevel'], 'JAVA_' + p['java_version'])
                self.assertEqual(main['depends']['cloth-config'], '>=' + p['cloth_config_version'])
                self.assertEqual(main['suggests']['modmenu'], '>=' + p['modmenu_version'])
                self.assertEqual(len(main['mixins']), 2)
                self.assertEqual(main['mixins'][1]['environment'], 'client')
                self.assertEqual(p.get('archive_minecraft_suffix',''), 'mc' + target)
                original_testmod = json.loads((ROOT / 'src/testmod/resources/fabric.mod.json').read_text())
                expected_entrypoints = list(original_testmod['entrypoints']['fabric-gametest'])
                if target == '1.21.11':
                    expected_entrypoints.append('com.mentality.customenchants.gametest.SpearAcquisitionGameTests')
                self.assertEqual(testmod['entrypoints']['fabric-gametest'], expected_entrypoints)
                files = {f.relative_to(output / 'main').as_posix(): f.read_bytes()
                         for f in (output / 'main/data').rglob('*') if f.is_file()}
                self.assertEqual(files, resource_overrides(target))
                self.assertEqual(set(files), set(SWORD_FIELDS_12111) if target == '1.21.11' else set())
    def test_native_registry_names_preserve_every_legacy_mod_case(self):
        old = load_expected_ids(ROOT / 'gradle/verification/gametest-expected.txt')
        new = load_expected_ids(ROOT / 'gradle/verification/gametest-expected-v1215.txt')
        seam_regression = 'custom-enchants-testmod:feedback_game_tests_actual_confirmed_shield_block_triggers_guardian_grace_only'
        self.assertIn(seam_regression, new)
        self.assertEqual({case for case in new if not case.startswith('custom-enchants-testmod:')}, {'minecraft:always_pass'})
        migrated = set()
        for case in new - {seam_regression}:
            if not case.startswith('custom-enchants-testmod:'):
                continue
            name = case[len('custom-enchants-testmod:'):]
            owner, separator, method = name.partition('_game_tests_')
            self.assertTrue(owner and separator and method, case)
            migrated.add(owner.replace('_', '') + 'gametests.' + method.replace('_', ''))
        self.assertEqual(len(old), 31)
        self.assertEqual(migrated, old)
        self.assertEqual(len(migrated) + 1, sum(case.startswith('custom-enchants-testmod:') for case in new))
    def test_late_native_inventory_preserves_previous_cases_and_distinct_regressions(self):
        old = load_expected_ids(ROOT / 'gradle/verification/gametest-expected-v1215.txt')
        late = load_expected_ids(ROOT / 'gradle/verification/gametest-expected-v1219.txt')
        final = load_expected_ids(ROOT / 'gradle/verification/gametest-expected-v12111.txt')
        additions = {
            'custom-enchants-testmod:custom_enchants_game_tests_shadow_blade_uses_open_floor_candidate_with_real_server_player_harness',
            'custom-enchants-testmod:custom_enchants_game_tests_sky_rage_runtime_definition_rejects_standard_trident_and_sword',
            'custom-enchants-testmod:lumberjack_magnet_game_tests_event_decay_works_without_random_ticks_and_respects_block_drops',
            'custom-enchants-testmod:utility_game_tests_auto_smelt_and_magnet_capture_final_ingot',
        }
        self.assertEqual(len(old), 33)
        self.assertEqual(late, old | additions)
        self.assertEqual(len(late), 37)
        self.assertEqual(final, late | {'custom-enchants-testmod:spear_acquisition_game_tests_poison_blade_preserves_documented_spear_support'})
        self.assertEqual(len(final), 38)

    def test_common_toolchain_matches_verified_official_release(self):
        self.assertEqual(resolve('1.21.11')['loom_version'], '1.14.10')
        wrapper = gradle_properties(ROOT / 'gradle/wrapper/gradle-wrapper.properties')
        self.assertEqual(wrapper['distributionUrl'], r'https\://services.gradle.org/distributions/gradle-9.5.1-bin.zip')
        self.assertEqual(wrapper['distributionSha256Sum'], 'bafc141b619ad6350fd975fc903156dd5c151998cc8b058e8c1044ab5f7b031f')
        for path, digest in (
            ('gradle/wrapper/gradle-wrapper.jar', '497c8c2a7e5031f6aa847f88104aa80a93532ec32ee17bdb8d1d2f67a194a9c7'),
            ('gradlew', '45bda8deaef01b732f07bd317f962a736e349c6faa6662829bc0f41293b51212'),
            ('gradlew.bat', '9e62ee9a1c6eb7cecc90e55acc3ff09a1631ccfe3edddf180538a1e42b1532dc'),
        ):
            raw = (ROOT / path).read_bytes()
            if path.endswith('.bat'):
                raw = raw.replace(bytes((13, 10)), bytes((10,)))
            self.assertEqual(hashlib.sha256(raw).hexdigest(), digest, path)
        self.assertIn("id 'net.fabricmc.fabric-loom-remap'", (ROOT / 'build.gradle').read_text())

    def test_reject_unsupported_and_path_values(self):
        for target in ('1.21.12','26.1','../1.21.2','1.21.*',''):
            with self.subTest(target=target), self.assertRaises(VerificationError): resolve(target)

if __name__ == '__main__': unittest.main()
