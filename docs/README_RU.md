# Mentalitys | Custom Enchantments

> [English version](../README.md)

[![CI](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=3.3%2F1.21.1)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml)

Версия исходников `3.3.0` · Minecraft `1.21.1` · Fabric · Java `21` · [Релизы](https://github.com/MrMentality/Custom-Enchants/releases) · [Документация](ENCHANTMENTS_RU.md) · [Ошибки](https://github.com/MrMentality/Custom-Enchants/issues)

Мод для Minecraft 1.21.1 на Fabric с 19 настраиваемыми зачарованиями.
Игровая логика принадлежит серверу; Cloth Config обязателен, а необязательный
Mod Menu открывает локальный экран настроек.

Автор и сопровождающий: **MrMentality**. Исходники подготовлены к релизу 3.3.0;
существующий публичный артефакт 3.2.5 не содержит этих изменений.

## Содержание

- [Указатель документации](README.md)
- [Карта веток](BRANCHES.md)
- [Архив версий](releases/README.md)
- [Справочник зачарований](ENCHANTMENTS_RU.md)
- [Справочник конфигурации](CONFIGURATION_RU.md)
- [Заметки к релизу 3.3.0 (подготовлен)](releases/RELEASE_NOTES_3.3.0_RU.md)
- [Исторические заметки к релизу 3.2.5](releases/RELEASE_NOTES_3.2.5_RU.md)
- [История изменений](CHANGELOG.md)
- [Репозиторий исходников](https://github.com/MrMentality/Custom-Enchants)
- [Ошибки и предложения](https://github.com/MrMentality/Custom-Enchants/issues)

## Совместимость

- Minecraft `~1.21.1`
- Java `>=21`
- Fabric Loader `>=0.19.3`
- Fabric API `>=0.116.15+1.21.1`
- Cloth Config `>=15.0.140`
- Mod Menu `>=11.0.4` (необязательно)

Полный список из 19 зачарований, предметы, уровни, конфликты, сделки
библиотекарей, поля конфигурации и ограничения приведены в справочниках.
Лицензия: [GPL-3.0-only](../LICENSE).

## Установка

Для проверки подготовленных исходников 3.3.0 соберите соответствующий JAR по инструкции ниже; для сетевой игры используйте одинаковую совместимую сборку на сервере и клиентах.

Для существующей опубликованной версии скачайте `custom-enchants-3.2.5-mc1.21.1.jar` из [релиза для Minecraft 1.21.1](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.2.5-mc1.21.1) и поместите его в каталог `mods/` Fabric. Нужны Fabric Loader `>=0.19.3`, Fabric API `>=0.116.15+1.21.1`, Cloth Config `>=15.0.140` и Java `>=21`; Mod Menu `>=11.0.4` необязателен.

Для Minecraft 1.20.1 используйте отдельную сборку из ветки сопровождения [`3.3/1.20.1`](https://github.com/MrMentality/Custom-Enchants/tree/3.3/1.20.1). Предыдущий опубликованный [релиз v3.2.4](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.2.4) остаётся доступен.

## Сборка и проверки

Нужны Java 21, Gradle Wrapper из репозитория и Python 3 (только стандартная
библиотека). Все зависимости остаются зафиксированными. Из каталога
исходников:

```bash
./gradlew --no-daemon clean test check build verifyReleaseJar
./gradlew --no-daemon gameTest
./gradlew --no-daemon dedicatedServerSmoke
```

Готовый remapped JAR: `build/libs/custom-enchants-3.3.0-mc1.21.1.jar`.
[Проверки CI](../gradle/verification/README.md) требуют точного списка GameTests
и свежего отчёта, а также проверяют метаданные фактического артефакта.
Dedicated smoke останавливается на непринятой EULA и не является проверкой
играбельного сервера. Для полноценной проверки клиента и сервера используйте
отдельный согласованный тестовый стенд. Эти команды не публикуют релиз.
