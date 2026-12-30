## Scope

- [ ] This PR stays within its declared scope. Minecraft gameplay, registry, config, balance, and build changes belong in the matching source family.
- [ ] No generated files, secrets, EULA acceptance, release publication, or wiki changes are included.

## Main branch validation

- [ ] `python3 -B -m unittest discover -s .github/scripts -p 'test_*.py' -v`
- [ ] `python3 -B -m unittest discover -s .github/scripts/legacy-trusted -p 'test_*.py' -v`
- [ ] Documentation links and English/Russian reference updates checked.
- [ ] Any reviewed family CI/verifier pin updates match the exact family source, with validation evidence.

For source changes, use the actual family's CI matrix rather than treating main's tooling tests as a Minecraft build.
