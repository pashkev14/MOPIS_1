package ru.etu.mopis.ui.common;

import ru.etu.mopis.user.User;

/**
 * Общие подписи интерфейса. Здесь нет названий классов, состояний, действий или ролей:
 * доменные названия приходят из конфигурации.
 */
public final class UiText {

    /** Прочерк для отсутствующего значения. */
    public static final String EMPTY = "—";

    /** Подпись «процесс не запущен». */
    public static final String NOT_RUNNING = "не запущен";

    /** Подпись «значение не задано». */
    public static final String NOT_SET = "не задано";

    /** Подпись «да». */
    public static final String YES = "да";

    /** Подпись «нет». */
    public static final String NO = "нет";

    /** Подпись отсутствующей сессии. */
    public static final String NO_SESSION = "вход не выполнен";

    private UiText() {
    }

    /** Заголовок сущности: {@code title}, если задан, иначе {@code id}. */
    public static String title(String title, String id) {
        return title == null || title.isBlank() ? orDash(id) : title;
    }

    /** Отображаемое имя пользователя: {@code name (id)}. */
    public static String userLabel(User user) {
        if (user == null) {
            return NO_SESSION;
        }
        String name = user.name() == null || user.name().isBlank() ? user.id() : user.name();
        return name + " (" + user.id() + ")";
    }

    /** Человекочитаемое булево значение. */
    public static String bool(boolean value) {
        return value ? YES : NO;
    }

    /** Значение или прочерк, если оно {@code null} или пустое. */
    public static String orDash(String value) {
        return value == null || value.isBlank() ? EMPTY : value;
    }
}
