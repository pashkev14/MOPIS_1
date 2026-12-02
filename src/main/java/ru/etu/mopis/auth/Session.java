package ru.etu.mopis.auth;

import java.time.Instant;
import java.util.Objects;

import ru.etu.mopis.user.User;

/**
 * Открытая сессия пользователя. Неизменяемое значение: смена пользователя создаёт новую сессию.
 *
 * @param user      вошедший пользователь
 * @param startedAt момент входа
 * @param sessionId идентификатор сессии (UUID)
 */
public record Session(User user, Instant startedAt, String sessionId) {

    public Session {
        Objects.requireNonNull(user, "user");
        Objects.requireNonNull(startedAt, "startedAt");
        Objects.requireNonNull(sessionId, "sessionId");
    }
}
