# Stable release workflow / Порядок стабильных выпусков

The current stable 3.3.0 is already published for all 18 exact Minecraft targets. Its original standalone and family release tags must not be changed. [The first family release guide](FAMILY_RELEASE.ru.md) is archival; do not repeat its initial branch/tag creation instructions.

## Branch responsibilities

| Branch | Responsibility |
| --- | --- |
| `main` | Project documentation, owner-only release tooling, offline tooling tests |
| `mc/1.20` | Minecraft 1.20.1–1.20.6 source and complete 6-target build CI |
| `mc/1.21` | Minecraft 1.21–1.21.11 source and complete 12-target build CI |
| `wiki` | Project wiki site |

For a future stable version, both families use the same mod version and every exact stable target is validated. Experimental Minecraft targets are separate from the stable release gates.

1. Update and verify both source families. The trusted CI/verifier copies and reviewed release notes on `main` must match the candidate family commits. If the CI or verifier changes, review its exact replacement before updating [family-trusted](../.github/scripts/family-trusted/). Add reviewed English notes under `.github/scripts/family-notes/<version>/1.20.md` and `1.21.md`. See the [tooling reference](../.github/scripts/README.md).
2. Pass each full family CI at the intended commit. Record its full commit SHA and exact successful first-attempt CI run ID. A new complete run is required instead of reusing rerun-attempt artifacts. Retain its artifacts until publication is finished (14-day retention).
3. The owner creates and pushes each exact family tag (`v<version>-family-1.20`; `v<version>-family-1.21`) without force. Do not move an existing published tag.
4. The owner manually dispatches [Owner family release draft](../.github/workflows/release-family-draft.yml) from `main` with family, version, commit, CI run ID and explicit approval. It validates the full family CI and creates a draft only. It never builds unreviewed code or implicitly creates a tag.
5. Review the draft asset inventory, `SHA256SUMS` and `CI-PROVENANCE.json`. Publish the exact reviewed draft manually. Choose latest-release status deliberately.
6. Dispatch [Publish family Modrinth version](../.github/workflows/publish-family-modrinth.yml) from `main` for each exact Minecraft target. Provide its public release tag commit and approved JAR SHA-256. It verifies the original CI evidence and public release bytes before one upload and reads back the result. The existing `MODRINTH_TOKEN` Actions secret supplies authorization; never print it.

The workflows refuse duplicate public versions, unsupported targets, incorrect hashes and unreviewed versions. An uncertain write is never an instruction to retry automatically: first inspect the exact workflow and destination.

## Как публиковать следующую версию

Сборка 3.3.0 уже завершена. Для следующего стабильного релиза владелец обновляет одинаковый номер в обеих семьях, проводит проверки и обновляет доверенные release-пины и notes на `main`. Новый номер сам по себе ничего не разрешает. `main` не собирает Minecraft; он проверяет документацию и инструменты выпуска.

После того как владелец сам отправил оба проверенных семейных commit, выберите одну семью, точную будущую версию, SHA её опубликованного commit и ID успешного полного CI. Ниже шаблон; замените параметры реальными, не используйте повторно 3.3.0.

```bash
export REPO=MrMentality/Custom-Enchants
export FAMILY=1.20
export VERSION='<reviewed stable version>'
export COMMIT='<exact successful family CI commit>'
export RUN='<exact CI databaseId>'
export TAG="v$VERSION-family-$FAMILY"
gh run view "$RUN" --repo "$REPO" --json headSha,headBranch,status,conclusion,jobs,url
git ls-remote --heads origin "refs/heads/mc/$FAMILY"
```

Сверьте весь CI, SHA и состояние удалённой ветки; затем владелец создаёт точный тег в локальном репозитории и отправляет его без force. Если тег уже существует, только проверьте его; не меняйте. Перейдите к актуальной отдельной рабочей копии `main` для запуска owner-инструмента:

```bash
python3 -B docs/release-tools/owner-family-dispatch.py draft \
  --family "$FAMILY" --version "$VERSION" --commit "$COMMIT" \
  --ci-run-id "$RUN" --owner-approved
```

В Actions будет создан только черновик. Владелец проверяет список JAR (6/12 для новой общей версии), `SHA256SUMS` и `CI-PROVENANCE.json`, скачивает точные вложения и вручную публикует GitHub Release. Если запуск остановился после создания черновика, текущий guard допускает проверку уже существующего полного черновика без повторной загрузки, но не удаляет и не перезаписывает неполный или иной релиз.

После публикации сохраните проверенные файлы в отдельном свежем каталоге:

```bash
export ASSETS="$(mktemp -d)"
gh release download "$TAG" --repo "$REPO" --dir "$ASSETS"
(cd "$ASSETS" && sha256sum --strict -c SHA256SUMS)
```

В той же актуальной рабочей копии `main` владелец может явно подтвердить последовательную публичную загрузку всей одной семьи:

```bash
python3 -B docs/release-tools/owner-family-dispatch.py publish \
  --family "$FAMILY" --version "$VERSION" --commit "$COMMIT" \
  --assets-dir "$ASSETS" --all --owner-approved
```

Скрипт ждёт точный workflow ID каждой цели и останавливается при любой ошибке. Проверяйте Modrinth и Actions перед повторным запуском. Для ещё не опубликованной цели используйте `--minecraft <точный Minecraft>` вместо `--all`. Повторите процесс отдельно для второй семьи. Не перезаписывайте старые версии, не передавайте токены и не заменяйте JAR локальными сборками. CI evidence должно оставаться доступным всё время публикации.

[Branch map / Ветки](BRANCHES.md) · [Release history / Релизы](releases/README.md)
