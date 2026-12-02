# Стратегия и матрица тестирования (итерация 2)

Документ обязателен для `developer`, `tester-qa` и `debugger`. Он определяет, что значит
«код покрыт тестами», как проверяются UI и редактор, и какие команды считаются приёмочными.

---

## 1. Политика

1. **Каждый новый класс с логикой имеет прямой тест.** Публичный класс без теста — дефект
   этапа, кроме чисто декларативных DTO, для которых есть тест сериализации/равенства.
2. **Тест проверяет поведение, а не реализацию.** Падение теста при удалении ветки/правила —
   признак покрытия; простой вызов конструктора покрытием не считается.
3. **Существующие тесты T1–T10 не ослабляются.** Изменение ожиданий допустимо только при
   изменении требований, зафиксированном в `docs/spec.md`.
4. **Тесты детерминированы.** `@TempDir`, фиксированные соль/итерации/часы, никаких
   `Thread.sleep`, сети и реального пользовательского окружения.
5. **Тесты не меняют production-код и `config/`.** Временные конфигурации — `@TempDir` или
   `src/test/resources/configs/<case>/`.
6. **UI-логика тестируется без дисплея.** Swing-компоненты — только smoke, и только при
   наличии дисплея; всё остальное — presenters/view-models.

---

## 2. Уровни тестирования

| Уровень | Что проверяет | Где | Запуск |
|---|---|---|---|
| **Unit** | формулы, парсеры, валидаторы, хеши, сервисы, presenters | `src/test/java/.../{auth,service,configeditor,ui}` | всегда, headless |
| **Component** | табличные модели, форматтеры, layout-модели | `ui/**/*ModelTest`, `configeditor/**/*ModelTest` | всегда |
| **Integration** | цепочка «конфигурация → движок → команда → журнал» | `src/test/java/.../integration` | всегда |
| **UI acceptance** | сценарий через presenters и фейковые вьюхи | `ui/UiFlowTest` | всегда, headless |
| **Smoke (Swing)** | создание диалогов/панелей, привязка действий | `*SmokeTest` | при дисплее (`Assumptions`) |
| **Manual** | внешний вид, удобство, скриншоты | чек-лист §10 | вручную |

---

## 3. Обязательные группы тестов

### 3.1. Базовая часть (сохранить)

| ID | Сценарий | Класс (существует) |
|---|---|---|
| T1 | основной маршрут до `allowed` | `MainRouteTest` |
| T2 | возврат на предыдущий этап | `MainRouteTest` |
| T3 | отказ по роли | `RoleRejectionTest` |
| T4 | отказ по условию | `DnfConditionTest` |
| T5 | наследование и переопределение | `InheritanceAndValuesTest` |
| T6 | `default` и явный `null` | `InheritanceAndValuesTest` |
| T7 | предикат класса | `InheritanceAndValuesTest`, `DnfConditionTest` |
| T8 | повторный запуск | `MainRouteTest` |
| T9 | неоднозначный переход | `AmbiguousTransitionTest` |
| T10 | журнал | `AuditLogTest` |

### 3.2. Авторизация (новое)

| ID | Проверка | Тест (план) |
|---|---|---|
| A1 | PBKDF2-хеш: формат, соль, итерации, verify | `PasswordHasherTest` |
| A2 | неверный пароль / неизвестный пользователь / нет хеша | `AuthenticatorTest` |
| A3 | сессия: вход, выход, слушатели, отсутствие сессии | `SessionServiceTest` |
| A4 | роли: `canStart`, `canAct`, причина | `AuthorizationServiceTest` |
| A5 | пароль/хеш не попадают в `toString`, журнал, UI-модель | `SecretLeakTest` |
| A6 | constant-time сравнение (поведенческий тест на одинаковый результат) | `PasswordHasherTest` |

### 3.3. Объекты (новое)

| ID | Проверка | Тест (план) |
|---|---|---|
| O1 | create: типы, `default`, явный `null`, лишние ключи | `ObjectServiceTest` |
| O2 | update: полная замена значений, влияние на предикаты | `ObjectServiceTest`, `ObjectServiceProcessTest` |
| O3 | delete: успех; запрет при запущенном процессе | `ObjectServiceRunningProcessTest` |
| O4 | duplicate: новый id, копия значений | `ObjectServiceTest` |
| O5 | сохранение `objects.yaml`: round-trip, атомарность | `ObjectPersistenceTest` |
| O6 | уведомления слушателей | `ObjectStoreListenerTest` |

### 3.4. Предпросмотр и журнал (новое)

| ID | Проверка | Тест (план) |
|---|---|---|
| P1 | preview не мутирует состояние | `ActionPreviewTest` |
| P2 | preview совпадает с `act` по роли/условию/неоднозначности | `ActionPreviewMatchesActTest` |
| P3 | `TeeAuditLog`: обе записи, порядок, исключения делегатов | `TeeAuditLogTest` |
| P4 | ровно одна запись на команду через tee | `TeeAuditLogTest` |
| P5 | `AuditRow` форматирует `null`, reason, state | `AuditRowTest` |

### 3.5. Основное UI (новое)

| ID | Проверка | Тест (план) |
|---|---|---|
| U1 | login presenter: успех/ошибка/busy | `LoginPresenterTest` |
| U2 | главный presenter: смена пользователя, выбор объекта | `MainPresenterTest` |
| U3 | таблица объектов: фильтр, состояние, сортировка | `ObjectTableModelTest` |
| U4 | CRUD через presenter + фейковая вьюха | `ObjectPresenterTest` |
| U5 | редактор объекта: типы, `default`, `null`, ошибки | `ObjectEditorPresenterTest` |
| U6 | процесс: start/act/preview, обновление | `ProcessPresenterTest` |
| U7 | таблица действий: disabled + причина | `ActionTableModelTest` |
| U8 | журнал: фильтры, обновление | `AuditTableModelTest` |
| U9 | граф: узлы/рёбра/текущее состояние | `StateGraphModelTest` |
| U10 | сквозной сценарий через presenters | `UiFlowTest` |
| U11 | Swing smoke (при дисплее) | `MainFrameSmokeTest`, `LoginDialogSmokeTest` |

### 3.6. Редактор конфигурации (новое)

| ID | Проверка | Тест (план) |
|---|---|---|
| E1 | черновик: добавление/удаление/изменение | `DraftModelTest` |
| E2 | reader: 4 файла, `extra`, ошибки | `DraftYamlReaderTest` |
| E3 | writer: кавычки `yes/no/on/off`, числа-строки, `null` | `YamlScalarsTest`, `DraftYamlWriterTest` |
| E4 | round-trip: черновик → YAML → loader → runtime | `DraftRoundTripTest` |
| E5 | валидатор: по тесту на каждое правило | `DraftValidatorTest` |
| E6 | сохранение: атомарность, backup, ошибка не портит файлы | `AtomicSaveTest` |
| E7 | классы: override, запрет удаления унаследованного, цикл | `ClassEditorPresenterTest` |
| E8 | объекты: значения, `null`, смена класса | `ObjectEditorPresenterTest` |
| E9 | пользователи: роли, пароль, удаление используемой роли | `UserEditorPresenterTest` |
| E10 | процесс: действия/состояния/предикаты | `ProcessEditorPresenterTest` |
| E11 | ДНФ: дизъюнкты, `not`, ссылки | `TransitionDnfEditorTest` |
| E12 | controller: dirty, open/save/close, ошибки | `ConfigEditorControllerTest` |
| E13 | интеграция «редактор → основная программа» | `ConfigEditorToAppTest` |

---

## 4. Тестовые данные и фикстуры

- `TestHarness` — существующая обвязка для ядра (загрузка `config/`, `MemoryLog`).
- `UiTestHarness` (план) — собирает `AppContext` с `MemoryLog`, фейковыми вьюхами и
  предсказуемой сессией; не создаёт `JFrame`.
- `DraftFixtures` (план) — минимальный валидный черновик и варианты с ошибками:
  цикл `parent`, несовпадение типа, два начальных состояния, неизвестная роль,
  `aggregate`, путь с точкой, `min > max`, неверный `default`.
- Конфигурации в `src/test/resources/configs/`:
  - `minimal/` — один класс, один объект, одна роль, один шаблон;
  - `inheritance/` — базовый + подкласс с override;
  - `ambiguous/` — два перехода с истинными условиями;
  - `invalid-*/` — по одному нарушению на каталог.
- Пароли в тестах: фиксированная соль и малые итерации (например, 1000), чтобы тесты были быстрыми.

---

## 5. Headless и Swing

```bash
# все тесты (на машине с дисплеем)
mvn test

# presenter/model/unit без дисплея
mvn -Djava.awt.headless=true test

# только UI-логика
mvn -Djava.awt.headless=true test -Dtest='*PresenterTest,*TableModelTest,*ModelTest'
```

Правила:

- `GraphicsEnvironment.isHeadless()` → `Assumptions.assumeFalse(...)` в smoke-тестах.
- Создание/изменение компонентов — в `SwingUtilities.invokeAndWait`.
- Не использовать `Robot`, реальные файловые диалоги и `JOptionPane` в автоматических тестах;
  диалоги заменяются интерфейсами (`ConfirmDialog`, `FileChooser`).
- Таймеры — с фиксированным/инъецируемым `Clock`, без ожидания реального времени.

---

## 6. Покрытие

| Пакет | Строки | Ветви | Примечание |
|---|---:|---:|---|
| `auth` | ≥ 85 % | ≥ 75 % | критично для безопасности |
| `service` | ≥ 85 % | ≥ 75 % | CRUD, preview, persistence |
| `config` (новые writer/validator) | ≥ 85 % | ≥ 75 % | round-trip |
| `ui.*Presenter` / `*Model` | ≥ 85 % | ≥ 75 % | без Swing-вьюх |
| `configeditor.*Presenter` / `yaml` / `validate` | ≥ 85 % | ≥ 75 % | ядро редактора |
| `ui` (вьюхи) | smoke | — | layout без логики |
| `Launcher` | smoke | — | точка входа |

- Порог проверяется `tester-qa`; при отсутствии JaCoCo — по матрице §3 и ревью.
- Исключения фиксируются таблицей «класс → причина исключения» в этом файле.
- Не повышайте покрытие тестами без утверждений (assert) — это запрещено.

### Заявка на JaCoCo (требует разрешения пользователя)

Добавить в `pom.xml` плагин `org.jacoco:jacoco-maven-plugin` с `prepare-agent`, `report`,
`check` (пороги §6). До разрешения — не менять `pom.xml`.

---

## 7. Что проверять в журнале

Для каждой команды:

- ровно одна запись;
- поля `command`, `user`, `object`, `state_before`, `state_after`, `result`, `reason`;
- `accepted`: `reason = null`, состояние изменилось (кроме подтверждений/циклов);
- `rejected`/`error`: `state_before == state_after`, `reason` непустой;
- `start`: `state_before = null`, `state_after = начальное`;
- повторный `start`: оба поля — текущее состояние;
- JSON парсится Jackson; строки не содержат паролей/хешей.

`TeeAuditLog` дополнительно: `MemoryLog.entries().size()` равно числу команд, порядок совпадает
с файлом.

---

## 8. Security-тесты

- Пароль не хранится в открытом виде: в `users.yaml` только `password_hash`;
- `User.toString`, `Session.toString`, `AuditEntry` не содержат хеш/пароль;
- неверный пароль не раскрывает, существует ли пользователь;
- без `password_hash` GUI-вход запрещён;
- команда без сессии отклоняется на уровне UI-сервиса (не доходит до движка);
- path traversal: сохранение конфигурации вне выбранного каталога отклоняется;
- YAML не десериализует произвольные классы (только tree/DTO);
- журнал экранирует спецсимволы (JSON-инъекция).

---

## 9. Матрица «требование → тест»

| Требование | Тесты |
|---|---|
| R1 Swing UI | U1–U11 |
| R2 объекты | O1–O6, U3–U5 |
| R2 процессы | P1–P2, U6–U9, T1–T10 |
| R2 авторизация | A1–A6, U1 |
| R3 редактор | E1–E13 |
| R4 покрытие | все группы + отчёт §6 |
| Базовая часть | T1–T10, CLI smoke |
| Журнал/неизменность | T10, P3–P5, §7 |

---

## 10. Ручной приёмочный чек-лист

- [ ] Вход верным/неверным паролем; пользователь без пароля; выход.
- [ ] Создание/изменение/удаление объекта; `default` и явный `null`; ошибки ввода.
- [ ] Запуск процесса; успешные действия; отказ по роли; отказ по условию.
- [ ] Отказ не меняет состояние; журнал обновляется.
- [ ] Смена пользователя; ролевая видимость действий.
- [ ] Схема состояний соответствует конфигурации.
- [ ] Редактор: открыть `config/`, проверить, изменить, сохранить, открыть заново.
- [ ] Основная программа загружает сохранённую конфигурацию.
- [ ] `mvn clean compile`, `mvn test`, CLI-демонстрация.
- [ ] Скриншоты ключевых экранов и журнала для отчёта.

---

## 11. Команды приёмки

```bash
mvn clean compile
mvn test
mvn -Djava.awt.headless=true test
mvn exec:java                     # CLI не сломан
mvn test -Dtest='MainRouteTest,RoleRejectionTest,DnfConditionTest'
mvn test -Dtest='*PresenterTest,*ModelTest'
mvn test -Dtest='DraftRoundTripTest,DraftValidatorTest,AtomicSaveTest'
```

Отчёт о результате: сколько тестов, сколько упало, покрытие по пакетам, известные исключения,
ссылки на дефекты/задачи.
