package ru.etu.mopis.auth;

import java.util.Objects;

import ru.etu.mopis.user.User;

/**
 * Результат аутентификации: статус и пользователь (только при {@link AuthStatus#OK}).
 */
public record AuthResult(AuthStatus status, User user) {

    public AuthResult {
        Objects.requireNonNull(status, "status");
        if (status == AuthStatus.OK && user == null) {
            throw new IllegalArgumentException("успешный вход требует пользователя");
        }
        if (status != AuthStatus.OK && user != null) {
            throw new IllegalArgumentException("неуспешный вход не содержит пользователя");
        }
    }

    public boolean ok() {
        return status == AuthStatus.OK;
    }

    public static AuthResult ok(User user) {
        return new AuthResult(AuthStatus.OK, Objects.requireNonNull(user, "user"));
    }

    public static AuthResult failure(AuthStatus status) {
        if (status == AuthStatus.OK) {
            throw new IllegalArgumentException("для успешного входа используйте AuthResult.ok(user)");
        }
        return new AuthResult(status, null);
    }
}
