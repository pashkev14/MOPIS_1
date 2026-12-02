package ru.etu.mopis.auth;

import java.util.Objects;
import java.util.Optional;

import ru.etu.mopis.user.User;
import ru.etu.mopis.user.UserDirectory;

/**
 * Проверка пользователя и пароля по справочнику и сохранённому хешу.
 *
 * <p>Политика статусов: {@code OK} — пароль верен; {@code INVALID} — неверен;
 * {@code NO_PASSWORD} — у пользователя нет хеша (GUI-вход запрещён); {@code UNKNOWN} —
 * пользователь не найден. Для неизвестного пользователя выполняется фиктивная проверка
 * с заранее сгенерированным хешем, чтобы время ответа не зависело от существования id.</p>
 */
public final class Authenticator {

    private final UserDirectory users;
    private final PasswordHasher hasher;
    private final PasswordHash dummyHash;

    public Authenticator(UserDirectory users, PasswordHasher hasher) {
        this.users = Objects.requireNonNull(users, "users");
        this.hasher = Objects.requireNonNull(hasher, "hasher");
        char[] dummyPassword = "dummy-password-for-unknown-user".toCharArray();
        try {
            this.dummyHash = hasher.hash(dummyPassword);
        } finally {
            PasswordHasher.clear(dummyPassword);
        }
    }

    /**
     * Проверка пары «пользователь — пароль».
     *
     * <p>Массив пароля не изменяется: его обнуляет вызывающий код после использования.</p>
     */
    public AuthResult authenticate(String userId, char[] password) {
        char[] effective = password == null ? new char[0] : password;
        Optional<User> found = userId == null || userId.isBlank()
                ? Optional.empty()
                : users.find(userId);
        if (found.isEmpty()) {
            // Фиктивная проверка выравнивает время ответа для несуществующего пользователя.
            hasher.verify(effective, dummyHash);
            return AuthResult.failure(AuthStatus.UNKNOWN);
        }
        User user = found.get();
        Optional<PasswordHash> stored = user.passwordHash();
        if (stored.isEmpty()) {
            return AuthResult.failure(AuthStatus.NO_PASSWORD);
        }
        return hasher.verify(effective, stored.get())
                ? AuthResult.ok(user)
                : AuthResult.failure(AuthStatus.INVALID);
    }

    @Override
    public String toString() {
        return "Authenticator[users=" + users.users().size() + ", iterations=" + hasher.iterations() + "]";
    }
}
