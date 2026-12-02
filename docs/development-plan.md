# План разработки итерации 2 (Swing UI + редактор конфигурации)

План детализирует `AGENTS.md` §6 и `docs/spec.md` §11–§17. Задачи выполняются по этапам,
**один этап за ход**. Каждая задача имеет критерий приёмки и минимальный набор тестов.

Обозначения: `[ ]` — не начато, `[~]` — в работе, `[x]` — принято.

## Текущий статус (2026-12-02)

| Этап | Статус | Подтверждение |
|---|---|---|
| 0 — архитектура и согласование | **принят** | ревизия 0; `mvn clean test` — 48 тестов, 0 падений |
| 1 — auth/service/preview/tee-log | **принят** | пакеты `auth`, `service`, `TeeAuditLog`, unit-тесты |
| 2 — основное Swing-приложение | **принят** | `ui.*`, presenter- и smoke-тесты, `UiFlowTest` |
| 3 — редактор конфигурации | **реализован (developer)** | `configeditor.*`, `DraftRoundTripTest`, `AtomicSaveTest`, `ConfigEditorToAppTest` |
| 4–6 — тесты/отладка/отчёт | не начаты | — |

Базовая линия: `mvn exec:java` — 38 команд, 29 `accepted`, 9 `rejected`, 38 строк журнала.
Документы ревизии: `docs/spec.md` §11.0/§11.7, `docs/testing.md` §3.0, этот раздел.

---

## 0. Базовая линия и согласование

| ID | Задача | Артефакт | Приёмка | Статус |
|---|---|---|---|---|
| 0.1 | Зафиксировать текущее поведение | `mvn clean compile`, `mvn test`, `mvn exec:java` | всё зелёное, CLI-сценарий воспроизводим | `[x]` |
| 0.2 | Согласовать архитектуру итерации | `docs/spec.md` §11–§17, `docs/ui-spec.md`, `docs/testing.md` | нет противоречий с `docs/task_3-1-1.md` | `[x]` ревизия 0 |
| 0.3 | Согласовать изменения `pom.xml` (если нужны) | заявка пользователю | явное разрешение; иначе не менять | `[x]` изменений нет |
| 0.4 | Определить демонстрационный сценарий UI | `docs/development-plan.md` §8 | сценарий проходит вручную после этапа 3 | `[x]` |

**Гейт 0:** документы готовы, базовые тесты зелёные, решения по спорным местам зафиксированы.

---

## 1. Этап 1 — сервисы и авторизация (без Swing)

### 1.1. Аутентификация

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 1.0.1 | Создать `src/test/resources/configs/` (minimal, inheritance, ambiguous, invalid-*) | фикстуры | используются тестами этапов 1–3 |
| 1.1.1 | `PasswordHash`/`PasswordHasher`: PBKDF2WithHmacSHA256, PHC-строка, parse, constant-time verify | `auth/PasswordHash.java`, `auth/PasswordHasher.java` | `PasswordHasherTest`, `PasswordHashTest` (векторы, соль, неверный пароль, формат, границы итераций) |
| 1.1.2 | Расширить `users.yaml`: `password_hash` (optional), загрузка/валидация формата | `user/User.java`, `user/UserDirectory.java`, `config/ConfigurationLoader.java` | `UserPasswordConfigTest` |
| 1.1.3 | `Authenticator`: `AuthResult`/`AuthStatus`, политика «нет хеша → NO_PASSWORD», фиктивный verify для неизвестного | `auth/Authenticator.java`, `auth/AuthResult.java`, `auth/AuthStatus.java` | `AuthenticatorTest` (OK, INVALID, NO_PASSWORD, UNKNOWN, одинаковый результат) |
| 1.1.4 | `Session`/`SessionService`: текущий пользователь, вход/выход, слушатели, `Clock`/UUID | `auth/Session.java`, `auth/SessionService.java` | `SessionServiceTest` |
| 1.1.5 | `AuthorizationService`: только делегирование `previewStart`/`previewActions` | `auth/AuthorizationService.java` | `AuthorizationServiceTest`, `StartAvailabilityTest` |
| 1.1.6 | Dev-утилита `PasswordHashCli`: чтение пароля без эха, вывод PHC; открытый пароль не хранится | `auth/PasswordHashCli.java` | исключение из покрытия обосновано в `docs/testing.md` §6 |

**Важно:** пароль не хранится и не логируется; `User.toString` не содержит хеш.

### 1.2. Управление объектами

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 1.2.1 | Управляемая мутация репозитория: `add/replace/remove`; мутируется тот же экземпляр, `all()` — снимок | `type/ObjectRepository.java` | `ObjectRepositoryMutationTest` |
| 1.2.2 | `ObjectService.create/update/delete/duplicate`; нормализация значений, `default` vs `null`, запрет лишних ключей, immutable `Obj` через `replace` | `service/ObjectService.java`, `service/ObjectValidationException.java` | `ObjectServiceTest` |
| 1.2.3 | Запрет удаления объекта с запущенным процессом | `service/ObjectService.java` + `ProcessEngine.instanceOf` | `ObjectServiceRunningProcessTest` |
| 1.2.4 | Сохранение объектов в `objects.yaml` (staging с остальными 3 файлами, проверка загрузчиком, атомарная замена, backup, path traversal) | `service/ObjectPersistence.java`, `config/YamlScalars.java` | `ObjectPersistenceTest` (`@TempDir`, round-trip, отказ загрузчика, traversal) |
| 1.2.5 | События изменения объектов для UI (`ObjectChangeListener` в `ObjectService`; отдельного `ObjectStore` нет) | `service/ObjectService.java`, `service/ObjectChangeListener.java` | `ObjectServiceListenerTest` |

### 1.3. Предпросмотр действий и журнал для UI

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 1.3.1 | `ActionPreview`: роль, условие, неоднозначность, цель; без мутаций | `fsm/ActionPreview.java`, `fsm/ProcessEngine.java` | `ActionPreviewTest` |
| 1.3.2 | `ProcessEngine.previewActions` на тех же кандидатах, что `act`; `StartAvailability`/`previewStart` | `fsm/ProcessEngine.java`, `fsm/StartAvailability.java` | `ActionPreviewMatchesActTest`, `StartAvailabilityTest` |
| 1.3.3 | `TeeAuditLog`: файл + память, ровно одна запись, потокобезопасность, `close()` | `audit/TeeAuditLog.java`, `audit/AuditLog.java`, `audit/MemoryLog.java` | `TeeAuditLogTest` |
| 1.3.4 | `AuditEntry` → view-model строки журнала (`AuditRow` в `ui.audit`, время из `Clock`) | `ui/audit/AuditRow.java` | `AuditRowTest` |

**Гейт 1:** `mvn clean compile`; unit-тесты этапа зелёные; существующие тесты не изменены;
`ProcessEngine.act` не изменил порядок диагностики и семантику; `ObjectPersistence` проверяет
staging через загрузчик; `AuditLog.close()` не ломает функциональный интерфейс; открытый
пароль не хранится ни в одном объекте.

---

## 2. Этап 2 — основное Swing-приложение

### 2.1. Каркас и вход

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 2.1.1 | `Launcher`: загрузка конфигурации, Look & Feel, обработка ошибок, `AppContext` | `ui/Launcher.java`, `ui/AppContext.java` | `AppContextTest`, smoke `LauncherSmokeTest` |
| 2.1.2 | `LoginDialog` + `LoginPresenter` | `ui/login/*` | `LoginPresenterTest`, `LoginDialogSmokeTest` (при дисплее) |
| 2.1.3 | `MainFrame` + `MainPresenter`: меню, вкладки, статус, смена пользователя | `ui/main/*` | `MainPresenterTest` |
| 2.1.4 | Общие компоненты: `ErrorDialog`, `BusyOverlay`, `UiText`, `Formatters`, `ConditionFormatter` | `ui/common/*` | `FormattersTest`, `UiTextTest`, `ConditionFormatterTest` |
| 2.1.5 | Перезагрузка конфигурации: новый `AppContext`/`MainFrame`, подтверждение потери процессов, `AutoCloseable` | `ui/main/*`, `ui/AppContext.java` | `ConfigReloadTest`, `AppContextCloseTest` |

### 2.2. Объекты

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 2.2.1 | `ObjectTableModel` + фильтр | `ui/objects/ObjectTableModel.java` | `ObjectTableModelTest` |
| 2.2.2 | `ObjectPresenter`: выбор, создание, изменение, удаление | `ui/objects/ObjectPresenter.java` | `ObjectPresenterTest` (фейковая вьюха) |
| 2.2.3 | `ObjectEditorDialog`: динамические поля по `Param` | `ui/objects/ObjectEditorDialog.java` | `ObjectEditorPresenterTest` |
| 2.2.4 | `ObjectCardPanel`: таблица действующих параметров, origin | `ui/objects/ObjectCardPanel.java` | `ObjectCardModelTest` |

### 2.3. Процесс, журнал, схема

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 2.3.1 | `ProcessPresenter`: start/act/preview, обновление состояния | `ui/process/ProcessPresenter.java` | `ProcessPresenterTest` |
| 2.3.2 | `ActionTableModel`: доступность, причина, цель | `ui/process/ActionTableModel.java` | `ActionTableModelTest` |
| 2.3.3 | `ProcessPanel`: кнопки, баннеры, прогресс состояний | `ui/process/ProcessPanel.java` | `ProcessPanelSmokeTest` |
| 2.3.4 | `AuditTableModel` + фильтры; `AuditRow` с временем из `Clock` | `ui/audit/AuditTableModel.java`, `ui/audit/AuditRow.java` | `AuditTableModelTest`, `AuditRowTest` |
| 2.3.5 | `StateGraphModel` (layout) + `StateGraphPanel` (Java2D) + `ConditionFormatter` | `ui/graph/*`, `ui/common/ConditionFormatter.java` | `StateGraphModelTest`, `ConditionFormatterTest`; smoke панели |
| 2.3.6 | Интеграционный сценарий UI через presenters | тест | `UiFlowTest` (login → объект → start → действия → журнал) |
| 2.3.7 | Закрытие окна/журнала, смена пользователя без потери процессов | `ui/main/*`, `ui/AppContext.java` | `AppContextCloseTest`, `MainPresenterTest` |

**Гейт 2:** ручной smoke-сценарий §8; presenter-тесты и `UiFlowTest` зелёные; UI не вызывает
`ProcessEngine.start/act` напрямую; все Swing-мутации на EDT; запуск только через
`previewStart`+`ProcessService`, действия только через `previewActions`+`ProcessService`;
журнал закрывается, смена пользователя не теряет процессы.

---

## 3. Этап 3 — редактор конфигурации

### 3.1. Черновик и YAML

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 3.1.1 | `ConfigurationDraft` и узлы (класс, параметр, объект, роль, пользователь, процесс, действие, предикат, состояние, переход); `extra` на всех узлах | `configeditor/draft/*` | `DraftModelTest`, `ExtraFieldsRoundTripTest` |
| 3.1.2 | `DraftYamlReader`: 4 файла → черновик, `extra` для неизвестных полей, `default: null` vs отсутствие | `configeditor/yaml/DraftYamlReader.java` | `DraftYamlReaderTest`, `DefaultNullRoundTripTest` |
| 3.1.3 | `config.YamlScalars`: принудительное цитирование `yes/no/on/off`, чисел-строк, пустых строк, спецсимволов | `config/YamlScalars.java` | `YamlScalarsTest` |
| 3.1.4 | `DraftYamlWriter`: стабильный порядок, 4 файла, `null`, типы, self-check reader'ом | `configeditor/yaml/DraftYamlWriter.java` | `DraftYamlWriterTest` |
| 3.1.5 | `DraftValidator`: структурные и семантические проверки, YAML-1.1-булевы в строках, права финальных состояний | `configeditor/validate/DraftValidator.java` | `DraftValidatorTest`, `YamlBooleanValidationTest` (по одному тесту на правило) |
| 3.1.6 | `ConfigurationDraftService`: load/save/validate/round-trip, staging, атомарная замена, backup, rollback, path traversal | `configeditor/ConfigurationDraftService.java` | `DraftRoundTripTest`, `AtomicSaveTest`, `SaveRollbackTest` |

### 3.2. UI редактора

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 3.2.1 | `ConfigEditorFrame` + `ConfigEditorController`: меню, вкладки, dirty, close | `configeditor/*` | `ConfigEditorControllerTest` |
| 3.2.2 | Вкладка «Классы и параметры»: дерево, формы, override | `configeditor/classes/*` | `ClassEditorPresenterTest` |
| 3.2.3 | Вкладка «Объекты»: таблица, редактор значений | `configeditor/objects/*` | `ObjectEditorPresenterTest` |
| 3.2.4 | Вкладка «Пользователи и роли»: роли, multi-select, пароль (проверка длины, хеш при вводе, `char[]` обнуляется) | `configeditor/users/*` | `UserEditorPresenterTest`, `SecretLeakTest` |
| 3.2.5 | Вкладка «Процесс»: шаблон, действия, состояния, предикаты | `configeditor/process/*` | `ProcessEditorPresenterTest` |
| 3.2.6 | Редактор переходов и ДНФ: дизъюнкты, `not`, предпросмотр | `configeditor/process/TransitionEditor*` | `TransitionDnfEditorTest` |
| 3.2.7 | Панель проверки: ошибки/предупреждения, навигация к полю, фоновая валидация по снимку | `configeditor/validate/*` | `ValidationPanelTest` |

**Гейт 3:** сохранённая редактором конфигурация загружается `ConfigurationLoader` и проходит
`UiFlowTest`/CLI; round-trip не меняет семантику (включая `extra`, `default`/`null`, YAML-1.1
строки); ошибки не приводят к частичной записи (rollback); открытый пароль не хранится.

---

## 4. Этап 4 — тестирование и покрытие (tester-qa)

| ID | Задача | Артефакт | Приёмка |
|---|---|---|---|
| 4.1 | Полная матрица «требование → класс → тест» | `docs/testing.md` | все строки заполнены, нет «—» без обоснования |
| 4.2 | Acceptance-тесты UI через presenters | `src/test/java/.../ui` | `mvn -Djava.awt.headless=true test` зелёный |
| 4.3 | Интеграция «редактор → основная программа» | `ConfigEditorToAppTest` | процесс проходит по созданной конфигурации |
| 4.4 | Security-тесты auth | `auth` | нет утечек, constant-time, блокировка без пароля, path traversal |
| 4.5 | Регресс T1–T10 + CLI | `mvn test`, `mvn exec:java` | без изменений поведения (38 команд, 29/9) |
| 4.6 | Отчёт покрытия | `target/site/jacoco` (если разрешён) или матрица | пороги §5.2 `AGENTS.md` |
| 4.7 | Round-trip/extra/YAML-bool/rollback | `configeditor` | `DraftRoundTripTest`, `ExtraFieldsRoundTripTest`, `YamlBooleanValidationTest`, `SaveRollbackTest` |
| 4.8 | Preview/start/listener/close | `fsm`, `service`, `audit`, `ui` | `ActionPreviewMatchesActTest`, `StartAvailabilityTest`, `ObjectServiceListenerTest`, `TeeAuditLogTest`, `AppContextCloseTest` |

**Гейт 4:** полный `mvn test` зелёный; покрытие достигнуто; дефекты зафиксированы.

---

## 5. Этап 5 — отладка (debugger)

| ID | Задача | Приёмка |
|---|---|---|
| 5.1 | Воспроизвести каждый дефект минимальным тестом/сценарием | тест падает до фикса |
| 5.2 | Исправить причину, а не симптом | минимальный diff, без рефакторинга «заодно» |
| 5.3 | Добавить регрессионный тест | тест падает без фикса |
| 5.4 | Прогнать целевой и полный `mvn test` | зелёный |

---

## 6. Этап 6 — документация, отчёт, защита

| ID | Задача | Артефакт |
|---|---|---|
| 6.1 | Обновить README/spec/ui-spec/testing | документы соответствуют коду |
| 6.2 | Отчёт по шаблону ЛЭТИ: новый раздел «UI и редактор» | `student-artifacts/report_3-1-1.docx` |
| 6.3 | Шпаргалка: вопросы по UI, auth, round-trip, тестам | `student-artifacts/defense_cheatsheet.md` |
| 6.4 | Демо-сценарий и скриншоты | §8 |

---

## 7. Зависимости и риски

| Риск | Вероятность | Митигация |
|---|---|---|
| Swing-тесты нестабильны/требуют дисплея | средняя | логика в presenters; headless; smoke-тесты под `Assumptions` |
| YAML round-trip меняет `"yes"`/`"no"` | высокая | `YamlScalars` + self-check + обязательный round-trip-тест |
| Расхождение предпросмотра и движка | средняя | один источник кандидатов/условий; `AuthorizationService` только делегирует; `ActionPreviewMatchesActTest` |
| Пароли в журнале/логах | низкая | хеш при вводе, запрет полей, `SecretLeakTest` |
| Нет пароля на этапе 2 | **высокая** | `PasswordHashCli` + шаг 0 демо; тестовая фикстура для автотестов |
| `ObjectPersistence` не проходит загрузчик | средняя | staging копирует остальные 3 файла; тест с отказом загрузчика |
| Частичная запись конфигурации | средняя | staging + backup + rollback; `AtomicSaveTest`/`SaveRollbackTest` |
| Новые зависимости в `pom.xml` | низкая | запрет без согласования; JaCoCo — отдельная заявка |
| Потеря неизвестных YAML-полей | средняя | `extra` на всех узлах; `ExtraFieldsRoundTripTest` |

---

## 8. Демонстрационный сценарий (ручной, после этапа 3)

0. **Подготовка пароля (обязательно до входа).** На этапе 2 — запустить `PasswordHashCli`
   (dev-утилита), ввести пароль без эха, получить PHC-строку и вставить её в
   `config/users.yaml` для выбранного пользователя. На этапе 3 то же делается диалогом
   «Задать пароль…». Открытый пароль в репозиторий не коммитится.
1. Запустить редактор конфигурации; открыть `config/`; убедиться, что валидация без ошибок.
2. Создать нового пользователя с ролью `developer` и паролем; сохранить.
3. Открыть основное приложение; войти под новым пользователем.
4. Создать объект класса `component` с `designation`, `mass`, `is_produced="yes"`,
   `suppliers_count=2`; сохранить.
5. Запустить процесс; выполнить `declare`, `submit`, `approve_kb`, `approve_to`,
   `find_suppliers`, `allow`; показать смену состояний и журнал.
6. Вернуться на шаг назад (`return_kb` или `return_to`), показать отказ по роли
   (действие от пользователя без нужной роли) и отказ по условию (например, масса > 250).
7. Показать, что отказ не изменил состояние и попал в журнал.
8. Открыть вкладку «Схема»; показать текущее состояние.
9. Сохранить конфигурацию; перезапустить основную программу; убедиться, что объект загрузился.
10. Запустить `mvn test`; показать зелёный результат и отчёт покрытия/матрицу.

---

## 9. Трассировка задач по требованиям

| Требование | Задачи |
|---|---|
| R1 Swing UI | 2.1–2.3 |
| R2 объекты, процессы, авторизация | 1.1–1.3, 2.2–2.3 |
| R3 редактор конфигурации | 3.1–3.2 |
| R4 тесты | 1.x/2.x/3.x тесты, 4.1–4.8 |
| Базовая часть 3-1-1 | 0.1, 4.5, 6.1 |
