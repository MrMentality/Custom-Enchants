<div align="center">

<img src="../src/main/resources/assets/custom-enchants/icon.png" alt="Custom Enchantments" width="96" />

# Mentalitys | Custom Enchantments

**Прокопайте тоннель 3×3, оттолкнитесь от воздуха или призовите молнию выстрелом из лука.**

![Загрузчик](https://img.shields.io/badge/Loader-Fabric-DBB68B?style=flat-square)
[![Сборка](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/MrMentality/Custom-Enchants/actions/workflows/ci.yml)
[![GitHub](https://img.shields.io/badge/GitHub-Releases-24292F?style=flat-square&logo=github)](https://github.com/MrMentality/Custom-Enchants/releases)
[![Modrinth](https://img.shields.io/badge/Modrinth-Project-1BD96A?style=flat-square&logo=modrinth)](https://modrinth.com/mod/mentalitys-custom-enchants)

[English](../README.md) · [Зачарования](ENCHANTMENTS_RU.md) · [Настройки](CONFIGURATION_RU.md)

</div>

Мод добавляет 19 настраиваемых зачарований для оружия, инструментов и брони. Зачарованные книги можно применять на наковальне и покупать у библиотекарей: книги мода участвуют в обычном ванильном выборе, а не добавляют второй книжный слот.

## Что попробовать

- **Бур** ломает блоки в плоскости 3×3. Присядьте, чтобы снова копать по одному блоку, не меняя инструмент.
- **Двойной прыжок** на ботинках даёт ещё один прыжок до приземления. В 1.21.x клиент предсказывает движение сразу, сервер проверяет прыжок, а подтверждение не добавляет повторный импульс.
- **Лесоруб + Магнит** рубит натуральные деревья, собирает связанные дропы брёвен даже с высокой кроны. Листва без опоры быстро опадает, а её обычный лут остаётся на земле. Рубка прекращается, когда топор ломается.
- **Ярость неба** позволяет вызвать молнию стрелой во время грозы, если над целью открытое небо.
- **Кинетический разряд** на элитрах отбрасывает ближайших мобов при приземлении на скорости.

## Установка

1. Выберите JAR строго для своей версии Minecraft. В исходных ветках подготовлена версия **3.3.0** для всех трёх уже поддерживаемых версий Minecraft. В таблице указаны имена новых JAR и ссылки на предыдущие опубликованные релизы. Доступные загрузки можно найти на [странице релизов](https://github.com/MrMentality/Custom-Enchants/releases).

   | Minecraft | Java | Исходники | JAR 3.3.0 | Предыдущий релиз |
   | --- | --- | --- | --- | --- |
   | 1.21.11 | 21 | [`main`](https://github.com/MrMentality/Custom-Enchants/tree/main) | `custom-enchants-3.3.0-mc1.21.11.jar` | [3.2.5 для 1.21.11](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.2.5-mc1.21.11) |
   | 1.21.1 | 21 | [`3.3/1.21.1`](https://github.com/MrMentality/Custom-Enchants/tree/3.3/1.21.1) | `custom-enchants-3.3.0-mc1.21.1.jar` | [3.2.5 для 1.21.1](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.2.5-mc1.21.1) |
   | 1.20.1 | 17 | [`3.3/1.20.1`](https://github.com/MrMentality/Custom-Enchants/tree/3.3/1.20.1) | `custom-enchants-3.3.0.jar` | [3.2.4 для 1.20.1](https://github.com/MrMentality/Custom-Enchants/releases/tag/v3.2.4) |

2. Установите Fabric Loader для выбранной версии. Поместите мод, [Fabric API](https://modrinth.com/mod/fabric-api) и [Cloth Config](https://modrinth.com/mod/cloth-config) в папку `mods/`. Для сетевой игры установите соответствующие версии на сервер и на клиенты игроков.
3. По желанию добавьте [Mod Menu](https://modrinth.com/mod/modmenu) на клиент, чтобы открывать экран настроек. Файл параметров: `config/custom-enchants.json`. Изменение файла на клиенте не меняет настройки удалённого сервера.

## Подробнее

[Актуальная документация](README.md) · [Изменения в 3.3.0](releases/RELEASE_NOTES_3.3.0_RU.md) · [История версий](CHANGELOG.md) · [Сообщить об ошибке](https://github.com/MrMentality/Custom-Enchants/issues)

Новые оригинальные изменения распространяются по [GPL-3.0-only](../LICENSE). Код, ранее опубликованный под CC0, остаётся доступен на прежних условиях.
