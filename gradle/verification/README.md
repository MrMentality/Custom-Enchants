# CI evidence validation

Python 3.8+ (standard library only) is required on the machine that runs verification. Use
`PYTHON=/path/to/python3` if it is not available as `python3`. Minecraft, Java, Gradle,
Loom and dependencies remain pinned by this branch. `./gradlew check` also runs the
fixture tests of the evidence verifiers; they intentionally do not launch Minecraft.
Run them standalone with `python3 -B -m unittest discover -s gradle/verification -p 'test_*.py' -v`.

- `./gradlew gameTest`: deletes previous `build/reports/gametest/results.xml` before
  `runGametest` starts, then requires every ID in `gametest-expected.txt` exactly once,
  no unknown cases, failures, errors or skips, and the actual Mojang XML report shape.
  The list is deliberately explicit: adding or retiring a GameTest requires reviewing it.
  The current IDs are based on the existing annotated test methods and the pinned
  Fabric GameTest naming algorithm, not a count learned from whichever tests ran.
- `./gradlew verifyReleaseJar`: checks the actual named remapped artifact, not source JARs.
  Validates duplicate/unsafe/forbidden archive entries, required packaging, the exact
  production `fabric.mod.json` identity/version/platform/author/license/contact and
  entrypoint bytecode version, and equality of the packaged license to the source license.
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

## The 1.20 family target matrix

This source line accepts `-PmcTarget=1.20.1|1.20.2|1.20.3|1.20.4|1.20.5|1.20.6` (default 1.20.1). Java 17 is required for 1.20.1–4, Java 21 for 1.20.5–6; the existing Gradle wrapper and pinned Loom are unchanged. `gradle.properties` is the canonical default profile; `gradle/targets/<version>.properties` overrides only the reviewed target keys. All six manifests use an exact Minecraft version, preventing the 1.20.1 binary from loading against incompatible newer game APIs. The already-published artifact is unchanged.

`prepareTargetMetadata` generates `build/<target>/target-metadata/effective.properties`, main/testmod metadata and two main/client Mixin compatibility configurations and validates the selected profile before the normal resource processing. The release verifier checks actual remapped JAR metadata, all own production class Java major versions, both Mixin Java levels and the ordinary LICENSE against that effective profile. All runtime identity fields and strict GameTest expectations are retained. The v1205 exact inventory adds the native crossbow pre-wear snapshot regression to the original 38 IDs. For manual inspection use `python3 -B gradle/verification/target_config.py --target 1.20.4 --output /tmp/ce-1204-profile` and run the existing fixtures with `CE_TARGET_PROPERTIES=/tmp/ce-1204-profile/effective.properties`.

Normal CI runs each target separately: `./gradlew -PmcTarget=1.20.4 --project-cache-dir .gradle/targets/1.20.4 clean test check build verifyReleaseJar gameTest dedicatedServerSmoke`. Build, run and evidence directories are isolated by exact target (`build/1.20.4/` etc). Use a per-target Gradle project cache as shown for local switching; the wrapper and downloaded dependency cache are shared. CI validates and uploads artifacts, never publishes a release.
