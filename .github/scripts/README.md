# Owner-only GitHub release drafts

One central [manual workflow](../workflows/release-draft.yml) on `main` creates a **draft only** from a successful existing CI run. Ordinary pushes do not release anything. There is no Modrinth integration. This workflow does not build, change the version, create tags or publish releases.

1. Wait for the selected branch's ordinary `CI` to pass at its current commit on attempt 1 (if a rerun is necessary, dispatch a fresh CI run instead, because artifacts are keyed to the run rather than the attempt). Record the full SHA and run ID. The artifact must still be retained.
2. As repository owner, create the historical-format Git tag at that exact commit yourself, and push only that tag normally (no force). For 3.3.0: `v3.3.0` on `3.3/1.20.1`, `v3.3.0-mc1.21.1` on `3.3/1.21.1`, `v3.3.0-mc1.21.11` on `main`. An existing exact tag is accepted; a wrong tag is refused. Never delete or move a published tag to get a green workflow.
3. Open Actions → **Owner release draft** → Run workflow, use workflow from `main`. Set `branch`, `version`, `expected_commit`, `ci_run_id` and check `owner_approved`. Use the source SHA, not the release-draft workflow run SHA. The branch must still point to the approved commit.
4. Review the draft, compare the two assets (exact JAR + `SHA256SUMS`), source commit, CI provenance and release notes. Only the owner manually publishes the draft and chooses its latest-release status in GitHub. All drafts are created with latest promotion disabled.

The guard requires the repository owner's original trigger/approval, checks the exact repository CI workflow, successful push/manual run and required steps, current branch and exact existing tag, one unexpired artifact matching the expected name and SHA-256 ZIP digest, then the original branch version/metadata/license using the trusted main release verifier. It never executes a selected branch's scripts. The release tag must already exist, and both existing published releases and drafts are refused. A failed or uncertain upload may leave a partial draft; inspect it in GitHub before taking any recovery action. There are no automatic DELETEs, retries or asset overwrites.

Run the read-only fixtures locally: `python3 -B -m unittest discover -s .github/scripts -p 'test_release_draft.py' -v`.
