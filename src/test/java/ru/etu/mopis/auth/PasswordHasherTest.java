package ru.etu.mopis.auth;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("PBKDF2-хеширование паролей")
class PasswordHasherTest {

    private static final int ITERATIONS = 1_000;

    private final PasswordHasher hasher = new PasswordHasher(ITERATIONS);

    @Test
    @DisplayName("A1: хеш имеет алгоритм, итерации, соль 16 байт и хеш 32 байта")
    void hashHasExpectedShape() {
        char[] password = "secret".toCharArray();
        try {
            PasswordHash hash = hasher.hash(password);

            assertEquals(PasswordHash.ALGORITHM, hash.algorithm());
            assertEquals(ITERATIONS, hash.iterations());
            assertEquals(PasswordHash.SALT_BYTES, hash.salt().length);
            assertEquals(PasswordHash.HASH_BYTES, hash.hash().length);
        } finally {
            PasswordHasher.clear(password);
        }
    }

    @Test
    @DisplayName("A1: случайная соль делает хеши одного пароля разными")
    void randomSaltMakesHashesDifferent() {
        char[] password = "secret".toCharArray();
        try {
            PasswordHash first = hasher.hash(password);
            PasswordHash second = hasher.hash(password);

            assertNotEquals(first, second);
            assertFalse(Arrays.equals(first.salt(), second.salt()));
        } finally {
            PasswordHasher.clear(password);
        }
    }

    @Test
    @DisplayName("A1: фиксированная соль даёт воспроизводимый хеш")
    void fixedSaltIsDeterministic() {
        char[] password = "secret".toCharArray();
        byte[] salt = new byte[PasswordHash.SALT_BYTES];
        try {
            PasswordHash first = hasher.hash(password, salt, ITERATIONS);
            PasswordHash second = hasher.hash(password, salt, ITERATIONS);

            assertEquals(first, second);
            assertArrayEquals(first.hash(), second.hash());
        } finally {
            PasswordHasher.clear(password);
        }
    }

    @Test
    @DisplayName("A1/A6: верный пароль подтверждается, неверный — нет")
    void verifyChecksPassword() {
        char[] password = "correct horse".toCharArray();
        PasswordHash stored = hasher.hash(password);
        try {
            assertTrue(hasher.verify(password, stored));

            char[] wrong = "correct horse!".toCharArray();
            try {
                assertFalse(hasher.verify(wrong, stored), "неверный пароль не проходит");
            } finally {
                PasswordHasher.clear(wrong);
            }
        } finally {
            PasswordHasher.clear(password);
        }
    }

    @Test
    @DisplayName("A6: null-пароль и null-хеш дают false без исключения")
    void verifyHandlesNulls() {
        char[] password = "secret".toCharArray();
        try {
            assertFalse(hasher.verify(null, hasher.hash(password)));
            assertFalse(hasher.verify(password, null));
        } finally {
            PasswordHasher.clear(password);
        }
    }

    @Test
    @DisplayName("A1: PHC-строка разбирается обратно и проверяет пароль")
    void phcRoundTrips() {
        char[] password = "secret".toCharArray();
        try {
            PasswordHash hash = hasher.hash(password);
            String phc = hash.toPhc();

            assertFalse(phc.contains("="), "Base64 без padding: " + phc);
            PasswordHash parsed = PasswordHash.parse(phc);
            assertEquals(hash, parsed);
            assertTrue(hasher.verify(password, parsed));
        } finally {
            PasswordHasher.clear(password);
        }
    }

    @Test
    @DisplayName("A1: неверный формат PHC отклоняется AuthException")
    void parseRejectsMalformedPhc() {
        assertThrows(AuthException.class, () -> PasswordHash.parse(null));
        assertThrows(AuthException.class, () -> PasswordHash.parse(""));
        assertThrows(AuthException.class, () -> PasswordHash.parse("pbkdf2-sha256$1000$abc"));
        assertThrows(AuthException.class, () -> PasswordHash.parse("md5$1000$abc$def"));
        assertThrows(AuthException.class, () -> PasswordHash.parse("pbkdf2-sha256$x$abc$def"));
        assertThrows(AuthException.class, () -> PasswordHash.parse("pbkdf2-sha256$999$abc$def"));
        assertThrows(AuthException.class, () -> PasswordHash.parse("pbkdf2-sha256$1000001$abc$def"));
        assertThrows(AuthException.class, () -> PasswordHash.parse(
                "pbkdf2-sha256$1000$!!!$!!!"));
    }

    @Test
    @DisplayName("A1: длины соли и хеша проверяются")
    void parseRejectsWrongLengths() {
        String salt = java.util.Base64.getEncoder().withoutPadding()
                .encodeToString(new byte[PasswordHash.SALT_BYTES - 1]);
        String hash = java.util.Base64.getEncoder().withoutPadding()
                .encodeToString(new byte[PasswordHash.HASH_BYTES]);
        assertThrows(AuthException.class,
                () -> PasswordHash.parse("pbkdf2-sha256$1000$" + salt + "$" + hash));

        String goodSalt = java.util.Base64.getEncoder().withoutPadding()
                .encodeToString(new byte[PasswordHash.SALT_BYTES]);
        String shortHash = java.util.Base64.getEncoder().withoutPadding()
                .encodeToString(new byte[PasswordHash.HASH_BYTES - 1]);
        assertThrows(AuthException.class,
                () -> PasswordHash.parse("pbkdf2-sha256$1000$" + goodSalt + "$" + shortHash));
    }

    @Test
    @DisplayName("A5: toString не раскрывает соль и хеш")
    void toStringMasksSecrets() {
        char[] password = "secret".toCharArray();
        try {
            PasswordHash hash = hasher.hash(password);
            String text = hash.toString();

            assertTrue(text.contains("***"));
            assertFalse(text.contains(java.util.Base64.getEncoder().encodeToString(hash.hash())));
            assertFalse(text.contains(java.util.Base64.getEncoder().encodeToString(hash.salt())));
        } finally {
            PasswordHasher.clear(password);
        }
    }

    @Test
    @DisplayName("Итерации вне границ отклоняются конструктором")
    void hasherRejectsIterationsOutOfRange() {
        assertThrows(AuthException.class, () -> new PasswordHasher(PasswordHash.MIN_ITERATIONS - 1));
        assertThrows(AuthException.class, () -> new PasswordHasher(PasswordHash.MAX_ITERATIONS + 1));
    }

    @Test
    @DisplayName("hash отклоняет null-пароль и неверную соль")
    void hashRejectsInvalidArguments() {
        assertThrows(AuthException.class, () -> hasher.hash(null));
        assertThrows(AuthException.class,
                () -> hasher.hash("x".toCharArray(), new byte[3], ITERATIONS));
    }

    @Test
    @DisplayName("clear обнуляет массив пароля")
    void clearZeroesPassword() {
        char[] password = "secret".toCharArray();
        PasswordHasher.clear(password);
        assertArrayEquals(new char[password.length], password);
    }
}
