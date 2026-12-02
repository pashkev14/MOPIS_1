package ru.etu.mopis.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

@DisplayName("Экранирование YAML-скаляров")
class YamlScalarsTest {

    private final ObjectMapper yaml = new ObjectMapper(new YAMLFactory());

    @Test
    @DisplayName("E3: строки, похожие на booleans, числа и null, цитируются и читаются обратно")
    void ambiguousStringsRoundTrip() throws Exception {
        List<String> values = List.of(
                "yes", "no", "on", "off", "true", "false", "null", "~",
                "123", "001", "1.5", "1e3", "", " leading", "trailing ",
                "a: b", "#comment", "- item", "line1\nline2", "quote\"and\\slash");

        for (String value : values) {
            String scalar = YamlScalars.scalar(value);
            assertTrue(scalar.startsWith("\"") && scalar.endsWith("\""),
                    "строка должна быть в кавычках: " + scalar);
            assertEquals(value, yaml.readTree("value: " + scalar).get("value").asText(),
                    "round-trip: " + value);
        }
    }

    @Test
    @DisplayName("E3: безопасные строки пишутся без кавычек")
    void plainStringsStayUnquoted() throws Exception {
        for (String value : List.of("abc", "A-1", "not ready", "Масса кг", "flow_1")) {
            String scalar = YamlScalars.scalar(value);
            assertFalse(scalar.startsWith("\""), "лишние кавычки: " + scalar);
            assertEquals(value, yaml.readTree("value: " + scalar).get("value").asText());
        }
    }

    @Test
    @DisplayName("E3: числа, booleans и null записываются без кавычек")
    void scalarsWithoutQuotes() {
        assertEquals("null", YamlScalars.scalar(null));
        assertEquals("true", YamlScalars.scalar(Boolean.TRUE));
        assertEquals("false", YamlScalars.scalar(Boolean.FALSE));
        assertEquals("5", YamlScalars.scalar(5L));
        assertEquals("1.50", YamlScalars.scalar(new BigDecimal("1.50")));
        assertEquals("0.5", YamlScalars.scalar(0.5d));
    }

    @Test
    @DisplayName("E3: YAML-1.1 booleans и числа-строки определяются как опасные")
    void ambiguousDetection() {
        assertTrue(YamlScalars.isBooleanLike("YES"));
        assertTrue(YamlScalars.isBooleanLike("on"));
        assertFalse(YamlScalars.isBooleanLike("maybe"));

        assertTrue(YamlScalars.isNumberLike("123"));
        assertTrue(YamlScalars.isNumberLike("-1.5e3"));
        assertTrue(YamlScalars.isNumberLike("0x1F"));
        assertFalse(YamlScalars.isNumberLike("12abc"));
        assertFalse(YamlScalars.isNumberLike(""));
    }

    @Test
    @DisplayName("E3: значения с ведущими/хвостовыми пробелами и спецсимволами цитируются")
    void specialCharacters() {
        assertTrue(YamlScalars.scalar(" padded ").startsWith("\""));
        assertTrue(YamlScalars.scalar("a#b").startsWith("\""));
        assertTrue(YamlScalars.scalar("a,b").startsWith("\""));
        assertTrue(YamlScalars.scalar("[x]").startsWith("\""));
        assertTrue(YamlScalars.scalar("it's").startsWith("\""));
    }

    @Test
    @DisplayName("E3: string() всегда цитирует значение — для хешей и паролей")
    void alwaysQuotedForSecrets() {
        assertEquals("\"pbkdf2-sha256$1000$abc$def\"",
                YamlScalars.string("pbkdf2-sha256$1000$abc$def"));
        assertEquals("\"yes\"", YamlScalars.string("yes"));
        assertEquals("null", YamlScalars.string(null));
    }

    @Test
    @DisplayName("E3: нечисловые double отклоняются")
    void nonFiniteDoubleIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> YamlScalars.scalar(Double.NaN));
        assertThrows(IllegalArgumentException.class,
                () -> YamlScalars.scalar(Double.POSITIVE_INFINITY));
    }

    @Test
    @DisplayName("E3: ключи также цитируются")
    void keysAreQuoted() {
        assertEquals("\"mass\"", YamlScalars.key("mass"));
        assertEquals("\"a: b\"", YamlScalars.key("a: b"));
        assertEquals("null", YamlScalars.key(null));
    }

    @Test
    @DisplayName("E3: управляющие символы экранируются")
    void controlCharacters() {
        assertEquals("\"a\\nb\"", YamlScalars.quote("a\nb"));
        assertEquals("\"a\\tb\"", YamlScalars.quote("a\tb"));
        assertEquals("\"a\\u0001b\"", YamlScalars.quote("a\u0001b"));
    }
}
