#!/usr/bin/env python3
"""Read-only validation of the actual Fabric GameTest report and remapped release JAR."""

import argparse
from collections import Counter
import datetime
import json
import math
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET
import zipfile


class VerificationError(Exception):
    pass


def require(condition, message):
    if not condition:
        raise VerificationError(message)


def non_negative_seconds(value, label):
    try:
        number = float(value)
    except (TypeError, ValueError):
        raise VerificationError(f"{label}: missing or invalid duration") from None
    require(math.isfinite(number) and number >= 0, f"{label}: invalid duration")


def load_expected_ids(path):
    ids = [line.strip() for line in path.read_text(encoding="utf-8").splitlines()
           if line.strip() and not line.lstrip().startswith("#")]
    require(ids and len(ids) == len(set(ids)), "Expected GameTest inventory is empty or contains duplicate IDs")
    require(all(re.fullmatch(r"[a-z0-9._:/-]+", value) for value in ids), "Invalid expected GameTest ID")
    return set(ids)


def verify_gametest(report, expected):
    require(expected, "No expected GameTests")
    require(report.is_file(), f"Missing GameTest report: {report}")
    require(report.stat().st_size <= 4 * 1024 * 1024, "GameTest report exceeds 4 MiB")
    xml = report.read_text(encoding="utf-8-sig")
    require("<!DOCTYPE" not in xml and "<!ENTITY" not in xml, "DTD/entity declarations are not allowed")
    try:
        tree = ET.fromstring(xml)
    except ET.ParseError as exc:
        raise VerificationError(f"Malformed GameTest XML: {exc}") from exc

    # All three pinned Mojang JUnitLikeTestReporter versions create a testsuite
    # wrapper containing exactly one testsuite (not the conventional testsuites).
    # Fail closed for surprising shapes, even if they contain valid testcase names.
    require(tree.tag == "testsuite" and len(tree) == 1 and tree[0].tag == "testsuite",
            "Unexpected GameTest report shape (expected testsuite/testsuite)")
    suite = tree[0]
    require(not (tree.text or "").strip() and not (suite.text or "").strip()
            and not (suite.tail or "").strip(), "Unexpected report text")
    try:
        # Java Instant may include nanoseconds; older Python parsers accept six
        # fractional digits only. Truncate sub-microsecond precision for parsing.
        raw = suite.get("timestamp", "").replace("Z", "+00:00")
        raw = re.sub(r"\.(\d{6})\d+(?=[+-]|$)", r".\1", raw)
        timestamp = datetime.datetime.fromisoformat(raw)
        require(timestamp.tzinfo is not None, "Missing GameTest timestamp timezone")
    except ValueError:
        raise VerificationError("Missing or invalid GameTest timestamp") from None
    non_negative_seconds(suite.get("time"), "GameTest suite")
    cases = list(suite)
    require(all(case.tag == "testcase" for case in cases), "Unexpected element in GameTest suite")

    # Actual reporters omit these counts; when present they must not contradict
    # the complete exact inventory and the lack of skipped/failed tests.
    for element in (tree, suite):
        for key, count in (("tests", len(cases)), ("failures", 0), ("errors", 0), ("skipped", 0), ("disabled", 0)):
            if key in element.attrib:
                raw = element.attrib[key]
                require(re.fullmatch(r"[0-9]+", raw) and int(raw) == count,
                        f"Inconsistent GameTest count: {key}={raw}, expected {count}")

    names = []
    failed = []
    for case in cases:
        name = case.get("name")
        require(name is not None and name.strip() == name and name, "GameTest testcase is missing a valid name")
        require(case.get("classname", "").strip(), f"{name}: missing testcase classname")
        non_negative_seconds(case.get("time"), name)
        require(not (case.text or "").strip() and not (case.tail or "").strip(), f"{name}: unexpected testcase text")
        names.append(name)
        # Vanilla emits only testcase children for failure/optional failure.
        # Reject ALL children, including failure, error, skipped or unknown nodes:
        # a runner format change must be reviewed, not silently counted as pass.
        if len(case):
            failed.append(f"{name} ({', '.join(child.tag for child in case)})")
        for marker in ("status", "result"):
            require(case.get(marker, "passed") in ("passed", "success"), f"{name}: non-success testcase {marker}")

    counts = Counter(names)
    missing = sorted(expected - counts.keys())
    extra = sorted(counts.keys() - expected)
    duplicates = sorted(name for name, count in counts.items() if count > 1)
    summary = (f"expected={len(expected)} present={len(cases)} missing={len(missing)} "
               f"unexpected={len(extra)} duplicate={len(duplicates)} failed/skipped={len(failed)}")
    require(not (missing or extra or duplicates or failed),
            f"GameTest evidence mismatch: {summary}; missing={missing}; unexpected={extra}; "
            f"duplicates={duplicates}; failed/skipped={failed}")
    print(f"GameTest XML verified: {summary}")


def unique_pairs(items):
    result = {}
    for key, value in items:
        require(key not in result, f"Duplicate JSON key: {key}")
        result[key] = value
    return result


def reject_json_constant(value):
    raise VerificationError(f"Non-finite JSON value: {value}")


def read_json(archive, name):
    require(archive.getinfo(name).file_size <= 1024 * 1024, f"Oversize JSON entry: {name}")
    try:
        return json.loads(archive.read(name).decode("utf-8"), object_pairs_hook=unique_pairs,
                          parse_constant=reject_json_constant)
    except (UnicodeError, json.JSONDecodeError) as exc:
        raise VerificationError(f"Invalid JSON in {name}: {exc}") from exc


def gradle_properties(path):
    props = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        stripped = line.strip()
        if not stripped or stripped.startswith(("#", "!")):
            continue
        key, sep, value = stripped.partition("=")
        require(sep and key not in props, f"Malformed or duplicate Gradle property: {key}")
        props[key] = value
    return props


MOD_ID = "custom-enchants"
OWNER_URL = "https://github.com/MrMentality/Custom-Enchants"
ENTRYPOINTS = {
    "main": ["com.mentality.customenchants.CustomEnchantsMod"],
    "client": ["com.mentality.customenchants.CustomEnchantsClient"],
    "modmenu": ["com.mentality.customenchants.config.ModMenuIntegration"],
}
MIXINS = ["custom-enchants.mixins.json", {"config": "custom-enchants.client.mixins.json", "environment": "client"}]
REQUIRED = {
    "META-INF/MANIFEST.MF", "fabric.mod.json", "LICENSE_custom-enchants",
    "assets/custom-enchants/icon.png", "assets/custom-enchants/lang/en_us.json",
    "assets/custom-enchants/lang/ru_ru.json", "custom-enchants.mixins.json",
    "custom-enchants.client.mixins.json",
}


FAMILY_121 = {"1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", "1.21.11"}
REQUIRED_121_DATA = {
    'data/custom-enchants/enchantment/auto_smelt.json',
    'data/custom-enchants/enchantment/double_jump.json',
    'data/custom-enchants/enchantment/drill.json',
    'data/custom-enchants/enchantment/feedback.json',
    'data/custom-enchants/enchantment/glow_strike.json',
    'data/custom-enchants/enchantment/guardians_grace.json',
    'data/custom-enchants/enchantment/kinetic_discharge.json',
    'data/custom-enchants/enchantment/lumberjack.json',
    'data/custom-enchants/enchantment/magnet.json',
    'data/custom-enchants/enchantment/poison_blade.json',
    'data/custom-enchants/enchantment/rebound.json',
    'data/custom-enchants/enchantment/sculk_bloom.json',
    'data/custom-enchants/enchantment/second_wind.json',
    'data/custom-enchants/enchantment/shadow_blade.json',
    'data/custom-enchants/enchantment/sky_rage.json',
    'data/custom-enchants/enchantment/tether_master.json',
    'data/custom-enchants/enchantment/vegetation.json',
    'data/custom-enchants/enchantment/vulnerability.json',
    'data/custom-enchants/enchantment/xp_syphon.json',
    'data/custom-enchants/tags/enchantment/exclusive_set/shield.json',
    'data/custom-enchants/tags/item/enchantable/axe.json',
    'data/custom-enchants/tags/item/enchantable/bow_and_crossbow.json',
    'data/custom-enchants/tags/item/enchantable/elytra.json',
    'data/custom-enchants/tags/item/enchantable/hoe.json',
    'data/custom-enchants/tags/item/enchantable/pickaxe.json',
    'data/custom-enchants/tags/item/enchantable/shield.json',
    'data/custom-enchants/tags/item/enchantable/sword_or_trident.json',
    'data/minecraft/tags/enchantment/non_treasure.json',
    'data/minecraft/tags/enchantment/on_random_loot.json',
    'data/minecraft/tags/enchantment/tradeable.json',
}


# 1.21.11 removes the old enchantable/sword tag. Preserve the accepted standalone
# definitions by changing only these four sword selectors, not enchantment eligibility generally.
SWORD_FIELDS_12111 = {
    'data/custom-enchants/enchantment/glow_strike.json': 'primary_items',
    'data/custom-enchants/enchantment/poison_blade.json': 'primary_items',
    'data/custom-enchants/enchantment/sculk_bloom.json': 'supported_items',
    'data/custom-enchants/enchantment/xp_syphon.json': 'supported_items',
}


def expected_sword_selector(mc):
    return '#minecraft:swords' if mc == '1.21.11' else '#minecraft:enchantable/sword'


def verify_release(jar, properties, license_path):
    props = gradle_properties(properties)
    mc = props["minecraft_version"]
    require(mc in (FAMILY_121 | {"1.20.1"}), f"Unsupported verification baseline: Minecraft {mc}")
    java = 17 if mc in {"1.20.1", "1.20.2", "1.20.3", "1.20.4"} else 21
    require(props.get("java_version", str(java)) == str(java), "Unexpected Java requirement")
    expected_mc_requirement = mc if mc in FAMILY_121 else "~" + mc
    require(props.get("minecraft_requirement", expected_mc_requirement) == expected_mc_requirement, "Unexpected Minecraft requirement")
    expected_version = props["mod_version"]
    suffix = f'-{props["archive_minecraft_suffix"]}' if "archive_minecraft_suffix" in props else ""
    if mc == "1.20.1":
        require(not suffix, "Unexpected 1.20.1 archive suffix")
    else:
        require(suffix == f"-mc{mc}", "Archive suffix must identify Minecraft version")
    require(jar.name == f'{props["archives_base_name"]}-{expected_version}{suffix}.jar',
            f"Not the expected remapped release artifact: {jar.name}")

    with zipfile.ZipFile(jar) as archive:
        infos = archive.infolist()
        names = [entry.filename for entry in infos]
        require(len(names) == len(set(names)), "Duplicate ZIP entries in release JAR")
        for entry in infos:
            name = entry.filename.rstrip("/") if entry.is_dir() else entry.filename
            parts = name.split("/")
            require(name and not any(part in {"", ".", ".."} for part in parts)
                    and not any(ch in name for ch in ("\\", ":")), f"Unsafe JAR entry: {entry.filename!r}")
            require(not (name.endswith(".java") or any(part in {"docs", ".git", "build", "run", "logs", "test", "testmod", "gametest"}
                                                       for part in parts)
                         or name.startswith("assets/custom-enchants-testmod/")
                         or name.startswith("data/custom-enchants-testmod/")),
                    f"Forbidden source/test/runtime entry: {entry.filename}")
        files = {entry.filename for entry in infos if not entry.is_dir()}
        missing = (REQUIRED | (REQUIRED_121_DATA if mc in FAMILY_121 else set())) - files
        require(not missing, f"Release JAR missing entries: {sorted(missing)}")
        require(archive.testzip() is None, "Release JAR has a corrupt ZIP entry")
        if mc in FAMILY_121:
            for name in sorted(REQUIRED_121_DATA):
                data = read_json(archive, name)
                require(isinstance(data, dict), f"Invalid data-driven registry resource: {name}")
                if name in SWORD_FIELDS_12111:
                    require(data.get(SWORD_FIELDS_12111[name]) == expected_sword_selector(mc),
                            f"Wrong target sword selector: {name} for Minecraft {mc}")
        require(archive.read("LICENSE_custom-enchants") == license_path.read_bytes(),
                "Packaged LICENSE differs from the checked-out LICENSE")
        mod = read_json(archive, "fabric.mod.json")
        expected_fields = {
            "schemaVersion": 1, "id": MOD_ID, "version": expected_version,
            "name": "Mentalitys | Custom Enchantments", "environment": "*",
            "authors": ["MrMentality"], "license": "GPL-3.0-only",
            "contact": {"sources": OWNER_URL, "issues": OWNER_URL + "/issues"},
            "icon": "assets/custom-enchants/icon.png", "entrypoints": ENTRYPOINTS,
            "mixins": MIXINS,
            "depends": {
                "minecraft": expected_mc_requirement, "java": ">=" + str(java),
                "fabricloader": ">=" + props["loader_version"],
                "fabric-api": ">=" + props["fabric_api_version"],
                "cloth-config": ">=" + props["cloth_config_version"],
            },
            "suggests": {"modmenu": ">=" + props["modmenu_version"]},
        }
        require(isinstance(mod, dict), "fabric.mod.json must be an object")
        for key, value in expected_fields.items():
            require(mod.get(key) == value, f"Release JAR metadata mismatch: {key}; expected {value!r}, got {mod.get(key)!r}")
        require(isinstance(mod.get("description"), str) and mc in mod["description"], "Wrong release description")

        for name in ("custom-enchants.mixins.json", "custom-enchants.client.mixins.json"):
            config = read_json(archive, name)
            require(isinstance(config, dict) and config.get("compatibilityLevel") == f"JAVA_{java}", f"Wrong mixin Java compatibility level: {name}")

        for side, classes in ENTRYPOINTS.items():
            for cls in classes:
                entry = cls.replace(".", "/") + ".class"
                require(entry in files, f"Missing {side} entrypoint class: {entry}")
        # Every own production class (not only the entrypoints) must target the
        # selected Java release. A mixed Java 17/21 artifact is invalid.
        for entry in sorted(files):
            if not entry.startswith("com/mentality/customenchants/") or not entry.endswith(".class"):
                continue
            with archive.open(entry) as stream:
                header = stream.read(8)
            require(len(header) == 8 and header[:4] == b"\xca\xfe\xba\xbe"
                    and int.from_bytes(header[6:8], "big") == java + 44,
                    f"Invalid production class header or Java class version: {entry}")

    print(f"Release JAR verified: {jar.name}; Minecraft {mc}, Java {java}, version {expected_version}; metadata and packaging")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    gametest = sub.add_parser("gametest")
    gametest.add_argument("report", type=Path)
    gametest.add_argument("expected_ids", type=Path)
    release = sub.add_parser("release")
    release.add_argument("jar", type=Path)
    release.add_argument("properties", type=Path)
    release.add_argument("license", type=Path)
    args = parser.parse_args()
    try:
        if args.command == "gametest":
            verify_gametest(args.report, load_expected_ids(args.expected_ids))
        else:
            verify_release(args.jar, args.properties, args.license)
    except (VerificationError, OSError, UnicodeError, KeyError, zipfile.BadZipFile, RuntimeError) as exc:
        print(f"Verification failed: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
