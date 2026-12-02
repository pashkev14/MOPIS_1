package ru.etu.mopis.auth;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.spec.InvalidKeySpecException;
import java.util.Arrays;
import java.util.Objects;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * PBKDF2WithHmacSHA256-хеширование паролей с солью и постоянным по времени сравнением.
 *
 * <p>Открытый пароль существует только в переданном {@code char[]}; {@code String} пароля
 * не создаётся. Внутренний буфер {@link PBEKeySpec} обнуляется после каждого вызова.
 * Вызывающий код обязан обнулить свой массив в {@code finally} (метод {@link #clear(char[])}).</p>
 */
public final class PasswordHasher {

    /** Число итераций по умолчанию. */
    public static final int DEFAULT_ITERATIONS = 120_000;

    private static final String PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256";

    private final SecureRandom random;
    private final int iterations;

    public PasswordHasher() {
        this(DEFAULT_ITERATIONS);
    }

    public PasswordHasher(int iterations) {
        this(iterations, new SecureRandom());
    }

    public PasswordHasher(int iterations, SecureRandom random) {
        PasswordHash.validateIterations(iterations);
        this.iterations = iterations;
        this.random = Objects.requireNonNull(random, "random");
    }

    public int iterations() {
        return iterations;
    }

    /** Случайная соль требуемой длины. */
    public byte[] randomSalt() {
        byte[] salt = new byte[PasswordHash.SALT_BYTES];
        random.nextBytes(salt);
        return salt;
    }

    /** Хеш пароля со случайной солью и числом итераций этого экземпляра. */
    public PasswordHash hash(char[] password) {
        return hash(password, randomSalt(), iterations);
    }

    /**
     * Хеш пароля с заданной солью и числом итераций (для тестов и воспроизводимых векторов).
     *
     * @throws AuthException если пароль не задан, соль неверной длины или итерации вне границ
     */
    public PasswordHash hash(char[] password, byte[] salt, int iterations) {
        if (password == null) {
            throw new AuthException("пароль не задан");
        }
        byte[] derived = derive(password, salt, iterations);
        return new PasswordHash(PasswordHash.ALGORITHM, iterations, salt, derived);
    }

    /**
     * Проверка пароля. Неверный пароль, неподдерживаемая соль или исключение криптопровайдера
     * дают {@code false}; исключение наружу не выбрасывается.
     */
    public boolean verify(char[] password, PasswordHash stored) {
        if (password == null || stored == null) {
            return false;
        }
        try {
            byte[] candidate = derive(password, stored.salt(), stored.iterations());
            return MessageDigest.isEqual(candidate, stored.hash());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Обнуление массива пароля; безопасно для {@code null}. */
    public static void clear(char[] password) {
        if (password != null) {
            Arrays.fill(password, '\0');
        }
    }

    private static byte[] derive(char[] password, byte[] salt, int iterations) {
        PasswordHash.validateIterations(iterations);
        if (salt == null || salt.length != PasswordHash.SALT_BYTES) {
            throw new AuthException("неверная длина соли хеша пароля");
        }
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, PasswordHash.HASH_BYTES * 8);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM);
            return factory.generateSecret(spec).getEncoded();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw new IllegalStateException("криптопровайдер не поддерживает " + PBKDF2_ALGORITHM, e);
        } finally {
            spec.clearPassword();
        }
    }

    @Override
    public String toString() {
        return "PasswordHasher[iterations=" + iterations + "]";
    }
}
