package ru.etu.mopis.auth;

/**
 * Ошибка аутентификации, сессии или формата хранения пароля.
 *
 * <p>Сообщение предназначено для пользователя и <b>не содержит</b> пароль, хеш или соль.</p>
 */
public class AuthException extends RuntimeException {

    public AuthException(String message) {
        super(message);
    }

    public AuthException(String message, Throwable cause) {
        super(message, cause);
    }
}
