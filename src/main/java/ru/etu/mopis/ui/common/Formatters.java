package ru.etu.mopis.ui.common;

import java.math.BigDecimal;

import ru.etu.mopis.type.Param;

/**
 * Форматирование значений для таблиц и карточек. Числа выводятся без потери точности,
 * {@code null} и отсутствие значения показываются как «не задано».
 */
public final class Formatters {

    private Formatters() {
    }

    /** Значение параметра для отображения. */
    public static String value(Object value) {
        if (value == null) {
            return UiText.NOT_SET;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        if (value instanceof Number number) {
            return number.toString();
        }
        return String.valueOf(value);
    }

    /** Значение по умолчанию или «не задано», если его нет. */
    public static String defaultValue(Param param) {
        if (param == null || !param.hasDefault()) {
            return UiText.NOT_SET;
        }
        return value(param.effectiveDefault());
    }

    /** Диапазон {@code min..max} или прочерк. */
    public static String range(Param param) {
        if (param == null) {
            return UiText.EMPTY;
        }
        boolean hasMin = param.min().isPresent();
        boolean hasMax = param.max().isPresent();
        if (!hasMin && !hasMax) {
            return UiText.EMPTY;
        }
        String min = hasMin ? param.min().get().toPlainString() : "";
        String max = hasMax ? param.max().get().toPlainString() : "";
        return min + ".." + max;
    }

    /** Подсказка «по умолчанию: …». */
    public static String defaultHint(Param param) {
        return "по умолчанию: " + defaultValue(param);
    }

    /** Предупреждение о выходе числового значения за границы {@code min/max}. */
    public static String rangeWarning(Param param, Object value) {
        if (param == null || value == null || !param.type().isNumeric()) {
            return null;
        }
        BigDecimal current;
        try {
            current = new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
        if (param.min().isPresent() && current.compareTo(param.min().get()) < 0) {
            return "значение меньше минимума " + param.min().get().toPlainString();
        }
        if (param.max().isPresent() && current.compareTo(param.max().get()) > 0) {
            return "значение больше максимума " + param.max().get().toPlainString();
        }
        return null;
    }
}
