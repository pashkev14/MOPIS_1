package ru.etu.mopis.configeditor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.etu.mopis.auth.PasswordHasher;
import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.support.DraftFixtures;
import ru.etu.mopis.configeditor.validate.DraftValidator;
import ru.etu.mopis.configeditor.yaml.DraftYamlReader;
import ru.etu.mopis.configeditor.yaml.DraftYamlWriter;
import ru.etu.mopis.support.TestHarness;

@DisplayName("E16: откат при сбое записи четырёх файлов")
class AtomicSaveRollbackTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-02T14:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("E16: сбой замены оставляет все четыре исходных файла нетронутыми")
    void failedReplaceRestoresAllFiles() throws IOException {
        Path project = tempDir.resolve("project");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);
        var before = readAll(config);

        // Целевой каталог заменяем файлом: создать его не удастся, замена упадёт.
        Path fakeTarget = project.resolve("broken");
        Files.writeString(fakeTarget, "это файл, а не каталог");

        ConfigurationDraftService service = new ConfigurationDraftService(
                new DraftYamlReader(), new DraftYamlWriter(), new DraftValidator(),
                new ConfigurationLoader(), CLOCK);
        ConfigurationDraft draft = new DraftYamlReader().read(config);

        ConfigurationDraftService.SaveResult result = service.save(draft, fakeTarget, project);

        assertFalse(result.saved());
        assertEquals(before, readAll(config), "исходные файлы не изменились");
        var model = new ConfigurationLoader().load(config);
        assertTrue(model.objects().contains("cmp-1"));
    }

    @Test
    @DisplayName("E16: предупреждения не мешают записи, ошибки — блокируют")
    void warningsAllowedErrorsBlocked() throws IOException {
        Path project = tempDir.resolve("project2");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);
        ConfigurationDraftService service = new ConfigurationDraftService(
                new DraftYamlReader(), new DraftYamlWriter(), new DraftValidator(),
                new ConfigurationLoader(), CLOCK);
        ConfigurationDraft draft = new DraftYamlReader().read(config);
        draft.getObjects().getFirst().putValue("mass", 5000);

        ConfigurationDraftService.SaveResult withWarning = service.save(draft, config, project);

        assertTrue(withWarning.saved());
        assertTrue(withWarning.hasWarnings());
        draft.getClasses().getFirst().setTitle("");
        assertFalse(service.save(draft, config, project).saved());
    }

    @Test
    @DisplayName("E16: PasswordHash в сохранённом файле не раскрывается в сообщениях")
    void passwordHashStaysSecret() throws IOException {
        Path project = tempDir.resolve("project3");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);
        ConfigurationDraft draft = new DraftYamlReader().read(config);
        var hash = new PasswordHasher(1_000).hash("hidden-password".toCharArray());
        draft.getUsers().getFirst().setPasswordHash(hash);
        String salt = java.util.Base64.getEncoder().withoutPadding().encodeToString(hash.salt());

        ConfigurationDraftService service = new ConfigurationDraftService(
                new DraftYamlReader(), new DraftYamlWriter(), new DraftValidator(),
                new ConfigurationLoader(), CLOCK);
        ConfigurationDraftService.SaveResult result = service.save(draft, config, project);

        assertTrue(result.saved());
        assertFalse(result.message().contains(salt));

        ConfigurationDraft reread = new DraftYamlReader().read(config);
        assertTrue(reread.getUsers().getFirst().hasPassword());
        assertFalse(reread.getUsers().getFirst().toString().contains(salt));
    }

    @Test
    @DisplayName("E16: закрытый путь не создаёт «смесь» старых и новых файлов")
    void noMixedState() throws IOException {
        Path project = tempDir.resolve("project4");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);
        ConfigurationDraftService service = new ConfigurationDraftService(
                new DraftYamlReader(), new DraftYamlWriter(), new DraftValidator(),
                new ConfigurationLoader(), CLOCK);

        ConfigurationDraft invalid = new DraftYamlReader().read(config);
        invalid.getProcess().setProcessId("");
        assertFalse(service.save(invalid, config, project).saved());

        var model = new ConfigurationLoader().load(config);
        assertEquals("component_catalog_entry",
                model.templates().requireForClass("component").processId());
    }

    @Test
    @DisplayName("E16: черновик с пустым каталогом-сохранением отклоняется до записи")
    void emptyDraftFailsFast() throws IOException {
        Path project = tempDir.resolve("project5");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);
        ConfigurationDraftService service = new ConfigurationDraftService(
                new DraftYamlReader(), new DraftYamlWriter(), new DraftValidator(),
                new ConfigurationLoader(), CLOCK);

        ConfigurationDraftService.SaveResult result = service.save(
                new ConfigurationDraft(), config, project);

        assertFalse(result.saved());
        assertFalse(result.issues().isEmpty());
        assertTrue(DraftFixtures.minimal().getObjects().size() > 0);
    }

    private static java.util.List<String> readAll(Path directory) throws IOException {
        return DraftYamlReader.FILES.stream()
                .map(name -> {
                    try {
                        return Files.readString(directory.resolve(name));
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                })
                .toList();
    }
}
