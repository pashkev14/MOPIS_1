package ru.etu.mopis.configeditor.draft;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Редактируемый предикат шаблона процесса.
 *
 * <p>Ровно одно из полей {@code parameter} / {@code classId} должно быть задано:
 * это правило проверяет валидатор, а не сам узел.</p>
 */
public final class PredicateDraft {

    private String id = "";
    private String parameter;
    private String classId;
    private String operator = "filled";

    private Object value;
    private boolean hasValue;

    private final Map<String, Object> extra = new LinkedHashMap<>();

    public PredicateDraft() {
    }

    public PredicateDraft(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = Objects.requireNonNullElse(id, "");
    }

    public Optional<String> getParameter() {
        return Optional.ofNullable(parameter);
    }

    public void setParameter(String parameter) {
        this.parameter = blankToNull(parameter);
        if (this.parameter != null) {
            this.classId = null;
        }
    }

    public Optional<String> getClassId() {
        return Optional.ofNullable(classId);
    }

    public void setClassId(String classId) {
        this.classId = blankToNull(classId);
        if (this.classId != null) {
            this.parameter = null;
        }
    }

    public String getOperator() {
        return operator;
    }

    public void setOperator(String operator) {
        this.operator = Objects.requireNonNullElse(operator, "");
    }

    public Object getValue() {
        return value;
    }

    public boolean isHasValue() {
        return hasValue;
    }

    public void setValue(Object value) {
        this.value = value;
        this.hasValue = true;
    }

    public void clearValue() {
        this.value = null;
        this.hasValue = false;
    }

    /** Запись {@code value} нужна для бинарных операторов. */
    public void setValueIfApplicable(Object newValue) {
        if (requiresValue()) {
            setValue(newValue);
        } else {
            clearValue();
        }
    }

    public boolean requiresValue() {
        return isBinaryOperator(operator);
    }

    /** Классические бинарные операторы: для них {@code value} обязателен. */
    public static boolean isBinaryOperator(String operator) {
        if (operator == null) {
            return false;
        }
        return switch (operator.trim()) {
            case "=", "!=", "<", "<=", ">", ">=" -> true;
            default -> false;
        };
    }

    public Map<String, Object> getExtra() {
        return extra;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
