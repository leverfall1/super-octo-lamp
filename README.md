# CircuitPlugin

![Build](https://img.shields.io/badge/Build-GitHub%20Actions-blue)
![Minecraft](https://img.shields.io/badge/Minecraft-1.20.4%2B-brightgreen)
![Java](https://img.shields.io/badge/Java-17-orange)
![ModelEngine](https://img.shields.io/badge/ModelEngine-4%20(optional)-purple)

Плагин для серверов **Paper / Spigot 1.20.4+** с монстром **Circuit**, перекрашенной в **чёрный цвет** Blockbench-моделью (`model/circuit.bbmodel`), полной поддержкой 12 анимаций через **ModelEngine 4** и режимом управления монстром от лица игрока.

## Автоматическая сборка `.jar` на GitHub

1. Создайте новый репозиторий на GitHub и загрузите все файлы из этого архива (включая скрытые файлы `.github/` и `.gitignore`).
2. Откройте вкладку **Actions** → выберите workflow **Build CircuitPlugin**.
3. После завершения сборки скачайте готовый `.jar` из раздела **Artifacts → CircuitPlugin-JAR**.
4. Для выпуска публичного релиза создайте тег формата `v1.0.0`:
   ```bash
   git tag v1.0.0
   git push origin v1.0.0
   ```

## Локальная сборка

```bash
mvn clean package
```
Готовый файл появится в `target/CircuitPlugin-1.0.0.jar`.

## Установка на сервер

1. Поместите `CircuitPlugin-1.0.0.jar` в папку `plugins/`.
2. *(Опционально для 3D-анимаций)* Установите **ModelEngine 4**, скопируйте `model/circuit.bbmodel` в `plugins/ModelEngine/blueprints/circuit.bbmodel` и выполните `/meg reload`. Без ModelEngine плагин работает без ошибок в режиме невидимой сущности с тёмными частицами.
3. Положите `.ogg`-файлы (моно, 44100 Hz) в `resourcepack/assets/circuit/sounds/` и подключите ресурспак к серверу:
   - `heartbeat.ogg`
   - `curvedspawn.ogg`
   - `integrityphase3loop.ogg`
   - `record1.ogg`
   - `record1_reversed.ogg`
   - `whitenoise.ogg`
   - `nullkillspkayer.ogg`
   - `circuit_jumpscare.ogg`

## Команды (`/bedrock`, право `bedrock.admin`)

| Команда | Описание |
| --- | --- |
| `/bedrock reload` | Перезагружает конфигурацию и плагин |
| `/bedrock spawn circuit` | Спавнит Circuit из-под земли со звуками `heartbeat` и `curvedspawn` |
| `/bedrock use circuit` | Превращает игрока в Circuit (повторный ввод возвращает обычный вид) |
| `/bedrock kill circuit` | Удаляет всех Circuit и убивает игрока, если он сейчас управляет монстром |

## Управление за монстра (`/bedrock use circuit`)

- **ЛКМ** — удар (3 сердца игнорируя броню; 5 сердец в режиме ярости).
- **ПКМ** — захват игрока с отрыванием головы и смертью в обход тотема бессмертия.
- **Shift + ПКМ** — режим ярости (КД 240 с, длительность 40 с, разрушение блоков 3×3, Glowing 5 с и Darkness 40 с игрокам в радиусе 40 блоков, красные фразы `get out`, `errorPlayer702`, `1/2/2`, `bedrock.zip`, `ACTIVE:true`).
- **Shift + ЛКМ** — помехи телевизора на 5 секунд игрокам в радиусе 40 блоков.
- **Автопроход 1–2 блока** — автоматический переход в `crawl_low` / `crawl_crouch` при проходе через низкие проёмы.

## Особенности ИИ-монстра

- Бессмертен, не горит в лаве, ходит по воде и лаве, не получает урон от падения и не агрится на мобов.
- Замечает игрока в радиусе 15 блоков с проверкой прямой видимости; после агра преследует на дистанции до 70 блоков под `integrityphase3loop`.
- В обычном агре скорость 1.5× от бега игрока (урон 3 сердца, 5% шанс захвата).
- Через 10 минут без поимки переходит в режим ярости: скорость 2×, урон 5 сердец, 20% шанс захвата, ломание блоков 3×3.
- При застревании телепортируется в радиусе 7–8 блоков от цели.
- При убийстве игрока проигрывает `nullkillspkayer` (50%) или `circuit_jumpscare` (30%).

## Структура репозитория

```text
├── .github/workflows/build.yml   # GitHub Actions автосборка JAR и релизов
├── .gitignore
├── pom.xml
├── model/
│   ├── circuit.bbmodel           # Чёрная модель Circuit (32 элемента, 12 анимаций)
│   └── circuit.png               # Чёрная текстура
├── resourcepack/
│   └── assets/circuit/
│       ├── sounds.json           # Описание 8 звуковых событий
│       └── sounds/README.txt
└── src/main/
    ├── java/com/bedrock/circuit/
    └── resources/
        ├── config.yml
        └── plugin.yml
```
