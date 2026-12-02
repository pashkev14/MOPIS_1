package ru.etu.mopis.ui.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.type.Param;
import ru.etu.mopis.type.ParamType;
import ru.etu.mopis.user.User;

@DisplayName("Форматирование значений")
class FormattersTest {

    @Test
    @DisplayName("U12: значения и null форматируются без потери точности")
    void formatsValues() {
        assertEquals(UiText.NOT_SET, Formatters.value(null));
        assertEquals("12.50", Formatters.value(new BigDecimal("12.50")));
        assertEquals("7", Formatters.value(7L));
        assertEquals("abc", Formatters.value("abc"));
    }

    @Test
    @DisplayName("U12: default, диапазон и подсказка")
    void formatsParam() {
        Param mass = new Param("mass", "Масса", ParamType.DECIMAL,
                new BigDecimal("0.001"), new BigDecimal("250"),
                new BigDecimal("0.5"), true);

        assertEquals("0.5", Formatters.defaultValue(mass));
        assertEquals("0.001..250", Formatters.range(mass));
        assertEquals("по умолчанию: 0.5", Formatters.defaultHint(mass));

        Param noDefault = new Param("name", "Имя", ParamType.STRING, null, null, null, false);
        assertEquals(UiText.NOT_SET, Formatters.defaultValue(noDefault));
        assertEquals(UiText.EMPTY, Formatters.range(noDefault));
    }

    @Test
    @DisplayName("U12: предупреждение о выходе за границы")
    void warnsOutsideRange() {
        Param mass = new Param("mass", "Масса", ParamType.DECIMAL,
                new BigDecimal("1"), new BigDecimal("10"), null, false);

        assertTrue(Formatters.rangeWarning(mass, new BigDecimal("0.5")).contains("минимум"));
        assertTrue(Formatters.rangeWarning(mass, new BigDecimal("11")).contains("максимум"));
        assertNull(Formatters.rangeWarning(mass, new BigDecimal("5")));
        assertNull(Formatters.rangeWarning(mass, null));
    }

    @Test
    @DisplayName("U12: подписи интерфейса")
    void uiTextLabels() {
        User user = new User("u1", "Пользователь", List.of("r"));

        assertEquals("Пользователь (u1)", UiText.userLabel(user));
        assertEquals(UiText.NO_SESSION, UiText.userLabel(null));
        assertEquals("Название", UiText.title("Название", "id"));
        assertEquals("id", UiText.title("", "id"));
        assertEquals(UiText.YES, UiText.bool(true));
        assertEquals(UiText.NO, UiText.bool(false));
        assertEquals(UiText.EMPTY, UiText.orDash(" "));
    }
}
