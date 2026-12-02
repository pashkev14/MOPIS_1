# Спецификация системы — Задание 3-1-1, Вариант 1

**Дисциплина:** Модели объектов и процессов информационных систем (ЛЭТИ)
**Вариант:** 1 — «Включение нового комплектующего в справочник» (рис. 1 задания)
**Класс объектов:** `component` — «Комплектующее изделие»
**Механизм объектной модели:** **только наследование параметров** (`parent` + полное переопределение параметра). Составность, пути `состав.параметр` и агрегаторы в данной реализации **не используются** (см. §10).
**Стек:** Java 25, Maven, Jackson YAML/JSON, JUnit 6.

Документ является **исходным заданием для этапа разработки** (`developer`), тестирования (`tester-qa`) и основой раздела «Устройство системы» отчёта.

> **Ревизия 2 — Swing UI, авторизация, редактор конфигурации, полное тестовое покрытие.**
> Разделы §1–§10 описывают базовый движок и остаются в силе. Разделы §11–§17 добавляют
> два Swing-приложения (`ru.etu.mopis.ui`, `ru.etu.mopis.configeditor`), авторизацию,
> управление объектами, предпросмотр действий, запись конфигурации и стратегию тестирования.
> Детальные экраны — `docs/ui-spec.md`, этапы — `docs/development-plan.md`, тесты —
> `docs/testing.md`, обязательные правила — `AGENTS.md`. Официальное задание
> `docs/task_3-1-1.md` не изменяется.

---

## 1. Задание, вариант и реализуемые механизмы

Система описывает и исполняет процессы над объектами предметной области на основе **конфигурируемых моделей**:

| Требование задания (§2) | Как реализуется |
|---|---|
| Описание классов, параметров и готовых объектов в конфигурации | `config/classes.yaml`, `config/objects.yaml`, `config/users.yaml` |
| Шаблон процесса: состояния, действия, переходы, роли, ДНФ-условия | `config/process.yaml` |
| Экземпляр процесса по шаблону, привязанному к классу объекта | `ProcessEngine.start`, точное совпадение `class` шаблона и класса объекта |
| Исполнение с проверкой действия, роли и условия | `ProcessEngine.act`, табличный автомат + Интерпретатор |
| Механизм объектной модели: **наследование параметров** | `parent: item` у класса `component`, переопределение `mass` |
| Регистрация всех команд в JSONL-журнале | `ProcessService.send` → `AuditLog` (`JsonLinesLog`, `MemoryLog`) |
| Проверка работоспособности на примере | `config/demo.yaml`, §7, §8 |

Схема «Модели отделены от механизма исполнения» соблюдается буквально: **в Java-коде нет ни одного** идентификатора класса, состояния, действия, роли, параметра или предиката варианта 1. Всё перечисленное приходит из YAML.

### 1.1. Демонстрируемые механизмы наследования

1. **Базовый класс** `item` («Изделие») — общие параметры `designation`, `mass`.
2. **Подкласс** `component` («Комплектующее изделие», `parent: item`):
   * **наследует** параметр `designation` без изменений;
   * **полностью переопределяет** параметр `mass`: другой диапазон (`max: 250` вместо `1000`) и другое значение по умолчанию (`0.5` вместо `1.0`);
   * **добавляет** собственные параметры `is_produced`, `suppliers_count`, `supplier_approved`, `tech_process_approved`.
3. **Проверка наследования в работе**: объект `cmp-heavy` с `mass: 320` **допустим** для класса `item` (≤ 1000), но **недопустим** для `component` (≤ 250) — переход `submit` отклоняется предикатом `mass_in_range`, который берёт диапазон из **действующего** (после переопределения) описания параметра.
4. **Предикат класса** `is_item` (`class_id: item`) истинен для объекта класса `component`, поскольку `component` — подкласс `item`. Это единственное место, где наследование влияет на логику перехода.

> **Важно.** Шаблон процесса **не наследуется**: он привязан к точному классу `component`, поэтому объект `itm-1` класса `item` процесса не имеет, и команда `start` для него отклоняется.

---

## 2. Описание процесса варианта 1

### 2.1. Диаграмма состояний

```mermaid
stateDiagram-v2
    state "Объявление нового комплектующего (declared)" as declared
    state "Редактирование параметров (editing)" as editing
    state "Согласование в КБ (review_kb)" as review_kb
    state "Согласование в ТО (review_to)" as review_to
    state "Определение возможных поставщиков (suppliers)" as suppliers
    state "Выставление требований поставщику (requirements)" as requirements
    state "Разрешение на использование (permission)" as permission
    state "Запрещено использовать (forbidden)" as forbidden
    state "Разрешено использовать (allowed)" as allowed

    [*] --> declared
    declared --> editing : declare — завершено
    editing --> review_kb : submit — завершено
    review_kb --> editing : return_kb — замечания КБ
    review_kb --> review_to : approve_kb — согласовано в КБ
    review_to --> editing : return_to — замечания ТО
    review_to --> suppliers : approve_to — согласовано в ТО
    suppliers --> permission : find_suppliers — поставщики найдены
    suppliers --> requirements : no_production — продукция не производится
    requirements --> requirements : supplier_refused — отказ поставщика
    requirements --> permission : supplier_agreed — согласовано с поставщиком
    permission --> allowed : allow — разрешение на использование
    permission --> forbidden : forbid — запрет на использование
    allowed --> permission : confirm_allow — подтверждение разрешения
    forbidden --> permission : confirm_forbid — подтверждение запрещения
```

Диаграмма полностью повторяет рис. 1 задания. **Конечных состояний нет**: `allowed` и `forbidden` — «результатные» состояния, из которых доступно действие подтверждения, возвращающее в `permission` (как в исходной диаграмме). Это допустимо по §2.1 задания («конечных состояний может быть несколько или не быть»). Результат процесса — состояние `allowed` либо `forbidden`.

### 2.2. Состояния и роли

| Состояние | Название | Роли, выполняющие действия | Особенности |
|---|---|---|---|
| `declared` | Объявление нового комплектующего | `developer` | **начальное**, ровно одно |
| `editing` | Редактирование параметров | `developer` | сюда возвращают `return_kb`, `return_to` |
| `review_kb` | Согласование в КБ | `kb` | |
| `review_to` | Согласование в ТО | `to` | |
| `suppliers` | Определение возможных поставщиков | `omts` | |
| `requirements` | Выставление требований поставщику | `omts` | есть переход в себя |
| `permission` | Разрешение на использование | `chief_designer` | |
| `forbidden` | Запрещено использовать | `chief_designer` | результат, не конечное |
| `allowed` | Разрешено использовать | `chief_designer` | результат, не конечное |

`create_roles: [developer]` — процесс над объектом может запустить только пользователь с ролью `developer`.

### 2.3. Действия

| Действие | Название | Переходы |
|---|---|---|
| `declare` | Завершить объявление | `declared → editing` |
| `submit` | Завершить редактирование и передать в КБ | `editing → review_kb` |
| `return_kb` | Вернуть с замечаниями КБ | `review_kb → editing` |
| `approve_kb` | Согласовать в КБ | `review_kb → review_to` |
| `return_to` | Вернуть с замечаниями ТО | `review_to → editing` |
| `approve_to` | Согласовать в ТО | `review_to → suppliers` |
| `find_suppliers` | Поставщики найдены | `suppliers → permission` |
| `no_production` | Продукция не производится | `suppliers → requirements` |
| `supplier_refused` | Отказ поставщика | `requirements → requirements` |
| `supplier_agreed` | Согласовано с поставщиком | `requirements → permission` |
| `allow` | Разрешить использование | `permission → allowed` |
| `forbid` | Запретить использование | `permission → forbidden` |
| `confirm_allow` | Подтвердить разрешение | `allowed → permission` |
| `confirm_forbid` | Подтвердить запрещение | `forbidden → permission` |

Названия действий — **данные конфигурации**, отдельными Java-классами не являются (Command `Action` хранит `action` как строку).

### 2.4. Предикаты

| Предикат | Параметр / класс | Оператор | Операнд | Смысл |
|---|---|---|---|---|
| `designation_filled` | `designation` | `filled` | — | обозначение задано |
| `mass_in_range` | `mass` | `in_range` | — | масса в диапазоне **действующего** описания `component` (0.001–250) |
| `mass_le_10` | `mass` | `<=` | `10` | масса не более 10 кг (лёгкое изделие) |
| `is_item` | класс `item` | — (предикат класса) | — | объект принадлежит `item` **или его подклассу** |
| `produced` | `is_produced` | `=` | `"yes"` | продукция серийно производится |
| `supplier_approved` | `supplier_approved` | `=` | `"yes"` | поставщик согласован |
| `tech_approved` | `tech_process_approved` | `=` | `"yes"` | технология изготовления согласована |
| `has_suppliers` | `suppliers_count` | `>=` | `1` | найден хотя бы один возможный поставщик |

Требование §3 задания «показать ИЛИ, И, `not` и проверку диапазона» выполнено: `И` — в каждой группе, `ИЛИ` — между группами и в переходе `approve_to`, `not` — в `no_production`, `allow`, `forbid`, диапазон — `mass_in_range` и `mass_le_10`. Дополнительно показан **предикат класса** `is_item`, проверяющий принадлежность базовому классу `item`.

### 2.5. Переходы и условия в ДНФ

Форма записи условия: **список дизъюнктов** (между ними «ИЛИ»), каждый дизъюнкт — **список предикатов** (между ними «И»), перед предикатом может стоять `not`. Переход без `condition` разрешён всегда (`Always`).

| № | Из | Действие | В | Условие (ДНФ) | Логическая формула |
|---|---|---|---|---|---|
| 1 | `declared` | `declare` | `editing` | `[[designation_filled, is_item]]` | обозначение задано **И** объект является изделием |
| 2 | `editing` | `submit` | `review_kb` | `[[designation_filled, mass_in_range]]` | обозначение задано **И** масса в диапазоне |
| 3 | `review_kb` | `return_kb` | `editing` | — | всегда |
| 4 | `review_kb` | `approve_kb` | `review_to` | `[[designation_filled, mass_in_range]]` | обозначение задано **И** масса в диапазоне |
| 5 | `review_to` | `return_to` | `editing` | — | всегда |
| 6 | `review_to` | `approve_to` | `suppliers` | `[[tech_approved], [mass_le_10]]` | технология согласована **ИЛИ** изделие лёгкое |
| 7 | `suppliers` | `find_suppliers` | `permission` | `[[produced, has_suppliers]]` | производится **И** есть поставщики |
| 8 | `suppliers` | `no_production` | `requirements` | `[[not produced]]` | **НЕ** производится |
| 9 | `requirements` | `supplier_refused` | `requirements` | — | всегда (цикл) |
| 10 | `requirements` | `supplier_agreed` | `permission` | `[[supplier_approved]]` | поставщик согласован |
| 11 | `permission` | `allow` | `allowed` | `[[produced, has_suppliers], [not produced, supplier_approved]]` | (P **И** S) **ИЛИ** (**НЕ** P **И** A) |
| 12 | `permission` | `forbid` | `forbidden` | `[[not produced, not supplier_approved], [produced, not has_suppliers]]` | (**НЕ** P **И** **НЕ** A) **ИЛИ** (P **И** **НЕ** S) |
| 13 | `allowed` | `confirm_allow` | `permission` | — | всегда |
| 14 | `forbidden` | `confirm_forbid` | `permission` | — | всегда |

Обозначения: **P** — `produced`, **S** — `has_suppliers`, **A** — `supplier_approved`.

**Почему переходы 11 и 12 не неоднозначны.** Условие перехода 12 получено из условия 11 по законам де Моргана:

```
НЕ[(P И S) ИЛИ (НЕ P И A)] = (НЕ P ИЛИ НЕ S) И (P ИЛИ НЕ A)
                            = (НЕ P И НЕ A) ИЛИ (P И НЕ S)
```

Следовательно, при любых значениях параметров истинно **ровно одно** из условий, поэтому неоднозначность («подходят несколько переходов») в этой конфигурации не возникает. Общий механизм обязан её обнаруживать и сообщать об ошибке (§5.4).

Аналогично не пересекаются переходы 7 и 8 (`produced` и `not produced`), поэтому выбор перехода всегда однозначен.

---

## 3. Предметная модель (наследование параметров)

### 3.1. Классы и параметры

```mermaid
classDiagram
    direction BT
    class Item["Изделие (item)"] {
        designation : string
        mass : decimal, min 0.001, max 1000, default 1.0
    }
    class Component["Комплектующее изделие (component)"] {
        mass : decimal, min 0.001, max 250, default 0.5 (переопределён)
        is_produced : string, default "no"
        suppliers_count : integer, min 0, max 20, default 0
        supplier_approved : string, default "no"
        tech_process_approved : string, default "no"
    }
    Component --|> Item : parent
```

| Класс | Параметр | Тип | `min` | `max` | `default` | Происхождение |
|---|---|---|---|---|---|---|
| `item` | `designation` | `string` | — | — | нет | собственный |
| `item` | `mass` | `decimal` | 0.001 | 1000 | 1.0 | собственный |
| `component` | `designation` | `string` | — | — | нет | **унаследован** |
| `component` | `mass` | `decimal` | 0.001 | **250** | **0.5** | **переопределён** |
| `component` | `is_produced` | `string` | — | — | `"no"` | собственный |
| `component` | `suppliers_count` | `integer` | 0 | 20 | 0 | собственный |
| `component` | `supplier_approved` | `string` | — | — | `"no"` | собственный |
| `component` | `tech_process_approved` | `string` | — | — | `"no"` | собственный |

Правила (реализует `ClassRegistry`):

1. У класса не более одного родителя (`parent`), циклы запрещены.
2. Действующий набор параметров = параметры родителя (рекурсивно, с сохранением порядка объявления) + собственные параметры.
3. Собственный параметр с тем же `id` **полностью заменяет** унаследованный: `title`, `min`, `max`, `default` берутся из подкласса; **тип обязан совпадать** (проверка при загрузке).
4. Удалить унаследованный параметр нельзя.
5. Диапазон и `default` берутся **только из действующего описания** — поэтому `mass` у `component` ограничена 250, а не 1000.

### 3.2. Готовые объекты

| Объект | Класс | Значения | Назначение в демонстрации |
|---|---|---|---|
| `cmp-1` | `component` | `designation=АБВГ.757412.001`, `mass=0.35`, `is_produced="yes"`, `suppliers_count=3`, `tech_process_approved="yes"`; `supplier_approved` — по умолчанию `"no"` | основной маршрут до `allowed`, отказы по ролям и условию |
| `cmp-custom` | `component` | `designation=АБВГ.757412.002`, `mass=12.5`, `is_produced="no"`, `suppliers_count=0`, `supplier_approved="yes"`, `tech_process_approved="yes"` | маршрут «продукция не производится» с циклом на `requirements` |
| `cmp-heavy` | `component` | `designation=АБВГ.757412.003`, `mass=320`, `is_produced="yes"`, `suppliers_count=2`, `tech_process_approved="yes"` | **отказ по `in_range`**: 320 > 250 (но ≤ 1000 у базового `item`) |
| `cmp-undefined` | `component` | значения не заданы: `mass=0.5`, `is_produced="no"`, `suppliers_count=0`, `supplier_approved="no"`, `tech_process_approved="no"`, `designation=null` | **`default`** и **незаданное значение**: отказ по `designation_filled` |
| `cmp-explicit-null` | `component` | `designation=АБВГ.757412.004`, `mass=5.0`, `is_produced="yes"`, `suppliers_count: null`, `tech_process_approved="yes"` | **явный `null`** не заменяется `default`: `has_suppliers` ложно |
| `itm-1` | `item` | `designation=АБВГ.300000.001`, `mass=25.0` | нет шаблона для класса `item` → `start` отклоняется |

Правила загрузки (`ObjectRepository` + `ConfigurationLoader`):

* для каждого действующего параметра класса: если ключ **присутствует** в `values` — берётся значение как есть (в том числе `null`); если ключ **пропущен** и у параметра есть `default` — подставляется `default`; иначе `null`;
* значения приводятся к типу параметра: `integer → Long`, `decimal → BigDecimal`, `string → String`;
* границы `min`/`max` при загрузке **не проверяются** — только в предикатах;
* лишние ключи в `values` игнорируются (полная валидация входа не требуется).

### 3.3. Пользователи и роли

| Роль | Название | Пользователь |
|---|---|---|
| `developer` | Разработчик | `ivanov` (Иванов И. И.) |
| `kb` | Конструкторское бюро | `petrov` (Петров П. П.) |
| `to` | Технологический отдел | `sokolova` (Соколова А. В.) |
| `omts` | Отдел материально-технического снабжения | `kuznetsov` (Кузнецов Д. С.) |
| `chief_designer` | Главный конструктор | `sidorov` (Сидоров С. С.) — роли `[chief_designer, omts]` |

Для разрешения операции достаточно **одной** подходящей роли (у `sidorov` их две).
В CLI аутентификация не требуется: пользователь указывается в команде (совместимость §11.5).
В GUI пользователь берётся из `Session`; команды без сессии невозможны.

---

## 4. Конфигурация: полные YAML-файлы и схемы

Каталог `config/`. Все четыре обязательных файла плюс демонстрационный сценарий `demo.yaml`.

### 4.1. `config/classes.yaml`

```yaml
# Наследование параметров: у класса не более одного родителя (parent).
# Собственный параметр с тем же id ПОЛНОСТЬЮ заменяет описание родителя (тип обязан совпадать).
# default подставляется, только если поле пропущено в объекте; явный null сохраняется.
classes:
  - id: item
    title: Изделие
    parameters:
      - id: designation
        title: Обозначение
        type: string
      - id: mass
        title: Масса, кг
        type: decimal
        min: 0.001
        max: 1000
        default: 1.0

  - id: component
    title: Комплектующее изделие
    parent: item
    parameters:
      - id: mass # переопределение: другой диапазон и другое значение по умолчанию
        title: Масса, кг
        type: decimal
        min: 0.001
        max: 250
        default: 0.5
      - id: is_produced
        title: Продукция серийно производится
        type: string
        default: "no"
      - id: suppliers_count
        title: Число возможных поставщиков
        type: integer
        min: 0
        max: 20
        default: 0
      - id: supplier_approved
        title: Поставщик согласован
        type: string
        default: "no"
      - id: tech_process_approved
        title: Технология изготовления согласована
        type: string
        default: "no"
```

### 4.2. `config/objects.yaml`

```yaml
objects:
  - id: cmp-1
    class: component
    values:
      designation: АБВГ.757412.001
      mass: 0.35
      is_produced: "yes"
      suppliers_count: 3
      tech_process_approved: "yes"
      # supplier_approved не задан -> "no" по умолчанию

  - id: cmp-custom
    class: component
    values:
      designation: АБВГ.757412.002
      mass: 12.5
      is_produced: "no"
      suppliers_count: 0
      supplier_approved: "yes"
      tech_process_approved: "yes"

  - id: cmp-heavy # масса вне диапазона подкласса component (max 250), но в диапазоне item
    class: component
    values:
      designation: АБВГ.757412.003
      mass: 320
      is_produced: "yes"
      suppliers_count: 2
      tech_process_approved: "yes"

  - id: cmp-undefined # все значения по умолчанию; designation не задано
    class: component

  - id: cmp-explicit-null # явный null не заменяется значением по умолчанию
    class: component
    values:
      designation: АБВГ.757412.004
      mass: 5.0
      is_produced: "yes"
      suppliers_count: null
      tech_process_approved: "yes"

  - id: itm-1 # объект базового класса: шаблона для item нет
    class: item
    values:
      designation: АБВГ.300000.001
      mass: 25.0
```

### 4.3. `config/users.yaml`

```yaml
roles:
  - id: developer
    title: Разработчик
  - id: kb
    title: Конструкторское бюро
  - id: to
    title: Технологический отдел
  - id: omts
    title: Отдел материально-технического снабжения
  - id: chief_designer
    title: Главный конструктор

users:
  - id: ivanov
    name: Иванов И. И.
    roles: [developer]
    # password_hash необязателен. В текущем config/users.yaml хешей нет:
    # GUI-вход появится после задачи 1.1.6 (PasswordHashCli) или 3.2.4 (редактор).
    # password_hash: "pbkdf2-sha256$120000$<base64-salt>$<base64-hash>"
  - id: petrov
    name: Петров П. П.
    roles: [kb]
  - id: sokolova
    name: Соколова А. В.
    roles: [to]
  - id: kuznetsov
    name: Кузнецов Д. С.
    roles: [omts]
  - id: sidorov
    name: Сидоров С. С.
    roles: [chief_designer, omts] # несколько ролей: прав больше
```

### 4.4. `config/process.yaml`

```yaml
process: component_catalog_entry
title: Включение нового комплектующего в справочник
class: component # шаблон привязан к ТОЧНОМУ классу; шаблоны не наследуются
create_roles: [developer]

actions:
  - id: declare
    title: Завершить объявление
  - id: submit
    title: Завершить редактирование и передать в КБ
  - id: return_kb
    title: Вернуть с замечаниями КБ
  - id: approve_kb
    title: Согласовать в КБ
  - id: return_to
    title: Вернуть с замечаниями ТО
  - id: approve_to
    title: Согласовать в ТО
  - id: find_suppliers
    title: Поставщики найдены
  - id: no_production
    title: Продукция не производится
  - id: supplier_refused
    title: Отказ поставщика
  - id: supplier_agreed
    title: Согласовано с поставщиком
  - id: allow
    title: Разрешить использование
  - id: forbid
    title: Запретить использование
  - id: confirm_allow
    title: Подтвердить разрешение
  - id: confirm_forbid
    title: Подтвердить запрещение

# Ровно одно из полей parameter / class_id.
predicates:
  - id: designation_filled
    parameter: designation
    operator: filled
  - id: mass_in_range
    parameter: mass
    operator: in_range
  - id: mass_le_10
    parameter: mass
    operator: '<='
    value: 10
  - id: is_item # предикат класса: объект класса item или его подкласса
    class_id: item
  - id: produced
    parameter: is_produced
    operator: '='
    value: "yes"
  - id: supplier_approved
    parameter: supplier_approved
    operator: '='
    value: "yes"
  - id: tech_approved
    parameter: tech_process_approved
    operator: '='
    value: "yes"
  - id: has_suppliers
    parameter: suppliers_count
    operator: '>='
    value: 1

states:
  - id: declared
    title: Объявление нового комплектующего
    initial: true
    roles: [developer]
  - id: editing
    title: Редактирование параметров
    roles: [developer]
  - id: review_kb
    title: Согласование в КБ
    roles: [kb]
  - id: review_to
    title: Согласование в ТО
    roles: [to]
  - id: suppliers
    title: Определение возможных поставщиков
    roles: [omts]
  - id: requirements
    title: Выставление требований поставщику
    roles: [omts]
  - id: permission
    title: Разрешение на использование
    roles: [chief_designer]
  - id: forbidden
    title: Запрещено использовать
    roles: [chief_designer]
  - id: allowed
    title: Разрешено использовать
    roles: [chief_designer]

# Условие: список дизъюнктов (ИЛИ), дизъюнкт — список предикатов (И), допускается "not <id>".
transitions:
  - from: declared
    action: declare
    to: editing
    condition:
      - [designation_filled, is_item] # И
  - from: editing
    action: submit
    to: review_kb
    condition:
      - [designation_filled, mass_in_range]
  - from: review_kb
    action: return_kb
    to: editing
  - from: review_kb
    action: approve_kb
    to: review_to
    condition:
      - [designation_filled, mass_in_range]
  - from: review_to
    action: return_to
    to: editing
  - from: review_to
    action: approve_to
    to: suppliers
    condition:
      - [tech_approved] # ИЛИ
      - [mass_le_10]
  - from: suppliers
    action: find_suppliers
    to: permission
    condition:
      - [produced, has_suppliers]
  - from: suppliers
    action: no_production
    to: requirements
    condition:
      - [not produced] # отрицание
  - from: requirements
    action: supplier_refused
    to: requirements # переход в себя
  - from: requirements
    action: supplier_agreed
    to: permission
    condition:
      - [supplier_approved]
  - from: permission # (P И S) ИЛИ (НЕ P И A)
    action: allow
    to: allowed
    condition:
      - [produced, has_suppliers]
      - [not produced, supplier_approved]
  - from: permission # дополнение предыдущего условия по де Моргану
    action: forbid
    to: forbidden
    condition:
      - [not produced, not supplier_approved]
      - [produced, not has_suppliers]
  - from: allowed
    action: confirm_allow
    to: permission
  - from: forbidden
    action: confirm_forbid
    to: permission
```

### 4.5. `config/demo.yaml` (воспроизводимая демонстрация)

```yaml
# Сценарий демонстрации: выполняется по порядку при запуске без аргументов.
commands:
  - {type: start,  user: ivanov,    object: cmp-1}
  - {type: action, user: ivanov,    object: cmp-1, action: declare}
  - {type: action, user: petrov,    object: cmp-1, action: submit}
  - {type: action, user: ivanov,    object: cmp-1, action: submit}
  - {type: action, user: petrov,    object: cmp-1, action: return_kb}
  - {type: action, user: ivanov,    object: cmp-1, action: submit}
  - {type: action, user: ivanov,    object: cmp-1, action: approve_kb}
  - {type: action, user: petrov,    object: cmp-1, action: approve_kb}
  - {type: action, user: sokolova,  object: cmp-1, action: approve_to}
  - {type: action, user: kuznetsov, object: cmp-1, action: find_suppliers}
  - {type: action, user: petrov,    object: cmp-1, action: allow}
  - {type: action, user: sidorov,   object: cmp-1, action: allow}
  - {type: action, user: sidorov,   object: cmp-1, action: confirm_allow}
  - {type: action, user: sidorov,   object: cmp-1, action: forbid}
  - {type: action, user: sidorov,   object: cmp-1, action: allow}

  - {type: start,  user: ivanov,    object: cmp-heavy}
  - {type: action, user: ivanov,    object: cmp-heavy, action: declare}
  - {type: action, user: ivanov,    object: cmp-heavy, action: submit}

  - {type: start,  user: ivanov,    object: cmp-undefined}
  - {type: action, user: ivanov,    object: cmp-undefined, action: declare}

  - {type: start,  user: ivanov,    object: cmp-custom}
  - {type: action, user: ivanov,    object: cmp-custom, action: declare}
  - {type: action, user: ivanov,    object: cmp-custom, action: submit}
  - {type: action, user: petrov,    object: cmp-custom, action: approve_kb}
  - {type: action, user: sokolova,  object: cmp-custom, action: approve_to}
  - {type: action, user: kuznetsov, object: cmp-custom, action: no_production}
  - {type: action, user: kuznetsov, object: cmp-custom, action: supplier_refused}
  - {type: action, user: kuznetsov, object: cmp-custom, action: supplier_agreed}
  - {type: action, user: sidorov,   object: cmp-custom, action: allow}
  - {type: action, user: sidorov,   object: cmp-custom, action: confirm_allow}

  - {type: start,  user: ivanov,    object: cmp-explicit-null}
  - {type: action, user: ivanov,    object: cmp-explicit-null, action: declare}
  - {type: action, user: ivanov,    object: cmp-explicit-null, action: submit}
  - {type: action, user: petrov,    object: cmp-explicit-null, action: approve_kb}
  - {type: action, user: sokolova,  object: cmp-explicit-null, action: approve_to}
  - {type: action, user: kuznetsov, object: cmp-explicit-null, action: find_suppliers}

  - {type: start,  user: ivanov,    object: itm-1}
  - {type: start,  user: ivanov,    object: cmp-1}
```

### 4.6. Схемы (формальное описание полей)

**`classes.yaml`**

| Путь | Тип | Обяз. | Правило |
|---|---|---|---|
| `classes` | list | да | список описаний классов |
| `classes[].id` | string | да | уникален |
| `classes[].title` | string | да | отображаемое имя |
| `classes[].parent` | string | нет | id существующего класса; без циклов; не более одного |
| `classes[].parameters` | list | нет | собственные параметры |
| `parameters[].id` | string | да | уникален в пределах класса |
| `parameters[].title` | string | да | |
| `parameters[].type` | `integer`\|`decimal`\|`string` | да | при переопределении должен совпадать с родительским |
| `parameters[].min` / `.max` | number | нет | только для числовых типов; незаданная граница не проверяется |
| `parameters[].default` | scalar по типу | нет | подставляется при **пропущенном** поле |

**`objects.yaml`**

| Путь | Тип | Обяз. | Правило |
|---|---|---|---|
| `objects[].id` | string | да | уникален |
| `objects[].class` | string | да | id существующего класса |
| `objects[].values` | dict | нет | `id параметра → значение`; `null` — допустимое явное значение |

**`users.yaml`**

| Путь | Тип | Обяз. | Правило |
|---|---|---|---|
| `roles[].id` / `.title` | string | да | уникальные id |
| `users[].id` / `.name` | string | да | уникальные id |
| `users[].roles` | list[string] | да | непустой список существующих ролей |
| `users[].password_hash` | string | нет | PHC `pbkdf2-sha256$<iterations>$<salt-b64>$<hash-b64>`; отсутствие → GUI-вход запрещён, CLI работает |

**`process.yaml`**

| Путь | Тип | Обяз. | Правило |
|---|---|---|---|
| `process` | string | да | идентификатор шаблона |
| `title` | string | да | |
| `class` | string | да | существующий класс; **не более одного шаблона на класс** |
| `create_roles` | list[string] | да | роли, дающие право `start` |
| `actions[].id` / `.title` | string | да | уникальные id |
| `predicates[].id` | string | да | уникален; на него ссылается `condition` |
| `predicates[].parameter` | string | ровно одно из двух | id параметра (проверяется по действующему описанию класса объекта) |
| `predicates[].class_id` | string | ровно одно из двух | предикат класса |
| `predicates[].operator` | enum §5.2 | да (для параметрического) | |
| `predicates[].value` | scalar | для `=`,`!=`,`<`,`<=`,`>`,`>=` | правый операнд |
| `predicates[].aggregate` | — | **запрещено** | присутствие → `ConfigurationException` (агрегаторы не поддерживаются) |
| `states[].id` / `.title` | string | да | `id` уникален |
| `states[].initial` | bool | нет | ровно у одного состояния `true` |
| `states[].final` | bool | нет | в этой конфигурации не используется |
| `states[].roles` | list[string] | да для неконечных | роли, которым разрешены действия в состоянии |
| `transitions[].from` / `.to` | string | да | id существующих состояний |
| `transitions[].action` | string | да | id существующего действия |
| `transitions[].condition` | list[list[string]] | нет | ДНФ; элемент — `id` предиката или `not <id>` |

**Ошибки загрузки** (`ConfigurationException`, fail-fast): отсутствует/дублируется `id`; неизвестная ссылка (`parent`, `class`, `roles`, `from/action/to`, предикат в условии); нет ровно одного начального состояния; у параметрического предиката одновременно `parameter` и `class_id` (или ни одного); тип переопределённого параметра не совпадает; два шаблона на один класс; присутствует `aggregate` или путь с точкой.

> **Фактическое поведение базового загрузчика (важно для этапа 3).**
> `ConfigurationLoader` **не проверяет**, что `predicates[].parameter` объявлен у класса шаблона:
> `ParamPredicate` при вычислении возвращает `false`, если параметра нет у класса объекта.
> Это не ошибка загрузки, но `DraftValidator` обязан проверять такое поле по действующим
> параметрам класса шаблона (ошибка, §15.3). Аналогично загрузчик не проверяет `min <= max`
> и приводимость `default`; это делает редактор.

---

## 5. Устройство системы

### 5.1. Пакеты и классы

Базовый пакет `ru.etu.mopis`.

| Пакет | Классы | Ответственность |
|---|---|---|
| `ru.etu.mopis` | `Main` | разбор аргументов, запуск демонстрации из `demo.yaml`, вывод результата |
| `ru.etu.mopis.config` | `ConfigurationLoader`, `ConditionCompiler`, `ApplicationModel` | чтение YAML, сборка реестров, компиляция ДНФ в дерево выражений |
| `ru.etu.mopis.type` | `ParamType`, `Param`, `ObjectClass`, `ClassRegistry`, `Obj`, `ObjectRepository` | Type Object: описания типов, наследование параметров, готовые объекты |
| `ru.etu.mopis.user` | `User`, `UserDirectory` | роли и пользователи |
| `ru.etu.mopis.fsm` | `State`, `ActionDef`, `Transition`, `StateMachine`, `TemplateCatalog`, `ProcessInstance`, `ProcessEngine` | общие правила шаблона, состояние экземпляра, исполнение переходов |
| `ru.etu.mopis.expr` | `Expression`, `Or`, `And`, `Not`, `ParamPredicate`, `ClassPredicate`, `Always`, `EvalContext` | Интерпретатор условий |
| `ru.etu.mopis.command` | `Command`, `StartCommand`, `ActionCommand`, `CommandMessage`, `CommandResult`, `ProcessService` | Command: запрос → исполнение → результат |
| `ru.etu.mopis.audit` | `AuditLog`, `AuditEntry`, `JsonLinesLog`, `MemoryLog` | журнал JSONL, подменяемая реализация |
| `ru.etu.mopis.error` | `CommandOutcome`, `CommandException`, `RejectedException`, `AmbiguousTransitionException`, `ConfigurationException` | исходы и причины |

**Разделение «шаблон / экземпляр» (требование §4 задания).** `StateMachine`, `State`, `ActionDef`, `Transition`, `Param`, `ObjectClass` — **неизменяемые общие данные**, создаются один раз при загрузке. `ProcessInstance` — единственный носитель изменяемого состояния процесса (`stateId`). `ProcessEngine` хранит словарь `objectId → ProcessInstance`; шаблон текущее состояние **не содержит**.

Ключевые операции:

```java
// ru.etu.mopis.type
Map<String, Param> params(String classId)          // действующие параметры с учётом parent
boolean isInstanceOf(String classId, String target) // совпадение или подкласс (рефлексивно)

// ru.etu.mopis.fsm
ProcessInstance start(User user, String objectId)   // create_roles, точный класс, повторный запуск
ProcessInstance act(User user, String objectId, String actionId) // роль + ДНФ + однозначность
String stateOf(String objectId)                     // текущее состояние или null

// ru.etu.mopis.command
CommandResult send(CommandMessage message)          // единственная точка обработки и записи в журнал
```

### 5.2. Семантика предикатов и операторов

`Expression.eval(Obj obj, EvalContext ctx)` — булево значение; выражение **никогда не бросает** исключений из-за данных.

| Оператор | Операнд | Семантика | Значение `null` |
|---|---|---|---|
| `filled` | нет | значение задано; пустая строка — **задана** | `false` |
| `=` | `value` | строки — точное совпадение; числа — числовое равенство (`2` = `2.0`) | `false` |
| `!=` | `value` | отрицание `=`, но при `null` — `false` | `false` |
| `<`, `<=`, `>`, `>=` | число | числовое сравнение (`BigDecimal`) | `false` |
| `in_range` | нет | `min ≤ value ≤ max` по **действующему** описанию параметра; незаданная граница не проверяется; обе границы отсутствуют — `true`; нечисловой параметр — `false` | `false` |
| (предикат класса) | `class_id` | `ClassRegistry.isInstanceOf(obj.classId, class_id)` | — |

Правила:
* параметр, отсутствующий у класса объекта, и незаданное значение дают `false` **для любого** параметрического предиката, включая `filled`; `not` инвертирует уже полученный булев результат;
* `Always` (переход без условия) возвращает `true`;
* описание параметра берётся из **действующего** набора класса объекта, а не из класса, где параметр объявлен впервые.

### 5.3. Компиляция ДНФ

`ConditionCompiler.compile(condition)`:

```
condition: [[a, "not b"], [c]]   →   Or( And(a, Not(b)), And(c) )
condition отсутствует            →   Always
[[a]]                            →   And(a)   (допустимо и просто a)
```

Дерево строится **один раз при загрузке**; при каждой команде только вычисляется. Неизвестный `id` предиката → `ConfigurationException` («понятная ошибка, а не подмена»).

### 5.4. Обработка команды (путь по программе)

```
Main.main → читает demo.yaml или argv → CommandMessage{type, user, object, action}
   ↓
ProcessService.send(message)
   ├─ stateBefore = engine.stateOf(object)          // null, если объект неизвестен или процесс не запущен
   ├─ command = new StartCommand(engine, user, object) | new ActionCommand(engine, user, object, action)
   ├─ result  = command.execute()                   // → engine.start / engine.act
   └─ finally: audit.write(entry)                   // ОДНА запись на каждую команду
```

**`ProcessEngine.start(user, object)`** — проверки по порядку:

1. пользователь существует, иначе `RejectedException("пользователь не найден")`;
2. объект существует, иначе `RejectedException("объект не найден")`;
3. в каталоге есть шаблон **точно** для класса объекта, иначе `RejectedException("нет шаблона процесса для класса …")`;
4. у пользователя есть одна из `create_roles`, иначе `RejectedException("требуется роль …")`;
5. процесс над объектом ещё не создан, иначе `RejectedException("процесс уже запущен")`;
6. создаётся `ProcessInstance(objectId, classId, processId, initialState.id)`.

**`ProcessEngine.act(user, object, action)`** — проверки по порядку:

1. пользователь существует, иначе `RejectedException`;
2. объект существует и процесс запущен, иначе `RejectedException("процесс не запущен")`;
3. экземпляр не в конечном состоянии, иначе отказ (в данной конфигурации конечных состояний нет, правило общее);
4. действие объявлено в шаблоне, иначе `RejectedException("неизвестное действие")`;
5. роль пользователя допустима в **текущем состоянии** (`State.roles`), иначе `RejectedException("требуется роль …")`;
6. `candidates = table[(state, action)]`; если пусто, `RejectedException("нет перехода по действию …")`;
7. `matched = candidates where condition.eval(obj, ctx) == true`:
   * `0`: `RejectedException("условие перехода не выполнено")`;
   * `> 1`: `AmbiguousTransitionException("неоднозначный переход: …")` (исход `error`);
   * `1`: **единственная мутация** — `instance.moveTo(target)`.

Состояние изменяется **только** на шаге 7 при единственном совпадении. Любое исключение до этого оставляет `stateId` неизменным — требование «отказ не меняет состояние» выполняется по построению.

Порядок диагностики при нескольких нарушениях заданием не фиксируется; приведённый порядок принят для воспроизводимости тестов.

### 5.5. Журнал (JSONL)

`ProcessService` — **единственная точка** записи. На каждую обработанную команду (успех, отказ, ошибка) ровно одна строка в `logs/audit.jsonl`.

Формат записи (порядок полей фиксирован):

```json
{"command":{"type":"action","user":"sidorov","object":"cmp-1","action":"allow"},"user":"sidorov","object":"cmp-1","state_before":"permission","state_after":"allowed","result":"accepted","reason":null}
```

| Поле | Смысл |
|---|---|
| `command` | исходная команда: `type` (`start`/`action`), `user`, `object`, `action` (только для `action`) |
| `user`, `object` | значения из команды |
| `state_before` | состояние до обработки; `null`, если процесса не было (успешный `start`, неизвестный объект, отказ `start`) |
| `state_after` | состояние после обработки; при отказе совпадает с `state_before` |
| `result` | `accepted` \| `rejected` \| `error` |
| `reason` | причина отказа/ошибки; `null` при успехе |

Правила:
* `start` принят → `state_before: null`, `state_after: "declared"`;
* повторный `start` → оба поля содержат текущее состояние процесса;
* `JsonLinesLog` открывает файл в режиме **перезаписи** при старте приложения и пишет по строке на команду с `flush()`;
* `MemoryLog` хранит `List<AuditEntry>` и используется в тестах — обработчик при этом не меняется (внедрение зависимости через конструктор).

### 5.6. Результат команды для вызывающей стороны

`CommandResult{ outcome, stateBefore, stateAfter, reason, message }`; `Main` печатает строку вида:

```
[1] start ivanov cmp-1 -> accepted | declared   (состояние: null -> declared)
[3] action petrov cmp-1 submit -> rejected | editing   (требуется роль developer)
```

---

## 6. Диаграммы классов программы

### 6.1. Данные предметной области и конечный автомат

```mermaid
classDiagram
    direction TB

    class ParamType {
        <<enumeration>>
        INTEGER
        DECIMAL
        STRING
    }

    class Param {
        +id : String
        +title : String
        +type : ParamType
        +min : optional BigDecimal
        +max : optional BigDecimal
        +defaultValue : optional Object
        +hasDefault : boolean
        +bounds() optional Range
        +coerce(raw) Object
    }

    class ObjectClass {
        +id : String
        +title : String
        +parentId : optional String
        +ownParams : Map~Param~
        +ownParam(id) optional Param
    }

    class ClassRegistry {
        -classes : Map~ObjectClass~
        +require(id) ObjectClass
        +params(classId) Map~Param~
        +isInstanceOf(classId, targetClassId) boolean
    }

    class Obj {
        +id : String
        +classId : String
        +values : Map~Object~
        +value(paramId) optional Object
    }

    class ObjectRepository {
        -objects : Map~Obj~
        +require(id) Obj
        +find(id) optional Obj
        +all() List~Obj~
    }

    class User {
        +id : String
        +name : String
        +roles : Set~String~
        +hasAnyRole(roles) boolean
    }

    class UserDirectory {
        -roles : Map~String~
        -users : Map~User~
        +require(id) User
        +requireRole(id) String
    }

    class State {
        +id : String
        +title : String
        +initial : boolean
        +final : boolean
        +roles : Set~String~
        +allows(user) boolean
    }

    class ActionDef {
        +id : String
        +title : String
    }

    class Transition {
        +sourceId : String
        +actionId : String
        +targetId : String
        +condition : Expression
        +isApplicable(obj, ctx) boolean
    }

    class StateMachine {
        +processId : String
        +title : String
        +classId : String
        +createRoles : Set~String~
        +states : Map~State~
        +actions : Map~ActionDef~
        +transitions : List~Transition~
        +table : Map~Transitions~
        +initialState() State
        +state(id) State
        +transitionsFrom(stateId, actionId) List~Transition~
        +canCreate(user) boolean
    }

    class TemplateCatalog {
        -byClass : Map~StateMachine~
        +register(machine) void
        +forClass(classId) optional StateMachine
    }

    class ProcessInstance {
        +objectId : String
        +classId : String
        +processId : String
        +stateId : String
        +moveTo(stateId) void
    }

    class ProcessEngine {
        -classes : ClassRegistry
        -objects : ObjectRepository
        -users : UserDirectory
        -templates : TemplateCatalog
        -running : Map~ProcessInstance~
        +start(user, objectId) ProcessInstance
        +act(user, objectId, actionId) ProcessInstance
        +instanceOf(objectId) optional ProcessInstance
        +stateOf(objectId) String
    }

    class Expression {
        <<interface>>
        +eval(obj, ctx) boolean
    }

    Obj "0..*" o-- "1" ObjectClass : тип объекта
    ObjectClass "0..*" --> "0..1" ObjectClass : parent
    ObjectClass "1" *-- "0..*" Param : собственные параметры
    ClassRegistry "1" o-- "0..*" ObjectClass : объединяет описания
    ObjectRepository "1" o-- "0..*" Obj : загруженные объекты
    UserDirectory "1" *-- "0..*" User : пользователи
    ProcessEngine "1" --> "0..*" ProcessInstance : запущенные процессы
    ProcessEngine ..> ClassRegistry
    ProcessEngine ..> ObjectRepository
    ProcessEngine ..> UserDirectory
    ProcessEngine ..> TemplateCatalog : ищет шаблон класса
    TemplateCatalog "1" o-- "0..*" StateMachine : не более одного на класс
    ProcessInstance "0..*" --> "1" Obj : объект по objectId
    ProcessInstance "0..*" --> "1" StateMachine : шаблон по classId
    ProcessInstance "0..*" --> "1" State : текущее состояние
    StateMachine "1" *-- "1..*" State : состояния
    StateMachine "1" *-- "1..*" ActionDef : действия
    StateMachine "1" *-- "0..*" Transition : переходы
    Transition "0..*" --> "1" State : исходное
    Transition "0..*" --> "1" State : целевое
    Transition "1" *-- "0..1" Expression : корень условия (0..1 у выражения)
```

Пояснения к диаграмме:

* `Obj` **агрегирует** общее описание типа: несколько объектов используют один `ObjectClass`. `parent` — ссылка на описание родителя в **данных**, а не наследование Java-классов.
* `ObjectClass` **владеет** только собственными объявлениями `Param`; унаследованные остаются у родителя, а `ClassRegistry.params()` собирает действующий набор.
* `StateMachine` **владеет** состояниями, действиями и переходами (композиция) и **не хранит** текущее состояние. Экземпляр и переходы **ссылаются** на состояния.
* `Transition.condition` — собственный корень выражения (`Always`, если условие не задано); вложенные предикаты могут использоваться совместно в разных переходах.

### 6.2. Интерпретатор, команды, журнал и загрузка

```mermaid
classDiagram
    direction TB

    class Expression {
        <<interface>>
        +eval(obj, ctx) boolean
    }

    class Or {
        +items : List~Expression~
        +eval(obj, ctx) boolean
    }

    class And {
        +items : List~Expression~
        +eval(obj, ctx) boolean
    }

    class Not {
        +inner : Expression
        +eval(obj, ctx) boolean
    }

    class ParamPredicate {
        +paramId : String
        +operator : String
        +operand : optional Object
        +eval(obj, ctx) boolean
    }

    class ClassPredicate {
        +targetClassId : String
        +eval(obj, ctx) boolean
    }

    class Always {
        +eval(obj, ctx) boolean
    }

    class EvalContext {
        +classes : ClassRegistry
        +objects : ObjectRepository
    }

    class Command {
        <<interface>>
        +execute() CommandResult
    }

    class StartCommand {
        -engine : ProcessEngine
        +userId : String
        +objectId : String
        +execute() CommandResult
    }

    class ActionCommand {
        -engine : ProcessEngine
        +userId : String
        +objectId : String
        +actionId : String
        +execute() CommandResult
    }

    class CommandMessage {
        +type : String
        +userId : String
        +objectId : String
        +actionId : optional String
    }

    class CommandResult {
        +outcome : CommandOutcome
        +stateBefore : optional String
        +stateAfter : optional String
        +reason : optional String
        +message : optional String
    }

    class ProcessService {
        -engine : ProcessEngine
        -audit : AuditLog
        +send(message) CommandResult
    }

    class AuditLog {
        <<interface>>
        +write(entry) void
    }

    class JsonLinesLog {
        -path : Path
        -mapper : ObjectMapper
        +write(entry) void
    }

    class MemoryLog {
        -entries : List~AuditEntry~
        +write(entry) void
        +entries() List~AuditEntry~
    }

    class AuditEntry {
        +command : dict
        +user : String
        +object : String
        +stateBefore : optional String
        +stateAfter : optional String
        +result : CommandOutcome
        +reason : optional String
        +toJson(mapper) dict
    }

    class CommandOutcome {
        <<enumeration>>
        ACCEPTED
        REJECTED
        ERROR
    }

    class CommandException {
        +outcome : CommandOutcome
        +reason : String
    }

    class RejectedException
    class AmbiguousTransitionException
    class ConfigurationException

    class ConfigurationLoader {
        +load(configDir) ApplicationModel
    }

    class ConditionCompiler {
        -predicates : Map~Expression~
        +compile(condition) Expression
    }

    class ApplicationModel {
        +classes : ClassRegistry
        +objects : ObjectRepository
        +users : UserDirectory
        +templates : TemplateCatalog
    }

    class Main {
        +main(args) void
        +runScript(commands) void
    }

    Or --|> Expression
    And --|> Expression
    Not --|> Expression
    ParamPredicate --|> Expression
    ClassPredicate --|> Expression
    Always --|> Expression

    Or "1" o-- "1..*" Expression : дизъюнкты ИЛИ
    And "1" o-- "1..*" Expression : конъюнкты И
    Not "1" o-- "1" Expression : отрицаемый элемент

    ParamPredicate ..> EvalContext : значение и описание параметра
    ClassPredicate ..> EvalContext : принадлежность классу

    StartCommand ..|> Command
    ActionCommand ..|> Command
    StartCommand "0..*" --> "1" ProcessEngine : получатель
    ActionCommand "0..*" --> "1" ProcessEngine : получатель

    ProcessService "1" --> "1" AuditLog : внедрённый журнал
    ProcessService ..> CommandMessage : разбирает
    ProcessService ..> Command : создаёт
    ProcessService ..> CommandResult : возвращает
    ProcessService ..> CommandException : перехватывает и журналирует
    Command ..> CommandResult
    Command ..> CommandException : порождает

    JsonLinesLog ..|> AuditLog
    MemoryLog ..|> AuditLog
    AuditLog ..> AuditEntry
    JsonLinesLog ..> AuditEntry

    CommandException <|-- RejectedException
    CommandException <|-- AmbiguousTransitionException
    CommandResult --> CommandOutcome
    CommandException --> CommandOutcome

    ConfigurationLoader ..> ConditionCompiler
    ConfigurationLoader ..> ApplicationModel
    ConfigurationLoader ..> Expression : создаёт предикаты
    ConditionCompiler ..> Expression : строит дерево ДНФ
    Main ..> ConfigurationLoader
    Main ..> ProcessService
    Main ..> JsonLinesLog
```

### 6.3. Как читать диаграммы

* **Поток команды:** `Main → CommandMessage → ProcessService.send → Command(Start|Action).execute → ProcessEngine.start/act → Transition.isApplicable → Expression.eval → CommandResult → AuditLog.write`.
* **Выбор перехода:** `StateMachine.transitionsFrom(state, action)` возвращает кандидатов; роль проверяется по `State.roles`; условия — деревом выражений; при единственном `true` выполняется `ProcessInstance.moveTo`.
* **Подмена журнала:** `ProcessService` зависит от интерфейса `AuditLog`; в тестах передаётся `MemoryLog`, в демонстрации — `JsonLinesLog` с потоком `logs/audit.jsonl`.
* **Добавление нового перехода/состояния/предиката не требует изменения Java-кода** — только `process.yaml`.

---

## 7. Демонстрационный сценарий

Все команды выполняются по порядку, по одной записи журнала на команду. «До → после» — значения `state_before` → `state_after` в журнале.

| № | Пользователь | Объект | Команда | Результат | До → после | Причина / сработавшее условие |
|:-:|---|---|---|---|---|---|
| 1 | ivanov | cmp-1 | start | accepted | null → declared | роль `developer` в `create_roles` |
| 2 | ivanov | cmp-1 | declare | accepted | declared → editing | `designation_filled И is_item` |
| 3 | petrov | cmp-1 | submit | rejected | editing → editing | требуется роль `developer` |
| 4 | ivanov | cmp-1 | submit | accepted | editing → review_kb | `designation_filled И mass_in_range` |
| 5 | petrov | cmp-1 | return_kb | accepted | review_kb → editing | **возврат на предыдущий этап** (без условия) |
| 6 | ivanov | cmp-1 | submit | accepted | editing → review_kb | повторная передача в КБ |
| 7 | ivanov | cmp-1 | approve_kb | rejected | review_kb → review_kb | требуется роль `kb` |
| 8 | petrov | cmp-1 | approve_kb | accepted | review_kb → review_to | условие выполнено |
| 9 | sokolova | cmp-1 | approve_to | accepted | review_to → suppliers | `tech_approved` (первый дизъюнкт) |
| 10 | kuznetsov | cmp-1 | find_suppliers | accepted | suppliers → permission | `produced И has_suppliers` (3 поставщика) |
| 11 | petrov | cmp-1 | allow | rejected | permission → permission | требуется роль `chief_designer` |
| 12 | sidorov | cmp-1 | allow | accepted | permission → allowed | `(P И S) ИЛИ (НЕ P И A)` — первая группа |
| 13 | sidorov | cmp-1 | confirm_allow | accepted | allowed → permission | без условия |
| 14 | sidorov | cmp-1 | forbid | rejected | permission → permission | условие `forbid` ложно (дополнение `allow`) |
| 15 | sidorov | cmp-1 | allow | accepted | permission → allowed | **результат процесса: `allowed`** |
| 16 | ivanov | cmp-heavy | start | accepted | null → declared | |
| 17 | ivanov | cmp-heavy | declare | accepted | declared → editing | |
| 18 | ivanov | cmp-heavy | submit | rejected | editing → editing | **`in_range`**: 320 > `max` подкласса (250) |
| 19 | ivanov | cmp-undefined | start | accepted | null → declared | |
| 20 | ivanov | cmp-undefined | declare | rejected | declared → declared | `designation_filled` ложно (`designation = null`) |
| 21 | ivanov | cmp-custom | start | accepted | null → declared | |
| 22 | ivanov | cmp-custom | declare | accepted | declared → editing | |
| 23 | ivanov | cmp-custom | submit | accepted | editing → review_kb | масса 12.5 в диапазоне |
| 24 | petrov | cmp-custom | approve_kb | accepted | review_kb → review_to | |
| 25 | sokolova | cmp-custom | approve_to | accepted | review_to → suppliers | `tech_approved` |
| 26 | kuznetsov | cmp-custom | no_production | accepted | suppliers → requirements | **`not produced`** |
| 27 | kuznetsov | cmp-custom | supplier_refused | accepted | requirements → requirements | переход в себя |
| 28 | kuznetsov | cmp-custom | supplier_agreed | accepted | requirements → permission | `supplier_approved` |
| 29 | sidorov | cmp-custom | allow | accepted | permission → allowed | **вторая группа**: `not produced И supplier_approved` |
| 30 | sidorov | cmp-custom | confirm_allow | accepted | allowed → permission | **результат: `allowed`** |
| 31 | ivanov | cmp-explicit-null | start | accepted | null → declared | |
| 32 | ivanov | cmp-explicit-null | declare | accepted | declared → editing | |
| 33 | ivanov | cmp-explicit-null | submit | accepted | editing → review_kb | |
| 34 | petrov | cmp-explicit-null | approve_kb | accepted | review_kb → review_to | |
| 35 | sokolova | cmp-explicit-null | approve_to | accepted | review_to → suppliers | |
| 36 | kuznetsov | cmp-explicit-null | find_suppliers | rejected | suppliers → suppliers | `suppliers_count: null` → `has_suppliers` ложно |
| 37 | ivanov | itm-1 | start | rejected | null → null | нет шаблона для класса `item` (точное совпадение) |
| 38 | ivanov | cmp-1 | start | rejected | allowed → allowed | процесс уже запущен (повторный запуск) |

Итог: **29 принятых** и **9 отклонённых** команд, 38 записей журнала.

### 7.1. Фрагмент `logs/audit.jsonl`

```json
{"command":{"type":"start","user":"ivanov","object":"cmp-1"},"user":"ivanov","object":"cmp-1","state_before":null,"state_after":"declared","result":"accepted","reason":null}
{"command":{"type":"action","user":"petrov","object":"cmp-1","action":"submit"},"user":"petrov","object":"cmp-1","state_before":"editing","state_after":"editing","result":"rejected","reason":"требуется роль developer в состоянии editing"}
{"command":{"type":"action","user":"sidorov","object":"cmp-1","action":"allow"},"user":"sidorov","object":"cmp-1","state_before":"permission","state_after":"allowed","result":"accepted","reason":null}
{"command":{"type":"action","user":"kuznetsov","object":"cmp-explicit-null","action":"find_suppliers"},"user":"kuznetsov","object":"cmp-explicit-null","state_before":"suppliers","state_after":"suppliers","result":"rejected","reason":"условие перехода не выполнено"}
{"command":{"type":"start","user":"ivanov","object":"itm-1"},"user":"ivanov","object":"itm-1","state_before":null,"state_after":null,"result":"rejected","reason":"нет шаблона процесса для класса item"}
```

Точные тексты `reason` спецификацией не фиксируются (кроме требований «понятно» и «непусто»); тесты проверяют `result`, `state_before`, `state_after` и непустой `reason` у отказов.

### 7.2. Запуск

```bash
mvn clean compile
mvn exec:java                                   # выполняет config/demo.yaml, пишет logs/audit.jsonl
mvn exec:java -Dexec.args="start ivanov cmp-1"  # одна команда из argv
mvn test
```

Отдельные команды из argv позволяют продемонстрировать любой шаг вручную; демонстрация из `demo.yaml` воспроизводима и не содержит предметных данных в Java-коде.

---

## 8. Обязательные тестовые сценарии (для `tester-qa`)

| ID | Сценарий | Вход | Ожидание |
|---|---|---|---|
| T1 | Основной маршрут до результата | `demo.yaml` №1–15 (`cmp-1`) | итоговое состояние `allowed`; приняты команды №1,2,4,5,6,8–10,12,13,15; отклонены №3,7,11,14; 15 записей журнала |
| T2 | Возврат на предыдущий этап | №5 `return_kb`, а также `return_to` на `cmp-1`-подобном объекте | `review_kb → editing` (`review_to → editing`), состояние изменилось, запись `accepted` |
| T3 | Отказ по роли | №3 (petrov `submit` в `editing`), №7 (ivanov `approve_kb`), №11 (petrov `allow`) | `result = rejected`, `state_before == state_after`, состояние процесса не изменилось |
| T4 | Отказ по условию | №18 (`cmp-heavy` `submit`), №20 (`cmp-undefined` `declare`), №36 (`cmp-explicit-null` `find_suppliers`) | `rejected`, состояние не изменилось, `reason` непустой |
| T5 | Наследование и переопределение | `cmp-heavy` (`mass 320`), `itm-1` | 320 вне диапазона `component` (≤250), но в диапазоне `item` (≤1000) → `submit` отклонён; `itm-1` не имеет шаблона → `start` отклонён |
| T6 | `default` и явный `null` | `cmp-undefined`, `cmp-explicit-null` | `cmp-undefined`: `mass = 0.5`, `is_produced = "no"`, `designation = null`; `cmp-explicit-null`: `suppliers_count = null` (не 0) |
| T7 | Предикат класса | `cmp-1` на переходе `declare` | `is_item` истинен для `component` (подкласс `item`) → переход выполнен |
| T8 | Повторный запуск | №38 | `rejected`, `state_before == state_after == allowed` |
| T9 | Неоднозначный переход (опционально) | тестовый YAML с двумя переходами, чьи условия истинны | `result = error`, состояние не изменилось |
| T10 | Журнал | все команды | на каждую команду ровно одна строка JSONL; поля `command`, `user`, `object`, `state_before`, `state_after`, `result`, `reason`; файл парсится Jackson; `MemoryLog.entries().size()` равно числу команд |

Тесты используют `MemoryLog` (без файла) и `JsonLinesLog` с временным файлом (`@TempDir`); состояние процесса проверяется через `ProcessEngine.stateOf(...)`.

---

## 9. Трассировка требований задания

| Пункт задания | Где реализовано |
|---|---|
| §2.1 классы, параметры, `min`/`max`/`default` | `config/classes.yaml`, `Param`, `ObjectClass` |
| §2.1 наследование (`parent`, переопределение) | `ClassRegistry.params`, `isInstanceOf`; `mass` у `component` |
| §2.1 `default` только для пропущенных полей | `ConfigurationLoader` (`containsKey` → `null` сохраняется) |
| §2.1 пользователи и роли, «достаточно одной роли» | `User`, `UserDirectory`, `User.hasAnyRole` |
| §2.1 один шаблон на класс, точное совпадение `class` | `TemplateCatalog`, `ProcessEngine.start` (шаг 3) |
| §2.1 одно начальное состояние, роли состояний | `StateMachine.initialState`, `State.roles` |
| §2.2 операторы `filled`, `=`, `!=`, `<`, `<=`, `>`, `>=`, `in_range` | `ParamPredicate` (§5.2) |
| §2.2 предикат класса | `ClassPredicate` + `ClassRegistry.isInstanceOf` |
| §2.2 ДНФ, `not`, переход без условия | `ConditionCompiler`, `Or`/`And`/`Not`/`Always` |
| §2.2 незаданное значение → `false` | `ParamPredicate.eval` (проверка `null` первой) |
| §2.3 `start` и `action`, причины отказа | `StartCommand`, `ActionCommand`, `ProcessEngine` |
| §2.3 неоднозначность → ошибка, состояние не меняется | `AmbiguousTransitionException` (шаг 7 `act`) |
| §2.4 запись каждой команды, JSONL, поля | `ProcessService.send`, `AuditEntry`, `JsonLinesLog` |
| §2.4 отказ не меняет состояние | единственная мутация — `ProcessInstance.moveTo` |
| §3 вариант 1, роли по этапам, И/ИЛИ/`not`/диапазон | §2.1–§2.5, `config/process.yaml` |
| §5 паттерны: Type Object, FSM, Interpreter, Command, Strategy*, DI | §5.1, §6 (`*` Strategy не требуется без составности) |
| §5.6 единая точка логирования, внедрение `AuditLog` | `ProcessService(engine, auditLog)`, `MemoryLog` в тестах |

---

## 10. Границы реализации и принятые решения

1. **Только наследование.** Составность, пути `состав.параметр`, `quantity_min`/`quantity_max` и агрегаторы не реализуются (§2.2 задания: «при выборе наследования без составности пути и агрегаторы не требуются»). Если в конфигурации встретится `aggregate` или путь с точкой, загрузчик обязан выдать **понятную ошибку** `ConfigurationException`, а не молча применить другой алгоритм (§2.1).
2. **Конечных состояний нет** — так на рис. 1: `allowed` и `forbidden` имеют исходящие переходы подтверждения. Результат процесса — одно из этих состояний. Правило «из конечного состояния действия не выполняются» реализуется общим кодом (`State.final`) и в этой конфигурации не активируется.
3. **Строки вместо булевых значений.** Типы параметров ограничены `integer|decimal|string` (§2.1), поэтому признаки заданы строками `"yes"`/`"no"`. Значения **обязательно заключать в кавычки**: в YAML 1.1 (`no`, `yes`, `on`, `off`) без кавычек превращаются в булевы.
4. **Диапазон `mass` у подкласса — 250, а не 1000.** Это осознанная демонстрация переопределения: объект `cmp-heavy` (320 кг) проходит проверку для `item`, но не проходит для `component`.
5. **`allow` и `forbid` — дополнения по де Моргану**, поэтому неоднозначности нет; механизм её обнаружения всё равно реализуется и покрывается отдельным (необязательным) тестом.
6. **Порядок диагностики** зафиксирован в §5.4 для воспроизводимости тестов; задание порядок не регламентирует.
7. **Журнал** перезаписывается при старте приложения; восстановление процессов из журнала не выполняется (§2.4).
8. **Сценарий демонстрации — данные** (`config/demo.yaml`), а не код: в `Main` нет идентификаторов варианта.
9. **Без сторонних логгеров** (SLF4J/Logback): журнал — собственная реализация `AuditLog` на Jackson.

---

## 11. Итерация 2: целевая архитектура

### 11.0. Статус ревизии этапа 0 (2026-12-02)

Этап 0 принят; таблица фиксирует **фактическое** состояние кода, чтобы план не принимался
за реализацию (правило `AGENTS.md` §1.3).

| Компонент | Фактический статус | Чем подтверждено |
|---|---|---|
| Ядро `config/type/fsm/expr/command/audit/user/error` | **реализовано** | `mvn clean test` — 6 тестовых классов, 48 тестов, 0 падений |
| CLI `ru.etu.mopis.Main` | **реализовано** | `mvn exec:java` — 38 команд, 29 `accepted`, 9 `rejected`, 38 строк `logs/audit.jsonl` |
| `auth`, `service`, `ui` | **реализованы** (этапы 1–2) | `src/main/java/ru/etu/mopis/{auth,service,ui}`, presenter- и smoke-тесты |
| `configeditor` | **реализован** (этап 3) | `src/main/java/ru/etu/mopis/configeditor`, `DraftRoundTripTest`, `AtomicSaveTest`, `ConfigEditorToAppTest` |
| Тесты T1–T10 | **реализованы** | `AmbiguousTransitionTest`, `AuditLogTest`, `DnfConditionTest`, `InheritanceAndValuesTest`, `MainRouteTest`, `RoleRejectionTest` |
| `src/test/resources/configs/` | **отсутствует** | временные конфигурации создаются через `@TempDir` и `TestHarness.copyStandardConfig` |
| `config/users.yaml` | **без `password_hash`** | GUI-вход невозможен до появления хешей (задачи 1.1.6 и 3.2.4) |

**Расхождения «документ ↔ код», устранённые ревизией:**

1. `ProcessEngine.stateOf` возвращает `String` (nullable), а не `Optional<String>`; диаграмма §6.1 исправлена.
2. `ObjectRepository` сейчас **неизменяемый** (`unmodifiableMap`); управляемые мутации — работа этапа 1, а не текущая реализация.
3. `ProcessInstance` **не хранит `User`**; удаление пользователя не меняет состояние процессов, но делает его будущие команды невозможными.
4. `ConfigurationLoader` не проверяет существование `predicates[].parameter` у класса шаблона: при вычислении такой предикат просто ложен. Проверка обязательна в `DraftValidator`, а не в текущем загрузчике.
5. `AuditLog` — функциональный интерфейс без `close()`, хотя `JsonLinesLog` уже реализует `AutoCloseable`; для корректного закрытия нужен аддитивный `default void close()`.
6. `ObjectPersistence` не может валидировать один `objects.yaml` через `ConfigurationLoader` — загрузчику нужны все 4 файла; во временный каталог копируются остальные три (см. §13.3).
7. `ObjectStore`, `ActionPreviewService`, `ConfigurationWriter` не существуют и не должны появляться как дубли: предпросмотр — один источник в `ProcessEngine`, общий `YamlScalars` — в `config`, `AuditRow` — в `ui.audit` (решения §11.7).

### 11.1. Два приложения и их границы

| Приложение | Точка входа | Назначение | Зависит от |
|---|---|---|---|
| **Основное** | `ru.etu.mopis.ui.Launcher` | вход, работа с объектами, запуск и исполнение процессов, журнал, схема состояний | ядро, `auth`, `service` |
| **Редактор конфигурации** | `ru.etu.mopis.configeditor.ConfigEditorLauncher` | создание/открытие/проверка/сохранение 4 YAML-файлов | `config` (загрузчик), собственные draft/writer/validator |
| **CLI** | `ru.etu.mopis.Main` | прежняя демонстрация из `demo.yaml`/argv | ядро |

Оба Swing-приложения — **тонкие клиенты**: бизнес-правила (состояния, роли, условия,
наследование, `default`/`null`) остаются в ядре и конфигурации. Редактор не исполняет
процессы, основное приложение не редактирует YAML (кроме сохранения объектов).

### 11.2. Слои

```mermaid
flowchart TB
    subgraph UI["Представление (Swing)"]
        MainUI["ui.*<br/>Launcher, MainFrame, диалоги, панели"]
        EditorUI["configeditor.*<br/>ConfigEditorFrame, вкладки"]
    end
    subgraph APP["Прикладные сервисы"]
        Auth["auth.*<br/>PasswordHasher, Authenticator, Session"]
        ObjSvc["service.*<br/>ObjectService, ObjectPersistence"]
        Preview["service.* / fsm.*<br/>ActionPreview"]
        Draft["configeditor.draft / yaml / validate<br/>черновик, writer, validator"]
    end
    subgraph CORE["Ядро (без Swing)"]
        Cfg["config.*"]
        Type["type.*"]
        Fsm["fsm.*"]
        Expr["expr.*"]
        Cmd["command.*"]
        Audit["audit.*"]
        User["user.*"]
        Err["error.*"]
    end
    MainUI --> Auth
    MainUI --> ObjSvc
    MainUI --> Preview
    MainUI --> Cmd
    MainUI --> Audit
    MainUI --> Cfg
    EditorUI --> Draft
    Draft --> Cfg
    Auth --> User
    ObjSvc --> Type
    Preview --> Fsm
    Cfg --> Type
    Cfg --> Fsm
    Cfg --> Expr
    Cfg --> User
    Cmd --> Fsm
    Cmd --> Audit
    Fsm --> Expr
```

Правила зависимостей:

- `ui` и `configeditor` **не импортируют** друг друга.
- Ядро не импортирует `javax.swing`, `java.awt` (кроме `java.awt.*`-независимых типов,
  если появятся; в ядре их быть не должно) и не знает о файловых диалогах.
- `configeditor.yaml` зависит от Jackson и draft-модели, но не от runtime `StateMachine`.
- `service` может зависеть от ядра и `auth`, но не от Swing.

### 11.3. Новые пакеты и классы

| Пакет | Классы (план) | Ответственность |
|---|---|---|
| `ru.etu.mopis.auth` | `PasswordHash`, `PasswordHasher`, `Authenticator`, `AuthResult`, `AuthStatus`, `Session`, `SessionService`, `AuthorizationService`, `AuthException` | хеширование, вход, сессия, проверки для UI |
| `ru.etu.mopis.service` | `ObjectService`, `ObjectPersistence`, `ObjectValidationException`, `ObjectChangeListener` | CRUD объектов, сохранение, события изменения; предпросмотр — в `fsm` |
| `ru.etu.mopis.audit` | `TeeAuditLog` (дополнение), `AuditLog.close()` (аддитивно) | журнал для UI (файл + память), закрытие ресурсов |
| `ru.etu.mopis.config` | `YamlScalars` (общий помощник записи скаляров) | единое цитирование YAML для persistence и редактора |
| `ru.etu.mopis.fsm` | `ActionPreview`, `StartAvailability` (дополнение), `ProcessEngine.previewActions`, `ProcessEngine.previewStart` | предпросмотр без мутаций; единственный источник истины для UI |
| `ru.etu.mopis.ui` | `Launcher`, `AppContext`, `main.*`, `login.*`, `objects.*`, `process.*`, `audit.*` (`AuditRow`), `graph.*`, `common.*` (`ConditionFormatter`) | основное Swing-приложение |
| `ru.etu.mopis.configeditor` | `ConfigEditorLauncher`, `ConfigEditorController`, `draft.*`, `yaml.*`, `validate.*`, `classes.*`, `objects.*`, `users.*`, `process.*`, `common.*` | редактор конфигурации |

### 11.4. Поток команды в UI

```text
Пользователь нажимает действие
   ↓ (EDT)
ProcessPresenter выбирает объект/действие
   ↓
SessionService.currentUser() → User
   ↓
CommandMessage.action(user.id(), objectId, actionId)
   ↓
ProcessService.send(message)        ← единственная точка исполнения и аудита
   ↓
ProcessEngine.act(...)              ← проверки, ДНФ, единственная мутация
   ↓
CommandResult
   ↓
TeeAuditLog (JsonLinesLog + MemoryLog)
   ↓
ProcessPresenter обновляет состояние, действия, журнал, граф, статус
```

Предпросмотр (`ProcessEngine.previewActions`) вызывается **до** нажатия и не участвует
в исполнении. Он использует тех же кандидатов и те же выражения, что `act`, но не вызывает
`moveTo`.

### 11.5. Обратная совместимость

- `Main` и CLI не меняют формат команд и журнала.
- `ConfigurationLoader` игнорирует новые необязательные поля (`password_hash`), пока
  `UserDirectory` не начнёт их читать; после — поле остаётся необязательным.
- `ObjectRepository` расширяется аддитивно (`add/replace/remove`), существующие вызовы
  `require/find/all` сохраняются.
- `ProcessEngine.act/start` сохраняют порядок диагностики §5.4.
- `User`/`UserDirectory` сохраняют `roles`, `hasAnyRole`; пароль — отдельное необязательное
  поле `PasswordHash` (не строка), `toString` его не раскрывает.
- `AuditLog` остаётся функциональным интерфейсом; добавляется `default void close() {}`,
  `TeeAuditLog` — декоратор, делегирующий `write`/`close`.

### 11.6. Что запрещено

- Хранить текущее состояние процесса в `StateMachine`, UI-модели или сессии.
- Вызывать `ProcessEngine.start/act` из вьюх/презентеров напрямую.
- Дублировать проверку ролей/условий в UI как «источник истины».
- Хардкодить идентификаторы варианта 1 в Java.
- Писать YAML вручную конкатенацией строк без экранирования.
- Хранить пароль/хеш в журнале, `toString`, исключениях, UI-моделях.

### 11.7. Решения ревизии 0 (ADR, 2026-12-02)

Формат: контекст → решение → альтернативы → последствия.

1. **Единственный источник предпросмотра.**
   *Контекст:* §12.4 (`AuthorizationService.availability`) и §14.2 (`ProcessEngine.previewActions`)
   описывали одну и ту же проверку в двух местах.
   *Решение:* `ProcessEngine` владеет `previewActions`/`previewStart`; `AuthorizationService`
   только делегирует им и не содержит второй копии условий/ролей.
   *Альтернатива:* два независимых сервиса — отклонена (риск расхождения).
   *Последствия:* `ActionAvailability` не вводится; UI использует `ActionPreview` и
   `StartAvailability`; тест `ActionPreviewMatchesActTest` обязателен.

2. **`ObjectRepository` мутирует тот же экземпляр.**
   *Контекст:* `ProcessEngine` хранит ссылку на репозиторий; замена экземпляра сделала бы
   движок слепым к изменениям.
   *Решение:* `add/replace/remove` меняют внутреннюю карту существующего `ObjectRepository`;
   `all()` возвращает снимок. `Obj` остаётся неизменяемым: `update` создаёт новый `Obj` и
   вызывает `replace`.
   *Альтернатива:* новый репозиторий + пересоздание движка — отклонена (теряются процессы).
   *Последствия:* мутации только через `ObjectService`; тест `ObjectRepositoryMutationTest`.

3. **Без `ObjectStore`.**
   *Контекст:* план содержал `ObjectStore` и `ObjectStoreListener`, но не описывал их API;
   `ObjectService` уже является фасадом CRUD.
   *Решение:* слушатели (`ObjectChangeListener`: created/updated/deleted) живут в
   `ObjectService`; отдельный `ObjectStore` не создаётся.
   *Альтернатива:* observable-обёртка репозитория — отклонена (лишний слой).
   *Последствия:* тест `ObjectServiceListenerTest`; правки `docs/development-plan.md` §1.2.

4. **Общий `YamlScalars` в `config`.**
   *Контекст:* `ObjectPersistence` и `DraftYamlWriter` должны одинаково цитировать `yes/no`,
   числа-строки, пустые строки и `null`; `config/ConfigurationWriter` в плане не существовал.
   *Решение:* `ru.etu.mopis.config.YamlScalars` — чистая утилита без Swing и без draft-модели;
   её используют оба writer'а.
   *Альтернатива:* дублирование правил — отклонена.
   *Последствия:* `configeditor.yaml` зависит от `config`; тест `YamlScalarsTest`.

5. **`AuditRow` — представление, а не ядро.**
   *Контекст:* в §11.3 `AuditRow` попадал в `audit`, хотя это view-model журнала.
   *Решение:* `ui.audit.AuditRow`; `audit` остаётся свободным от форматирования для UI.
   *Последствия:* `AuditTableModel`/`AuditPresenter` работают с `AuditRow`; `AuditEntry` не меняется.

6. **Закрытие журнала.**
   *Решение:* в `AuditLog` добавляется `default void close() {}`; `JsonLinesLog` закрывает
   writer, `TeeAuditLog` закрывает делегаты. `AppContext implements AutoCloseable`.
   *Последствия:* функциональный интерфейс сохраняется; `MemoryLog.close()` — no-op.

7. **Результат входа различает «нет пароля» и «неверный пароль».**
   *Контекст:* `Optional<User>` не позволял UI показать требуемое ui-spec сообщение.
   *Решение:* `Authenticator.authenticate` возвращает `AuthResult(AuthStatus, User)` со
   статусами `OK`, `INVALID`, `NO_PASSWORD`, `UNKNOWN`; UI показывает `UNKNOWN` как `INVALID`.
   Для неизвестного пользователя выполняется фиктивный `verify`, чтобы не раскрывать
   существование по времени.
   *Последствия:* `AuthenticatorTest` проверяет все статусы; `SecretLeakTest` — отсутствие утечек.

8. **Список пользователей не является секретом.**
   *Контекст:* ui-spec §3.2 требует `JComboBox` пользователей, а §12.5 запрещал раскрывать
   существование пользователя.
   *Решение:* в учебном приложении список пользователей виден; парольная ошибка остаётся
   общей, verify — constant-time и с фиктивным хешем для неизвестного id.
   *Последствия:* §12.5 и `docs/testing.md` §8 уточнены.

9. **Пароль хешируется при вводе, а не при сохранении.**
   *Контекст:* хранение открытого пароля в черновике до save противоречит §12.5.
   *Решение:* диалог пароля вызывает `PasswordHasher.hash` сразу (в фоне), хранит только
   `PasswordHash`, `char[]` обнуляет; `DraftYamlWriter` пишет готовый PHC-хеш.
   *Последствия:* политика длины проверяется до хеширования; `DraftValidator` проверяет формат
   хеша; `SecretLeakTest` проверяет черновик.

10. **Демо-пароль для этапа 2.**
    *Контекст:* редактор появляется только на этапе 3, а GUI-вход нужен уже на этапе 2;
    `config/users.yaml` не содержит хешей, открытый пароль в репозитории запрещён.
    *Решение:* этап 1 добавляет dev-утилиту `PasswordHashCli` (чтение пароля без эха, вывод PHC);
    разработчик один раз генерирует хеш и вставляет его в `config/users.yaml`. Для автотестов
    используется тестовая фикстура с известным паролем. Этап 3 даёт штатный диалог задания пароля.
    *Альтернатива:* коммитить открытый демо-пароль — отклонена (`AGENTS.md` §8).
    *Последствия:* ручной сценарий §8 начинается с шага генерации хеша.

11. **Перезагрузка конфигурации создаёт новый контекст.**
    *Контекст:* `ProcessInstance` ссылается на `processId/classId`; при смене модели старые
    экземпляры могут стать несовместимыми.
    *Решение:* «Открыть конфигурацию» = новый `AppContext` + новый `MainFrame`; если есть
    запущенные процессы, пользователь подтверждает их потерю. Журнал новой сессии — новый файл.
    *Последствия:* `ConfigReloadTest`; UI не пытается «починить» процессы.

12. **Время в журнале — только UI.**
    *Контекст:* формат `AuditEntry`/JSONL фиксирован и не содержит времени.
    *Решение:* `AuditRow` получает `receivedAt` от `Clock` в `AuditPresenter` при первом
    отображении записи; в файл время не пишется.
    *Последствия:* `AuditRowTest` с фиксированными часами; JSONL не меняется.

13. **`extra` на всех узлах черновика.**
    *Контекст:* §15.1 описывал `extra` только у параметра и предиката, хотя неизвестные поля
    могут быть у класса, объекта, пользователя, состояния, действия, перехода, шаблона и корня.
    *Решение:* `Map<String,Object> extra` есть у каждого draft-узла и у `ConfigurationDraft`.
    *Последствия:* writer сохраняет их, validator выдаёт предупреждение; `ExtraFieldsRoundTripTest`.

14. **YAML 1.1-булевы значения в строковых полях — ошибка редактора.**
    *Контекст:* `yes/no/on/off` без кавычек Jackson читает как `Boolean`, и runtime-значение
    станет `"true"/"false"`, а не `"yes"/"no"`.
    *Решение:* `DraftValidator` считает `Boolean` в строковом параметре/значении ошибкой с
    подсказкой «заключите в кавычки»; writer всегда цитирует такие строки.
    *Последствия:* `YamlBooleanValidationTest`; `YamlScalars` покрывает векторы.

15. **Кнопки «Открыть редактор» в основном приложении нет.**
    *Контекст:* §11.2 запрещает `ui` импортировать `configeditor`, а ui-spec §7 предлагал кнопку.
    *Решение:* диалог ошибки показывает путь к файлу и текст «Откройте редактор конфигурации»
    без прямого запуска.
    *Последствия:* слои не нарушаются; E13 проверяет интеграцию через файловую систему, не через импорт.

16. **Атомарность 4 файлов — через staging + backup + rollback.**
    *Контекст:* один `ATOMIC_MOVE` не покрывает четыре файла.
    *Решение:* запись в `target/config-staging-<uuid>/`; проверка загрузчиком; backup старых
    файлов; последовательный `ATOMIC_MOVE`; при ошибке — восстановление всех файлов из backup.
    *Последствия:* `AtomicSaveTest`/`SaveRollbackTest`; частичная конфигурация не остаётся.

---

## 12. Авторизация и сессия

### 12.1. Расширение `users.yaml`

```yaml
roles:
  - id: developer
    title: Разработчик

users:
  - id: ivanov
    name: Иванов И. И.
    roles: [developer]
    password_hash: "pbkdf2-sha256$120000$<base64-salt>$<base64-hash>"
```

| Поле | Обяз. | Правило |
|---|---|---|
| `users[].password_hash` | нет | PHC-строка; отсутствие → GUI-вход запрещён, CLI работает |
| формат | — | `pbkdf2-sha256$<iterations>$<salt-b64>$<hash-b64>` |
| `iterations` | — | целое `1000 ≤ n ≤ 1_000_000`; по умолчанию 120000; больше предела → `ConfigurationException` (защита от CPU-DoS) |
| `salt` | — | ровно 16 случайных байт, Base64 без padding |
| `hash` | — | ровно 32 байта PBKDF2WithHmacSHA256, Base64 без padding |

Правила загрузки:

- хеш не логируется и не включается в `User.toString`;
- неверный формат → `ConfigurationException` с id пользователя (fail-fast); проверка через
  `PasswordHash.parse` (алгоритм, итерации, длины);
- дубли пользователей/ролей запрещены (как раньше);
- роли пользователя проверяются по справочнику;
- отсутствие `password_hash` допустимо; `User.passwordHash()` возвращает `Optional<PasswordHash>`.

### 12.2. Хеширование

```java
// ru.etu.mopis.auth
public record PasswordHash(String algorithm, int iterations, byte[] salt, byte[] hash) {
    public String toPhc();
    public static PasswordHash parse(String phc); // неверный формат → AuthException
}

public final class PasswordHasher {
    public static final int DEFAULT_ITERATIONS = 120_000;
    public PasswordHasher();                              // SecureRandom
    public PasswordHasher(int iterations);                // для тестов
    public PasswordHash hash(char[] password);            // случайная соль
    public PasswordHash hash(char[] password, byte[] salt, int iterations);
    public boolean verify(char[] password, PasswordHash stored); // constant-time
}
```

- `SecureRandom` для соли; `SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")`.
- `MessageDigest.isEqual` для сравнения байтов; при неверном пароле/формате — `false`, без исключения.
- `char[]` обнуляется вызывающим кодом в `finally`; `String` пароля не создаётся.
- Итерации по умолчанию — 120000; в тестах — 1000 (инъекция параметра).
- `PasswordHash` — неизменяемый record; `toString` маскирует хеш и соль; `equals` не используется для проверки пароля.
- `PasswordHash.parse` проверяет алгоритм, границы итераций и длины соли/хеша; неизвестный алгоритм → `AuthException`.
- `PasswordHasher` не навязывает политику длины пароля: её проверяет редактор до хеширования (§15.3).

### 12.3. Вход и сессия

```mermaid
sequenceDiagram
    actor U as Пользователь
    participant L as LoginDialog
    participant P as LoginPresenter
    participant A as Authenticator
    participant H as PasswordHasher
    participant S as SessionService
    U->>L: id + пароль
    L->>P: onSubmit(userId, password)
    P->>A: authenticate(userId, password)
    A->>H: verify(password, stored)
    H-->>A: true/false
    A-->>P: AuthResult(status, user)
    alt status = OK
        P->>S: open(user)
        S-->>P: Session
        P-->>L: success(session)
    else NO_PASSWORD
        P-->>L: error("Для пользователя не задан пароль…")
    else INVALID / UNKNOWN
        P-->>L: error("Неверный пользователь или пароль")
    end
```

```java
public enum AuthStatus { OK, INVALID, NO_PASSWORD, UNKNOWN }

public record AuthResult(AuthStatus status, User user) {
    public boolean ok();
    public static AuthResult ok(User user);
    public static AuthResult failure(AuthStatus status);
}

public final class Authenticator {
    public AuthResult authenticate(String userId, char[] password);
}

public record Session(User user, Instant startedAt, String sessionId) {}

public final class SessionService {
    public SessionService(Clock clock, Supplier<UUID> idGenerator);
    public Session open(User user);
    public Optional<Session> current();
    public Session requireCurrent() throws AuthException; // "требуется вход"
    public void logout();
    public void addListener(SessionListener listener);
    public void removeListener(SessionListener listener);
}
```

- `Session` — record: `User user`, `Instant startedAt`, `String sessionId` (UUID).
- `SessionService` хранит текущую сессию, уведомляет слушателей (`onSessionChanged`/`onLogout`),
  `logout()` очищает. Слушатели вызываются на EDT; сервис не создаёт потоков.
- Команды UI формируются только при наличии сессии; иначе `AuthException` до вызова движка.
- Смена пользователя = `logout()` + новый `LoginDialog`; состояние процессов в памяти
  сохраняется (это не перезапуск приложения). `MainFrame` переиспользуется, выбор/фильтры
  сбрасываются.
- Таймаут сессии в этой итерации не обязателен; если добавляется — настраиваемый и
  тестируемый, без обязательного фонового потока.
- **Блокировка перебора:** после 5 неудачных попыток подряд `LoginPresenter` запускает
  задержку 2 с через инъецируемый `Scheduler`/`Timer` (не `Thread.sleep` на EDT) и сбрасывает
  счётчик; успешный вход и смена пользователя сбрасывают счётчик. Тест использует фейковый
  планировщик.
- `AuthResult.UNKNOWN` не показывается пользователю отдельно: UI отображает общий текст
  «Неверный пользователь или пароль». Для неизвестного id `Authenticator` всё равно выполняет
  фиктивный `verify` с заранее сгенерированным хешем, чтобы время ответа не зависело от
  существования пользователя.

### 12.4. Авторизация операций

`AuthorizationService` — **тонкий фасад для UI**, не замена движку и не второй источник истины:

```java
StartAvailability canStart(User user, String objectId);       // delegates ProcessEngine.previewStart
List<ActionPreview> availableActions(User user, String objectId); // = ProcessEngine.previewActions
ActionPreview availability(User user, String objectId, String actionId); // выбор из previewActions
```

- `ProcessEngine.previewStart` проверяет: пользователь существует, объект существует, шаблон
  есть для **точного** класса, роль в `create_roles`, процесс не запущен. Возвращает
  `StartAvailability(boolean allowed, String reason)`; при успехе `reason = null`.
- `ProcessEngine.previewActions` — единственная реализация проверок роли/кандидатов/условий
  (см. §14.2). `AuthorizationService` **не дублирует** `transitionsFrom`, `Expression.eval`
  или `State.roles`.
- Окончательное решение — `ProcessEngine.act`; расхождение `ActionPreview.executable()` и
  результата `act` — дефект (тест `ActionPreviewMatchesActTest`).
- UI не показывает действие, которого нет в шаблоне; недоступное по роли/условию показывает
  disabled с причиной из preview.
- `AuthException("требуется вход")` бросается до вызова сервиса, если сессии нет; это
  проверяет presenter, а не движок.

### 12.5. Инварианты безопасности

1. Пароль не хранится и не передаётся в `CommandMessage`; в черновике редактора — только `PasswordHash`.
2. Хеш/соль не попадают в журнал, исключения, `toString`, UI-таблицы.
3. Сравнение — constant-time; для неизвестного пользователя выполняется фиктивный verify;
   сообщение об ошибке входа общее. Список пользователей в `JComboBox` не считается секретом
   (осознанное решение §11.7 п. 8); парольная проверка при этом не раскрывает, существует ли id.
4. Пользователь команды в GUI — из сессии; поле «пользователь» в UI отсутствует/read-only.
   В CLI пользователь по-прежнему задаётся в `CommandMessage` (совместимость).
5. Без `password_hash` GUI-вход запрещён; CLI-демонстрация — без изменений.
6. Роли проверяются движком; UI-скрытие — только UX.
7. Файлы конфигурации и объектов пишутся только в выбранный каталог внутри корня проекта;
   `..`, абсолютные пути вне корня и symlink-выход за корень отклоняются.
8. В журнал не пишутся значения параметров, помеченные как секретные. В этой конфигурации
   таких параметров нет; правило зарезервировано и не требует реализации в итерации 2.

### 12.6. Тесты

`PasswordHasherTest`, `PasswordHashTest`, `AuthenticatorTest`, `SessionServiceTest`,
`AuthorizationServiceTest`, `StartAvailabilityTest`, `SecretLeakTest`, `UserPasswordConfigTest`,
`LoginPresenterTest`, `PasswordHashCliTest` (или исключение утилиты, `docs/testing.md` §6).
Подробно — `docs/testing.md` §3.2.

---

## 13. Управление объектами

### 13.1. Модель и мутация

`ObjectRepository` остаётся фасадом для движка, но получает управляемые операции:

```java
public final class ObjectRepository {
    public Optional<Obj> find(String id);
    public Obj require(String id);
    public boolean contains(String id);
    public List<Obj> all();                 // неизменяемый снимок
    public void add(Obj obj);               // дубликат → IllegalArgumentException
    public void replace(Obj obj);           // отсутствует → IllegalArgumentException
    public void remove(String id);          // отсутствует → IllegalArgumentException
}
```

- Мутации — только через `ObjectService`; UI не вызывает `add/replace/remove` напрямую.
- Мутируется **тот же экземпляр** репозитория, который получил `ProcessEngine`; замена
  экземпляра запрещена, иначе движок перестанет видеть изменения.
- `Obj` остаётся неизменяемым: `ObjectService.update` создаёт новый `Obj` с тем же `id`/`classId`
  и вызывает `replace`. `ProcessInstance` ссылается на объект по id и не пересоздаётся.
- Потокобезопасность: мутации и команды выполняются на EDT; если появится фон —
  синхронизация/копирование на запись. В тестах — один поток.
- `all()` возвращает снимок в порядке вставки; UI может сортировать его независимо.

### 13.2. `ObjectService`

```java
public final class ObjectService {
    public ObjectService(ClassRegistry classes,
                         ObjectRepository repository,
                         ProcessEngine engine,
                         Clock clock);          // clock — для событий/аудита UI (если нужен)

    public Obj create(String classId, String id, Map<String, Object> values);
    public Obj update(String id, Map<String, Object> values); // classId не меняется
    public void delete(String id);
    public Obj duplicate(String id, String newId);
    public List<Obj> all();
    public void addListener(ObjectChangeListener listener);
    public void removeListener(ObjectChangeListener listener);
}
```

Нормализация значений:

1. `classId` существует, иначе `ObjectValidationException("неизвестный класс …")`.
2. `id` непустой, уникальный, соответствует `[A-Za-z0-9._-]{1,64}`.
3. Для каждого действующего параметра класса:
   - ключ **присутствует** → `param.coerce(value)` (включая `null`);
   - ключ **пропущен**, есть `default` → `effectiveDefault()`;
   - иначе → `null`.
4. Лишние ключи → `ObjectValidationException` (в отличие от загрузчика, который их игнорирует;
   UI должен ловить опечатки).
5. Границы `min/max` не проверяются; UI показывает предупреждение.
6. `update` заменяет набор значений целиком (семантика «форма содержит все поля»);
   `classId` у существующего объекта изменить нельзя (в сигнатуре его нет).
7. Ошибки — `ObjectValidationException` (RuntimeException) с понятным сообщением и, где
   возможно, именем поля; UI показывает их без закрытия диалога.
8. `duplicate` копирует `classId` и все действующие значения (включая `null`), требует новый
   уникальный `id`; исходный объект не меняется.
9. После успешной мутации `ObjectService` уведомляет `ObjectChangeListener`
   (`onCreated(Obj)`, `onUpdated(Obj old, Obj updated)`, `onDeleted(String id)`).
   Слушатели вызываются после изменения репозитория; исключение слушателя не откатывает
   уже выполненную мутацию, но логируется в `stderr` (не глотать).

Удаление:

- если `ProcessEngine.instanceOf(id).isPresent()` → отказ «нельзя удалить объект с запущенным
  процессом»; UI показывает причину.
- иначе объект удаляется из репозитория; запущенных процессов нет по определению.

### 13.3. Сохранение `objects.yaml`

`ObjectPersistence.save(Path configDir, ObjectRepository repository, Path projectRoot)`:

1. **Staging.** Создать `target/object-staging-<uuid>/` (внутри проекта) и скопировать туда
   `classes.yaml`, `users.yaml`, `process.yaml` из `configDir`; записать туда **все** объекты
   (не только изменённые) в `objects.yaml`.
2. **Проверка.** `ConfigurationLoader.load(stagingDir)` — загрузчик требует все 4 файла,
   поэтому одного `objects.yaml` недостаточно. Ошибка → исходные файлы не тронуты.
3. **Backup.** Скопировать текущий `objects.yaml` в
   `target/config-backup-<timestamp>/objects.yaml` (timestamp из инъецируемого `Clock`).
4. **Замена.** `Files.move(staging/objects.yaml, configDir/objects.yaml, ATOMIC_MOVE, REPLACE_EXISTING)`;
   при отсутствии атомарного перемещения — `REPLACE_EXISTING` после backup.
5. **Ошибка на любом шаге** → исходный `objects.yaml` не изменён, исключение с путём/причиной.
6. **Path traversal.** `configDir` и `projectRoot` нормализуются; `configDir` обязан быть
   внутри `projectRoot` (после `toAbsolutePath().normalize()`), иначе `ObjectValidationException`.
   Символические ссылки, выводящие за корень, отклоняются.

Формат — тот же, что у `DraftYamlWriter` (см. §15.2): строки `"yes"/"no"` в кавычках,
`null` — `null`, числа без потери точности. Для общих правил используется
`ru.etu.mopis.config.YamlScalars` (см. §11.7 п. 4).

> **Семантика.** Persistence пишет **действующие** значения: пропущенный `default` становится
> явным, пропущенное поле без `default` — `null`. Для runtime это эквивалентно; комментарии
> и порядок несемантических ключей исходного файла не сохраняются (принятое ограничение).
> Редакторский round-trip (§15.5) сохраняет черновик точнее, чем persistence.

### 13.4. Связь с UI

- `ObjectTableModel` — снимок `repository.all()` + состояние из `ProcessEngine.stateOf` и
  число доступных действий из `ProcessEngine.previewActions` для текущего пользователя
  (0, если процесса/сессии нет).
- `ObjectPresenter` вызывает `ObjectService`, затем обновляет модель и уведомляет слушателей;
  он не вызывает `ProcessEngine.start/act` и не мутирует репозиторий напрямую.
- `ObjectEditorPresenter` строит поля по `ClassRegistry.params(classId)`; origin параметра:
  `own` (объявлен в классе), `inherited` (в родителе), `overridden` (own + есть у родителя).
- После сохранения объект сразу доступен для запуска процесса; список объектов и карточка
  обновляются без перезагрузки конфигурации.
- Сохранение `objects.yaml` выполняется по снимку, взятому на EDT; запись/валидация — в
  `SwingWorker`, результат публикуется на EDT.

### 13.5. Тесты

`ObjectRepositoryMutationTest`, `ObjectServiceTest`, `ObjectServiceRunningProcessTest`,
`ObjectServiceListenerTest`, `ObjectPersistenceTest`, `ObjectServiceProcessTest` (влияние update
на предикаты), `ObjectPresenterTest`, `ObjectEditorPresenterTest`. Подробно — `docs/testing.md` §3.3.

---

## 14. Предпросмотр действий

### 14.1. Зачем

UI должен показать доступные действия, причины отказа и целевые состояния **до** выполнения.
Дублировать логику в презентере нельзя: это неизбежно разойдётся с движком.

### 14.2. API

```java
public record ActionPreview(
        String actionId,
        String title,
        boolean known,              // в списке preview всегда true; поле оставлено для UI-таблицы
        boolean roleAllowed,
        boolean conditionMatched,
        boolean ambiguous,
        String targetStateId,       // null, если перехода нет или он неоднозначен
        String reason) {            // null только при executable() == true
    public boolean executable();
}

public record StartAvailability(boolean allowed, String reason) {
    public static StartAvailability allowed();
    public static StartAvailability denied(String reason);
}

public List<ActionPreview> previewActions(User user, String objectId);
public StartAvailability previewStart(User user, String objectId);
```

`ProcessEngine.previewActions`:

1. Если процесса нет или состояние `final` → пустой список (запуск — отдельная операция).
2. Для каждого действия, у которого есть переходы из текущего состояния (действия без
   переходов в таблицу не попадают):
   - сначала роль по `State.roles`; если роль не разрешена — `roleAllowed=false`,
     `conditionMatched=false`, причина «требуется роль …», условия **не вычисляются**
     (как в `act`, который останавливается на роли);
   - кандидаты `transitionsFrom(state, action)`;
   - вычислить условия (те же `Transition.isApplicable`);
   - 0 совпадений → `conditionMatched=false`, причина «условие не выполнено»;
   - >1 → `ambiguous=true`, причина «неоднозначный переход»;
   - 1 → `targetStateId`, `executable=true`, `reason=null`.
3. `known=true` для всех элементов; действия, отсутствующие в шаблоне, не выводятся.
4. Не менять `ProcessInstance`, не писать в журнал, не бросать исключения на ожидаемых отказах.

`ProcessEngine.previewStart` повторяет проверки `start` в том же порядке (пользователь →
объект → точный шаблон → `create_roles` → процесс не запущен) и возвращает причину; `start`
остаётся единственным местом создания экземпляра.

**Приоритет причины** (обязателен для UI и для `ActionPreviewMatchesActTest`):
`роль` → `нет перехода` → `условие` → `неоднозначность`. Причина `null` только у `executable`.
Порядок совпадает с `ProcessEngine.act` §5.4.

### 14.3. Совпадение с `act`

- Оба метода используют один и тот же `StateMachine.transitionsFrom` и `Expression.eval`.
- `ActionPreview.executable()` должен быть `true` тогда и только тогда, когда
  `act` с теми же аргументами не бросит `CommandException` (при неизменном состоянии).
- Тест `ActionPreviewMatchesActTest` перебирает состояния/действия/пользователей и сравнивает.
  Для каждого действия используется **свежий** экземпляр движка/конфигурации (или откат
  состояния), иначе предыдущий `act` изменит состояние и сравнение станет ложным.
- `previewStart` проверяется отдельно `StartAvailabilityTest`: успех, нет шаблона, нет роли,
  повторный запуск, неизвестный объект; `start` не вызывается.

### 14.4. UI

- `ActionTableModel` показывает все действия, у которых есть переходы из текущего состояния;
  `allowed` = `executable`.
- Причина: роль / условие / неоднозначность / нет перехода (приоритет §14.2).
- Кнопка «Выполнить» disabled для `allowed=false`; кнопка «Запустить процесс» использует
  `StartAvailability` и показывает его причину.
- После `act` — пересчёт preview; после неудачного `act` — причина из `CommandResult`, но
  состояние и preview не меняются.

### 14.5. Тесты

`ActionPreviewTest`, `ActionPreviewMatchesActTest`, `StartAvailabilityTest`,
`ActionTableModelTest`, `ProcessPresenterTest`.

---

## 15. Редактор конфигурации

### 15.1. Черновик

`ConfigurationDraft` — изменяемая модель, независимая от runtime:

```text
ConfigurationDraft
├── List<ClassDraft>       (id, title, parentId, List<ParamDraft>, extra)
├── List<ObjectDraft>      (id, classId, Map<String,Object> values, extra)
├── List<RoleDraft>        (id, title, extra)
├── List<UserDraft>        (id, name, Set<String> roles, PasswordHash passwordHash, extra)
├── ProcessDraft           (id, title, classId, createRoles,
│                           List<ActionDraft>, List<PredicateDraft>,
│                           List<StateDraft>, List<TransitionDraft>, extra)
└── Map<String,Object> extra   // неизвестные ключи корня
```

- `ParamDraft`: `id`, `title`, `type`, `min`, `max`, `default`, `hasDefault`, `extra`.
- `PredicateDraft`: `id`, `parameter` или `classId`, `operator`, `value`, `extra`.
- `TransitionDraft`: `from`, `action`, `to`, `List<List<PredicateRef>> condition`,
  где `PredicateRef` = `id` + `negated`.
- `extra` — неизвестные YAML-поля **каждого** узла; writer сохраняет их после известных полей,
  validator выдаёт предупреждение. Это единственный способ не потерять данные без ошибки.
- `UserDraft.passwordHash` — только PHC-хеш; открытый пароль в черновике не хранится.
  `null` означает «пароль не задан»; writer тогда не пишет `password_hash`.
- Порядок списков сохраняется (YAML-порядок = порядок UI).
- Dirty-state хранится в `ConfigEditorController` (или в `ConfigurationDraft` флагом
  `dirty`/`markClean`), а не в Swing-компонентах.

### 15.2. Чтение и запись

| Класс | Ответственность |
|---|---|
| `DraftYamlReader` | 4 YAML → `ConfigurationDraft`; понятные ошибки с путём; `default: null` отличается от отсутствия |
| `DraftYamlWriter` | `ConfigurationDraft` → 4 YAML; стабильный порядок, кавычки |
| `config.YamlScalars` | общая сериализация скаляров: строки, числа, `null`, YAML-1.1-опасные значения |
| `DraftValidator` | структурная и семантическая проверка |
| `ConfigurationDraftService` | load/save/validate, temp-dir, atomic move, backup |

Файлы и ключи (жёстко зафиксировано):

| Файл | Верхний уровень |
|---|---|
| `classes.yaml` | `classes` |
| `objects.yaml` | `objects` |
| `users.yaml` | `roles`, `users` |
| `process.yaml` | `process`, `title`, `class`, `create_roles`, `actions`, `predicates`, `states`, `transitions` |

`demo.yaml` редактор **не** читает и не пишет; он остаётся ручным/генерируемым отдельно.

`DraftYamlWriter` обязан:

- писать ключи в порядке, указанном выше, и сохранять порядок элементов списков;
- цитировать строки `yes`, `no`, `on`, `off`, `true`, `false`, `null`, числа-строки,
  пустые строки, строки с ведущими/хвостовыми пробелами, а также значения с `:`, `#`,
  `-`, `?`, `{`, `}`, `[`, `]`, `,`, `&`, `*`, `!`, `|`, `>`, `'`, `"`, `%`, `@`, `` ` ``;
  остальные строки пишутся открыто — реализация `config.YamlScalars.quoteIfNeeded`
  (`quote` принудительно используется для `password_hash` и ключей);
- всегда цитировать `password_hash` и любые значения, похожие на PHC/Base64;
- **не писать** `default`, если `hasDefault=false`; `default: null` писать только при
  явном `hasDefault=true` с `null` (такой default не подставляется, но и не теряется);
- писать `password_hash` только если `PasswordHash != null`;
- писать неизвестные поля (`extra`) после известных, сохраняя скалярные типы;
- не использовать якоря/алиасы и многострочные блоки без необходимости;
- после записи проходить self-check: `DraftYamlReader` читает результат и сравнивает
  скаляры; расхождение — ошибка сохранения (защита от `yes/no`).

### 15.3. Валидация

| Правило | Уровень |
|---|---|
| обязательные поля (`id`, `title`, `type`, `class`, роли) | ошибка |
| уникальность id классов/параметров/объектов/ролей/пользователей/действий/предикатов/состояний | ошибка |
| `parent` существует, не сам себя, без циклов | ошибка |
| переопределение параметра сохраняет тип | ошибка |
| `min <= max`, числовые границы только у чисел | ошибка |
| `default` приводится к типу | ошибка |
| `class` объекта существует | ошибка |
| `objects[].values` содержит только действующие параметры класса; значения приводятся к типу | ошибка |
| `users[].roles` непуст и существует | ошибка |
| `password_hash` (если задан) соответствует PHC и проходит `PasswordHash.parse` | ошибка |
| новый пароль (до хеширования) — не короче 8 символов | ошибка |
| `create_roles` существует и непуст | ошибка |
| `states[].roles` существует; для **неконечных** состояний непуст, для `final` может быть пустым | ошибка |
| ровно одно `initial: true` | ошибка |
| не более одного шаблона на класс (в этой итерации — один `process.yaml`) | ошибка |
| `process.class` существует; `process.id`/`title` непусты | ошибка |
| `from/to` существуют, `action` существует | ошибка |
| предикат: ровно одно из `parameter`/`class_id` | ошибка |
| `class_id` существует | ошибка |
| `parameter` существует в действующих параметрах класса шаблона | ошибка |
| `aggregate` или путь с точкой | ошибка |
| оператор из §5.2; `value` есть для бинарных | ошибка |
| ссылки ДНФ существуют; `not` только перед id | ошибка |
| `Boolean` в строковом поле/значении (YAML 1.1 `yes/no/on/off` без кавычек) | ошибка с подсказкой «заключите в кавычки» |
| пустые `id`/`title`, недопустимые символы id (`[A-Za-z0-9._-]{1,64}`) | ошибка |
| дубликаты id действий/предикатов/состояний; полностью совпадающие переходы `from/action/to` | ошибка |
| недостижимые состояния | предупреждение |
| потенциально пересекающиеся условия | предупреждение |
| значения объектов вне `min/max` | предупреждение |
| неизвестные поля (`extra`) | предупреждение |

Валидатор возвращает `List<ValidationIssue>` с `severity`, `path`, `message`, `tab`, `fieldId`.
Ошибки блокируют сохранение; предупреждения — нет (подтверждение пользователя).

### 15.4. Сохранение

```text
DraftValidator.validate(draft)
   ├── errors → показать, не писать
   └── ok
        ↓
DraftYamlWriter.write(draft, stagingDir)      // target/config-staging-<uuid>/
        ↓
ConfigurationLoader.load(stagingDir)          // финальная проверка (4 файла)
   ├── ошибка → показать, старые файлы не тронуты
   └── ok
        ↓
backup(targetDir) → target/config-backup-<timestamp>/   // 4 файла
        ↓
for each file: Files.move(staging/file, target/file, ATOMIC_MOVE, REPLACE_EXISTING)
   ├── ошибка → восстановить все 4 файла из backup, сообщить
   └── ok
        ↓
draft.markClean()
```

- Временный каталог — внутри `target/` или `@TempDir` (тесты); он должен быть на той же
  файловой системе, что и целевой каталог, иначе `ATOMIC_MOVE` не сработает.
- Backup — `target/config-backup-<timestamp>/` с копией всех 4 файлов; timestamp из
  инъецируемого `Clock`.
- Частичная запись запрещена: при ошибке на любом шаге выполняется rollback из backup;
  если backup не удалось создать — сохранение не начинается.
- `ATOMIC_MOVE` может быть не поддержан; тогда используется `REPLACE_EXISTING` после backup
  с тем же rollback. Ошибка не оставляет «смесь» старых и новых файлов.
- `targetDir` нормализуется и обязан находиться внутри `projectRoot`; `..` и абсолютные пути
  вне корня отклоняются (`DraftValidationException`/`ConfigurationException`).
- После сохранения редактор может предложить «Открыть в основной программе» (опционально;
  не требуется для приёмки). Прямой импорт `configeditor` в `ui` запрещён.

### 15.5. Round-trip-инвариант

Для любой валидной конфигурации:

```text
runtime = ConfigurationLoader.load(dir)
draft   = DraftYamlReader.read(dir)
write(draft, dir2)
runtime2 = ConfigurationLoader.load(dir2)
```

`runtime` и `runtime2` семантически эквивалентны:

- те же классы, действующие параметры (включая override), типы, `min/max/default`;
- те же объекты и значения (включая `null` и различие «поле пропущено» / `default: null`);
- те же роли/пользователи (пароли сравниваются по `verify`, не по строке; `password_hash`
  сохраняется или генерируется только при явном новом пароле);
- тот же шаблон: состояния, действия, предикаты, переходы, ДНФ;
- те же неизвестные поля (`extra`) на всех узлах;
- `demo.yaml` не участвует и не изменяется.

Обязательный тест `DraftRoundTripTest` на `config/` и на синтетических черновиках; отдельные
векторы — `ExtraFieldsRoundTripTest`, `YamlBooleanValidationTest`, `DefaultNullRoundTripTest`.

### 15.6. UI редактора

Экраны и поля — `docs/ui-spec.md` §6. Ключевые правила:

- вкладки «Классы», «Объекты», «Пользователи», «Процесс»;
- панель проверки с переходом к полю;
- dirty-state и подтверждение закрытия;
- пароль задаётся отдельно, хешируется **при вводе** (в фоне), хеш не отображается;
- удаление используемой роли/класса/предиката блокируется с показом ссылок;
- все изменения — в черновике; runtime-модель не мутируется;
- неизвестные поля сохраняются в `extra` и показываются предупреждением;
- значения, которые YAML прочитал как `Boolean` в строковом поле, подсвечиваются ошибкой
  «заключите в кавычки».

### 15.7. Тесты

`DraftModelTest`, `DraftYamlReaderTest`, `YamlScalarsTest`, `DraftYamlWriterTest`,
`DraftRoundTripTest`, `DraftValidatorTest`, `AtomicSaveTest`, `SaveRollbackTest`,
`ExtraFieldsRoundTripTest`, `YamlBooleanValidationTest`, `DefaultNullRoundTripTest`,
`ClassEditorPresenterTest`, `ObjectEditorPresenterTest`, `UserEditorPresenterTest`,
`ProcessEditorPresenterTest`, `TransitionDnfEditorTest`, `ConfigEditorControllerTest`,
`ConfigEditorToAppTest`. Подробно — `docs/testing.md` §3.6.

### 15.8. Фактическая структура реализации (этап 3)

```text
ru.etu.mopis.configeditor
├── ConfigEditorLauncher / ConfigEditorFrame / ConfigEditorController
├── ConfigurationDraftService          // load/validate/save: staging → loader → backup → atomic move
├── draft/                             // ConfigurationDraft, ClassDraft, ParamDraft, ObjectDraft,
│                                      // RoleDraft, UserDraft, ProcessDraft, ActionDraft,
│                                      // PredicateDraft, StateDraft, TransitionDraft,
│                                      // PredicateRef, DraftGraph (наследование и происхождение)
├── yaml/                              // DraftYamlReader, DraftYamlWriter, DraftNodes, DraftYamlException
├── validate/                          // DraftValidator, ValidationIssue, ValidationTableModel
├── classes/                           // ClassEditorPresenter, ClassEditorPanel, ParamEditorDialog
├── objects/                           // ObjectEditorPresenter, ObjectEditorPanel
├── users/                             // UserEditorPresenter, UserEditorPanel
├── process/                           // ProcessEditorPresenter, ProcessEditorPanel,
│                                      // TransitionDnfEditorPresenter, PredicateDialog,
│                                      // TransitionDialog, TransitionDnfDialog
└── common/                            // ConfigEditorDialogService, SwingConfigEditorDialogService,
                                       // StringTableModel
```

Решения реализации, дополняющие §15:

1. Числовые поля параметра (`min`, `max`) в черновике хранятся **текстом**: незавершённый
   ввод не теряется, ошибка «не число» сообщается с путём до поля. `default` хранится как
   значение исходного типа (включая явный `null`).
2. `DraftGraph` учитывает наследование без исключений на незавершённой конфигурации:
   циклы обрываются, происхождение параметра — `OWN / INHERITED / OVERRIDDEN`.
3. `DraftYamlReader` использует строгую проверку дубликатов ключей и точные `BigDecimal`
   для чисел с плавающей точкой, поэтому `1.50` не превращается в `1.5`.
4. `password_hash` пишется только при заданном `PasswordHash` и всегда в кавычках; открытый
   пароль не попадает ни в черновик, ни в файл, ни в сообщения.
5. Редактор не импортируется из `ui` и не импортирует `ui`; интеграция — только через
   `ConfigurationLoader` и общие `config/type`-классы.

---

## 16. Архитектура Swing-приложений

### 16.1. MVP/Presenter

```mermaid
classDiagram
    direction LR
    class MainFrame {
        +setPresenter(p)
        +show()
    }
    class MainPresenter {
        -MainView view
        -AppContext context
        +onObjectSelected(id)
        +onStartProcess(id)
        +onAction(id, action)
        +refresh()
    }
    class MainView {
        <<interface>>
        +showObjects(rows)
        +showProcess(state, actions)
        +showAudit(rows)
        +showError(message)
    }
    class AppContext {
        +ApplicationModel model
        +Path configDir
        +Path projectRoot
        +ProcessService service
        +SessionService sessions
        +ObjectService objects
        +AuthorizationService authz
        +TeeAuditLog audit
        +Clock clock
        +close()
    }
    MainFrame ..|> MainView
    MainPresenter --> MainView
    MainPresenter --> AppContext
```

- Вьюха реализует интерфейс; фейковая вьюха в тестах записывает вызовы.
- Presenter не создаёт `JFrame`, не показывает `JOptionPane`, не читает файлы.
- Диалоги/файловые операции инжектируются как интерфейсы (`ConfirmDialog`, `FileChooser`,
  `ConfigLoaderPort`), чтобы тесты были headless.
- Модели таблиц (`AbstractTableModel`) могут быть в `ui.*` и тестироваться без дисплея.
- `AppContext` создаётся один раз при старте, владеет `TeeAuditLog`/`JsonLinesLog` и реализует
  `AutoCloseable`; `Launcher`/`MainFrame` закрывают его в `finally`/`WindowListener`.
  Time/backup-имена берутся из инъецируемого `Clock`.

### 16.2. Основное приложение

Экран/панель → presenter → сервис:

| Экран | Presenter | Сервисы |
|---|---|---|
| Login | `LoginPresenter` | `Authenticator`, `SessionService` |
| MainFrame | `MainPresenter` | `AppContext`, `SessionService` |
| Objects | `ObjectPresenter` | `ObjectService`, `ProcessEngine` (чтение), `previewActions` |
| Object editor | `ObjectEditorPresenter` | `ObjectService`, `ClassRegistry` |
| Process | `ProcessPresenter` | `ProcessService`, `ProcessEngine.previewActions/previewStart` |
| Audit | `AuditPresenter` | `MemoryLog`/`TeeAuditLog`, `ui.audit.AuditRow` |
| Graph | `StateGraphModel` | `StateMachine`, `ConditionFormatter` |

### 16.3. Редактор

| Вкладка | Presenter | Данные |
|---|---|---|
| Классы | `ClassEditorPresenter` | `ConfigurationDraft.classes` |
| Объекты | `ObjectEditorPresenter` | `ConfigurationDraft.objects` |
| Пользователи | `UserEditorPresenter` | `roles`, `users` |
| Процесс | `ProcessEditorPresenter` | `ProcessDraft` |
| Переходы/ДНФ | `TransitionEditorPresenter` | `TransitionDraft` |
| Проверка | `ValidationPresenter` | `List<ValidationIssue>` |

### 16.4. Многопоточность

- Создание/изменение Swing — только на EDT.
- Загрузка/сохранение/валидация — `SwingWorker` (или `ExecutorService` + `invokeLater`).
- Busy-state: кнопки disabled, прогресс/статус, отмена где возможно.
- Команды движка — синхронно на EDT (in-memory); если аудит станет блокирующим —
  вынести в фон и синхронизировать `ProcessService`.
- Сохранение объектов/конфигурации: снимок модели берётся на EDT, запись/валидация — в фоне;
  повторное применение фонового результата не должно перетирать более новые правки (dirty-check).
- Запрещены `Thread.sleep` на EDT, `System.exit` из панелей, «пустые» `catch`.

### 16.5. Ошибки

| Тип | UI |
|---|---|
| `ConfigurationException` | диалог: файл, поле, сообщение; путь к каталогу и подсказка «Откройте редактор конфигурации» (без прямого запуска — слои не пересекаются) |
| `RejectedException` (ожидаемый отказ) | жёлтый баннер/статус, без модала |
| `AmbiguousTransitionException` | красный баннер/диалог, `result=error` |
| `IOException` | диалог с путём и причиной; данные в памяти не теряются |
| Неожиданное `RuntimeException` | диалог + stack trace в `stderr`; не глотать |

### 16.6. Тестируемость

- `setName`/`AccessibleContext` для ключевых компонентов.
- Фейковые вьюхи и диалоги; никаких статических ссылок на окна.
- `UiTestHarness` собирает `AppContext` с `MemoryLog`, фейковыми вьюхами и сессией.
- Swing smoke-тесты — только при дисплее, через `Assumptions`.
- Модели таблиц/графа тестируются без `JFrame`.

### 16.7. Навигация и состояние

- `AppContext` — композиция сервисов, создаётся один раз при старте.
- `MainPresenter` хранит выбранный объект, текущую вкладку, фильтр; не хранит состояние процесса.
- После каждой команды: `refresh()` → объекты, процесс, журнал, граф, статус.
- Смена пользователя: `logout()` → login → переиспользование `MainFrame` с очисткой
  выбора/фильтров; процессы в памяти сохраняются.
- «Открыть конфигурацию»: новый `ConfigurationLoader.load` → новый `AppContext` и `MainFrame`;
  если есть запущенные процессы, пользователь подтверждает их потерю. Старый `AppContext`
  закрывается (`close()`), новый журнал открывается в новом файле.
- Закрытие: остановить фоновые задачи, закрыть `TeeAuditLog`/`JsonLinesLog`, подтвердить
  несохранённое (редактор). `System.exit` из панелей запрещён.

### 16.8. Внешний вид

- Системный Look & Feel; без сторонних тем.
- Русские подписи; доменные названия — из конфигурации.
- Мнемоники, `Tab`-порядок, `Enter`/`Esc`.
- Ошибки текстом и цветом; не только цвет.
- Размеры окон разумные, минимальные; `pack()` + ограничения.

---

## 17. Тестирование, этапы и трассировка итерации 2

### 17.1. Уровни

| Уровень | Что | Где |
|---|---|---|
| Unit | хеши, сервисы, валидаторы, presenters, модели | `src/test/java/.../{auth,service,ui,configeditor}` |
| Integration | конфигурация → движок → команда → журнал | `.../integration` |
| UI acceptance | сценарий через presenters/фейковые вьюхи | `UiFlowTest` |
| Smoke | создание панелей/диалогов | `*SmokeTest` (при дисплее) |
| Manual | внешний вид, удобство, скриншоты | чек-лист `docs/testing.md` §10 |

### 17.2. Покрытие

- ≥ 85 % строк / ≥ 75 % ветвей для `auth`, `service`, `config` (новые writer/validator),
  `ui.*Presenter/*Model`, `configeditor.*Presenter/yaml/validate`.
- Каждый новый класс — прямой тест; layout-вьюхи — smoke.
- JaCoCo — после согласования `pom.xml`; до этого — матрица «класс → тест» в `docs/testing.md`.

### 17.3. Обязательные тесты

См. `docs/testing.md` §3: T1–T10 (база), A1–A7 (auth), O1–O7 (объекты),
P1–P7 (preview/журнал), U1–U13 (UI), E1–E16 (редактор), плюс security и round-trip.

### 17.4. Этапы и гейты

| Этап | Содержание | Гейт | Статус на 2026-12-02 |
|---|---|---|---|
| 0 | архитектура, ui-spec, план, тестовая матрица | документы согласованы | **принят**, ревизия 0 |
| 1 | auth, session, object service, preview, tee-log | compile + unit-тесты | **принят** |
| 2 | основное Swing-приложение | smoke + presenter-тесты + ручной сценарий | **принят** |
| 3 | редактор конфигурации | round-trip + загрузка основной программой | **реализован**, ждёт приёмки tester-qa |
| 4 | полное тестирование | `mvn test`, покрытие, матрица | не начат |
| 5 | отладка | целевой и полный `mvn test` | не начат |
| 6 | отчёт/защита | демо по чек-листу | не начат |

Детали — `docs/development-plan.md`.

### 17.5. Риски и решения

| Риск | Решение |
|---|---|
| Swing-тесты требуют дисплея | логика в presenters; headless; smoke под `Assumptions` |
| YAML round-trip ломает `"yes"/"no"` | `YamlScalars` + self-check + `DraftRoundTripTest`/`YamlBooleanValidationTest` |
| Preview расходится с `act` | общий код кандидатов/условий; `AuthorizationService` только делегирует; `ActionPreviewMatchesActTest` |
| Пароли утекают | PHC-хеш, constant-time, хеш при вводе, запрет полей, `SecretLeakTest` |
| Частичная запись конфигурации | staging + backup + rollback; `AtomicSaveTest`/`SaveRollbackTest` |
| `ObjectPersistence` не проходит загрузчик | staging копирует остальные 3 файла; `ObjectPersistenceTest` |
| Мутация репозитория «мимо» движка | мутируется тот же экземпляр; `ObjectRepositoryMutationTest` |
| Долгая валидация | `SwingWorker`, busy-state, снимок на EDT |
| Новые зависимости | запрет без согласования; JaCoCo — отдельная заявка |
| Потеря неизвестных полей | `extra` на всех узлах + предупреждение + `ExtraFieldsRoundTripTest` |
| Этап 2 без пароля (редактор позже) | `PasswordHashCli` в этапе 1 или тестовая фикстура; ручной демо-шаг §8 |
| Перезагрузка конфигурации ломает процессы | новый `AppContext` с подтверждением потери запущенных процессов |

### 17.6. Трассировка новых требований

| Требование | Где |
|---|---|
| R1 Swing UI | §11, §16; `ui.*` |
| R2 объекты | §13; `service.ObjectService`, `ui.objects.*` |
| R2 процессы | §14, §16; `ProcessService`, `ProcessEngine.previewActions/previewStart`, `ui.process.*` |
| R2 авторизация | §12; `auth.*`, `ui.login.*` |
| R3 редактор | §15; `configeditor.*`, `config.YamlScalars` |
| R4 тесты | §17; `docs/testing.md` |
| Журнал/неизменность | §3.5, §5.5, §14; `TeeAuditLog`, тесты |
| Базовая часть 3-1-1 | §1–§10 без изменений |

### 17.7. Открытые решения (фиксируются до этапа 1)

Решения ниже закрыты ревизией 0; новые вопросы, возникающие по ходу, фиксируются здесь же.

1. **Парольная политика:** минимальная длина 8; без блокировки по словарю (учебный проект).
   Проверка — до хеширования в редакторе; `PasswordHasher` политику не навязывает.
2. **Смена пользователя:** процессы в памяти сохраняются; новый пользователь видит те же объекты,
   но его действия ограничены ролями; `MainFrame` переиспользуется.
3. **Удаление объекта с процессом:** запрещено; отмена процесса не реализуется.
4. **Сохранение конфигурации:** только 4 обязательных файла; `demo.yaml` редактируется вручную
   или генерируется отдельно (вне приёмки).
5. **JaCoCo:** подключается только с разрешения пользователя; до этого — матрица покрытия.
6. **Неизвестные YAML-поля:** сохраняются в `extra` на всех узлах с предупреждением; ошибка
   только при конфликте схемы.
7. **Один шаблон процесса:** `process.yaml` содержит один шаблон; редактор не создаёт несколько.
8. **Пароли в начальной конфигурации:** `config/users.yaml` не содержит хешей; для GUI
   используется `PasswordHashCli` (этап 1) или редактор (этап 3); открытый пароль в репозиторий
   не коммитится.
9. **Список пользователей в login виден** (не секрет); ошибка входа общая, verify constant-time
   с фиктивным хешем для неизвестного id.
10. **Предпросмотр один:** `ProcessEngine.previewActions/previewStart`; `AuthorizationService`
    только делегирует.
11. **`AuditRow` — в `ui.audit`;** `TeeAuditLog` — в `audit`; время в журнале только UI.
12. **Перезагрузка конфигурации** создаёт новый `AppContext`; запущенные процессы теряются
    с подтверждением.
13. **Прямой запуск редактора из основного приложения не делается** (слои).
14. **`YamlScalars` — в `config`**, общий для persistence и редактора.
15. **`ObjectPersistence` staging** копирует остальные 3 файла; иначе загрузчик не проверит
    результат.
