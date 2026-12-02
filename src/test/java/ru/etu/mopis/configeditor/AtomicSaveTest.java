package ru.etu.mopis.configeditor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.ObjectDraft;
import ru.etu.mopis.configeditor.support.DraftFixtures;
import ru.etu.mopis.configeditor.validate.DraftValidator;
import ru.etu.mopis.configeditor.yaml.DraftYamlReader;
import ru.etu.mopis.configeditor.yaml.DraftYamlWriter;
import ru.etu.mopis.configeditor.yaml.DraftYamlException;
import ru.etu.mopis.support.TestHarness;

@DisplayName("E6: атомарное сохранение конфигурации")
class AtomicSaveTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-02T10:15:30Z"), ZoneOffset.UTC);

    @TempDir
    Path tempDir;

    private Path projectRoot;
    private Path configDir;

    private ConfigurationDraftService service() {
        return new ConfigurationDraftService(new DraftYamlReader(), new DraftYamlWriter(),
                new DraftValidator(), new ConfigurationLoader(), CLOCK);
    }

    private Path prepareConfig() throws IOException {
        projectRoot = tempDir.resolve("project");
        configDir = projectRoot.resolve("config");
        TestHarness.copyStandardConfig(configDir);
        return configDir;
    }

    @Test
    @DisplayName("E6: сохранение заменяет все четыре файла и загружается загрузчиком")
    void savesAllFourFiles() throws IOException {
        prepareConfig();
        ConfigurationDraft draft = new DraftYamlReader().read(configDir);
        draft.getObjects().add(new ObjectDraft("new-object", "item"));

        ConfigurationDraftService.SaveResult result = service().save(draft, configDir, projectRoot);

        assertTrue(result.saved(), () -> result.message() + " " + result.issues());
        var model = new ConfigurationLoader().load(configDir);
        assertTrue(model.objects().contains("new-object"));
        assertTrue(result.issues().stream().noneMatch(issue -> issue.isError()));
    }

    @Test
    @DisplayName("E6: перед заменой создаётся backup всех четырёх файлов")
    void createsBackup() throws IOException {
        prepareConfig();
        ConfigurationDraft draft = new DraftYamlReader().read(configDir);

        ConfigurationDraftService.SaveResult result = service().save(draft, configDir, projectRoot);

        assertTrue(result.saved());
        assertNotNull(result.backupDir());
        for (String name : DraftYamlReader.FILES) {
            assertTrue(Files.isRegularFile(result.backupDir().resolve(name)),
                    "в backup есть " + name);
        }
        assertTrue(result.backupDir().toString().contains("config-backup-20261202-101530"));
    }

    @Test
    @DisplayName("E6: ошибки валидации блокируют запись и не трогают файлы")
    void errorsBlockWrite() throws IOException {
        prepareConfig();
        String before = Files.readString(configDir.resolve("classes.yaml"));
        ConfigurationDraft draft = new DraftYamlReader().read(configDir);
        draft.getClasses().getFirst().setId("");

        ConfigurationDraftService.SaveResult result = service().save(draft, configDir, projectRoot);

        assertFalse(result.saved());
        assertTrue(result.issues().stream().anyMatch(issue -> issue.isError()));
        assertEquals(before, Files.readString(configDir.resolve("classes.yaml")));
    }

    @Test
    @DisplayName("E6: предупреждения не блокируют сохранение")
    void warningsDoNotBlock() throws IOException {
        prepareConfig();
        ConfigurationDraft draft = new DraftYamlReader().read(configDir);
        draft.getClasses().getFirst().getExtra().put("owner", "team");

        ConfigurationDraftService.SaveResult result = service().save(draft, configDir, projectRoot);

        assertTrue(result.saved());
        assertTrue(result.hasWarnings());
        assertTrue(Files.readString(configDir.resolve("classes.yaml")).contains("team"));
    }

    @Test
    @DisplayName("E6: staging-каталог удаляется после сохранения")
    void stagingIsRemoved() throws IOException {
        prepareConfig();
        ConfigurationDraft draft = new DraftYamlReader().read(configDir);

        service().save(draft, configDir, projectRoot);

        try (var paths = Files.list(projectRoot.resolve("target"))) {
            assertTrue(paths.noneMatch(path -> path.getFileName().toString()
                    .startsWith("config-staging-")));
        }
    }

    @Test
    @DisplayName("E6: черновик, не проходящий загрузчик, не пишется")
    void loaderFailureDoesNotWrite() throws IOException {
        prepareConfig();
        ConfigurationDraft draft = new DraftYamlReader().read(configDir);
        // Валидатор пропускает имя предиката без оператора, но загрузчик — нет.
        draft.getProcess().getPredicates().getFirst().setOperator("");

        ConfigurationDraftService.SaveResult result = service().save(draft, configDir, projectRoot);

        assertFalse(result.saved());
        assertTrue(result.message().contains("загрузчик") || !result.issues().isEmpty());
        var reloaded = new ConfigurationLoader().load(configDir);
        assertEquals("Включение нового комплектующего в справочник",
                reloaded.templates().requireForClass("component").title());
    }

    @Test
    @DisplayName("E6: каталог вне корня проекта отклоняется (path traversal)")
    void pathTraversalRejected() throws IOException {
        prepareConfig();
        Path outside = tempDir.resolve("outside");
        Files.createDirectories(outside);
        ConfigurationDraft draft = DraftFixtures.minimal();

        assertThrows(DraftYamlException.class,
                () -> service().save(draft, outside, projectRoot));
        assertThrows(DraftYamlException.class,
                () -> ConfigurationDraftService.normalizeTarget(
                        configDir.resolve("../../etc"), projectRoot));
    }

    @Test
    @DisplayName("E6: сохранение в новый каталог создаёт четыре файла")
    void savesIntoNewDirectory() throws IOException {
        projectRoot = tempDir.resolve("project2");
        Files.createDirectories(projectRoot);
        Path target = projectRoot.resolve("fresh");
        ConfigurationDraftService.SaveResult result = service()
                .save(DraftFixtures.minimal(), target, projectRoot);

        assertTrue(result.saved(), result::message);
        for (String name : DraftYamlReader.FILES) {
            assertTrue(Files.isRegularFile(target.resolve(name)));
        }
        var model = new ConfigurationLoader().load(target);
        assertTrue(model.objects().contains("obj-1"));
    }

    @Test
    @DisplayName("E6: сохранение идемпотентно — повторная запись не меняет файлы")
    void saveIsIdempotent() throws IOException {
        prepareConfig();
        ConfigurationDraft draft = new DraftYamlReader().read(configDir);
        service().save(draft, configDir, projectRoot);
        List<String> first = readAll(configDir);

        service().save(draft, configDir, projectRoot);
        List<String> second = readAll(configDir);

        assertEquals(first, second);
    }

    @Test
    @DisplayName("E6: backup прошлой версии не влияет на новую запись")
    void backupDoesNotRestoreOldVersion() throws IOException {
        prepareConfig();
        ConfigurationDraft draft = new DraftYamlReader().read(configDir);
        service().save(draft, configDir, projectRoot);

        ConfigurationDraft updated = new DraftYamlReader().read(configDir);
        updated.getObjects().add(new ObjectDraft("added-later", "item"));
        service().save(updated, configDir, projectRoot);

        var model = new ConfigurationLoader().load(configDir);
        assertTrue(model.objects().contains("added-later"));
    }

    @Test
    @DisplayName("E6: сервис читает, проверяет и сохраняет без контроллера")
    void serviceLoadValidateSave() throws IOException {
        prepareConfig();
        ConfigurationDraft draft = service().load(configDir);

        assertTrue(service().validate(draft).stream().noneMatch(issue -> issue.isError()));
        assertTrue(service().save(draft, configDir, projectRoot).saved());
    }

    @Test
    @DisplayName("E6: без каталога конфигурации сохранение отклоняется")
    void nullTargetRejected() {
        assertThrows(DraftYamlException.class,
                () -> ConfigurationDraftService.normalizeTarget(null, projectRoot));
        assertThrows(DraftYamlException.class,
                () -> ConfigurationDraftService.normalizeTarget(tempDir, null));
    }

    @Test
    @DisplayName("E6: корень проекта нельзя использовать как каталог конфигурации")
    void projectRootIsNotConfigDir() {
        assertThrows(DraftYamlException.class,
                () -> ConfigurationDraftService.normalizeTarget(tempDir, tempDir));
    }

    private static List<String> readAll(Path directory) throws IOException {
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
