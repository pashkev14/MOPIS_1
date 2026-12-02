# План разработки итерации 2 (Swing UI + редактор конфигурации)

План детализирует `AGENTS.md` §6 и `docs/spec.md` §11–§17. Задачи выполняются по этапам,
**один этап за ход**. Каждая задача имеет критерий приёмки и минимальный набор тестов.

Обозначения: `[ ]` — не начато, `[~]` — в работе, `[x]` — принято.

---

## 0. Базовая линия и согласование

| ID | Задача | Артефакт | Приёмка |
|---|---|---|---|
| 0.1 | Зафиксировать текущее поведение | `mvn clean compile`, `mvn test`, `mvn exec:java` | всё зелёное, CLI-сценарий воспроизводим |
| 0.2 | Согласовать архитектуру итерации | `docs/spec.md` §11–§17, `docs/ui-spec.md`, `docs/testing.md` | нет противоречий с `docs/task_3-1-1.md` |
| 0.3 | Согласовать изменения `pom.xml` (если нужны) | заявка пользователю | явное разрешение; иначе не менять |
| 0.4 | Определить демонстрационный сценарий UI | `docs/development-plan.md` §8 | сценарий проходит вручную после этапа 3 |

**Гейт 0:** документы готовы, базовые тесты зелёные, решения по спорным местам зафиксированы.

---

## 1. Этап 1 — сервисы и авторизация (без Swing)

### 1.1. Аутентификация

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 1.1.1 | `PasswordHasher`: PBKDF2WithHmacSHA256, PHC-строка, constant-time verify | `auth/PasswordHasher.java`, `auth/PasswordHash.java` | `PasswordHasherTest` (векторы, соль, неверный пароль, формат) |
| 1.1.2 | Расширить `users.yaml`: `password_hash` (optional), загрузка/валидация формата | `user/User.java`, `user/UserDirectory.java`, `config/ConfigurationLoader.java` | `UserPasswordConfigTest` |
| 1.1.3 | `Authenticator`: вход по id/паролю, политика «нет хеша → отказ» | `auth/Authenticator.java` | `AuthenticatorTest` (успех, неверный пароль, нет пользователя, нет хеша) |
| 1.1.4 | `Session`/`SessionService`: текущий пользователь, вход/выход, слушатели | `auth/Session.java`, `auth/SessionService.java` | `SessionServiceTest` |
| 1.1.5 | `AuthorizationService`: `canStart`, `canAct`, причины; только подсказки UI | `auth/AuthorizationService.java` | `AuthorizationServiceTest` (совпадает с движком) |

**Важно:** пароль не хранится и не логируется; `User.toString` не содержит хеш.

### 1.2. Управление объектами

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 1.2.1 | Управляемая мутация репозитория: `add/replace/remove`, snapshot `all()` | `type/ObjectRepository.java` | `ObjectRepositoryMutationTest` |
| 1.2.2 | `ObjectService.create/update/delete/duplicate`; нормализация значений, `default` vs `null`, запрет лишних ключей | `service/ObjectService.java`, `service/ObjectValidationException.java` | `ObjectServiceTest` |
| 1.2.3 | Запрет удаления объекта с запущенным процессом | `service/ObjectService.java` + `ProcessEngine.instanceOf` | `ObjectServiceRunningProcessTest` |
| 1.2.4 | Сохранение объектов в `objects.yaml` (атомарно, с проверкой загрузкой) | `service/ObjectPersistence.java`, `config/ConfigurationWriter.java` | `ObjectPersistenceTest` (`@TempDir`, round-trip) |
| 1.2.5 | События изменения объектов для UI (`ObjectStoreListener`) | `service/ObjectStore.java` | `ObjectStoreListenerTest` |

### 1.3. Предпросмотр действий и журнал для UI

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 1.3.1 | `ActionPreview`/`ActionAvailability`: роль, условие, неоднозначность, цель; без мутаций | `fsm/ActionPreview.java`, `fsm/ProcessEngine.java` | `ActionPreviewTest` |
| 1.3.2 | `ProcessEngine.previewActions(user, objectId)` на тех же кандидатах, что `act` | `fsm/ProcessEngine.java` | `ActionPreviewMatchesActTest` |
| 1.3.3 | `TeeAuditLog`: файл + память, ровно одна запись, потокобезопасность | `audit/TeeAuditLog.java`, `audit/MemoryLog.java` | `TeeAuditLogTest` |
| 1.3.4 | `AuditEntry` → view-model строки журнала (`AuditRow`) | `audit/AuditRow.java` | `AuditRowTest` |

**Гейт 1:** `mvn clean compile`; unit-тесты этапа зелёные; существующие тесты не изменены;
`ProcessEngine.act` не изменил порядок диагностики и семантику.

---

## 2. Этап 2 — основное Swing-приложение

### 2.1. Каркас и вход

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 2.1.1 | `Launcher`: загрузка конфигурации, Look & Feel, обработка ошибок, `AppContext` | `ui/Launcher.java`, `ui/AppContext.java` | `AppContextTest`, smoke `LauncherSmokeTest` |
| 2.1.2 | `LoginDialog` + `LoginPresenter` | `ui/login/*` | `LoginPresenterTest`, `LoginDialogSmokeTest` (при дисплее) |
| 2.1.3 | `MainFrame` + `MainPresenter`: меню, вкладки, статус, смена пользователя | `ui/main/*` | `MainPresenterTest` |
| 2.1.4 | Общие компоненты: `ErrorDialog`, `BusyOverlay`, `UiText`, `Formatters` | `ui/common/*` | `FormattersTest`, `UiTextTest` |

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
| 2.3.4 | `AuditTableModel` + фильтры | `ui/audit/AuditTableModel.java` | `AuditTableModelTest` |
| 2.3.5 | `StateGraphModel` (layout) + `StateGraphPanel` (Java2D) | `ui/graph/*` | `StateGraphModelTest`; smoke панели |
| 2.3.6 | Интеграционный сценарий UI через presenters | тест | `UiFlowTest` (login → объект → start → действия → журнал) |

**Гейт 2:** ручной smoke-сценарий §8; presenter-тесты и `UiFlowTest` зелёные; UI не вызывает
`ProcessEngine.start/act` напрямую; все Swing-мутации на EDT.

---

## 3. Этап 3 — редактор конфигурации

### 3.1. Черновик и YAML

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 3.1.1 | `ConfigurationDraft` и узлы (класс, параметр, объект, роль, пользователь, процесс, действие, предикат, состояние, переход) | `configeditor/draft/*` | `DraftModelTest` |
| 3.1.2 | `DraftYamlReader`: 4 файла → черновик, `extra` для неизвестных полей | `configeditor/yaml/DraftYamlReader.java` | `DraftYamlReaderTest` |
| 3.1.3 | `YamlScalars`: принудительное цитирование `yes/no/on/off`, чисел-строк, пустых строк | `configeditor/yaml/YamlScalars.java` | `YamlScalarsTest` |
| 3.1.4 | `DraftYamlWriter`: стабильный порядок, 4 файла, `null`, типы | `configeditor/yaml/DraftYamlWriter.java` | `DraftYamlWriterTest` |
| 3.1.5 | `DraftValidator`: структурные и семантические проверки | `configeditor/validate/DraftValidator.java` | `DraftValidatorTest` (по одному тесту на правило) |
| 3.1.6 | `ConfigurationDraftService`: load/save/validate/round-trip, атомарная замена, backup | `configeditor/ConfigurationDraftService.java` | `DraftRoundTripTest`, `AtomicSaveTest` |

### 3.2. UI редактора

| ID | Задача | Файлы (план) | Тесты |
|---|---|---|---|
| 3.2.1 | `ConfigEditorFrame` + `ConfigEditorController`: меню, вкладки, dirty, close | `configeditor/*` | `ConfigEditorControllerTest` |
| 3.2.2 | Вкладка «Классы и параметры»: дерево, формы, override | `configeditor/classes/*` | `ClassEditorPresenterTest` |
| 3.2.3 | Вкладка «Объекты»: таблица, редактор значений | `configeditor/objects/*` | `ObjectEditorPresenterTest` |
| 3.2.4 | Вкладка «Пользователи и роли»: роли, multi-select, пароль | `configeditor/users/*` | `UserEditorPresenterTest` |
| 3.2.5 | Вкладка «Процесс»: шаблон, действия, состояния, предикаты | `configeditor/process/*` | `ProcessEditorPresenterTest` |
| 3.2.6 | Редактор переходов и ДНФ: дизъюнкты, `not`, предпросмотр | `configeditor/process/TransitionEditor*` | `TransitionDnfEditorTest` |
| 3.2.7 | Панель проверки: ошибки/предупреждения, навигация к полю | `configeditor/validate/*` | `ValidationPanelTest` |

**Гейт 3:** сохранённая редактором конфигурация загружается `ConfigurationLoader` и проходит
`UiFlowTest`/CLI; round-trip не меняет семантику; ошибки не приводят к частичной записи.

---

## 4. Этап 4 — тестирование и покрытие (tester-qa)

| ID | Задача | Артефакт | Приёмка |
|---|---|---|---|
| 4.1 | Полная матрица «требование → класс → тест» | `docs/testing.md` | все строки заполнены, нет «—» без обоснования |
| 4.2 | Acceptance-тесты UI через presenters | `src/test/java/.../ui` | `mvn -Djava.awt.headless=true test` зелёный |
| 4.3 | Интеграция «редактор → основная программа» | `ConfigEditorToAppTest` | процесс проходит по созданной конфигурации |
| 4.4 | Security-тесты auth | `auth` | нет утечек, constant-time, блокировка без пароля |
| 4.5 | Регресс T1–T10 + CLI | `mvn test`, `mvn exec:java` | без изменений поведения |
| 4.6 | Отчёт покрытия | `target/site/jacoco` (если разрешён) или матрица | пороги §5.2 `AGENTS.md` |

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
| YAML round-trip меняет `"yes"`/`"no"` | высокая | `YamlScalars` + обязательный round-trip-тест |
| Расхождение предпросмотра и движка | средняя | один источник кандидатов/условий; `ActionPreviewMatchesActTest` |
| Пароли в журнале/логах | низкая | запрет полей, тест на отсутствие секретов |
| Долгая валидация блокирует EDT | средняя | `SwingWorker`, busy-state, отмена |
| Частичная запись конфигурации | средняя | temp dir + `ATOMIC_MOVE`, backup |
| Новые зависимости в `pom.xml` | низкая | запрет без согласования; JaCoCo — отдельная заявка |
| Потеря неизвестных YAML-полей | средняя | `extra` или явная ошибка; тест |

---

## 8. Демонстрационный сценарий (ручной, после этапа 3)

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
| R4 тесты | 1.x/2.x/3.x тесты, 4.1–4.6 |
| Базовая часть 3-1-1 | 0.1, 4.5, 6.1 |
