# Запуски и результаты

Результаты и их интерпретация приведены в `ОТЧЁТ.md`. Ниже - команды и расположение исходных файлов.

## Локальные прогоны 15 декабря

Linux x86_64, Temurin 21.0.12.1, Maven 3.9.12, Playwright 1.56.0, Chromium 141.0.7390.37 build 1194. На данном хосте Ubuntu 26.04 Playwright не определяет сборку автоматически, поэтому использована сборка для Ubuntu 24.04:

```bash
export JAVA_HOME=/home/lol/.local/jdks/temurin-21
export PATH="$JAVA_HOME/bin:/home/lol/.local/tools/apache-maven-3.9.12/bin:$PATH"
export PLAYWRIGHT_HOST_PLATFORM_OVERRIDE=ubuntu24.04-x64
export WORKSHOP_BROWSER=/home/lol/.cache/ms-playwright/chromium-1194/chrome-linux/chrome
mvn -B -ntp test-compile exec:java -Dexec.mainClass=com.microsoft.playwright.CLI -Dexec.args="install chromium"
java tools/RunChecks.java preflight
java tools/RunChecks.java full
java tools/RunChecks.java smoke
```

Пути приведены для машины проверки. В поддерживаемой среде override и явный путь браузера могут не понадобиться. Preflight и старые прогоны: `evidence/preflight_1797349406731/`, `evidence/full_1797351030567/`, `evidence/full_1797351048832/`, `evidence/smoke_1797351066740/`.

После исправлений локально выполнены RunChecks [full](evidence/full_1797357045836/summary.properties): 26/26, из них [7/7 UI-регрессий](evidence/full_1797357045836/surefire-reports/ru.mts.itmo.finalwork.UiRaceRegressionTest.txt), и [smoke](evidence/smoke_1797357077190/summary.properties): 3/3; ошибок и пропусков нет, Allure построен. В evidence скопированы компактные сводки и текстовые отчёты Surefire; полные локальные артефакты остаются в игнорируемом `artifacts/`. Это один локальный full и один smoke, не повторные full и не CI.

## CI

Опубликованная проверенная ревизия `f7f65e95217e52c4eecd08c21078cfa49bea8854`:

- [Full: 26/26](https://github.com/m4itmo/s7-test-mts-final/actions/runs/49608396641).
- [Контролируемый failure: 25/26](https://github.com/m4itmo/s7-test-mts-final/actions/runs/49608429847): намеренно упал `EnvironmentTest.pipelineSignal` при `demo.fail=true`; шаг загрузки отчётов выполнен успешно. В Ubuntu CI используется штатный Chromium.

Результаты относятся к указанному SHA; последующий коммит только с документацией запустит собственный CI.

Историческая ревизия `948332df4e9b4a02196ff1f301f911a532f4ee78`:

- Полный набор: https://github.com/m4itmo/s7-test-mts-final/actions/runs/49585929417
- Контролируемое падение: https://github.com/m4itmo/s7-test-mts-final/actions/runs/49585928328

В обоих случаях архив артефактов скачан и помещён в `evidence/ci/`. При контролируемом падении неуспешен именно `pipelineSignal`, шаг загрузки отчётов выполнен. Эти исторические результаты относятся только к ревизии `948332d` и не включают последующие исправления UI и новые тесты.

## Нагрузка

```bash
mvn -B -ntp compile exec:java -Dapp.port=18080 -Dexec.mainClass=ru.mts.itmo.finalwork.App
# В другом терминале:
java tools/LoadProbe.java http://127.0.0.1:18080 100 2
```

Результаты: `evidence/load_1797349467238/`. Приложение хранит данные в памяти, поэтому после остановки заказы исчезают.

## Исследование

[Итоговая сессия](evidence/exploration-final-20min/report.md): окно 24 мин 35,615 с, 85 автоматизированных запросов с интервалами не менее 15 с и браузерные проверки. Значительная часть окна — ожидание; это не подтверждает 20 минут непрерывного активного исследования человеком. SHA-256 исследованного `index.html` совпадает с текущим: `0f9b9e1aae87b268bcebb2d9117c06ec0a974183f03252ea6ca652ea76daa691`; это не доказывает совпадение всех исходников. Предыдущие короткие сессии и проверка API старой версии сохранены в `evidence/`. Старый пробник `evidence/exploration/probe.py` создаёт заказы в запущенном приложении.
