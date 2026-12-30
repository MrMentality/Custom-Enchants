#!/usr/bin/env python3
"""Resolve one reviewed Minecraft target profile and its exact Fabric manifests."""
import argparse
import json
from pathlib import Path
import sys
from verify import gradle_properties, require, VerificationError, unique_pairs

ROOT = Path(__file__).resolve().parents[2]
TARGETS = ('1.20.1', '1.20.2', '1.20.3', '1.20.4', '1.20.5', '1.20.6')
COMPONENT_TARGETS = ('1.20.5', '1.20.6')
PROFILE_KEYS = {'minecraft_version', 'minecraft_requirement', 'loader_version', 'fabric_api_version',
                'cloth_config_version', 'modmenu_version', 'archive_minecraft_suffix', 'compat_profile', 'java_version'}


def resolve(target, root=ROOT):
    require(target in TARGETS, f'Unsupported mcTarget: {target}')
    common = gradle_properties(root / 'gradle.properties')
    require(common.get('minecraft_version') == '1.20.1' and common.get('minecraft_requirement') == '1.20.1'
            and common.get('compat_profile') == 'v1201' and common.get('java_version') == '17' and 'archive_minecraft_suffix' not in common,
            'Default historical 1.20.1 profile is missing or changed')
    result = dict(common)
    if target != '1.20.1':
        profile = gradle_properties(root / 'gradle/targets' / (target + '.properties'))
        require(set(profile) == PROFILE_KEYS and profile['minecraft_version'] == target
                and profile['minecraft_requirement'] == target and profile['archive_minecraft_suffix'] == 'mc' + target
                and profile['compat_profile'] == ('v1205' if target in COMPONENT_TARGETS else 'v1202')
                and profile['java_version'] == ('21' if target in COMPONENT_TARGETS else '17'), 'Invalid exact target profile')
        result.update(profile)
    return result


def manifest_bytes(target, props, root=ROOT, testmod=False):
    name = 'testmod' if testmod else 'main'
    raw = (root / f'src/{name}/resources/fabric.mod.json').read_text(encoding='utf-8')
    data = json.loads(raw, object_pairs_hook=unique_pairs)
    # The default metadata uses an exact Minecraft gate, like all family targets.
    require(data['depends']['minecraft'] == '1.20.1', 'Source manifest is not the reviewed base')
    if target == '1.20.1':
        return raw.encode('utf-8') if testmod else raw.replace('${version}', props['mod_version']).encode('utf-8')
    depends = data['depends']
    depends['minecraft'] = props['minecraft_requirement']
    depends['fabricloader'] = '>=' + props['loader_version']
    depends['fabric-api'] = '>=' + props['fabric_api_version']
    if not testmod or target in COMPONENT_TARGETS:
        depends['java'] = '>=' + props['java_version']
    if not testmod:
        data['version'] = props['mod_version']
        data['description'] = f'A configurable collection of gameplay enchantments for Minecraft {target} on Fabric.'
        depends['cloth-config'] = '>=' + props['cloth_config_version']
        data['suggests']['modmenu'] = '>=' + props['modmenu_version']
    return (json.dumps(data, ensure_ascii=False, indent=2) + '\n').encode('utf-8')


def generate(target, output, root=ROOT):
    props = resolve(target, root)
    output.mkdir(parents=True, exist_ok=True)
    (output / 'effective.properties').write_text(''.join(f'{k}={v}\n' for k,v in sorted(props.items())), encoding='utf-8')
    for testmod, name in ((False,'main'), (True,'testmod')):
        dest = output / name
        dest.mkdir(exist_ok=True)
        (dest / 'fabric.mod.json').write_bytes(manifest_bytes(target, props, root, testmod))
    for side, filename in (("main", "custom-enchants.mixins.json"), ("client", "custom-enchants.client.mixins.json")):
        raw = (root / f'src/{side}/resources' / filename).read_bytes()
        require(json.loads(raw, object_pairs_hook=unique_pairs)['compatibilityLevel'] == 'JAVA_17',
                f'Unexpected common mixin compatibility level: {filename}')
        dest = output / side
        dest.mkdir(exist_ok=True)
        if target in COMPONENT_TARGETS:
            raw = raw.replace(b'"JAVA_17"', b'"JAVA_21"', 1)
        (dest / filename).write_bytes(raw)
    return props


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--target', default='1.20.1')
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    try:
        generate(args.target, args.output)
    except (VerificationError, OSError, ValueError, KeyError) as exc:
        print(f'Target profile rejected: {exc}', file=sys.stderr)
        return 1
    return 0

if __name__ == '__main__':
    sys.exit(main())
