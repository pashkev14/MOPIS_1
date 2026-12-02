package ru.etu.mopis.auth;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.user.User;
import ru.etu.mopis.user.UserDirectory;

@DisplayName("Аутентификация пользователя")
class AuthenticatorTest {

    private static final char[] PASSWORD = "correct-password".toCharArray();
    private static final int ITERATIONS = 1_000;

    private PasswordHasher hasher;
    private User userWithPassword;
    private User userWithoutPassword;
    private Authenticator authenticator;

    @BeforeEach
    void setUp() {
        hasher = new PasswordHasher(ITERATIONS);
        PasswordHash hash = hasher.hash(PASSWORD);
        userWithPassword = new User("alice", "Alice", Set.of("reader"), hash);
        userWithoutPassword = new User("bob", "Bob", Set.of("reader"), null);

        Map<String, String> roles = new LinkedHashMap<>();
        roles.put("reader", "Читатель");
        Map<String, User> users = new LinkedHashMap<>();
        users.put(userWithPassword.id(), userWithPassword);
        users.put(userWithoutPassword.id(), userWithoutPassword);
        authenticator = new Authenticator(new UserDirectory(roles, users), hasher);
    }

    @Test
    @DisplayName("A2: верный пароль даёт OK и пользователя")
    void correctPasswordReturnsOk() {
        AuthResult result = authenticator.authenticate("alice", PASSWORD.clone());

        assertEquals(AuthStatus.OK, result.status());
        assertTrue(result.ok());
        assertSame(userWithPassword, result.user());
    }

    @Test
    @DisplayName("A2: неверный пароль даёт INVALID без пользователя")
    void wrongPasswordReturnsInvalid() {
        char[] wrong = "wrong-password".toCharArray();
        try {
            AuthResult result = authenticator.authenticate("alice", wrong);
            assertEquals(AuthStatus.INVALID, result.status());
            assertFalse(result.ok());
            assertNull(result.user());
        } finally {
            PasswordHasher.clear(wrong);
        }
    }

    @Test
    @DisplayName("A2: пользователь без хеша даёт NO_PASSWORD")
    void userWithoutHashReturnsNoPassword() {
        AuthResult result = authenticator.authenticate("bob", PASSWORD.clone());

        assertEquals(AuthStatus.NO_PASSWORD, result.status());
        assertNull(result.user());
    }

    @Test
    @DisplayName("A2: неизвестный пользователь даёт UNKNOWN")
    void unknownUserReturnsUnknown() {
        AuthResult result = authenticator.authenticate("nobody", PASSWORD.clone());

        assertEquals(AuthStatus.UNKNOWN, result.status());
        assertNull(result.user());
    }

    @Test
    @DisplayName("A2: null/пустой id и null-пароль не бросают исключений")
    void nullAndBlankInputsAreFailures() {
        assertEquals(AuthStatus.UNKNOWN, authenticator.authenticate(null, PASSWORD.clone()).status());
        assertEquals(AuthStatus.UNKNOWN, authenticator.authenticate("  ", PASSWORD.clone()).status());
        assertEquals(AuthStatus.INVALID, authenticator.authenticate("alice", null).status());
    }

    @Test
    @DisplayName("A2: аутентификация не изменяет массив пароля — его обнуляет вызывающий")
    void passwordArrayIsNotModified() {
        char[] password = PASSWORD.clone();
        try {
            authenticator.authenticate("alice", password);
            assertArrayEquals(PASSWORD, password);
        } finally {
            PasswordHasher.clear(password);
        }
    }

    @Test
    @DisplayName("A5: toString не раскрывает хеш")
    void toStringDoesNotLeakHash() {
        String text = authenticator.toString();

        assertTrue(text.contains("users=2"));
        assertFalse(text.contains("password"));
    }

    @Test
    @DisplayName("AuthResult: успешный вход требует пользователя, неуспешный — нет")
    void authResultInvariants() {
        assertEquals(AuthStatus.OK, AuthResult.ok(userWithPassword).status());
        assertEquals(AuthStatus.INVALID, AuthResult.failure(AuthStatus.INVALID).status());
        org.junit.jupiter.api.Assertions.assertThrows(NullPointerException.class,
                () -> AuthResult.ok(null));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> AuthResult.failure(AuthStatus.OK));
    }

    @Test
    @DisplayName("неизвестный и неверный пароль различаются только статусом, без утечки id")
    void unknownAndInvalidAreDistinctStatuses() {
        AuthResult unknown = authenticator.authenticate("nobody", PASSWORD.clone());
        AuthResult invalid = authenticator.authenticate("alice", "bad".toCharArray());

        assertFalse(unknown.ok());
        assertFalse(invalid.ok());
        assertEquals(AuthStatus.UNKNOWN, unknown.status());
        assertEquals(AuthStatus.INVALID, invalid.status());
    }
}
