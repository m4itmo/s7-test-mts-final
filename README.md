# Проверка выпуска магазина

Репозиторий содержит приложение версии 1.0.0, автотесты и материалы проверки. Условия и контракт сохранены в `Задание.md` и `Спецификация.md`. Результаты, риски, дефект и решение о выпуске описаны в `ОТЧЁТ.md`.

## Состав

- `src/main/` - приложение и интерфейс.
- `src/test/` - unit-, API-, DB- и UI-тесты.
- `tools/RunChecks.java` - запуск и сбор результатов; `tools/LoadProbe.java` - нагрузочный эксперимент.
- `.github/workflows/checks.yml` - GitHub Actions; `.gitlab-ci.yml` - исходная конфигурация GitLab.
- `evidence/` - журналы, Allure, результаты нагрузки, снимки экрана и материалы исследования.
- `README-РЕЗУЛЬТАТ.md` - сведения о фактических запусках и CI.
- `ЗАЩИТА.md` - конспект для подготовки к вопросам по работе.

## Запуск

Нужны JDK 21, Maven 3.9+ и Chromium, устанавливаемый Playwright 1.56.0 из зависимостей проекта. На Linux с установленными системными библиотеками:

```bash
mvn -B -ntp test-compile
mvn -B -ntp exec:java -Dexec.mainClass=com.microsoft.playwright.CLI -Dexec.args="install chromium"
java tools/RunChecks.java preflight
java tools/RunChecks.java full
java tools/RunChecks.java smoke
java tools/RunChecks.java failure
```

При установке в новой среде Linux может понадобиться `install --with-deps chromium` и права администратора для системных библиотек. `preflight` проверяет окружение, но не заменяет полный прогон. Режим `failure` намеренно возвращает ошибку, чтобы проверить реакцию CI. Отчёты и журналы сохраняются в `artifacts/`; этот каталог исключён из Git. Проверенные результаты включены в `evidence/`.

Приложение запускается командой:

```bash
mvn -B -ntp compile exec:java -Dexec.mainClass=ru.mts.itmo.finalwork.App
```

Адрес - `http://127.0.0.1:8080`. Для нагрузочной проверки в другом терминале:

```bash
java tools/LoadProbe.java http://127.0.0.1:8080 100 2
```

Остановка приложения очищает H2 в памяти. Другой порт можно задать свойством `-Dapp.port=8090`.

## CI

При push и pull request выполняется `full`. Через ручной запуск workflow `Checks` можно выбрать `full` или `failure`. Шаг отправки артефактов выполняется при любом исходе, а ошибка теста не подавляется. Ссылки на реальные запуски и SHA указаны в отчёте.

Исследовательская проверка выявила несогласованное отображение статуса после отмены и запоздавшие ответы после переключения пользователя. Исправления проверены локально: [full 26/26](evidence/full_1797357045836/summary.properties), [smoke 3/3](evidence/smoke_1797357077190/summary.properties). Для опубликованного коммита `f7f65e95217e52c4eecd08c21078cfa49bea8854` в GitHub Actions прошли [full 26/26](https://github.com/m4itmo/s7-test-mts-final/actions/runs/49608396641) и [контролируемый failure 25/26](https://github.com/m4itmo/s7-test-mts-final/actions/runs/49608429847): намеренно упал `EnvironmentTest.pipelineSignal` с `demo.fail=true`, отчёты загружены. В Ubuntu CI используется штатный Chromium. Эти результаты относятся к указанному коммиту; последующий коммит только с документацией запустит собственный CI.

[Итоговая сессия](evidence/exploration-final-20min/report.md) охватывает окно 24:35 с автоматизированными запросами и браузерными проверками, включая ожидание; 20 минут непрерывного активного исследования человеком не подтверждены.
