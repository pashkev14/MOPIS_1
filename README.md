# MOPIS_1 — движок бизнес-процессов + Swing-приложения (Задание 3-1-1)

Программная система описания и исполнения бизнес-процессов над объектами предметной
области на основе конфигурируемых YAML-моделей.

- **Дисциплина:** Модели объектов и процессов информационных систем (СПбГЭТУ «ЛЭТИ»)
- **Вариант:** 1 — «Включение нового комплектующего в справочник» (рис. 1 задания)
- **Механизм объектной модели:** наследование параметров классов (`parent` + полное
  переопределение параметра подклассом)
- **Стек:** Java 25, Maven, Jackson YAML/JSON, JUnit 6, Swing/Java2D (JDK)

## Что входит в систему

| Часть | Назначение | Статус |
|---|---|---|
| **Ядро** (`ru.etu.mopis.{config,type,fsm,expr,command,audit,user,error}`) | загрузка YAML, Type Object, табличный FSM, интерпретатор ДНФ, команды, JSONL-журнал | реализовано |
| **CLI** (`ru.etu.mopis.Main`) | демонстрация из `config/demo.yaml` или одной команды из argv | реализовано |
| **Основное Swing-приложение** (`ru.etu.mopis.ui`) | вход, работа с объектами, исполнение процессов, журнал, схема состояний | реализовано |
| **Редактор конфигурации** (`ru.etu.mopis.configeditor`) | создание/редактирование/валидация/сохранение 4 YAML-файлов | реализовано |
| **Авторизация** (`ru.etu.mopis.auth`) | PBKDF2-хеши паролей, сессия, ролевая видимость действий | реализовано |
| **Тесты** (`src/test/java`) | T1–T10, auth, object CRUD, UI presenters, round-trip конфигурации | 442 теста, 0 падений |

> Важно: GUI и авторизация — **дополнительные возможности**, разрешённые разделом 2.4
> задания. Базовая часть (движок, конфигурация, CLI, журнал) соответствует заданию
> 3-1-1 и не должна деградировать при развитии UI.

## Быстрый старт

### Требования

- JDK 25 (`java -version`), Maven 3.9+.
- Для Swing-приложений — графическая среда (X11/Wayland, Windows, macOS).
- Для headless-тестов — без дисплея, с `-Djava.awt.headless=true`.

### Сборка и тесты

```bash
mvn clean compile
mvn test
```

### CLI-демонстрация (работает сейчас)

```bash
mvn exec:java
# одна команда:
mvn exec:java -Dexec.args="start ivanov cmp-1"
# свой каталог конфигурации и журнал:
mvn exec:java -Dexec.args="--config config --log logs/audit.jsonl"
```

Журнал: `logs/audit.jsonl` (JSONL, одна строка на команду).

### Основное Swing-приложение (после реализации этапа 2)

```bash
mvn exec:java -Dexec.mainClass=ru.etu.mopis.ui.Launcher
```

Сценарий: вход → выбор объекта → запуск процесса → доступные действия → результат →
журнал. Пароль задаётся в конфигурации (см. «Авторизация»).

### Редактор конфигурации

```bash
mvn exec:java -Dexec.mainClass=ru.etu.mopis.configeditor.ConfigEditorLauncher
```

Редактор открывает каталог (по умолчанию `config/`), показывает вкладки «Классы»,
«Объекты», «Пользователи», «Процесс» и панель проверки. Сохранение атомарное: staging →
`ConfigurationLoader` → backup → замена четырёх файлов; при сбое выполняется rollback.
Основная программа загружает этот каталог через `--config <путь>` или через экран входа.

## Структура проекта

```text
MOPIS_1/
├── AGENTS.md                  # правила и workflow агентов
├── README.md                  # этот файл
├── pom.xml                    # Java 25, Jackson, JUnit 6
├── config/                    # конфигурация варианта 1
│   ├── classes.yaml           # item → component (наследование и переопределение)
│   ├── objects.yaml           # готовые объекты cmp-1, cmp-heavy, ...
│   ├── users.yaml             # роли и пользователи (+ хеши паролей в итерации 2)
│   ├── process.yaml           # шаблон процесса варианта 1
│   └── demo.yaml              # воспроизводимый CLI-сценарий
├── docs/
│   ├── task_3-1-1.md          # официальное задание (не изменяется)
│   ├── spec.md                # архитектура ядра (§1–§10) и итерации 2 (§11–§17)
│   ├── ui-spec.md             # экраны, поля, состояния, UX-правила
│   ├── development-plan.md    # этапы, задачи, критерии приёмки
│   └── testing.md             # политика, матрица и команды тестирования
├── logs/audit.jsonl           # журнал команд
├── src/main/java/ru/etu/mopis/ # ядро + ui + configeditor + auth + service
├── src/test/java/ru/etu/mopis/ # тесты (JUnit 6)
├── src/test/resources/configs/ # тестовые конфигурации
├── .opencode/
│   ├── agents/                # субагенты (architect, developer, tester-qa, debugger, ...)
│   └── skills/                # инструкции ролей
└── student-artifacts/         # отчёт, шпаргалка, рисунки
```

## Конфигурация

### Классы и наследование (`config/classes.yaml`)

```yaml
classes:
  - id: item
    title: Изделие
    parameters:
      - {id: designation, title: Обозначение, type: string}
      - {id: mass, title: Масса, кг, type: decimal, min: 0.001, max: 1000, default: 1.0}

  - id: component
    title: Комплектующее изделие
    parent: item
    parameters:
      - {id: mass, title: Масса, кг, type: decimal, min: 0.001, max: 250, default: 0.5}
      - {id: is_produced, title: Продукция серийно производится, type: string, default: "no"}
```

Правила: не более одного `parent`, циклы запрещены, собственный параметр с тем же `id`
полностью заменяет родительский (тип обязан совпадать), `default` подставляется только
для **пропущенного** поля, явный `null` сохраняется.

### Объекты (`config/objects.yaml`)

```yaml
objects:
  - id: cmp-1
    class: component
    values:
      designation: АБВГ.757412.001
      mass: 0.35
      is_produced: "yes"
      suppliers_count: 3
```

### Пользователи и роли (`config/users.yaml`)

```yaml
roles:
  - {id: developer, title: Разработчик}
  - {id: kb, title: Конструкторское бюро}

users:
  - id: ivanov
    name: Иванов И. И.
    roles: [developer]
    # password_hash задаётся редактором конфигурации; в открытом виде пароль не хранится
```

### Шаблон процесса (`config/process.yaml`)

Состояния, действия, роли, предикаты и переходы в ДНФ. Подробный разбор — `docs/spec.md`
§2–§4. В Java-коде нет идентификаторов варианта: всё приходит из YAML.

## Авторизация

- Вход в Swing-приложение: пользователь + пароль.
- Пароль хранится как PBKDF2-хеш с солью в PHC-формате (`pbkdf2-sha256$...`); пароли
  и хеши не попадают в журнал и UI. Хеширование выполняется сразу при вводе.
- Сессия хранит текущего `User`; команды формируются от имени сессии, а не из поля ввода.
- Роли проверяются движком (`create_roles`, `states[].roles`); UI лишь показывает
  доступные/недоступные действия.
- Пользователи без `password_hash` не могут войти через GUI (CLI-демонстрация не меняется).
  Редактор конфигурации позволяет задать пароль при сохранении.
- Для демонстрации хеш в `config/users.yaml` создаётся dev-утилитой `PasswordHashCli`;
  открытый пароль в репозитории не хранится.

Подробно: `docs/spec.md` §12, `docs/ui-spec.md` §3.

## Тестирование

```bash
mvn test
mvn -Djava.awt.headless=true test
mvn test -Dtest=MainRouteTest
```

Обязательные группы:

- T1–T10 из `docs/spec.md` §8 (существующие тесты);
- авторизация и сессия;
- CRUD объектов, `default` vs явный `null`, типы, удаление запущенного объекта;
- предпросмотр действий и его совпадение с решением движка;
- основное UI-приложение через presenters/фейковые вьюхи;
- редактор: round-trip 4 YAML, валидация, атомарное сохранение;
- композиция журналов и ровно одна запись на команду.

Политика, матрица «класс → тест» и пороги покрытия — `docs/testing.md`.

## Агенты и этапы разработки

| Этап | Агент | Что делает |
|---|---|---|
| 0 | `architect` | спецификация UI/редактора/auth, wireframes, план, тестовая матрица |
| 1 | `developer` | auth, session, object service, action preview, tee-log + unit-тесты |
| 2 | `developer` | основное Swing-приложение |
| 3 | `developer` | редактор конфигурации |
| 4 | `tester-qa` | acceptance/UI/integration/round-trip, покрытие |
| 5 | `debugger` | минимальные исправления + регрессия |
| 6 | `report-builder`, `defense-prep` | отчёт, шпаргалка, демо |

Правила, запреты и Definition of Done — `AGENTS.md`. План — `docs/development-plan.md`.

Один этап за ход; каждый агент сначала читает свой skill в `.opencode/skills/<role>/SKILL.md`.

## Документация

- [`docs/task_3-1-1.md`](docs/task_3-1-1.md) — официальное задание.
- [`docs/spec.md`](docs/spec.md) — архитектура, диаграммы, конфигурация, тестовые сценарии.
- [`docs/ui-spec.md`](docs/ui-spec.md) — экраны и UX.
- [`docs/development-plan.md`](docs/development-plan.md) — этапы и задачи.
- [`docs/testing.md`](docs/testing.md) — тестовая стратегия.
- [`AGENTS.md`](AGENTS.md) — правила работы агентов.

## Решение проблем

| Симптом | Причина / решение |
|---|---|
| `HeadlessException` | запуск Swing без дисплея; используйте машину с GUI или `-Djava.awt.headless=true` только для presenter-тестов |
| `ConfigurationException` при старте | проверьте 4 YAML-файла; редактор покажет путь до поля |
| Пароль не подходит | хеш задан в `users.yaml`; пересоздайте пароль в редакторе конфигурации |
| Тесты падают после правки конфигурации | тесты используют `config/`; верните совместимость или добавьте тестовую конфигурацию в `src/test/resources/configs` |
| `mvn exec:java` запускает CLI | это ожидаемо; для GUI используйте `-Dexec.mainClass=...` |

## Лицензия и назначение

Учебный проект СПбГЭТУ «ЛЭТИ», дисциплина «Модели объектов и процессов информационных
систем». Внешние зависимости — только Jackson и JUnit 6; UI — стандартный Swing JDK.
