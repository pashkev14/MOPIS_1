package ru.etu.mopis.auth;

import java.util.Arrays;
import java.util.Base64;
import java.util.Objects;

/**
 * Сохранённый хеш пароля в формате PHC:
 * {@code pbkdf2-sha256$<iterations>$<salt-base64>$<hash-base64>}.
 *
 * <p>Соль — ровно 16 байт, хеш — ровно 32 байта, итерации — от 1000 до 1 000 000
 * (защита от CPU-DoS при чтении конфигурации). Неверный формат — {@link AuthException}.</p>
 *
 * <p>{@link #toString()} маскирует соль и хеш, чтобы они не попадали в журнал и сообщения.
 * Значение неизменяемо: массивы копируются при создании и при чтении.</p>
 */
public record PasswordHash(String algorithm, int iterations, byte[] salt, byte[] hash) {

    /** Имя алгоритма в PHC-строке. */
    public static final String ALGORITHM = "pbkdf2-sha256";

    /** Нижняя граница числа итераций. */
    public static final int MIN_ITERATIONS = 1_000;

    /** Верхняя граница числа итераций (защита от CPU-DoS). */
    public static final int MAX_ITERATIONS = 1_000_000;

    /** Длина соли в байтах. */
    public static final int SALT_BYTES = 16;

    /** Длина хеша в байтах. */
    public static final int HASH_BYTES = 32;

    public PasswordHash {
        if (!ALGORITHM.equals(algorithm)) {
            throw new AuthException("неподдерживаемый алгоритм хеша пароля");
        }
        validateIterations(iterations);
        if (salt == null || salt.length != SALT_BYTES) {
            throw new AuthException("неверная длина соли хеша пароля");
        }
        if (hash == null || hash.length != HASH_BYTES) {
            throw new AuthException("неверная длина хеша пароля");
        }
        salt = salt.clone();
        hash = hash.clone();
    }

    /** Проверка допустимого числа итераций. */
    public static void validateIterations(int iterations) {
        if (iterations < MIN_ITERATIONS || iterations > MAX_ITERATIONS) {
            throw new AuthException("недопустимое число итераций хеша пароля: " + iterations);
        }
    }

    /** PHC-строка для хранения в {@code users.yaml}. */
    public String toPhc() {
        Base64.Encoder encoder = Base64.getEncoder().withoutPadding();
        return ALGORITHM + '$' + iterations + '$' + encoder.encodeToString(salt) + '$'
                + encoder.encodeToString(hash);
    }

    /**
     * Разбор PHC-строки.
     *
     * @throws AuthException если формат, алгоритм, итерации или длины неверны
     */
    public static PasswordHash parse(String phc) {
        if (phc == null || phc.isBlank()) {
            throw new AuthException("неверный формат хеша пароля");
        }
        String[] parts = phc.trim().split("\\$", -1);
        if (parts.length != 4) {
            throw new AuthException("неверный формат хеша пароля");
        }
        if (!ALGORITHM.equals(parts[0])) {
            throw new AuthException("неподдерживаемый алгоритм хеша пароля");
        }
        int iterations;
        try {
            iterations = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            throw new AuthException("неверный формат хеша пароля", e);
        }
        byte[] salt;
        byte[] hash;
        try {
            salt = Base64.getDecoder().decode(parts[2]);
            hash = Base64.getDecoder().decode(parts[3]);
        } catch (IllegalArgumentException e) {
            throw new AuthException("неверный формат хеша пароля", e);
        }
        return new PasswordHash(parts[0], iterations, salt, hash);
    }

    @Override
    public byte[] salt() {
        return salt.clone();
    }

    @Override
    public byte[] hash() {
        return hash.clone();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        return other instanceof PasswordHash that
                && iterations == that.iterations
                && algorithm.equals(that.algorithm)
                && Arrays.equals(salt, that.salt)
                && Arrays.equals(hash, that.hash);
    }

    @Override
    public int hashCode() {
        return Objects.hash(algorithm, iterations, Arrays.hashCode(salt), Arrays.hashCode(hash));
    }

    @Override
    public String toString() {
        return "PasswordHash[" + algorithm + ", iterations=" + iterations + ", salt=***, hash=***]";
    }
}
