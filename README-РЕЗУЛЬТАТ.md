# Запуски и результаты

Результаты и их интерпретация приведены в `ОТЧЁТ.md`. Ниже - команды и расположение исходных файлов.

## Локальные прогоны 15 декабря

Linux x86_64, Temurin 21.0.12.1, Maven 3.9.12, Playwright 1.56.0, Chromium 141.0.7390.37 build 1194. На данном хосте Ubuntu 26.04 Playwright не определяет сборку автоматически, поэтому использована сборка для Ubuntu 24.04:

```bash
export JAVA_HOME=/home/lol/.local/jdks/temurin-21
export PATH="$JAVA_HOME/bin:/home/lol/.local/tools/apache-maven-3.9.12/bin:$PATH"
export PLAYWRIGHT_HOST_PLATFORM_OVERRIDE=ubuntu24.04-x64
mvn -B -ntp test-compile exec:java -Dexec.mainClass=com.microsoft.playwright.CLI -Dexec.args="install chromium"
java tools/RunChecks.java preflight
java tools/RunChecks.java full
java tools/RunChecks.java full
java tools/RunChecks.java smoke
```

Пути к JDK и Maven приведены для машины, на которой проводилась проверка. В поддерживаемой среде переменная `PLAYWRIGHT_HOST_PLATFORM_OVERRIDE` не нужна. Файлы результатов: `evidence/preflight_1797349406731/`, `evidence/full_1797351030567/`, `evidence/full_1797351048832/`, `evidence/smoke_1797351066740/`.

## CI

Ревизия `948332df4e9b4a02196ff1f301f911a532f4ee78`:

- Полный набор: https://github.com/m4itmo/s7-test-mts-final/actions/runs/49585929417
- Контролируемое падение: https://github.com/m4itmo/s7-test-mts-final/actions/runs/49585928328

В обоих случаях архив артефактов скачан и помещён в `evidence/ci/`. При контролируемом падении неуспешен именно `pipelineSignal`, шаг загрузки отчётов выполнен. Результаты CI соответствуют указанной ревизии, а не последующим изменениям документации.

## Нагрузка

```bash
mvn -B -ntp compile exec:java -Dapp.port=18080 -Dexec.mainClass=ru.mts.itmo.finalwork.App
# В другом терминале:
java tools/LoadProbe.java http://127.0.0.1:18080 100 2
```

Результаты: `evidence/load_1797349467238/`. Приложение хранит данные в памяти, поэтому после остановки заказы исчезают.

## Исследование

Короткие проверки с журналами и снимками дефектов находятся в `evidence/exploration-session-2026-12-15/` и `evidence/exploration-2026-12-15-full/`. Фактическое время меньше требуемых 20 минут; это отмечено в отчёте. Старый пробник `evidence/exploration/probe.py` делает HTTP-запросы к запущенному приложению и создаёт в нём заказы.
