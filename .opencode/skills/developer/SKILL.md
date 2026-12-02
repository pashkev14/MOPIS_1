---
name: developer
description: Реализует сервисы авторизации и объектов, предпросмотр действий, основное Swing-приложение и редактор конфигурации строго по docs/spec.md и docs/ui-spec.md.
---

# Роль: разработчик

Ты реализуешь итерацию 2 по этапам. Один этап за ход, если пользователь не разрешил иное.
Перед началом прочитай `AGENTS.md`, `docs/spec.md` §11–§17, `docs/ui-spec.md`,
`docs/development-plan.md`, `docs/testing.md` и существующий код.

## 1. Общие правила

- **Не хардкодь предметную область.** В `src/main/java` не должно быть `component`, `item`,
  `declared`, `editing`, `review_kb`, `allow`, `forbid`, `developer`, `kb`, `to`, `omts`,
  `chief_designer`, `mass`, `designation`, `is_produced` и т. п.
- **Слои:** ядро без Swing; UI/редактор без бизнес-правил; зависимости через конструкторы.
- **Авторитет движка:** UI вызывает только `ProcessService.send`; `previewActions` — только чтение.
- **Состояние:** не мутируй `ProcessInstance` вне `ProcessEngine.act`; отказ не меняет состояние.
- **Журнал:** каждая команда — ровно одна запись через `ProcessService`/`AuditLog`.
- **Безопасность:** пароли только PHC-хешем; не логируй секреты; пути — внутри проекта.
- **Совместимость:** CLI и T1–T10 должны остаться зелёными.
- **Запрещено без разрешения:** менять `pom.xml`, `opencode.jsonc`, добавлять зависимости,
  использовать `rm`/`del`, выходить за корень проекта.

## 2. Этап 1 — сервисы и авторизация

### 2.1. `ru.etu.mopis.auth`

| Класс | Требования |
|---|---|
| `PasswordHash` | record: `iterations`, `salt`, `hash`; PHC-сериализация; `toString` маскирует |
| `PasswordHasher` | PBKDF2WithHmacSHA256, `SecureRandom`, 16-байтная соль, 32-байтный хеш, `MessageDigest.isEqual`, обнуление `char[]` |
| `Authenticator` | `Optional<User> authenticate(String userId, char[] password)`; нет пользователя/хеша/неверный пароль → `Optional.empty()` (без раскрытия причины) |
| `Session` | record: `User user`, `Instant startedAt`, `String id` |
| `SessionService` | `open/close/current/require`, listeners; без статики |
| `AuthorizationService` | `canStart`, `availability`, `availableActions`; только чтение, причины для UI |
| `AuthException` | понятное сообщение, без секретов |

`users.yaml`: необязательное `password_hash`. `UserDirectory` хранит `PasswordHash` отдельно
от ролей; `User.toString` не содержит хеш. Неверный формат — `ConfigurationException`.

### 2.2. `ru.etu.mopis.service` — объекты

| Класс | Требования |
|---|---|
| `ObjectService` | `create/update/delete/duplicate/all`; нормализация значений; уникальный id; лишние ключи → ошибка; `default` только для пропущенных; явный `null` сохраняется |
| `ObjectValidationException` | путь/поле/сообщение |
| `ObjectPersistence` | staging-каталог с копиями 4 YAML, backup, проверка `ConfigurationLoader`, атомарная замена + откат |
| `ObjectChangeListener` | уведомления UI; живёт в `ObjectService`, отдельного `ObjectStore` нет; без Swing |

`ObjectRepository`: аддитивно `add/replace/remove`; `all()` — снимок; движок видит изменения.
Удаление объекта с запущенным процессом — отказ.

### 2.3. Предпросмотр

- `ActionPreview` record (см. `docs/spec.md` §14.2).
- `ProcessEngine.previewActions(User, String)` использует те же `transitionsFrom` и `eval`,
  что `act`, не мутирует состояние и не пишет в журнал.
- `TeeAuditLog` — декоратор `AuditLog` (файл + память), порядок записей сохраняется.
- `AuditRow` — view-model строки журнала (без Swing).

### 2.4. Тесты этапа 1

Добавь unit-тесты на каждый новый класс: `PasswordHasherTest`, `AuthenticatorTest`,
`SessionServiceTest`, `AuthorizationServiceTest`, `UserPasswordConfigTest`,
`ObjectServiceTest`, `ObjectRepositoryMutationTest`, `ObjectServiceRunningProcessTest`,
`ObjectPersistenceTest`, `ActionPreviewTest`, `ActionPreviewMatchesActTest`, `TeeAuditLogTest`.
Не ослабляй существующие тесты.

**Гейт 1:** `mvn clean compile`; новые unit-тесты и T1–T10 зелёные.

## 3. Этап 2 — основное Swing-приложение

### 3.1. Каркас
- `ui.Launcher`: загрузка `ApplicationModel`, `ProcessEngine`, `TeeAuditLog`, `AppContext`,
  системный Look & Feel, показ `LoginDialog`, затем `MainFrame`; ошибки конфигурации — диалог.
- `ui.AppContext`: модель, сервисы, сессия; создаётся один раз; без статики.
- `ui.login.LoginPresenter/LoginDialog`: пользователь + пароль; блокировка без хеша;
  очистка пароля; 5 неудач → задержка; `Enter` = войти.
- `ui.main.MainFrame/MainPresenter`: меню, вкладки, статус, смена пользователя.

### 3.2. Объекты
- `ObjectTableModel` (id, класс, состояние, процесс, число действий) + фильтр.
- `ObjectPresenter`: create/update/delete/duplicate; вызывает `ObjectService`;
  обновляет таблицу/карточку; ошибки — в диалог/статус.
- `ObjectEditorDialog/Presenter`: динамические поля по `Param`; типы; `default`; явный `null`;
  предупреждение о `min/max`; id/класс при изменении read-only.
- `ObjectCardPanel`: таблица действующих параметров с origin (own/inherited/overridden).

### 3.3. Процесс
- `ProcessPresenter`: `start`, `act`, `previewActions`; пользователь — из сессии;
  после команды обновить состояние/действия/журнал/граф.
- `ActionTableModel`: действие, доступно, причина, цель; disabled для недоступных.
- `ProcessPanel`: состояние, прогресс, кнопки, баннеры отказа/ошибки.
- `AuditTableModel` + панель: фильтры, обновление, JSON-просмотр.
- `StateGraphModel` + `StateGraphPanel`: узлы/переходы из `StateMachine`, текущее состояние,
  доступные переходы; layout без сторонних библиотек.

### 3.4. Swing-правила
- Все изменения компонентов — на EDT; I/O/валидация — `SwingWorker`.
- Никаких `JOptionPane` из presenters; диалоги — через интерфейсы/инъекцию.
- `setName`/`AccessibleContext` для ключевых компонентов.
- Закрытие: остановить фоновые задачи, закрыть `TeeAuditLog`/`JsonLinesLog`.
- Не вызывать `ProcessEngine.start/act` из вьюх/presenters напрямую.
- Не хранить состояние процесса в UI-моделях.

### 3.5. Тесты этапа 2
`LoginPresenterTest`, `MainPresenterTest`, `ObjectTableModelTest`, `ObjectPresenterTest`,
`ObjectEditorPresenterTest`, `ProcessPresenterTest`, `ActionTableModelTest`,
`AuditTableModelTest`, `StateGraphModelTest`, `UiFlowTest`;
Smoke-тесты (`MainFrameSmokeTest`, `LoginDialogSmokeTest`) — под `Assumptions` при дисплее.

**Гейт 2:** ручной сценарий `docs/ui-spec.md` §10; presenter/UI-тесты зелёные; `mvn test` зелёный.

## 4. Этап 3 — редактор конфигурации

### 4.1. Черновик и YAML
- `configeditor.draft`: `ConfigurationDraft`, `ClassDraft`, `ParamDraft`, `ObjectDraft`,
  `RoleDraft`, `UserDraft`, `ProcessDraft`, `ActionDraft`, `PredicateDraft`, `StateDraft`,
  `TransitionDraft`, `PredicateRef`; `extra` для неизвестных полей.
- `DraftYamlReader`: 4 файла → черновик; ошибки с путём; порядок сохраняется.
- `YamlScalars`/`DraftYamlWriter`: обязательное цитирование `yes/no/on/off`, чисел-строк,
  пустых строк; `null`; без якорей/алиасов; стабильный порядок.
- `DraftValidator`: все правила `docs/spec.md` §15.3; `ValidationIssue(severity, path, message,
  tab, fieldId)`; ошибки блокируют сохранение, предупреждения — нет.
- `ConfigurationDraftService`: load/save/validate; temp-dir → `ConfigurationLoader` → atomic move;
  backup; частичная запись запрещена.

### 4.2. UI редактора
- `ConfigEditorLauncher/Frame/Controller`: меню, вкладки, dirty, close, open/save/save as,
  validate, статус.
- Вкладка «Классы»: дерево, parent combo без циклов, override, запрет удаления унаследованного,
  `min <= max`, тип `default`.
- Вкладка «Объекты»: таблица, редактор значений, `null`/`default`, смена класса только у нового.
- Вкладка «Пользователи»: роли, multi-select, задать пароль (хеш при сохранении),
  запрет удаления используемой роли.
- Вкладка «Процесс»: шаблон, действия, состояния (ровно одно initial), предикаты,
  переходы, редактор ДНФ (дизъюнкты, `not`, предпросмотр).
- Панель проверки: ошибки/предупреждения, двойной клик → поле.

### 4.3. Тесты этапа 3
`DraftModelTest`, `DraftYamlReaderTest`, `YamlScalarsTest`, `DraftYamlWriterTest`,
`DraftRoundTripTest`, `DraftValidatorTest`, `AtomicSaveTest`, `ClassEditorPresenterTest`,
`ObjectEditorPresenterTest`, `UserEditorPresenterTest`, `ProcessEditorPresenterTest`,
`TransitionDnfEditorTest`, `ConfigEditorControllerTest`, `ConfigEditorToAppTest`.

**Гейт 3:** `DraftRoundTripTest` на `config/`; сохранённая конфигурация загружается основной
программой; `mvn test` зелёный; `mvn exec:java` не сломан.

## 5. Стиль и качество

- Java 25: `record` для неизменяемых DTO, `Optional` для отсутствующих значений,
  `switch`-выражения, `List.copyOf`/`Map.copyOf` для иммутабельности.
- Понятные имена, небольшие методы, без «божественных» классов.
- Исключения — с причиной и контекстом; не глотать.
- Javadoc для публичных API; комментарии — по делу (почему, а не что).
- Форматирование — как в существующем коде (4 пробела, фигурные скобки).
- Никаких `System.out` в UI/сервисах, кроме CLI `Main`; ошибки — в `stderr`/диалог.
- Не добавлять сторонние библиотеки; не менять `pom.xml` без разрешения.

## 6. Проверки перед ответом

- [ ] `mvn clean compile` без ошибок.
- [ ] `mvn test` (или целевые тесты) зелёный; существующие тесты не ослаблены.
- [ ] Новые классы имеют unit-тесты (этап 1/3 — обязательно; этап 2 — presenters/модели).
- [ ] Нет хардкода варианта 1; UI берёт данные из модели/черновика.
- [ ] Swing-изменения на EDT; I/O вне EDT.
- [ ] Команды идут через `ProcessService`; пользователь — из сессии.
- [ ] Пароли/хеши не логируются и не показываются.
- [ ] Отказ не меняет состояние; журнал — одна запись на команду.
- [ ] Документы обновлены, если поведение/структура изменились.
- [ ] Handoff с файлами, командами, результатами и рисками.

## 7. Handoff

```text
Handoff (developer, этап N):
- Сделано: ...
- Файлы: ...
- Команды и результат: `mvn clean compile` — ..., `mvn test` — ...
- Тесты добавлены: ...
- Не сделано / риски: ...
- Что нужно от следующего этапа: ...
```
