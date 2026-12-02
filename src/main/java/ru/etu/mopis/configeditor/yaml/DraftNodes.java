package ru.etu.mopis.configeditor.yaml;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Преобразование дерева YAML в Java-значения черновика.
 *
 * <p>Дублирование ключей запрещено на уровне парсера, а здесь сохраняется порядок полей
 * и точный скалярный тип: {@code Long}, {@link BigDecimal}, {@link Boolean}, {@link String},
 * {@code null}, список или словарь. Именно поэтому {@code "yes"} и {@code yes} различимы:
 * первое — строка, второе — {@link Boolean}.</p>
 */
public final class DraftNodes {

    private DraftNodes() {
    }

    /** Скаляр/список/словарь в Java-значение; {@code null} остаётся {@code null}. */
    public static Object toJava(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        if (node.isIntegralNumber()) {
            return node.longValue();
        }
        if (node.isFloatingPointNumber()) {
            return node.decimalValue();
        }
        if (node.isTextual()) {
            return node.asText();
        }
        if (node.isArray()) {
            List<Object> list = new ArrayList<>();
            for (JsonNode element : node) {
                list.add(toJava(element));
            }
            return list;
        }
        if (node.isObject()) {
            Map<String, Object> map = new LinkedHashMap<>();
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                map.put(entry.getKey(), toJava(entry.getValue()));
            }
            return map;
        }
        return node.asText();
    }

    /**
     * Неизвестные поля узла: всё, что не входит в {@code known}, в исходном порядке.
     */
    public static Map<String, Object> extra(JsonNode node, Set<String> known) {
        Map<String, Object> extra = new LinkedHashMap<>();
        if (node == null || !node.isObject()) {
            return extra;
        }
        Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            if (!known.contains(entry.getKey())) {
                extra.put(entry.getKey(), toJava(entry.getValue()));
            }
        }
        return extra;
    }

    /** Текстовое поле: отсутствие и {@code null} дают {@code fallback}. */
    public static String text(JsonNode node, String field, String fallback) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || value.isNull()) {
            return fallback;
        }
        return value.asText();
    }

    /** Обязательное текстовое поле; отсутствие даёт пустую строку (ошибку покажет валидатор). */
    public static String text(JsonNode node, String field) {
        return text(node, field, "");
    }

    /** Булево поле; отсутствие — {@code false}. */
    public static boolean bool(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && !value.isNull() && value.asBoolean(false);
    }

    /** Список строк; отсутствие — пустой список. */
    public static List<String> stringList(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        List<String> result = new ArrayList<>();
        if (value == null || value.isNull() || !value.isArray()) {
            return result;
        }
        for (JsonNode element : value) {
            result.add(element.asText());
        }
        return result;
    }

    /** Список узлов; отсутствие — пустой список. */
    public static List<JsonNode> array(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        List<JsonNode> result = new ArrayList<>();
        if (value == null || value.isNull() || !value.isArray()) {
            return result;
        }
        value.forEach(result::add);
        return result;
    }

    /** Истинно, если поле присутствует и не {@code null}. */
    public static boolean present(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && !value.isNull();
    }
}
