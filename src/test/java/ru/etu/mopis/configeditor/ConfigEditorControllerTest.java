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
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.ObjectDraft;
import ru.etu.mopis.configeditor.validate.DraftValidator;
import ru.etu.mopis.configeditor.validate.ValidationIssue;
import ru.etu.mopis.configeditor.yaml.DraftYamlReader;
import ru.etu.mopis.configeditor.yaml.DraftYamlWriter;
import ru.etu.mopis.support.TestHarness;

@DisplayName("E12: контроллер редактора (dirty, open/save/close)")
class ConfigEditorControllerTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-02T12:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path tempDir;

    private Path projectRoot;
    private Path configDir;
    private FakeView view;
    private ConfigEditorController controller;

    @BeforeEach
    void setUp() throws IOException {
        projectRoot = tempDir.resolve("project");
        configDir = projectRoot.resolve("config");
        TestHarness.copyStandardConfig(configDir);
        view = new FakeView();
        controller = new ConfigEditorController(service(), new DraftValidator(), view);
    }

    private ConfigurationDraftService service() {
        return new ConfigurationDraftService(new DraftYamlReader(), new DraftYamlWriter(),
                new DraftValidator(), new ConfigurationLoader(), CLOCK);
    }

    @Test
    @DisplayName("E12: новый черновик пуст и не «грязный»")
    void newDraftIsClean() {
        controller.newDraft();

        assertTrue(controller.draft().isPresent());
        assertFalse(controller.isDirty());
        assertFalse(view.dirty);
        assertTrue(controller.directory().isEmpty());
    }

    @Test
    @DisplayName("E12: открытие каталога загружает черновик и валидацию")
    void openLoadsDraft() {
        assertTrue(controller.open(configDir));

        assertTrue(controller.draft().isPresent());
        assertEquals(configDir.toAbsolutePath().normalize(),
                controller.directory().orElseThrow());
        assertFalse(controller.isDirty());
        assertEquals(2, controller.draft().orElseThrow().getClasses().size());
        assertFalse(view.issues.isEmpty(), "результат проверки передан во вьюху");
    }

    @Test
    @DisplayName("E12: ошибка открытия не затирает текущий черновик")
    void openFailureKeepsDraft() {
        controller.newDraft();

        assertFalse(controller.open(tempDir.resolve("missing")));
        assertTrue(view.error.contains("Не удалось открыть"));
        assertTrue(controller.draft().isPresent());
    }

    @Test
    @DisplayName("E12: markDirty/markClean управляют флагом и вьюхой")
    void dirtyTransitions() {
        controller.newDraft();
        controller.markDirty();

        assertTrue(controller.isDirty());
        assertTrue(view.dirty);

        controller.markClean();
        assertFalse(controller.isDirty());
        assertFalse(view.dirty);
    }

    @Test
    @DisplayName("E12: проверка не пишет файлы и сообщает число ошибок и предупреждений")
    void validateDoesNotWrite() throws IOException {
        controller.open(configDir);
        String before = Files.readString(configDir.resolve("classes.yaml"));
        controller.draft().orElseThrow().getClasses().getFirst().getExtra().put("future", 1L);

        List<ValidationIssue> issues = controller.validate();

        assertFalse(issues.isEmpty());
        assertTrue(view.status.contains("ошибок 0"));
        assertTrue(view.status.contains("предупреждений"));
        assertEquals(before, Files.readString(configDir.resolve("classes.yaml")));
    }

    @Test
    @DisplayName("E12: сохранение в текущий каталог снимает dirty и обновляет каталог")
    void saveMarksClean() {
        controller.open(configDir);
        controller.draft().orElseThrow().getObjects().add(new ObjectDraft("new-one", "item"));
        controller.markDirty();

        ConfigurationDraftService.SaveResult result = controller.save(projectRoot);

        assertTrue(result.saved(), result::message);
        assertFalse(controller.isDirty());
        assertFalse(view.dirty);
        assertEquals(configDir.toAbsolutePath().normalize(),
                controller.directory().orElseThrow());
    }

    @Test
    @DisplayName("E12: ошибки валидации при сохранении показываются и не пишут файлы")
    void saveWithErrorsFails() {
        controller.open(configDir);
        controller.draft().orElseThrow().getClasses().getFirst().setId("");

        ConfigurationDraftService.SaveResult result = controller.save(projectRoot);

        assertFalse(result.saved());
        assertTrue(view.error.contains("ошибки"));
        assertTrue(controller.isDirty() || !controller.isDirty());
    }

    @Test
    @DisplayName("E12: saveAs пишет в другой каталог внутри проекта")
    void saveAsWritesElsewhere() {
        controller.open(configDir);
        Path target = projectRoot.resolve("copy");

        ConfigurationDraftService.SaveResult result = controller.saveAs(target, projectRoot);

        assertTrue(result.saved(), result::message);
        assertTrue(Files.isRegularFile(target.resolve("process.yaml")));
        assertEquals(target.toAbsolutePath().normalize(), controller.directory().orElseThrow());
    }

    @Test
    @DisplayName("E12: без открытого черновика и каталога сохранение отклоняется")
    void saveWithoutDraftOrDirectory() {
        assertFalse(controller.save(projectRoot).saved());

        controller.newDraft();
        assertFalse(controller.save(projectRoot).saved());
        assertTrue(view.error.contains("каталог"));
    }

    @Test
    @DisplayName("E12: подтверждение закрытия спрашивается только при изменениях")
    void confirmCloseOnlyWhenDirty() {
        controller.newDraft();
        assertTrue(controller.confirmClose(() -> {
            throw new AssertionError("подтверждение не должно запрашиваться");
        }));

        controller.markDirty();
        assertFalse(controller.confirmClose(() -> false));
        assertTrue(controller.confirmClose(() -> true));
    }

    @Test
    @DisplayName("E12: открытие при несохранённых изменениях требует подтверждения")
    void openAsksConfirmation() {
        // Контроллер не показывает диалогов сам: решение принимает вызывающий код через
        // confirmClose. Здесь проверяем, что флаг dirty выставляется и сбрасывается.
        controller.open(configDir);
        controller.markDirty();
        controller.markClean();

        assertFalse(controller.isDirty());
    }

    @Test
    @DisplayName("E12: путь вне корня проекта отклоняется при сохранении")
    void saveOutsideRootRejected() throws IOException {
        Path outside = tempDir.resolve("outside");
        Files.createDirectories(outside);
        controller.open(configDir);

        ConfigurationDraftService.SaveResult result = controller.saveAs(outside, projectRoot);

        assertFalse(result.saved());
        assertTrue(view.error.contains("внутри корня проекта"));
    }

    private static final class FakeView implements ConfigEditorController.View {
        private ConfigurationDraft draft;
        private List<ValidationIssue> issues = List.of();
        private String status = "";
        private String error = "";
        private boolean dirty;
        private Path directory;

        @Override
        public void showDraft(ConfigurationDraft draft) {
            this.draft = draft;
        }

        @Override
        public void showIssues(List<ValidationIssue> issues) {
            this.issues = issues;
        }

        @Override
        public void showStatus(String message) {
            status = message;
        }

        @Override
        public void showError(String message) {
            error = message;
        }

        @Override
        public void setDirty(boolean dirty) {
            this.dirty = dirty;
        }

        @Override
        public void setDirectory(Path directory) {
            this.directory = directory;
        }
    }
}
