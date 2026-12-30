# CI evidence validation

Python 3.8+ (standard library only) is required on the machine that runs verification. Use
`PYTHON=/path/to/python3` if it is not available as `python3`. Minecraft, Java, Gradle,
Loom and dependencies remain pinned by this branch. `./gradlew check` also runs the
fixture tests of the evidence verifiers; they intentionally do not launch Minecraft.
Run them standalone with `python3 -B -m unittest discover -s gradle/verification -p 'test_*.py' -v`.

- `./gradlew gameTest`: deletes previous `build/<target>/reports/gametest/results.xml` before
  `runGametest` starts, then requires every ID in the selected exact inventory (`gametest-expected.txt` through 1.21.4;
  `gametest-expected-v1215.txt` for 1.21.5–1.21.8;
  `gametest-expected-v1219.txt` for 1.21.9/1.21.10; `gametest-expected-v12111.txt` for 1.21.11) exactly once,
  no unknown cases, failures, errors or skips, and the actual Mojang XML report shape.
  The list is deliberately explicit: adding or retiring a GameTest requires reviewing it.
  The current IDs are based on the existing annotated test methods and the pinned
  Fabric GameTest naming algorithm, not a count learned from whichever tests ran.
- `./gradlew verifyReleaseJar`: checks the actual named remapped artifact, not source JARs.
  Validates duplicate/unsafe/forbidden archive entries, required packaging, the exact
  production `fabric.mod.json` identity/version/platform/author/license/contact and
  all own production class bytecode versions, and equality of the packaged license to the source license.
- `./gradlew dedicatedServerSmoke`: isolated initialization only. Requires the mod
  initialization marker and stops at the unaccepted EULA gate; it does not demonstrate
  playable dedicated gameplay, joining a server, or client behavior. An already accepted
  EULA in this smoke directory is refused, not modified. Private playable runtime testing
  uses a separate approved sandbox.

The GameTest XML contract was derived from the exact Mojang
`net.minecraft.gametest.framework.JUnitLikeTestReporter` bytecode and the
Fabric API `TestFunctionsMixin` / `TestAnnotationLocator` for the pinned versions.
The actual root is a `testsuite` containing another `testsuite` (not `testsuites`);
the inner suite has a timestamp and elapsed time. Each testcase has name,
classname (the test structure), and elapsed time; failures or optional
failures include a failure/skipped child. These fixture tests do not validate actual gameplay.

Successful CI archives unit-test XML, GameTest XML and the initialization smoke log.
Failure diagnostics archive bounded log/report paths rather than generated worlds.

## Exact family target matrix

`-PmcTarget=1.21|1.21.1|1.21.2|1.21.3|1.21.4|1.21.5|1.21.6|1.21.7|1.21.8|1.21.9|1.21.10|1.21.11`, default 1.21.1. All targets require Java 21, the pinned Gradle 9.5.1 wrapper and Fabric Loom 1.14.10 (modern remap plugin). This common toolchain supports the newer 1.21.9–1.21.11 dependencies while preserving the previous nine runtime dependency pins. Profiles in `gradle/targets` override the exact published dependencies and select `v1211`, `v1212`, `v1215` (inherits v1212), `v1216` (inherits v1212 and v1215), `v1219` (inherits v1212/v1215/v1216), or `v12111` (inherits v1219 and its predecessors) source compatibility. The 1.21.2/1.21.3 testmod also selects the test-only `fishing-rod` adapter for that exact native hook constructor; production profiles and packaged metadata are unchanged. Generated `build/<target>/target-metadata/effective.properties`, main/testmod metadata, both Mixin configs and the four reviewed 1.21.11 sword-tag definition overrides are the authoritative packaged identity; Minecraft compatibility is exact, not `~`.

The release verifier requires the expected suffixed JAR name, exact manifest, all own production class Java major versions, both Mixin Java levels, byte-identical license, and all 19 data-driven enchantment JSON definitions plus 11 registry tag files with valid JSON and the exact supported/primary sword tag alias appropriate to the target. The strict GameTest ID inventory remains required. Source-level resource tests and runtime registry tests check the actual data, not only packaging presence.

Run `./gradlew -PmcTarget=1.21.11 --project-cache-dir .gradle/targets/1.21.11 clean test check build verifyReleaseJar gameTest dedicatedServerSmoke`. Other targets use the same commands with their exact selector. Development worlds/configs are in `run/<target>/client` or `run/<target>/server`; private test/smoke worlds and reports remain separate under `build/<target>/`. CI runs the twelve target jobs on `mc/1.21` and uploads checked artifacts/evidence only; it does not publish releases.
