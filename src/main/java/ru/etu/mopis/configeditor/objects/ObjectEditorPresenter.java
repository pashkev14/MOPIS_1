package ru.etu.mopis.configeditor.objects;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import ru.etu.mopis.configeditor.classes.ClassEditorPresenter;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.DraftGraph;
import ru.etu.mopis.configeditor.draft.ObjectDraft;
import ru.etu.mopis.configeditor.draft.ParamDraft;
import ru.etu.mopis.configeditor.validate.ValidationIssue;
import ru.etu.mopis.configeditor.validate.ValidationIssue.Tab;

/**
 * Логика вкладки «Объекты»: таблица объектов и редактор значений по действующим параметрам
 * класса. Класс можно менять только у нового объекта.
 *
 * <p>Значение поля хранится как текст; различие «пропущено → default» и «явный null»
 * expressed флагом {@code nullSelected}. Сохранение пишет в черновик, не в runtime.</p>
 */
public final class ObjectEditorPresenter {

    /** Строка таблицы объектов. */
    public record ObjectRow(String id, String classId, int givenValues) {
    }

    /**
     * Поле редактора значений.
     *
     * @param id          id параметра
     * @param title       название
     * @param type        тип
     * @param min         минимум (текст) или {@code null}
     * @param max         максимум (текст) или {@code null}
     * @param hasDefault  есть ли значение по умолчанию
     * @param defaultText значение по умолчанию
     * @param valueText   введённое значение
     * @param nullSelected отмечено «не задано» (явный null)
     * @param warning     предупреждение или {@code null}
     */
    public record Field(String id,
                        String title,
                        String type,
                        String min,
                        String max,
                        boolean hasDefault,
                        String defaultText,
                        String valueText,
                        boolean nullSelected,
                        String warning) {
    }

    /** Результат операции. */
    public record Result(boolean ok, String message) {

        static Result ok(String message) {
            return new Result(true, message);
        }

        static Result fail(String message) {
            return new Result(false, message);
        }
    }

    /** Представление вкладки; в тестах — фейк. */
    public interface View {
        void showObjects(List<ObjectRow> rows);

        void showFields(String objectId, List<Field> fields);

        void showMessage(String message);

        void showError(String message);
    }

    private static final class MutableField {
        private final ParamDraft param;
        private String valueText = "";
        private boolean nullSelected;
        private String warning;

        private MutableField(ParamDraft param) {
            this.param = param;
        }

        private Field snapshot() {
            return new Field(param.getId(), param.getTitle(), param.getType(),
                    param.getMin(), param.getMax(), param.isHasDefault(),
                    defaultText(param), valueText, nullSelected, warning);
        }
    }

    private final ConfigurationDraft draft;
    private final View view;
    private final Runnable onChange;

    private String objectId;
    private String classId = "";
    private boolean editMode;
    private final Map<String, MutableField> fields = new LinkedHashMap<>();

    public ObjectEditorPresenter(ConfigurationDraft draft, View view, Runnable onChange) {
        this.draft = Objects.requireNonNull(draft, "draft");
        this.view = Objects.requireNonNull(view, "view");
        this.onChange = onChange == null ? () -> { } : onChange;
    }

    public List<ObjectRow> objects() {
        List<ObjectRow> rows = new ArrayList<>();
        for (ObjectDraft object : draft.getObjects()) {
            rows.add(new ObjectRow(object.getId(), object.getClassId(), object.getValues().size()));
        }
        return List.copyOf(rows);
    }

    public void refresh() {
        view.showObjects(objects());
    }

    public boolean isEditMode() {
        return editMode;
    }

    public Optional<String> objectId() {
        return Optional.ofNullable(objectId);
    }

    public String classId() {
        return classId;
    }

    /** Начать создание объекта выбранного класса. */
    public void startCreate(String initialClassId) {
        objectId = null;
        editMode = false;
        classId = initialClassId == null ? "" : initialClassId;
        fields.clear();
        if (!classId.isBlank()) {
            for (ParamDraft param : effectiveParams(classId).values()) {
                fields.put(param.getId(), new MutableField(param));
            }
        }
        view.showFields(null, fields());
    }

    /** Начать изменение существующего объекта. */
    public void startEdit(String existingObjectId) {
        ObjectDraft object = draft.findObject(existingObjectId).orElse(null);
        if (object == null) {
            view.showError("объект не найден: " + existingObjectId);
            return;
        }
        objectId = object.getId();
        editMode = true;
        classId = object.getClassId();
        fields.clear();
        for (ParamDraft param : effectiveParams(classId).values()) {
            MutableField field = new MutableField(param);
            if (object.getValues().containsKey(param.getId())) {
                Object value = object.getValues().get(param.getId());
                field.nullSelected = value == null;
                field.valueText = value == null ? "" : display(value);
                field.warning = warning(param, value);
            }
            fields.put(param.getId(), field);
        }
        view.showFields(objectId, fields());
    }

    /** Сменить класс можно только у нового объекта; значения сбрасываются. */
    public Result setClass(String newClassId) {
        if (editMode) {
            String message = "класс нельзя изменить у существующего объекта";
            view.showError(message);
            return Result.fail(message);
        }
        startCreate(newClassId);
        return Result.ok("Класс выбран: " + newClassId);
    }

    public void setId(String newId) {
        if (editMode) {
            throw new IllegalStateException("id существующего объекта нельзя изменить");
        }
        objectId = newId;
    }

    public List<Field> fields() {
        List<Field> snapshot = new ArrayList<>();
        fields.values().forEach(field -> snapshot.add(field.snapshot()));
        return List.copyOf(snapshot);
    }

    public void setValue(String paramId, String valueText) {
        MutableField field = fields.get(paramId);
        if (field == null) {
            return;
        }
        field.valueText = valueText == null ? "" : valueText;
        field.nullSelected = false;
        field.warning = warning(field.param, parseOrNull(field));
    }

    /** Отметить «не задано» — значение сохраняется как явный {@code null}. */
    public void setNull(String paramId, boolean nullSelected) {
        MutableField field = fields.get(paramId);
        if (field == null) {
            return;
        }
        field.nullSelected = nullSelected;
        field.warning = nullSelected ? null : warning(field.param, parseOrNull(field));
    }

    public List<String> warnings() {
        List<String> result = new ArrayList<>();
        for (MutableField field : fields.values()) {
            if (field.warning != null) {
                result.add(field.param.getId() + ": " + field.warning);
            }
        }
        return List.copyOf(result);
    }

    /**
     * Собрать значения для черновика: отмеченный null пишется явно, пустое значение
     * параметра без default пропускается, пустая строка строкового параметра — значение.
     */
    public Map<String, Object> collectValues() {
        Map<String, Object> values = new LinkedHashMap<>();
        for (MutableField field : fields.values()) {
            if (field.nullSelected) {
                values.put(field.param.getId(), null);
                continue;
            }
            if (isBlank(field)) {
                continue;
            }
            Object parsed = parseOrNull(field);
            values.put(field.param.getId(), parsed != null ? parsed : field.valueText);
        }
        return values;
    }

    /** Сохранить объект в черновик. */
    public Result save() {
        String id = objectId == null ? "" : objectId.trim();
        if (id.isEmpty()) {
            return fail("не задан id объекта");
        }
        if (classId == null || classId.isBlank()) {
            return fail("не выбран класс объекта");
        }
        Map<String, Object> values = collectValues();
        if (editMode) {
            ObjectDraft existing = draft.findObject(id).orElse(null);
            if (existing == null) {
                return fail("объект не найден: " + id);
            }
            existing.setValues(values);
            changed("Объект изменён: " + id);
            return Result.ok("Объект изменён: " + id);
        }
        if (draft.findObject(id).isPresent()) {
            return fail("объект с id уже существует: " + id);
        }
        ObjectDraft object = new ObjectDraft(id, classId);
        object.setValues(values);
        draft.getObjects().add(object);
        objectId = id;
        editMode = true;
        changed("Объект создан: " + id);
        return Result.ok("Объект создан: " + id);
    }

    /** Дублировать объект под новым id. */
    public Result duplicate(String existingObjectId, String newObjectId) {
        ObjectDraft source = draft.findObject(existingObjectId).orElse(null);
        if (source == null) {
            return fail("объект не найден: " + existingObjectId);
        }
        String copyId = newObjectId == null ? "" : newObjectId.trim();
        if (copyId.isEmpty()) {
            return fail("не задан id копии");
        }
        if (draft.findObject(copyId).isPresent()) {
            return fail("объект с id уже существует: " + copyId);
        }
        ObjectDraft copy = new ObjectDraft(copyId, source.getClassId());
        copy.setValues(source.getValues());
        copy.getExtra().putAll(source.getExtra());
        draft.getObjects().add(copy);
        changed("Создана копия объекта: " + copyId);
        return Result.ok("Создана копия объекта: " + copyId);
    }

    /** Удалить объект из черновика. */
    public Result delete(String existingObjectId) {
        ObjectDraft object = draft.findObject(existingObjectId).orElse(null);
        if (object == null) {
            return fail("объект не найден: " + existingObjectId);
        }
        draft.getObjects().remove(object);
        if (Objects.equals(objectId, existingObjectId)) {
            objectId = null;
            editMode = false;
            fields.clear();
            view.showFields(null, List.of());
        }
        changed("Объект удалён: " + existingObjectId);
        return Result.ok("Объект удалён: " + existingObjectId);
    }

    /** Замечания валидатора по вкладке объектов. */
    public List<ValidationIssue> issues() {
        return new ru.etu.mopis.configeditor.validate.DraftValidator().validate(draft).stream()
                .filter(issue -> issue.tab() == Tab.OBJECTS)
                .toList();
    }

    /** Действующие параметры класса — источник полей редактора. */
    public Map<String, ParamDraft> effectiveParams(String targetClassId) {
        Map<String, ParamDraft> result = new LinkedHashMap<>();
        DraftGraph graph = new DraftGraph(draft.getClasses());
        graph.effective(targetClassId).forEach((id, effective) -> result.put(id, effective.param()));
        return result;
    }

    /** Классы черновика для выбора у нового объекта. */
    public List<ClassEditorPresenter.ClassRow> classes() {
        List<ClassEditorPresenter.ClassRow> rows = new ArrayList<>();
        draft.getClasses().forEach(classDraft -> rows.add(new ClassEditorPresenter.ClassRow(
                classDraft.getId(), classDraft.getTitle(), classDraft.getParentId().orElse(null),
                classDraft.getParameters().size())));
        return List.copyOf(rows);
    }

    // ------------------------------------------------------------------ helpers

    private boolean isBlank(MutableField field) {
        if (field.valueText.isBlank()) {
            // Пустая строка — заданное значение; числовое поле с пустым вводом — «пропущено».
            return !"string".equals(field.param.getType());
        }
        return false;
    }

    private Object parseOrNull(MutableField field) {
        if (field.valueText.isBlank()) {
            return null;
        }
        String text = field.valueText.trim();
        try {
            return switch (field.param.getType()) {
                case "integer" -> Long.parseLong(text);
                case "decimal" -> new BigDecimal(text);
                default -> field.valueText;
            };
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String warning(ParamDraft param, Object value) {
        if (value == null || !param.resolvedType().map(ru.etu.mopis.type.ParamType::isNumeric)
                .orElse(false)) {
            return null;
        }
        BigDecimal number;
        try {
            number = value instanceof BigDecimal decimal
                    ? decimal : new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
        if (param.parsedMin().filter(min -> number.compareTo(min) < 0).isPresent()) {
            return "значение меньше минимума " + param.getMin();
        }
        if (param.parsedMax().filter(max -> number.compareTo(max) > 0).isPresent()) {
            return "значение больше максимума " + param.getMax();
        }
        return null;
    }

    private static String display(Object value) {
        return value instanceof BigDecimal decimal ? decimal.toPlainString() : String.valueOf(value);
    }

    private static String defaultText(ParamDraft param) {
        if (!param.isHasDefault()) {
            return "—";
        }
        return param.getDefaultValue() == null ? "null" : String.valueOf(param.getDefaultValue());
    }

    private Result fail(String message) {
        view.showError(message);
        return Result.fail(message);
    }

    private void changed(String message) {
        onChange.run();
        view.showMessage(message);
        refresh();
    }
}
