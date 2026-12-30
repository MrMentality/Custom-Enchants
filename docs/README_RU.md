<div align="center">

<img src="../src/main/resources/assets/custom-enchants/icon.png" alt="Custom Enchantments" width="96" />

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

| Minecraft | Java | Ветка исходников | CI | Файл сборки |
| --- | --- | --- | --- | --- |
| 1.21.11 | 21 | [`main`](https://github.com/MrMentality/Custom-Enchants/tree/main) | [![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml?query=branch%3Amain) | `custom-enchants-3.3.0-mc1.21.11.jar` |
| 1.21.1 | 21 | [`3.3/1.21.1`](https://github.com/MrMentality/Custom-Enchants/tree/3.3/1.21.1) | [![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=3.3%2F1.21.1)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml?query=branch%3A3.3%2F1.21.1) | `custom-enchants-3.3.0-mc1.21.1.jar` |
| 1.20.1 | 17 | [`3.3/1.20.1`](https://github.com/MrMentality/Custom-Enchants/tree/3.3/1.20.1) | [![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=3.3%2F1.20.1)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml?query=branch%3A3.3%2F1.20.1) | `custom-enchants-3.3.0.jar` |

### Зависимости

Минимальные версии для каждой версии Minecraft:

| Minecraft | Fabric Loader | [Fabric API](https://modrinth.com/mod/fabric-api) | [Cloth Config](https://modrinth.com/mod/cloth-config) | [Mod Menu](https://modrinth.com/mod/modmenu) (необязательно) |
| --- | --- | --- | --- | --- |
| 1.21.11 | 0.19.3 | 0.141.6+1.21.11 | 21.11.153 | 17.0.0 |
| 1.21.1 | 0.19.3 | 0.116.15+1.21.1 | 15.0.140 | 11.0.4 |
| 1.20.1 | 0.18.4 | 0.92.7+1.20.1 | 11.1.118 | 7.2.2 |

## Установка

1. Выберите файл для своей версии Minecraft на странице [GitHub Releases](https://github.com/MrMentality/Custom-Enchants/releases) или соберите его из соответствующей ветки по инструкции ниже.
2. Установите Fabric Loader, Fabric API и Cloth Config для этой версии. Поместите мод и зависимости в папку `mods/`.
3. Для сетевой игры установите соответствующие совместимые сборки на сервер и на клиенты игроков. По желанию добавьте Mod Menu на клиент для доступа к экрану настроек.

Настройки хранятся в `config/custom-enchants.json`. Игровую логику контролирует сервер; изменение локального клиентского файла не меняет настройки удалённого сервера.

## Сборка из исходников

Используйте соответствующую ветку, указанную в таблице версию Java, Python 3.8+ для инструментов проверки и Gradle Wrapper из репозитория.

```bash
./gradlew --no-daemon clean test check build verifyReleaseJar
```

Готовый remapped JAR находится в `build/libs/` под именем из таблицы версий.

Дополнительные проверки:

```bash
./gradlew --no-daemon gameTest
./gradlew --no-daemon dedicatedServerSmoke
```

[Руководство по проверкам](../gradle/verification/README.md) объясняет назначение каждой команды. Проверка инициализации выделенного сервера останавливается на EULA и не заменяет полноценную игровую проверку.

## Документация

- [Указатель документации](README.md)
- [Справочник зачарований](ENCHANTMENTS_RU.md)
- [Справочник настроек](CONFIGURATION_RU.md)
- [Ветки исходников](BRANCHES.md)
- [История изменений](CHANGELOG.md) · [Архив версий](releases/README.md)
- [Сообщить об ошибке](https://github.com/MrMentality/Custom-Enchants/issues)

## Лицензия

Автор и сопровождающий: **MrMentality**. [GPL-3.0-only](../LICENSE).

## Разработка семейства Minecraft 1.20

Ветка семейства `mc/1.20` содержит отдельные цели сборки для Minecraft 1.20.1–1.20.6. Исходная 1.20.1 остаётся эталоном механик и имени JAR; каждый артефакт семейства ограничен своей точной версией Minecraft. Опубликованные загрузки указаны выше.

| Цель | Java | Fabric API | Cloth Config | Mod Menu (необязательно) |
| --- | --- | --- | --- | --- |
| 1.20.1 | 17 | 0.92.7+1.20.1 | 11.1.118 | 7.2.2 |
| 1.20.2 | 17 | 0.91.6+1.20.2 | 12.0.137 | 8.0.1 |
| 1.20.3 | 17 | 0.91.1+1.20.3 | 13.0.138 | 9.0.0 |
| 1.20.4 | 17 | 0.97.3+1.20.4 | 13.0.138 | 9.2.0 |
| 1.20.5 | 21 | 0.97.8+1.20.5 | 14.0.139 | 10.0.0 |
| 1.20.6 | 21 | 0.100.8+1.20.6 | 14.0.139 | 10.0.0 |

Все цели семейства используют Fabric Loader 0.18.4. Штатный Gradle wrapper, указанная версия Java, одна точная цель за запуск (по умолчанию 1.20.1):

```bash
# Цель с Java 17
./gradlew -PmcTarget=1.20.4 --project-cache-dir .gradle/targets/1.20.4 clean test check build verifyReleaseJar gameTest dedicatedServerSmoke
# Цель с Java 21 (запускайте на JDK 21)
./gradlew -PmcTarget=1.20.6 --project-cache-dir .gradle/targets/1.20.6 clean test check build verifyReleaseJar gameTest dedicatedServerSmoke
```

Артефакты и игровые стенды изолированы в `build/<точная версия>/`. Для 1.20.1 сохраняется имя `custom-enchants-3.3.0.jar`, для остальных добавляется суффикс `-mc1.20.x`. Профиль 1.20.5/6 адаптирует API компонентов предметов, торговли и типизированных сетевых сообщений, сохраняя общую механику зачарований, идентификаторы и поля корректных пакетов. [Профили и проверки](../gradle/verification/README.md) · [Адаптеры API](../src/compat/README.md).
