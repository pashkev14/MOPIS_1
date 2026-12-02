package ru.etu.mopis.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.etu.mopis.config.ApplicationModel;
import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.support.TestHarness;
import ru.etu.mopis.type.Obj;

@DisplayName("Сохранение objects.yaml: staging, проверка загрузчиком, атомарная замена")
class ObjectPersistenceTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-02T10:15:30Z"), ZoneOffset.UTC);

    @TempDir
    Path tempDir;

    private Path prepareConfig() throws IOException {
        Path config = tempDir.resolve("config");
        TestHarness.copyStandardConfig(config);
        return config;
    }

    private static ObjectService service(TestHarness harness) {
        return new ObjectService(harness.model().classes(), harness.model().objects(), harness.engine());
    }

    private ObjectPersistence persistence() {
        return new ObjectPersistence(new ConfigurationLoader(), CLOCK);
    }

    @Test
    @DisplayName("O5: сохранённый objects.yaml загружается и сохраняет типы, default и null")
    void savedObjectsAreReloadable() throws IOException {
        Path config = prepareConfig();
        TestHarness harness = TestHarness.from(config);
        ObjectService service = service(harness);

        Map<String, Object> values = new HashMap<>();
        values.put("designation", "123");
        values.put("mass", null);
        values.put("is_produced", "yes");
        service.create("component", "saved-1", values);

        persistence().save(config, harness.model().objects(), tempDir);

        ApplicationModel reloaded = new ConfigurationLoader().load(config);
        Obj saved = reloaded.objects().require("saved-1");
        assertEquals("component", saved.classId());
        assertEquals("123", saved.value("designation"), "число-строка остаётся строкой");
        assertNull(saved.value("mass"), "явный null сохранён");
        assertEquals("yes", saved.value("is_produced"), "YAML 1.1 boolean остаётся строкой");
        assertEquals(Long.valueOf(0), saved.value("suppliers_count"), "default записан явно");

        Obj explicitNull = reloaded.objects().require("cmp-explicit-null");
        assertNull(explicitNull.value("suppliers_count"));
        Obj undefined = reloaded.objects().require("cmp-undefined");
        assertNull(undefined.value("designation"));
        assertEquals(new BigDecimal("0.5"), undefined.value("mass"));
    }

    @Test
    @DisplayName("O5: строки, похожие на booleans, цитируются в файле")
    void booleanLikeStringsAreQuoted() throws IOException {
        Path config = prepareConfig();
        TestHarness harness = TestHarness.from(config);

        persistence().save(config, harness.model().objects(), tempDir);

        String written = Files.readString(config.resolve("objects.yaml"));
        assertTrue(written.contains("\"is_produced\": \"yes\""), written);
        assertTrue(written.contains("\"is_produced\": \"no\""), written);
    }

    @Test
    @DisplayName("O5: backup создаётся, staging удаляется")
    void backupIsCreatedAndStagingRemoved() throws IOException {
        Path config = prepareConfig();
        TestHarness harness = TestHarness.from(config);

        persistence().save(config, harness.model().objects(), tempDir);

        assertTrue(Files.isRegularFile(tempDir.resolve("target")
                .resolve("config-backup-20261202-101530-000").resolve("objects.yaml")));
        try (Stream<Path> target = Files.list(tempDir.resolve("target"))) {
            assertFalse(target.anyMatch(path -> path.getFileName().toString().startsWith("object-staging-")));
        }
    }

    @Test
    @DisplayName("O5: повторное сохранение идемпотентно по содержимому objects.yaml")
    void secondSaveKeepsContent() throws IOException {
        Path config = prepareConfig();
        TestHarness harness = TestHarness.from(config);
        persistence().save(config, harness.model().objects(), tempDir);
        String first = Files.readString(config.resolve("objects.yaml"));

        persistence().save(config, harness.model().objects(), tempDir);

        assertEquals(first, Files.readString(config.resolve("objects.yaml")));
    }

    @Test
    @DisplayName("O5: отказ загрузчика не портит исходный objects.yaml")
    void loaderFailureKeepsOriginalFile() throws IOException {
        Path config = prepareConfig();
        String before = Files.readString(config.resolve("objects.yaml"));
        ObjectRepositorySource source = new ObjectRepositorySource();
        TestHarness.write(config.resolve("process.yaml"), """
                process: broken
                class: missing-class
                """);

        ObjectValidationException error = assertThrows(ObjectValidationException.class,
                () -> persistence().save(config, source.repository(), tempDir));

        assertTrue(error.getMessage().contains("не удалось сохранить"));
        assertEquals(before, Files.readString(config.resolve("objects.yaml")));
    }

    @Test
    @DisplayName("O5: неполная конфигурация отклоняется до записи")
    void incompleteConfigIsRejected() throws IOException {
        Path config = tempDir.resolve("partial");
        Files.createDirectories(config);
        Files.copy(Path.of("config", "classes.yaml"), config.resolve("classes.yaml"));
        String before = Files.readString(config.resolve("classes.yaml"));

        ObjectValidationException error = assertThrows(ObjectValidationException.class,
                () -> persistence().save(config, new ObjectRepositorySource().repository(), tempDir));

        assertTrue(error.getMessage().contains("конфигурация неполна"));
        assertEquals(before, Files.readString(config.resolve("classes.yaml")));
    }

    @Test
    @DisplayName("O5: каталог конфигурации вне корня проекта отклоняется (path traversal)")
    void traversalIsRejected() throws IOException {
        Path root = tempDir.resolve("root");
        Path config = tempDir.resolve("outside");
        Files.createDirectories(root);
        Files.createDirectories(config);

        assertThrows(ObjectValidationException.class,
                () -> persistence().save(config, new ObjectRepositorySource().repository(), root));
        assertThrows(ObjectValidationException.class,
                () -> persistence().save(root, new ObjectRepositorySource().repository(), root));
    }

    /** Репозиторий штатной конфигурации для сценариев отказа. */
    private static final class ObjectRepositorySource {
        private final TestHarness harness = TestHarness.standard();

        private ru.etu.mopis.type.ObjectRepository repository() {
            return harness.model().objects();
        }
    }
}
