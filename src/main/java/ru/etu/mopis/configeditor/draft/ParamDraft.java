package ru.etu.mopis.configeditor.draft;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import ru.etu.mopis.error.ConfigurationException;
import ru.etu.mopis.type.Param;
import ru.etu.mopis.type.ParamType;

/**
 * Редактируемое описание параметра класса.
 *
 * <p>{@code type}, {@code min} и {@code max} хранятся как текст: так редактор показывает
 * незавершённый ввод и сообщает об ошибке с путём, а не теряет данные. Приведение к
 * {@link Param} выполняет {@link #toParam()} после проверки валидатором.</p>
 */
public final class ParamDraft {

    private String id = "";
    private String title = "";
    private String type = ParamType.STRING.wireName();
    private String min;
    private String max;

    /** Явное значение по умолчанию; {@code null} допустим только при {@code hasDefault}. */
    private Object defaultValue;

    private boolean hasDefault;

    private final Map<String, Object> extra = new LinkedHashMap<>();

    public ParamDraft() {
    }

    public ParamDraft(String id, String title, String type) {
        this.id = id;
        this.title = title;
        this.type = type;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = Objects.requireNonNullElse(id, "");
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = Objects.requireNonNullElse(title, "");
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = Objects.requireNonNullElse(type, "");
    }

    public String getMin() {
        return min;
    }

    public void setMin(String min) {
        this.min = blankToNull(min);
    }

    public String getMax() {
        return max;
    }

    public void setMax(String max) {
        this.max = blankToNull(max);
    }

    public Object getDefaultValue() {
        return defaultValue;
    }

    public void setDefaultValue(Object defaultValue) {
        this.defaultValue = defaultValue;
    }

    public boolean isHasDefault() {
        return hasDefault;
    }

    public void setHasDefault(boolean hasDefault) {
        this.hasDefault = hasDefault;
    }

    /** Задать значение по умолчанию (включая явный {@code null}) и включить флаг. */
    public void withDefault(Object value) {
        this.defaultValue = value;
        this.hasDefault = true;
    }

    /** Неизвестные YAML-поля параметра; writer сохраняет их после известных. */
    public Map<String, Object> getExtra() {
        return extra;
    }

    /** Разобранный тип или пусто, если текст не является одним из трёх типов. */
    public Optional<ParamType> resolvedType() {
        try {
            return Optional.of(ParamType.fromWire(type));
        } catch (ConfigurationException e) {
            return Optional.empty();
        }
    }

    /** Числовая граница или пусто, если она не задана/не разбирается. */
    public Optional<BigDecimal> parsedMin() {
        return parseDecimal(min);
    }

    public Optional<BigDecimal> parsedMax() {
        return parseDecimal(max);
    }

    /**
     * Приведение к неизменяемому описанию параметра.
     *
     * @throws ConfigurationException если тип или границы некорректны
     */
    public Param toParam() {
        ParamType resolved = ParamType.fromWire(type);
        BigDecimal minValue = resolved.isNumeric() ? parsedMin().orElse(null) : null;
        BigDecimal maxValue = resolved.isNumeric() ? parsedMax().orElse(null) : null;
        if (resolved.isNumeric()) {
            if (min != null && parsedMin().isEmpty()) {
                throw new ConfigurationException("min параметра '" + id + "' не является числом: " + min);
            }
            if (max != null && parsedMax().isEmpty()) {
                throw new ConfigurationException("max параметра '" + id + "' не является числом: " + max);
            }
        }
        return new Param(id, title, resolved, minValue, maxValue, defaultValue, hasDefault);
    }

    public static Optional<BigDecimal> parseDecimal(String text) {
        if (text == null || text.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new BigDecimal(text.trim()));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
