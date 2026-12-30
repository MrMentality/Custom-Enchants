"""All exact target profiles use one resolver and preserve the reviewed baseline."""
import json
from pathlib import Path
import tempfile
import unittest
from target_config import ROOT, TARGETS, COMPONENT_TARGETS, generate, resolve, manifest_bytes
from verify import VerificationError, gradle_properties

class TargetConfigTests(unittest.TestCase):
    def test_default_manifest_identity_and_exact_gate(self):
        p = resolve('1.20.1')
        original = (ROOT / 'src/main/resources/fabric.mod.json').read_text()
        self.assertEqual(manifest_bytes('1.20.1', p), original.replace('${version}', p['mod_version']).encode())
        self.assertNotIn('archive_minecraft_suffix', p)
        self.assertEqual(p['fabric_api_version'], '0.92.7+1.20.1')
        self.assertEqual(p['cloth_config_version'], '11.1.118')
        self.assertEqual(p['loader_version'], '0.18.4')
        self.assertEqual(p['modmenu_version'], '7.2.2')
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
                self.assertEqual(p['java_version'], '21' if target in COMPONENT_TARGETS else '17')
                self.assertEqual(main['depends']['java'], '>=' + p['java_version'])
                if target in COMPONENT_TARGETS: self.assertEqual(testmod['depends']['java'], '>=21')
                for side, name in (('main','custom-enchants.mixins.json'),('client','custom-enchants.client.mixins.json')):
                    mixins = json.loads((output / side / name).read_text())
                    self.assertEqual(mixins['compatibilityLevel'], 'JAVA_' + p['java_version'])
                self.assertEqual(main['depends']['cloth-config'], '>=' + p['cloth_config_version'])
                self.assertEqual(main['suggests']['modmenu'], '>=' + p['modmenu_version'])
                self.assertEqual(len(main['mixins']), 2)
                self.assertEqual(main['mixins'][1]['environment'], 'client')
                self.assertEqual(p.get('archive_minecraft_suffix',''), '' if target == '1.20.1' else 'mc' + target)
    def test_reject_unsupported_and_path_values(self):
        for target in ('1.20.7','1.21.1','../1.20.2','1.20.*',''):
            with self.subTest(target=target), self.assertRaises(VerificationError): resolve(target)

if __name__ == '__main__': unittest.main()
