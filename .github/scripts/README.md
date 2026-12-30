# Central release tooling

`main` is the repository's documentation and release-tooling branch. Minecraft sources and build CI live in `mc/1.20` and `mc/1.21`.

- [Owner family release draft](../workflows/release-family-draft.yml): validates a successful full family CI run, exact commit and owner-created tag; creates a draft only.
- [Publish family Modrinth version](../workflows/publish-family-modrinth.yml): checks the reviewed public GitHub release, exact JAR hash and retained original CI evidence; performs at most one owner-approved upload for one exact Minecraft version.
- [Current owner workflow](../../docs/RELEASE_WORKFLOW.md): shared stable versions, review, publication and failure handling.

Both release workflows are manual and owner-only on `main`. Ordinary pushes do not publish anything. Existing published versions are immutable. CI evidence must remain retained (14 days). Never rerun an uncertain write before inspecting the destination.

`family-trusted/` contains reviewed copies of family CI workflows and verifiers, not buildable Minecraft code. A release verifies those exact bytes against the approved family commit before executing trusted copies. Updating family CI or verification tooling requires a coordinated, reviewed pin update on `main`. `family-notes/` contains explicit reviewed release notes keyed by exact stable version and family.

The earlier standalone release workflow entrypoints are retired. `release_draft.py` and `publish_modrinth.py` remain importable because the family guard reuses their exact transport, tag, artifact and Modrinth verification helpers. Their direct CLI entrypoints refuse standalone publication. The small `legacy-trusted/` and `legacy-fixtures/` directories contain the original verifier, expected GameTest IDs and historical 1.21.11 packaging fixture data for offline regression tests only. `modrinth-notes/` preserves original 3.3.0 player-facing notes. They are not a build source or an alternative publication route.

Run all central and historical offline fixtures:

```bash
python3 -B -m unittest discover -s .github/scripts -p 'test_*.py' -v
python3 -B -m unittest discover -s .github/scripts/legacy-trusted -p 'test_*.py' -v
```

These tests validate tooling and synthetic evidence. They are not Minecraft builds, native GameTests, or runtime acceptance. Those gates run in the respective source family CI.
