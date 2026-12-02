package ru.etu.mopis.ui.objects;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import ru.etu.mopis.service.ObjectService;
import ru.etu.mopis.service.ObjectValidationException;
import ru.etu.mopis.type.ClassRegistry;
import ru.etu.mopis.type.Obj;
import ru.etu.mopis.type.Param;
import ru.etu.mopis.type.ParamType;
import ru.etu.mopis.ui.common.Formatters;

/**
 * Логика редактора объекта: набор полей по действующим параметрам класса, значения,
 * явный {@code null}, {@code default} для пропущенных полей и предупреждения о границах.
 *
 * <p>Не зависит от Swing. Сохранение делегируется {@link ObjectService}.</p>
 */
public final class ObjectEditorPresenter {

    /**
     * Снимок поля редактора.
     *
     * @param id          идентификатор параметра
     * @param title       название
     * @param type        тип
     * @param min         минимум или {@code null}
     * @param max         максимум или {@code null}
     * @param hasDefault  задано ли значение по умолчанию
     * @param defaultText значение по умолчанию в виде текста
     * @param valueText   введённое значение
     * @param nullSelected выбрано «не задано»
     * @param warning     предупреждение или {@code null}
     */
    public record Field(String id,
                        String title,
                        ParamType type,
                        BigDecimal min,
                        BigDecimal max,
                        boolean hasDefault,
                        String defaultText,
                        String valueText,
                        boolean nullSelected,
                        String warning) {
    }

    private static final class MutableField {
        private final Param param;
        private String valueText = "";
        private boolean nullSelected;
        private String warning;

        private MutableField(Param param) {
            this.param = param;
        }

        private Field snapshot() {
            return new Field(param.id(), param.title(), param.type(),
                    param.min().orElse(null), param.max().orElse(null),
                    param.hasDefault(), Formatters.defaultValue(param),
                    valueText, nullSelected, warning);
        }
    }

    private final ObjectService objects;
    private final ClassRegistry classes;

    private String objectId;
    private String classId;
    private boolean editMode;
    private final Map<String, MutableField> fields = new LinkedHashMap<>();

    public ObjectEditorPresenter(ObjectService objects, ClassRegistry classes) {
        this.objects = Objects.requireNonNull(objects, "objects");
        this.classes = Objects.requireNonNull(classes, "classes");
    }

    /** Режим создания: id и класс доступны, значения пусты. */
    public void startCreate(String initialClassId) {
        this.objectId = null;
        this.editMode = false;
        this.classId = initialClassId;
        fields.clear();
        if (initialClassId == null) {
            return;
        }
        for (Param param : classes.params(initialClassId).values()) {
            fields.put(param.id(), new MutableField(param));
        }
    }

    /** Режим изменения: id и класс фиксированы, значения заполнены из объекта. */
    public void startEdit(String existingObjectId) {
        Obj object = objects.find(existingObjectId).orElseThrow(
                () -> new ObjectValidationException("id", "объект не найден: " + existingObjectId));
        this.objectId = object.id();
        this.editMode = true;
        this.classId = object.classId();
        fields.clear();
        for (Param param : classes.params(object.classId()).values()) {
            MutableField field = new MutableField(param);
            Object value = object.value(param.id());
            field.nullSelected = value == null;
            field.valueText = value == null ? "" : Formatters.value(value);
            field.warning = Formatters.rangeWarning(param, value);
            fields.put(param.id(), field);
        }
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

    /** Сменить класс можно только в режиме создания. */
    public void setClass(String newClassId) {
        if (editMode) {
            throw new ObjectValidationException("class", "класс нельзя изменить у существующего объекта");
        }
        startCreate(newClassId);
    }

    /** Задать id нового объекта. */
    public void setId(String newId) {
        if (editMode) {
            throw new ObjectValidationException("id", "id существующего объекта нельзя изменить");
        }
        this.objectId = newId;
    }

    public List<Field> fields() {
        List<Field> snapshot = new ArrayList<>();
        fields.values().forEach(field -> snapshot.add(field.snapshot()));
        return List.copyOf(snapshot);
    }

    public Optional<Field> field(String paramId) {
        MutableField field = fields.get(paramId);
        return field == null ? Optional.empty() : Optional.of(field.snapshot());
    }

    /** Ввести значение поля; ввод снимает отметку «не задано». */
    public void setValue(String paramId, String valueText) {
        MutableField field = requireField(paramId);
        field.valueText = valueText == null ? "" : valueText;
        field.nullSelected = false;
        recomputeWarning(field);
    }

    /** Явно отметить «не задано»; значение сохраняется как {@code null}. */
    public void setNull(String paramId, boolean nullSelected) {
        MutableField field = requireField(paramId);
        field.nullSelected = nullSelected;
        if (nullSelected) {
            field.warning = null;
        } else {
            recomputeWarning(field);
        }
    }

    /** Предупреждения по всем полям (не блокируют сохранение). */
    public List<String> warnings() {
        List<String> result = new ArrayList<>();
        for (MutableField field : fields.values()) {
            if (field.warning != null) {
                result.add(field.param.id() + ": " + field.warning);
            }
        }
        return Collections.unmodifiableList(result);
    }

    /**
     * Собрать значения: отмеченный {@code null} сохраняется явно, пустое числовое поле
     * пропускается (сервис подставит {@code default}), пустая строка — заданное значение.
     */
    public Map<String, Object> collectValues() {
        Map<String, Object> values = new LinkedHashMap<>();
        for (MutableField field : fields.values()) {
            if (field.nullSelected) {
                values.put(field.param.id(), null);
                continue;
            }
            if (field.param.type() == ParamType.STRING) {
                values.put(field.param.id(), field.valueText);
                continue;
            }
            if (!field.valueText.isBlank()) {
                values.put(field.param.id(), parse(field));
            }
        }
        return values;
    }

    /**
     * Сохранить объект через {@link ObjectService}.
     *
     * @throws ObjectValidationException при некорректном id, типе значения или данных сервиса
     */
    public Obj save() {
        Map<String, Object> values = collectValues();
        if (editMode) {
            return objects.update(objectId, values);
        }
        String id = objectId == null ? "" : objectId.trim();
        Obj created = objects.create(classId, id, values);
        this.objectId = created.id();
        return created;
    }

    private Object parse(MutableField field) {
        String text = field.valueText.trim();
        try {
            return switch (field.param.type()) {
                case INTEGER -> Long.parseLong(text);
                case DECIMAL -> new BigDecimal(text);
                case STRING -> field.valueText;
            };
        } catch (NumberFormatException e) {
            throw new ObjectValidationException(field.param.id(),
                    "значение не соответствует типу " + field.param.type().wireName() + ": " + field.valueText);
        }
    }

    private void recomputeWarning(MutableField field) {
        if (field.valueText.isBlank()) {
            field.warning = null;
            return;
        }
        if (!field.param.type().isNumeric()) {
            field.warning = null;
            return;
        }
        Object parsed;
        try {
            parsed = parse(field);
        } catch (ObjectValidationException e) {
            field.warning = null;
            return;
        }
        field.warning = Formatters.rangeWarning(field.param, parsed);
    }

    private MutableField requireField(String paramId) {
        MutableField field = fields.get(paramId);
        if (field == null) {
            throw new IllegalArgumentException("неизвестный параметр редактора: " + paramId);
        }
        return field;
    }
}
