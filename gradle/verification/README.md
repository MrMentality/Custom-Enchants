# CI evidence validation

Python 3.8+ (standard library only) is required on the machine that runs verification. Use
`PYTHON=/path/to/python3` if it is not available as `python3`. Minecraft, Java, Gradle,
Loom and dependencies remain pinned by this branch. `./gradlew check` also runs the
fixture tests of the evidence verifiers; they intentionally do not launch Minecraft.
Run them standalone with `python3 -B -m unittest discover -s gradle/verification -p 'test_*.py' -v`.

- `./gradlew gameTest`: deletes previous `build/reports/gametest/results.xml` before
  `runGametest` starts, then requires every ID in `gametest-expected.txt` exactly once,
  no unknown cases, failures, errors or skips, and the actual Mojang XML report shape.
  The list is deliberately explicit: adding or retiring a GameTest requires reviewing it. In Minecraft 1.21.11
  the pinned default unfiltered runner also includes the built-in `minecraft:always_pass`
  control; it is expected explicitly, not counted as a mod regression test.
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
