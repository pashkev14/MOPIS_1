package ru.etu.mopis.auth;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Base64;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.etu.mopis.config.ApplicationModel;
import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.error.ConfigurationException;
import ru.etu.mopis.support.TestHarness;

@DisplayName("Необязательный password_hash в users.yaml")
class UserPasswordConfigTest {

    private static final String ROLES = """
            roles:
              - id: developer
                title: Разработчик
              - id: kb
                title: Конструкторское бюро
              - id: to
                title: Технологический отдел
              - id: omts
                title: Отдел снабжения
              - id: chief_designer
                title: Главный конструктор
            """;

    @TempDir
    Path tempDir;

    private Path configWithUsers(String usersSection) throws Exception {
        Path config = tempDir.resolve("config");
        TestHarness.copyStandardConfig(config);
        TestHarness.write(config.resolve("users.yaml"), ROLES + "\n" + usersSection);
        return config;
    }

    private String phcFor(String password) {
        char[] chars = password.toCharArray();
        try {
            return new PasswordHasher(1_000).hash(chars).toPhc();
        } finally {
            PasswordHasher.clear(chars);
        }
    }

    @Test
    @DisplayName("A1: корректный password_hash загружается и проверяется")
    void validHashIsLoaded() throws Exception {
        String phc = phcFor("secret");
        Path config = configWithUsers("""
                users:
                  - id: ivanov
                    name: Иванов И. И.
                    roles: [developer]
                    password_hash: "%s"
                """.formatted(phc));

        ApplicationModel model = new ConfigurationLoader().load(config);
        var user = model.users().require("ivanov");

        assertTrue(user.passwordHash().isPresent());
        assertEquals(PasswordHash.parse(phc), user.passwordHash().orElseThrow());
        char[] password = "secret".toCharArray();
        try {
            assertTrue(new PasswordHasher(1_000).verify(password, user.passwordHash().orElseThrow()));
        } finally {
            PasswordHasher.clear(password);
        }
    }

    @Test
    @DisplayName("A1: отсутствие password_hash допустимо")
    void missingHashIsAllowed() {
        ApplicationModel model = new ConfigurationLoader().load(TestHarness.CONFIG_DIR);

        model.users().users().values().forEach(user ->
                assertTrue(user.passwordHash().isEmpty(), "у пользователя нет хеша: " + user.id()));
    }

    @Test
    @DisplayName("A1: неверный формат отклоняется ConfigurationException с id пользователя")
    void malformedHashFailsFast() throws Exception {
        Path config = configWithUsers("""
                users:
                  - id: ivanov
                    roles: [developer]
                    password_hash: "broken"
                """);

        ConfigurationException error = assertThrows(ConfigurationException.class,
                () -> new ConfigurationLoader().load(config));
        assertTrue(error.getMessage().contains("ivanov"));
        assertTrue(error.getMessage().contains("password_hash"));
        assertFalse(error.getMessage().contains("broken"), "значение хеша не попадает в сообщение");
    }

    @Test
    @DisplayName("A1: нестроковый password_hash отклоняется")
    void nonTextualHashFailsFast() throws Exception {
        Path config = configWithUsers("""
                users:
                  - id: ivanov
                    roles: [developer]
                    password_hash: 123
                """);

        ConfigurationException error = assertThrows(ConfigurationException.class,
                () -> new ConfigurationLoader().load(config));
        assertTrue(error.getMessage().contains("ivanov"));
    }

    @Test
    @DisplayName("A1: пустой password_hash отклоняется")
    void blankHashFailsFast() throws Exception {
        Path config = configWithUsers("""
                users:
                  - id: ivanov
                    roles: [developer]
                    password_hash: "   "
                """);

        assertThrows(ConfigurationException.class,
                () -> new ConfigurationLoader().load(config));
    }

    @Test
    @DisplayName("A1: неизвестный алгоритм и итерации вне границ отклоняются")
    void algorithmAndIterationsAreValidated() throws Exception {
        String salt = Base64.getEncoder().withoutPadding()
                .encodeToString(new byte[PasswordHash.SALT_BYTES]);
        String hash = Base64.getEncoder().withoutPadding()
                .encodeToString(new byte[PasswordHash.HASH_BYTES]);

        Path wrongAlgorithm = configWithUsers("""
                users:
                  - id: ivanov
                    roles: [developer]
                    password_hash: "pbkdf2-sha512$1000$%s$%s"
                """.formatted(salt, hash));
        assertThrows(ConfigurationException.class,
                () -> new ConfigurationLoader().load(wrongAlgorithm));

        Path tooFewIterations = configWithUsers("""
                users:
                  - id: ivanov
                    roles: [developer]
                    password_hash: "pbkdf2-sha256$999$%s$%s"
                """.formatted(salt, hash));
        assertThrows(ConfigurationException.class,
                () -> new ConfigurationLoader().load(tooFewIterations));
    }

    @Test
    @DisplayName("A5: User.toString не содержит хеш")
    void userToStringDoesNotLeakHash() throws Exception {
        String phc = phcFor("secret");
        Path config = configWithUsers("""
                users:
                  - id: ivanov
                    roles: [developer]
                    password_hash: "%s"
                """.formatted(phc));

        var user = new ConfigurationLoader().load(config).users().require("ivanov");
        String text = user.toString();

        assertEquals("User[ivanov:[developer]]", text);
        assertFalse(text.contains(phc));
    }

    @Test
    @DisplayName("A1: стандартная конфигурация загружается без изменений")
    void standardConfigStillLoads() {
        assertDoesNotThrow(() -> new ConfigurationLoader().load(TestHarness.CONFIG_DIR));
    }
}
