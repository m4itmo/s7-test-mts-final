# Результаты итоговой работы

Основной отчёт — `ОТЧЁТ.md`. Условия и контракт сохранены в `Задание.md` и `Спецификация.md`. Исходные результаты локальных запусков и CSV — в `evidence/`. Материалы **не полностью готовы к сдаче**: нет двух исходов GitLab CI, обязательной 20-минутной исследовательской сессии и проверки стандартного браузера. Все ограничения раскрыты в отчёте.

## Выполненные команды

На машине проверки: Linux x86_64; Eclipse Temurin 21.0.12.1; Maven 3.9.12; Playwright Java 1.56.0. Стандартный запуск на Ubuntu 26.04 не прошёл: Playwright сообщил, что платформа Chromium не поддерживается. Для диагностического прогона использован Chromium 156.0.8078.4 из локального кэша:

```bash
export JAVA_HOME=/home/lol/.local/jdks/temurin-21
export PATH="$JAVA_HOME/bin:/home/lol/.local/tools/apache-maven-3.9.12/bin:$PATH"
export PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1
export WORKSHOP_BROWSER=/home/lol/.cache/ms-playwright/chromium-1248/chrome-linux64/chrome
java tools/RunChecks.java preflight
java tools/RunChecks.java full
java tools/RunChecks.java full
java tools/RunChecks.java smoke
java tools/RunChecks.java failure
```

Пути к JDK/Maven/браузеру относятся только к машине проверки. `WORKSHOP_BROWSER` — диагностическое отклонение, не эквивалент закреплённого Playwright Chromium. Для стандартного воспроизведения используйте совместимую среду и команды подготовки из `README.md`, не задавая `WORKSHOP_BROWSER`.

Для нагрузки в одном терминале запущено приложение:

```bash
mvn -B -ntp compile exec:java -Dexec.mainClass=ru.mts.itmo.finalwork.App
```

В другом выполнено:

```bash
java tools/LoadProbe.java http://127.0.0.1:8080 100 2
python3 evidence/exploration/probe.py
```

Пробник создаёт данные в локальном приложении, они исчезают после остановки. Для чистого прогона сначала перезапустите приложение. Исторический файл `session.txt` не перезаписывается командой выше.

Режим `failure` намеренно возвращает ненулевой код. Локальный failure не доказывает красный GitLab job: его и успешный job необходимо запустить на выданном runner, сохранить URL/SHA и выгруженные артефакты. Содержимое `evidence` относится к выполненным локальным запускам; дерево `target/`, кэши Maven и браузеров не включены. В исходных результатах Allure и Maven сохраняются диагностические пути исходной машины.
