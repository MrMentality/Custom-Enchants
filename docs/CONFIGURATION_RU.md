# Конфигурация

Файл находится в `config/custom-enchants.json`. Он создаётся со значениями по умолчанию,
объединяется с текущей схемой, нормализуется и по возможности сохраняется
атомарно. Сейчас `configVersion` равен `1`. Логические поля включают и выключают
механику. Длительности и перезарядки указаны в тиках, если не сказано иначе; у «Второго дыхания» — в секундах. Здоровье измеряется в HP (2 HP = одно сердце).

| Группа | Поля (значение по умолчанию; допустимый диапазон) |
|---|---|
| Glow Strike | `glowStrikeEnabled` (true); `glowStrikeDurationL1/L2/L3` (40/80/140; 0–6000, неубывающие) |
| Double Jump | `doubleJumpEnabled` (true) |
| Drill | `drillEnabled` (true) |
| Poison Blade | `poisonBladeEnabled` (true); `poisonBladeDurationL1/L2/L3` (40/60/80; 0–6000, неубывающие) |
| Lumberjack | `lumberjackEnabled` (true); `lumberjackMaxBlocksL1/L2/L3` (16/48/128; 1–256, неубывающие) |
| Shadow Blade | `shadowBladeEnabled` (true); `shadowBladeChanceL1/L2/L3` (15/25/35%; 0–100, неубывающие); `shadowBladeSlowDurationL1/L2/L3` (20/40/60; 0–6000, неубывающие) |
| Magnet | `magnetEnabled` (true); `magnetRadius` (5; 1–20) |
| Auto Smelt | `autoSmeltEnabled` (true) |
| Vegetation | `vegetationEnabled` (true); `vegetationChanceL1/L2/L3` (30/60/100%; 0–100, неубывающие) |
| Rebound | `reboundEnabled` (true); `reboundKnockbackL1/L2/L3` (5/10/20; 0–50, неубывающие) |
| Feedback | `feedbackEnabled` (true); `feedbackHealAmount` (2.0; 0–20); `feedbackRepairAmount` (2; 0–50) |
| Second Wind | `secondWindEnabled` (true); `secondWindSpeedDuration` (5; 1–60 секунд, базовая длительность); `secondWindCooldown` (60; 0–600 секунд) |
| Guardian's Grace | `guardiansGraceEnabled` (true); `guardiansGraceChanceL1/L2/L3` (10/20/30%; 0–100, неубывающие) |
| Vulnerability | `vulnerabilityEnabled` (true); `vulnerabilityIgnoreL1/L2/L3` (10/20/30%; 0–100, неубывающие) |
| Tether Master | `tetherMasterEnabled` (true) |
| Sky Rage | `skyRageEnabled` (true); `skyRageCooldownTicks` (0; 0–6000) |
| XP Syphon | `xpSyphonEnabled` (true) |
| Kinetic Discharge | `kineticDischargeEnabled` (true); `kineticDischargeMinSpeed` (1.2; 0.1–8.0); `kineticDischargeKnockbackL1/L2/L3` (1.5/2.5/3.5; 0–10, неубывающие); `kineticDischargeDamageL3` (2.0; 0–20) |
| Sculk Bloom | `sculkBloomEnabled` (true) |

Повреждённый JSON по возможности резервируется и заменяется значениями по
умолчанию. Не копируйте конфигурацию клиента вслепую на выделенный сервер.
Клиентский экран сохраняет локальный файл, а не изменяет настройки удалённого
сервера.

Числовые элементы интерфейса используют те же диапазоны и неубывающие
значения уровней, что и серверная нормализация. Нормализация выполняется даже
при невозможности записать файл. Выключение механики не отменяет регистрацию
зачарования и не переписывает сохранённые предметы или сделки.
`lumberjackMaxBlocksL1/L2/L3` — количество дополнительных брёвен без первого
блока; обычная прочность инструмента ограничивает рубку. `magnetRadius` —
обычный радиус подбора в блоках; исключение только для точного дропа
успешно срубленных дополнительных брёвен Лесоруба. Ускоренный естественный
распад листьев входит в механику Лесоруба, отдельной глобальной настройки для
него нет. `shadowBladeChanceL*` — базовый шанс до прежней добавки за расстояние;
для полного отключения используйте `shadowBladeEnabled`. Детали механик см.
в [справочнике зачарований](ENCHANTMENTS_RU.md).
