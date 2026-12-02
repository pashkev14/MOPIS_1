package ru.etu.mopis.ui.common;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import ru.etu.mopis.expr.Always;
import ru.etu.mopis.expr.And;
import ru.etu.mopis.expr.ClassPredicate;
import ru.etu.mopis.expr.Expression;
import ru.etu.mopis.expr.Not;
import ru.etu.mopis.expr.Or;
import ru.etu.mopis.expr.ParamPredicate;

/**
 * Человекочитаемое представление ДНФ-условия перехода. Используется в панели схемы и
 * подсказках; не изменяет выражение и не зависит от Swing.
 */
public final class ConditionFormatter {

    private ConditionFormatter() {
    }

    /** Формула без замены названий классов. */
    public static String format(Expression expression) {
        return format(expression, Function.identity());
    }

    /**
     * Формула с подстановкой названий классов.
     *
     * @param expression  условие перехода; {@code null} трактуется как «всегда»
     * @param classTitles функция «id класса → отображаемое название»
     */
    public static String format(Expression expression, Function<String, String> classTitles) {
        Function<String, String> titles = classTitles == null ? Function.identity() : classTitles;
        if (expression == null || expression instanceof Always) {
            return "всегда";
        }
        if (expression instanceof Or or) {
            return join(or.items(), " ИЛИ ", true, titles);
        }
        if (expression instanceof And and) {
            return join(and.items(), " И ", false, titles);
        }
        if (expression instanceof Not not) {
            String inner = format(not.inner(), titles);
            return not.inner() instanceof And || not.inner() instanceof Or
                    ? "НЕ (" + inner + ")"
                    : "НЕ " + inner;
        }
        if (expression instanceof ClassPredicate predicate) {
            return "класс: " + titles.apply(predicate.targetClassId());
        }
        if (expression instanceof ParamPredicate predicate) {
            return formatParam(predicate);
        }
        return expression.toString();
    }

    private static String join(List<Expression> items,
                               String delimiter,
                               boolean parenthesizeConjunctions,
                               Function<String, String> titles) {
        return items.stream()
                .map(node -> {
                    String text = format(node, titles);
                    if (parenthesizeConjunctions && node instanceof And) {
                        return "(" + text + ")";
                    }
                    if (!parenthesizeConjunctions && node instanceof Or) {
                        return "(" + text + ")";
                    }
                    return text;
                })
                .collect(Collectors.joining(delimiter, "", ""));
    }

    private static String formatParam(ParamPredicate predicate) {
        String param = predicate.paramId();
        return switch (predicate.operator()) {
            case ParamPredicate.FILLED -> param + " заполнено";
            case ParamPredicate.IN_RANGE -> param + " в диапазоне";
            default -> param + " " + predicate.operator() + " " + predicate.operand();
        };
    }
}
