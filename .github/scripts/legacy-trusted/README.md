# Historical standalone verifier fixtures

This directory preserves the exact original standalone 1.21.11 release verifier and GameTest inventory from the pre-central `main` source snapshot. It also retains their original synthetic verifier test assertions; only the paths to the relocated historical inputs have changed. The historical `gradle.properties` and `fabric.mod.json` files in the adjacent `legacy-fixtures/` directory are fixture data, not a build project.

The active family release guard uses `../family-trusted/`, not this historical verifier. Run these offline tests with `python3 -B -m unittest discover -s .github/scripts/legacy-trusted -p 'test_*.py' -v`. Earlier release tags and their complete source snapshots are retained in Git.
