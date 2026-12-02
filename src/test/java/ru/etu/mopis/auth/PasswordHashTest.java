package ru.etu.mopis.auth;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Значение PasswordHash")
class PasswordHashTest {

    private static final int ITERATIONS = 1_000;

    private static PasswordHash sample() {
        byte[] salt = new byte[PasswordHash.SALT_BYTES];
        byte[] hash = new byte[PasswordHash.HASH_BYTES];
        for (int i = 0; i < salt.length; i++) {
            salt[i] = (byte) i;
        }
        for (int i = 0; i < hash.length; i++) {
            hash[i] = (byte) (i + 1);
        }
        return new PasswordHash(PasswordHash.ALGORITHM, ITERATIONS, salt, hash);
    }

    @Test
    @DisplayName("A1: массивы копируются при создании и чтении")
    void arraysAreDefensive() {
        byte[] salt = new byte[PasswordHash.SALT_BYTES];
        byte[] hash = new byte[PasswordHash.HASH_BYTES];
        PasswordHash value = new PasswordHash(PasswordHash.ALGORITHM, ITERATIONS, salt, hash);

        salt[0] = 42;
        hash[0] = 42;
        assertArrayEquals(new byte[PasswordHash.SALT_BYTES], value.salt());
        assertArrayEquals(new byte[PasswordHash.HASH_BYTES], value.hash());

        byte[] read = value.salt();
        read[0] = 7;
        assertArrayEquals(new byte[PasswordHash.SALT_BYTES], value.salt());
        assertNotSame(value.hash(), value.hash());
    }

    @Test
    @DisplayName("A1: equals/hashCode сравнивают содержимое массивов")
    void equalityUsesArrayContent() {
        assertEquals(sample(), sample());
        assertEquals(sample().hashCode(), sample().hashCode());
    }

    @Test
    @DisplayName("A1: PHC-строка без padding и с ровно четырьмя частями")
    void phcFormat() {
        String phc = sample().toPhc();
        String[] parts = phc.split("\\$", -1);

        assertEquals(4, parts.length);
        assertEquals(PasswordHash.ALGORITHM, parts[0]);
        assertEquals(String.valueOf(ITERATIONS), parts[1]);
        assertEquals(sample(), PasswordHash.parse(phc));
    }

    @Test
    @DisplayName("A1: конструктор проверяет алгоритм, итерации и длины")
    void constructorValidates() {
        byte[] salt = new byte[PasswordHash.SALT_BYTES];
        byte[] hash = new byte[PasswordHash.HASH_BYTES];
        assertThrows(AuthException.class,
                () -> new PasswordHash("md5", ITERATIONS, salt, hash));
        assertThrows(AuthException.class,
                () -> new PasswordHash(PasswordHash.ALGORITHM, 1, salt, hash));
        assertThrows(AuthException.class,
                () -> new PasswordHash(PasswordHash.ALGORITHM, ITERATIONS, null, hash));
        assertThrows(AuthException.class,
                () -> new PasswordHash(PasswordHash.ALGORITHM, ITERATIONS, salt, null));
        assertThrows(AuthException.class,
                () -> new PasswordHash(PasswordHash.ALGORITHM, ITERATIONS, new byte[1], hash));
    }

    @Test
    @DisplayName("A1: границы итераций включительно допустимы")
    void iterationBoundsAreInclusive() {
        PasswordHash.validateIterations(PasswordHash.MIN_ITERATIONS);
        PasswordHash.validateIterations(PasswordHash.MAX_ITERATIONS);
        assertThrows(AuthException.class,
                () -> PasswordHash.validateIterations(PasswordHash.MIN_ITERATIONS - 1));
        assertThrows(AuthException.class,
                () -> PasswordHash.validateIterations(PasswordHash.MAX_ITERATIONS + 1));
    }
}
