package ru.etu.mopis.ui.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.expr.Always;
import ru.etu.mopis.expr.And;
import ru.etu.mopis.expr.ClassPredicate;
import ru.etu.mopis.expr.Expression;
import ru.etu.mopis.expr.Not;
import ru.etu.mopis.expr.Or;
import ru.etu.mopis.expr.ParamPredicate;

@DisplayName("Форматтер условий")
class ConditionFormatterTest {

    @Test
    @DisplayName("U12: пустое условие — «всегда»")
    void formatsAlways() {
        assertEquals("всегда", ConditionFormatter.format(null));
        assertEquals("всегда", ConditionFormatter.format(Always.INSTANCE));
    }

    @Test
    @DisplayName("U12: предикаты параметра и класса")
    void formatsPredicates() {
        assertEquals("designation заполнено",
                ConditionFormatter.format(new ParamPredicate("designation", "filled", null)));
        assertEquals("mass в диапазоне",
                ConditionFormatter.format(new ParamPredicate("mass", "in_range", null)));
        assertEquals("mass <= 10",
                ConditionFormatter.format(new ParamPredicate("mass", "<=", 10)));
        assertEquals("класс: Изделие",
                ConditionFormatter.format(new ClassPredicate("item"), id -> "Изделие"));
    }

    @Test
    @DisplayName("U12: ДНФ с И, ИЛИ и НЕ")
    void formatsDnf() {
        Expression expression = new Or(List.of(
                new And(List.of(
                        new ParamPredicate("designation", "filled", null),
                        new Not(new ParamPredicate("produced", "=", "yes")))),
                new ClassPredicate("item")));

        String text = ConditionFormatter.format(expression, id -> "Изделие");

        assertEquals("(designation заполнено И НЕ produced = yes) ИЛИ класс: Изделие", text);
    }

    @Test
    @DisplayName("U12: отрицание составного условия берётся в скобки")
    void formatsNotComposite() {
        Expression expression = new Not(new And(List.of(
                new ParamPredicate("a", "filled", null),
                new ParamPredicate("b", "filled", null))));

        String text = ConditionFormatter.format(expression);

        assertTrue(text.startsWith("НЕ ("));
        assertTrue(text.contains(" И "));
    }
}
