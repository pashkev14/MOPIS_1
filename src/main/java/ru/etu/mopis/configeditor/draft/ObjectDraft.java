package ru.etu.mopis.configeditor.draft;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Редактируемый объект предметной области: класс и заданные значения.
 *
 * <p>{@code values} содержит только <b>заданные</b> ключи: пропущенный ключ означает
 * «подставить {@code default}», присутствующий {@code null} — явное «не задано».
 * Это различие writer обязан сохранить.</p>
 */
public final class ObjectDraft {

    private String id = "";
    private String classId = "";
    private final Map<String, Object> values = new LinkedHashMap<>();
    private final Map<String, Object> extra = new LinkedHashMap<>();

    public ObjectDraft() {
    }

    public ObjectDraft(String id, String classId) {
        this.id = id;
        this.classId = classId;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = Objects.requireNonNullElse(id, "");
    }

    public String getClassId() {
        return classId;
    }

    public void setClassId(String classId) {
        String next = Objects.requireNonNullElse(classId, "");
        if (!next.equals(this.classId)) {
            // При смене класса старые ключи описывают другой набор параметров.
            values.clear();
        }
        this.classId = next;
    }

    public Map<String, Object> getValues() {
        return values;
    }

    public void putValue(String paramId, Object value) {
        values.put(paramId, value);
    }

    public void removeValue(String paramId) {
        values.remove(paramId);
    }

    public void setValues(Map<String, Object> newValues) {
        values.clear();
        if (newValues != null) {
            values.putAll(newValues);
        }
    }

    public Map<String, Object> getExtra() {
        return extra;
    }
}
