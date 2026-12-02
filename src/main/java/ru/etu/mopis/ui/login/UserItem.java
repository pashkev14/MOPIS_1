package ru.etu.mopis.ui.login;

import ru.etu.mopis.user.User;

/**
 * Пользователь в списке входа. Показывается как {@code name (id)}; пароль и хеш не раскрываются.
 */
public record UserItem(String id, String name) {

    public static UserItem of(User user) {
        return new UserItem(user.id(), user.name());
    }

    public String display() {
        return name + " (" + id + ")";
    }

    @Override
    public String toString() {
        return display();
    }
}
