# Custom Enchants: стабильная публикация 3.3.0

> **Архив первой публикации семейств.** Этот порядок был использован для 3.3.0: все 18 точных версий уже опубликованы. Ссылки на начальные SHA, патчи и создание веток исторические; не повторяйте их. Текущий процесс описан в [порядке публикации](RELEASE_WORKFLOW.md).

| Ветка исходников | Новые точные версии Minecraft | GitHub-тег | Полный CI |
| --- | --- | --- | --- |
| `mc/1.20` | 1.20.2–1.20.6 | `v3.3.0-family-1.20` | 6 целей, включая 1.20.1 |
| `mc/1.21` | 1.21, 1.21.2–1.21.10 | `v3.3.0-family-1.21` | 12 целей, включая 1.21.1 и 1.21.11 |

Итого 15 новых отдельных JAR и 15 отдельных стабильных версий Modrinth. Опубликованные `v3.3.0` (1.20.1), `v3.3.0-mc1.21.1` и `v3.3.0-mc1.21.11` не изменяем. Каждый JAR соответствует ровно одной версии Minecraft. Java 17 для 1.20.2–1.20.4, Java 21 для остальных новых целей; Fabric API и Cloth Config обязательны, Mod Menu опционален.

Новые workflow выполняются вручную владельцем на `main`. Первый создаёт исключительно **черновик** GitHub Release из проверенных CI-артефактов. Владелец отдельно публикует этот черновик, после чего второй workflow по одному загружает JAR на Modrinth. Старые release workflow остаются без изменений.

## 0. Подготовка

На ноутбуке нужны Git, `gh` и Python 3.10+; работаем в существующих локальных репозиториях, не клонируем заново. Вход `gh` под `MrMentality`; для Modrinth используем существующий GitHub Actions secret `MODRINTH_TOKEN` (право создания версий нужного проекта). Токен не вводится в команды и не отправляется в чат. SSH origin оставляем как есть.

```bash
export KIT="$HOME/Downloads/Custom-Enchants-3.3.0-family-release"
export REPO=MrMentality/Custom-Enchants
export MAIN_WT="$HOME/.cache/custom-enchants-family-release-main-3.3.0"
(cd "$KIT" && sha256sum --quiet -c SHA256SUMS)
gh auth status
gh api user --jq .login
```

При любой ошибке **остановитесь** и выясните причину. Не используйте `git reset --hard`, `git clean` или force-push.

## 1. Один раз: установить release-инструменты на default branch

GitHub требует наличия файла ручного workflow в default branch. Патч рассчитан на точный опубликованный `main`: `b53408d84dfa526abd9e37d9b7831057a6489498`. Работаем в отдельном worktree, не переключаем текущий проект. Если удалённый HEAD изменился, проверяем новую базу, не перезаписываем историю.

```bash
bash <<'BASH'
set -euo pipefail
BASE=b53408d84dfa526abd9e37d9b7831057a6489498
(cd "$KIT" && sha256sum --quiet -c SHA256SUMS)
git fetch origin main
test "$(git rev-parse FETCH_HEAD)" = "$BASE"
test ! -e "$MAIN_WT"
mkdir -p "$(dirname "$MAIN_WT")"
git worktree add -b chore/family-release-330 "$MAIN_WT" "$BASE"
cd "$MAIN_WT"
sha256sum --quiet -c "$KIT/MAIN-PREVIOUS.sha256"
git apply --check --index --whitespace=error-all "$KIT/MAIN-family-release.patch"
git apply --index --whitespace=error-all "$KIT/MAIN-family-release.patch"
sha256sum --quiet -c "$KIT/MAIN-FINAL.sha256"
git diff --cached --check
git diff --cached --exit-code -- .github/workflows/ci.yml .github/workflows/release-draft.yml .github/workflows/publish-modrinth.yml .github/scripts/release_draft.py .github/scripts/publish_modrinth.py
python3 -B -m unittest discover -s .github/scripts -p 'test_family_release.py' -v
git diff --cached --stat
BASH
```

Проверьте изменения и самостоятельно выполните commit/push:

```bash
bash <<'BASH'
set -euo pipefail
cd "$MAIN_WT"
sha256sum --quiet -c "$KIT/MAIN-FINAL.sha256"
git diff --cached --check
git commit -m "ci: add guarded family release workflows"
git push origin HEAD:refs/heads/main
BASH
```

Push без `--force` не перезапишет новую историю. Убедитесь, что в Actions появились **Owner family release draft** и **Publish family Modrinth version**. Пока не запускайте их.

## 2. Создать две семейные ветки с уже проверенными исходниками

Выполните этот блок отдельно из корня существующей локальной копии финального семейства 1.20, затем из копии 1.21 (для второй меняем `FAMILY`). Ничего не сбрасываем и не переносим правки между семьями. Укажите правильный снимок, если у вас несколько worktree. В индекс попадут только файлы из проверенного снимка и уже отсутствующие отслеживаемые пути при переносах/удалениях: локальные отчёты, кэши и другие untracked не добавляются.

```bash
export FAMILY=1.20  # для второй копии: 1.21
bash <<'BASH'
set -euo pipefail
case "$FAMILY" in
  1.20) KEY=MC120 ;;
  1.21) KEY=MC121 ;;
  *) echo 'STOP: unknown family' >&2; exit 1 ;;
esac
BRANCH="mc/$FAMILY"
MANIFEST="$KIT/$KEY-FINAL.sha256"
TREE=$(tr -d '\r\n' < "$KIT/$KEY-FINAL-TREE.txt")
git status --short
sha256sum --quiet -c "$MANIFEST"
REMOTE=$(git ls-remote --heads origin "refs/heads/$BRANCH")
test -z "$REMOTE"
if [ "$(git branch --show-current)" != "$BRANCH" ]; then
  git switch -c "$BRANCH"
fi
python3 -B "$MAIN_WT/docs/release-tools/owner-family-stage.py" "$MANIFEST" "$TREE"
git diff --cached --check
git diff --cached --stat
BASH
```

Если проверенное дерево совпало, выполните в той же копии:

```bash
bash <<'BASH'
set -euo pipefail
case "$FAMILY" in 1.20) KEY=MC120;; 1.21) KEY=MC121;; *) exit 1;; esac
test "$(git branch --show-current)" = "mc/$FAMILY"
TREE=$(tr -d '\r\n' < "$KIT/$KEY-FINAL-TREE.txt")
test "$(git write-tree)" = "$TREE"
git diff --cached --check
if ! git diff --cached --quiet; then
  git commit -m "feat: support Minecraft $FAMILY family"
fi
test "$(git rev-parse HEAD^{tree})" = "$TREE"
git push -u origin "mc/$FAMILY"
git rev-parse HEAD
BASH
```

Повторите для другой семьи. Старые ветки и теги сохраняются. Если нужная удалённая ветка уже создана, сначала сравните её HEAD и дерево со своим снимком, не переписывайте историю. При несовпадении проверки исходников остановитесь.

## 3. Дождаться полного CI и создать точный тег

В каждой семейной ветке отдельно:

```bash
export FAMILY=1.20  # для второй: 1.21
export VERSION=3.3.0
export BRANCH="mc/$FAMILY"
export COMMIT="$(git rev-parse HEAD)"
export TAG="v$VERSION-family-$FAMILY"
gh run list --repo "$REPO" --workflow ci.yml --branch "$BRANCH" --commit "$COMMIT" --json databaseId,headSha,headBranch,status,conclusion,event,url --limit 10
```

Выберите конкретный ID полного CI этого commit (все 6/12 jobs, не PR и не другой commit). Для черновика требуется первый проход запуска (`run_attempt=1`): если вы нажали Re-run jobs, запустите новый полный CI этой же семейной ветки после проверки HEAD.
```bash
export RUN=123456789  # заменить точным databaseId
gh run watch "$RUN" --repo "$REPO" --exit-status
gh run view "$RUN" --repo "$REPO" --json headSha,headBranch,status,conclusion,jobs,url
```

После успешного полного CI владелец создаёт тег именно этого commit и отправляет его без force:

```bash
bash <<'BASH'
set -euo pipefail
test "$(git branch --show-current)" = "$BRANCH"
test "$(git rev-parse HEAD)" = "$COMMIT"
REMOTE_BRANCH=$(git ls-remote --heads origin "refs/heads/$BRANCH")
test "$REMOTE_BRANCH" = "$(printf '%s\trefs/heads/%s' "$COMMIT" "$BRANCH")"
gh api "repos/$REPO/actions/runs/$RUN" | python3 -c '
import json, os, sys
r=json.load(sys.stdin)
assert r["head_sha"] == os.environ["COMMIT"]
assert r["head_branch"] == os.environ["BRANCH"]
assert r["status"] == "completed" and r["conclusion"] == "success" and r["event"] in ("push", "workflow_dispatch") and r["run_attempt"] == 1
assert r["head_repository"]["full_name"] == os.environ["REPO"]
print("EXACT CI RUN OK")'
REMOTE_TAG=$(git ls-remote --tags origin "refs/tags/$TAG" "refs/tags/$TAG^{}")
test -z "$REMOTE_TAG"
if git show-ref --verify --quiet "refs/tags/$TAG"; then
  test "$(git rev-parse "$TAG^{commit}")" = "$COMMIT"
else
  git tag -a "$TAG" "$COMMIT" -m "Custom Enchants $VERSION - Minecraft $FAMILY family compatibility"
fi
git push origin "refs/tags/$TAG:refs/tags/$TAG"
BASH
```

Если тег уже есть удалённо, остановитесь, проверьте его peeled commit и состояние релиза. Не заменяйте тег и не создавайте произвольное новое имя.

## 4. Создать и просмотреть GitHub draft

Для каждой семьи сохраняйте её `FAMILY`, `COMMIT`, `RUN`, `TAG`. Release-инструменты используют только доверенный `main` и точные данные CI/tag, а не произвольную локальную сборку.

```bash
python3 -B "$MAIN_WT/docs/release-tools/owner-family-dispatch.py" draft \
  --family "$FAMILY" --version "$VERSION" \
  --commit "$COMMIT" --ci-run-id "$RUN" --owner-approved
```

Скрипт отправляет один явно подтверждённый ручной запуск, используя точный ID, возвращённый GitHub API версии `2026-03-10`, и ждёт результат именно этого job. Если API не вернул однозначный ID, сначала выясните, был ли запуск уже принят через Actions; не повторяйте dispatch автоматически. Альтернатива: вручную запустить workflow **Owner family release draft** на ветке `main` с теми же значениями и отметить `owner_approved`.

Workflow проверяет точный commit, тег, полный CI всех 6/12 целей, архивы CI, полный инвентарь GameTests, JUnit, JAR/манифесты и контрольные суммы. Он не запускает сборку из непроверенного payload и не публикует релиз. Server smoke проверяет только инициализацию до EULA-гейта; это не подтверждение игрового мира.

Откройте черновик GitHub Release. Должно быть ровно 5 или 10 новых JAR, `SHA256SUMS`, `CI-PROVENANCE.json`. В последнем содержится вся матрица CI, включая сохранённые цели без повторной публикации. Проверьте релиз, описание и конкретные файлы. Скачайте вложения в новый каталог:

```bash
mkdir -p "$HOME/.cache"
export ASSETS="$(mktemp -d "$HOME/.cache/ce-family-$FAMILY-$VERSION.XXXXXX")"
gh release view "$TAG" --repo "$REPO"
gh release download "$TAG" --repo "$REPO" --dir "$ASSETS"
(cd "$ASSETS" && sha256sum --strict -c SHA256SUMS)
```

Только после ручной проверки черновика опубликуйте его сами:

```bash
gh release edit "$TAG" --repo "$REPO" --verify-tag --draft=false --latest=false
```

`--latest=false` сохраняет текущий latest-релиз GitHub; расширение совместимости 3.3.0 не должно его вытеснять. Если версия `gh` не поддерживает параметр, в интерфейсе GitHub откройте нужный draft, отключите отметку latest и нажмите Publish release. Не удаляйте существующий standalone-релиз.

## 5. Modrinth: одна версия на один JAR

После публичного GitHub Release можно запустить все разрешённые версии этого семейства последовательно. Требуются тот же `COMMIT`, `VERSION` и чистый каталог `ASSETS` с проверенными вложениями.

```bash
python3 -B "$MAIN_WT/docs/release-tools/owner-family-dispatch.py" publish \
  --family "$FAMILY" --version "$VERSION" --commit "$COMMIT" \
  --assets-dir "$ASSETS" --all --owner-approved
```

Это явное подтверждение публичной загрузки всех 5 или 10 новых целевых JAR выбранной семьи, по одному точному workflow за раз. Каждый запуск получает `expected_jar_sha256`, сверяет публичный GitHub Release и его исходное CI, точную версию Minecraft, доступность зафиксированных зависимостей и реальный проект Modrinth `NJPtH6f5` (`mentalitys-custom-enchants`). Затем выполняет не более одной загрузки и проверяет результат чтением. Версия Modrinth будет называться `3.3.0-mc1.20.2`, `3.3.0-mc1.20.3` и т. д., с типом `release` и загрузчиком `fabric`. Старые 3.3.0 версии защищены.

При остановке посмотрите конкретный Actions run и страницу версий Modrinth. Если версия уже появилась, не повторяйте её: helper намеренно запрещает дубликаты и перезапись. После проверки причины ошибки можно отдельно опубликовать только следующую ещё отсутствующую цель:

```bash
python3 -B "$MAIN_WT/docs/release-tools/owner-family-dispatch.py" publish \
  --family "$FAMILY" --version "$VERSION" --commit "$COMMIT" \
  --assets-dir "$ASSETS" --minecraft 1.20.2 --owner-approved
```

Замените `1.20.2` на конкретную ещё не опубликованную цель этого семейства. Ручной вариант в Actions: **Publish family Modrinth version**, обязательно `main`, точная версия мода, точный Minecraft, `expected_commit`, `expected_jar_sha256` и явное подтверждение. После неясного ответа сети не повторяйте загрузку до проверки Modrinth.

Важно: CI-артефакты и evidence сохраняются 14 дней; первичный CI должен оставаться доступным вплоть до окончания Modrinth-публикации. Если он истёк, уже опубликованные файлы не трогайте; потребуется отдельное согласованное восстановление доказательств, не обход проверки. Не меняйте исходный тег или существующий release.

## 6. Следующие общие версии мода

В 3.3.0 семейства только добавляют совместимость. Для следующей стабильной версии (например, `3.3.1`) обновляем оба семейства до одинакового номера, проверяем всю матрицу и публикуем 18 точных сборок. Workflow принимает новый стабильный номер, но до его запуска нужно проверить новые family CI/Gradle/верификаторы, обновить доверенные копии на `main`, добавить отдельно проверенное описание `.github/scripts/family-notes/<версия>/1.20.md` и `1.21.md`, убедиться в точном номере версии в исходниках и пройти все проверки. Номер сам по себе ничего не разрешает. Для экспериментальных/Snapshot-целей будет отдельный workflow/артефакт без блокировки стабильных 18 целей.

Официальные источники: [ручной запуск Actions](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/manually-run-a-workflow), [REST API workflow_dispatch](https://docs.github.com/en/rest/actions/workflows), [GitHub Releases](https://docs.github.com/en/rest/releases/releases).
