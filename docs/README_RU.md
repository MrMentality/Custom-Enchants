<div align="center">

<img src="assets/custom-enchants.png" alt="Custom Enchantments" width="96" />

# Custom Enchantments

**Прокопайте тоннель 3×3, прыгните ещё раз в воздухе или призовите молнию выстрелом из лука.**

![Version](https://img.shields.io/badge/Version-3.3.0-blue?style=flat-square)
![Loader](https://img.shields.io/badge/Loader-Fabric-DBB68B?style=flat-square)
[![GitHub](https://img.shields.io/badge/GitHub-Releases-24292F?style=flat-square&logo=github)](https://github.com/MrMentality/Custom-Enchants/releases)
[![Modrinth](https://img.shields.io/badge/Modrinth-Project-1BD96A?style=flat-square&logo=modrinth)](https://modrinth.com/mod/mentalitys-custom-enchants)
[![License](https://img.shields.io/badge/License-GPL--3.0--only-blue?style=flat-square)](../LICENSE)

[English](../README.md) · [Зачарования](ENCHANTMENTS_RU.md) · [Настройки](CONFIGURATION_RU.md)

</div>

Мод добавляет 19 настраиваемых зачарований для оружия, инструментов и брони.
Зачарованные книги можно применять на наковальне и покупать у библиотекарей: книги мода участвуют в обычных ванильных книжных сделках.

## Возможности

- **Бур** ломает блоки в плоскости 3×3. Присядьте, чтобы снова копать по одному блоку.
- **Двойной прыжок** на ботинках даёт ещё один прыжок до приземления.
- **Лесоруб + Магнит** рубит натуральные деревья и собирает связанный дроп брёвен даже с высокой кроны. Естественная листва без опоры быстро опадает с обычным дропом; рубка прекращается при поломке или замене топора.
- **Ярость неба** позволяет призвать молнию стрелой во время грозы, если над целью открытое небо.
- **Кинетический разряд** на элитрах отбрасывает ближайших мобов при приземлении на скорости.

Все 19 зачарований, совместимые предметы, уровни, конфликты и способы получения описаны в [справочнике](ENCHANTMENTS_RU.md).

## Поддерживаемые версии

Стабильный релиз **3.3.0** для Fabric доступен для 18 точных версий Minecraft. В `main` находятся документация и центральные инструменты публикации; исходники и сборки Minecraft находятся в двух ветках семейств.

| Minecraft | Java | Ветка исходников | CI |
| --- | --- | --- | --- |
| 1.20.1–1.20.4 | 17 | [`mc/1.20`](https://github.com/MrMentality/Custom-Enchants/tree/mc/1.20) | [![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=mc%2F1.20)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml?query=branch%3Amc%2F1.20) |
| 1.20.5–1.20.6 | 21 | [`mc/1.20`](https://github.com/MrMentality/Custom-Enchants/tree/mc/1.20) | [![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=mc%2F1.20)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml?query=branch%3Amc%2F1.20) |
| 1.21–1.21.11 | 21 | [`mc/1.21`](https://github.com/MrMentality/Custom-Enchants/tree/mc/1.21) | [![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=mc%2F1.21)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml?query=branch%3Amc%2F1.21) |

Для новых версий совместимости скачайте точный JAR из [релиза семейства Minecraft 1.20](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.3.0-family-1.20) или [релиза семейства Minecraft 1.21](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.3.0-family-1.21). Все 18 точных версий доступны на [Modrinth](https://modrinth.com/mod/mentalitys-custom-enchants). Исходные релизы 3.3.0 для [1.20.1](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.3.0), [1.21.1](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.3.0-mc1.21.1) и [1.21.11](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.3.0-mc1.21.11) сохраняются без изменений.

### Зависимости

- Fabric Loader 0.18.4 для Minecraft 1.20.1–1.20.6; 0.19.3 для Minecraft 1.21–1.21.11.
- [Fabric API](https://modrinth.com/mod/fabric-api) и [Cloth Config](https://modrinth.com/mod/cloth-config) обязательны; [Mod Menu](https://modrinth.com/mod/modmenu) необязателен.
- Точные минимальные версии зависимостей приведены в таблицах [семейства 1.20](https://github.com/MrMentality/Custom-Enchants/blob/mc/1.20/README.md) и [семейства 1.21](https://github.com/MrMentality/Custom-Enchants/blob/mc/1.21/README.md).

## Установка

1. Выберите файл для своей версии Minecraft на странице [GitHub Releases](https://github.com/MrMentality/Custom-Enchants/releases) или соберите его из соответствующей ветки по инструкции ниже.
2. Установите Fabric Loader, Fabric API и Cloth Config для этой версии. Поместите мод и зависимости в папку `mods/`.
3. Для сетевой игры установите соответствующие совместимые сборки на сервер и на клиенты игроков. По желанию добавьте Mod Menu на клиент для доступа к экрану настроек.

Настройки хранятся в `config/custom-enchants.json`. Игровую логику контролирует сервер; изменение локального клиентского файла не меняет настройки удалённого сервера.

## Сборка из исходников

В `main` нет Gradle-сборки мода. Выберите ветку семейства и точную версию Minecraft. Используйте соответствующую версию Java, Python 3.8+ для инструментов проверки и Gradle Wrapper из выбранной ветки. Например, для Minecraft 1.20.4 (Java 17):

```bash
git switch mc/1.20
./gradlew -PmcTarget=1.20.4 --project-cache-dir .gradle/targets/1.20.4 --no-daemon clean test check build verifyReleaseJar
```

Для Minecraft 1.21.11 (Java 21):

```bash
git switch mc/1.21
./gradlew -PmcTarget=1.21.11 --project-cache-dir .gradle/targets/1.21.11 --no-daemon clean test check build verifyReleaseJar
```

Готовый remapped JAR находится в `build/<target>/libs/`: `custom-enchants-3.3.0-mc<target>.jar`, кроме Minecraft 1.20.1 (`custom-enchants-3.3.0.jar`). Укажите тот же `-PmcTarget` и отдельный `--project-cache-dir` для `gameTest`, `dedicatedServerSmoke`, `runClient` или `runServer`.

[Проверки 1.20](https://github.com/MrMentality/Custom-Enchants/blob/mc/1.20/gradle/verification/README.md) · [Проверки 1.21](https://github.com/MrMentality/Custom-Enchants/blob/mc/1.21/gradle/verification/README.md). Проверка инициализации выделенного сервера останавливается на EULA и не заменяет полноценную игровую проверку.

## Документация

- [Указатель документации](README.md)
- [Справочник зачарований](ENCHANTMENTS_RU.md)
- [Справочник настроек](CONFIGURATION_RU.md)
- [Ветки исходников](BRANCHES.md)
- [История изменений](CHANGELOG.md) · [Архив версий](releases/README.md)
- [Порядок публикации для автора](RELEASE_WORKFLOW.md)
- [Сообщить об ошибке](https://github.com/MrMentality/Custom-Enchants/issues)

## Лицензия

Автор и сопровождающий: **MrMentality**. [GPL-3.0-only](../LICENSE).
