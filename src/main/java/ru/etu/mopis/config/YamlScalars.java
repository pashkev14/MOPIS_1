package ru.etu.mopis.config;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Экранирование YAML-скаляров для записи конфигурации без потери семантики.
 *
 * <p>Строка, которую YAML прочитает не как строку (YAML 1.1 booleans {@code yes/no/on/off},
 * числа, {@code null}, {@code ~}), а также строка с ведущими/хвостовыми пробелами,
 * пустая строка и строка со спецсимволами, заключается в двойные кавычки. Остальные строки
 * пишутся открыто — так файл остаётся читаемым. Утилита не зависит от Swing и модели
 * редактора; порядок и отступы задаёт вызывающий writer.</p>
 */
public final class YamlScalars {

    private static final Set<String> AMBIGUOUS = Set.of(
            "yes", "no", "on", "off", "true", "false", "null", "~");

    /** Спецсимволы из §15.2 спецификации: при любом из них строка цитируется. */
    private static final String SPECIAL = ":#,{}[]&*!|>'\"%@`";

    private static final Pattern NUMBER_LIKE =
            Pattern.compile("[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?");
    private static final Pattern HEX_LIKE = Pattern.compile("[+-]?0[xX][0-9a-fA-F]+");

    private YamlScalars() {
    }

    /** YAML-представление скалярного значения ({@code null} → {@code null}). */
    public static String scalar(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Boolean bool) {
            return bool ? "true" : "false";
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.toPlainString();
        }
        if (value instanceof Double || value instanceof Float) {
            double number = ((Number) value).doubleValue();
            if (Double.isNaN(number) || Double.isInfinite(number)) {
                throw new IllegalArgumentException("нечисловое значение нельзя записать в YAML: " + value);
            }
            return BigDecimal.valueOf(number).toPlainString();
        }
        if (value instanceof Number number) {
            return number.toString();
        }
        return quoteIfNeeded(String.valueOf(value));
    }

    /** Строковый скаляр: кавычки только когда без них значение изменило бы тип или форму. */
    public static String quoteIfNeeded(String text) {
        if (text == null) {
            return "null";
        }
        return needsQuotes(text) ? quote(text) : text;
    }

    /** Всегда цитировать строку (пароли, хеши, значения из внешних источников). */
    public static String string(Object value) {
        return value == null ? "null" : quote(String.valueOf(value));
    }

    /** Строковый скаляр в двойных кавычках с экранированием. */
    public static String quote(String text) {
        if (text == null) {
            return "null";
        }
        StringBuilder out = new StringBuilder(text.length() + 2);
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '\\' -> out.append("\\\\");
                case '"' -> out.append("\\\"");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append("\\u");
                        String hex = Integer.toHexString(c);
                        out.append("0".repeat(4 - hex.length())).append(hex);
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
        return out.toString();
    }

    /** Ключ словаря: всегда в кавычках, чтобы спецсимволы не меняли структуру. */
    public static String key(String text) {
        return quote(text);
    }

    /** Похоже ли значение на число (тогда строка обязана быть в кавычках). */
    public static boolean isNumberLike(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        String trimmed = text.trim();
        return NUMBER_LIKE.matcher(trimmed).matches() || HEX_LIKE.matcher(trimmed).matches();
    }

    /** Похоже ли значение на YAML 1.1 boolean или null. */
    public static boolean isBooleanLike(String text) {
        return text != null && AMBIGUOUS.contains(text.trim().toLowerCase(Locale.ROOT));
    }

    private static boolean needsQuotes(String text) {
        if (text.isEmpty()) {
            return true;
        }
        if (!text.equals(text.strip())) {
            return true;
        }
        if (isBooleanLike(text) || isNumberLike(text)) {
            return true;
        }
        char first = text.charAt(0);
        if (first == '-' || first == '?' || first == ' ' || first == ':') {
            return true;
        }
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 0x20 || SPECIAL.indexOf(c) >= 0 || c == '#') {
                return true;
            }
        }
        return false;
    }
}
