package ru.etu.mopis.configeditor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.etu.mopis.command.CommandMessage;
import ru.etu.mopis.command.CommandResult;
import ru.etu.mopis.config.ApplicationModel;
import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.ObjectDraft;
import ru.etu.mopis.configeditor.draft.UserDraft;
import ru.etu.mopis.configeditor.support.DraftFixtures;
import ru.etu.mopis.configeditor.validate.DraftValidator;
import ru.etu.mopis.configeditor.yaml.DraftYamlReader;
import ru.etu.mopis.configeditor.yaml.DraftYamlWriter;
import ru.etu.mopis.error.CommandOutcome;
import ru.etu.mopis.fsm.ProcessEngine;
import ru.etu.mopis.command.ProcessService;
import ru.etu.mopis.audit.MemoryLog;
import ru.etu.mopis.support.TestHarness;

@DisplayName("E13: сохранённая редактором конфигурация работает в основной программе")
class ConfigEditorToAppTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-02T13:00:00Z"), ZoneOffset.UTC);

    @TempDir
    Path tempDir;

    private ConfigurationDraftService service() {
        return new ConfigurationDraftService(new DraftYamlReader(), new DraftYamlWriter(),
                new DraftValidator(), new ConfigurationLoader(), CLOCK);
    }

    @Test
    @DisplayName("E13: конфигурация, собранная редактором с нуля, загружается и исполняется")
    void draftCreatedFromScratchRuns() throws IOException {
        Path project = tempDir.resolve("project");
        Path config = project.resolve("config");

        ConfigurationDraft draft = DraftFixtures.minimal();
        // Добавим второго пользователя с паролем: вход в основную программу.
        UserDraft user = new UserDraft("user-2", "Второй пользователь");
        user.setRoles(java.util.List.of("worker"));
        draft.getUsers().add(user);

        var result = service().save(draft, config, project);

        assertTrue(result.saved(), result::message);
        ApplicationModel model = new ConfigurationLoader().load(config);
        assertTrue(model.objects().contains("obj-1"));
        assertEquals(2, model.users().users().size());

        ProcessEngine engine = new ProcessEngine(model.classes(), model.objects(),
                model.users(), model.templates());
        MemoryLog log = new MemoryLog();
        ProcessService service = new ProcessService(engine, log);

        CommandResult start = service.send(CommandMessage.start("user-1", "obj-1"));
        assertEquals(CommandOutcome.ACCEPTED, start.outcome());
        assertEquals("start", start.stateAfter());

        CommandResult action = service.send(CommandMessage.action("user-1", "obj-1", "go"));
        assertEquals(CommandOutcome.ACCEPTED, action.outcome());
        assertEquals("done", action.stateAfter());
        assertEquals(2, log.size(), "ровно одна запись на команду");
    }

    @Test
    @DisplayName("E13: правка стандартной конфигурации редактором не ломает CLI-сценарий")
    void editedStandardConfigStillRunsDemo() throws IOException {
        Path project = tempDir.resolve("project2");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);

        ConfigurationDraft draft = new DraftYamlReader().read(config);
        ObjectDraft extra = new ObjectDraft("cmp-editor-made", "component");
        extra.putValue("designation", "EDITOR-1");
        extra.putValue("mass", new java.math.BigDecimal("3.5"));
        extra.putValue("is_produced", "yes");
        extra.putValue("suppliers_count", 2L);
        extra.putValue("tech_process_approved", "yes");
        draft.getObjects().add(extra);

        assertTrue(service().save(draft, config, project).saved());

        ApplicationModel model = new ConfigurationLoader().load(config);
        assertTrue(model.objects().contains("cmp-editor-made"));

        ProcessEngine engine = new ProcessEngine(model.classes(), model.objects(),
                model.users(), model.templates());
        MemoryLog log = new MemoryLog();
        ProcessService processService = new ProcessService(engine, log);

        assertEquals(CommandOutcome.ACCEPTED,
                processService.send(CommandMessage.start("ivanov", "cmp-editor-made")).outcome());
        assertEquals(CommandOutcome.ACCEPTED,
                processService.send(CommandMessage.action("ivanov", "cmp-editor-made", "declare")).outcome());
        assertEquals(CommandOutcome.ACCEPTED,
                processService.send(CommandMessage.action("ivanov", "cmp-editor-made", "submit")).outcome());
    }

    @Test
    @DisplayName("E13: пароль, заданный редактором, подходит для входа в основную программу")
    void passwordSetInEditorWorksInApp() throws IOException {
        Path project = tempDir.resolve("project3");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);

        ConfigurationDraft draft = new DraftYamlReader().read(config);
        var hasher = new ru.etu.mopis.auth.PasswordHasher(1_000);
        draft.getUsers().getFirst().setPasswordHash(hasher.hash("editor-password".toCharArray()));

        assertTrue(service().save(draft, config, project).saved());

        ApplicationModel model = new ConfigurationLoader().load(config);
        var authenticator = new ru.etu.mopis.auth.Authenticator(model.users(),
                new ru.etu.mopis.auth.PasswordHasher(1_000));
        String userId = draft.getUsers().getFirst().getId();

        var success = authenticator.authenticate(userId, "editor-password".toCharArray());
        assertTrue(success.ok());
        assertFalse(authenticator.authenticate(userId, "wrong-password".toCharArray()).ok());
        assertTrue(success.user().passwordHash().isPresent());
    }

    @Test
    @DisplayName("E13: сохранённый файл не содержит открытого пароля")
    void noPlaintextPasswordOnDisk() throws IOException {
        Path project = tempDir.resolve("project4");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);

        ConfigurationDraft draft = new DraftYamlReader().read(config);
        draft.getUsers().getFirst().setPasswordHash(new ru.etu.mopis.auth.PasswordHasher(1_000)
                .hash("very-secret-value".toCharArray()));
        service().save(draft, config, project);

        assertFalse(Files.readString(config.resolve("users.yaml")).contains("very-secret-value"));
        assertTrue(Files.readString(config.resolve("users.yaml")).contains("pbkdf2-sha256$"));
    }

    @Test
    @DisplayName("E13: demo.yaml редактор не создаёт и не трогает")
    void demoFileUntouched() throws IOException {
        Path project = tempDir.resolve("project5");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);
        String demoBefore = Files.readString(TestHarness.CONFIG_DIR.resolve(TestHarness.DEMO_FILE));

        ConfigurationDraft draft = new DraftYamlReader().read(config);
        service().save(draft, config, project);

        assertEquals(demoBefore, Files.readString(TestHarness.CONFIG_DIR.resolve(TestHarness.DEMO_FILE)));
        assertTrue(Files.notExists(config.resolve("demo.yaml")));
    }

    @Test
    @DisplayName("E13: новые действия и состояния редактора участвуют в процессе")
    void newStateAndActionTakeEffect() throws IOException {
        Path project = tempDir.resolve("project6");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);

        ConfigurationDraft draft = new DraftYamlReader().read(config);
        var process = draft.getProcess();
        var state = new ru.etu.mopis.configeditor.draft.StateDraft("archived", "Архив");
        state.setRoles(java.util.List.of("chief_designer"));
        process.getStates().add(state);
        var transition = new ru.etu.mopis.configeditor.draft.TransitionDraft(
                "allowed", "confirm_allow", "archived");
        process.getTransitions().removeIf(item -> item.getFrom().equals("allowed"));
        process.getTransitions().add(transition);

        var save = service().save(draft, config, project);
        assertTrue(save.saved(), save::message);

        ApplicationModel model = new ConfigurationLoader().load(config);
        var machine = model.templates().requireForClass("component");
        assertTrue(machine.states().containsKey("archived"));
        assertEquals("archived", machine.transitionsFrom("allowed", "confirm_allow")
                .getFirst().targetId());
    }

    @Test
    @DisplayName("E13: удаление объекта редактором отражается в загруженной модели")
    void removedObjectIsGone() throws IOException {
        Path project = tempDir.resolve("project7");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);

        ConfigurationDraft draft = new DraftYamlReader().read(config);
        draft.getObjects().removeIf(object -> object.getId().equals("cmp-heavy"));
        assertTrue(service().save(draft, config, project).saved());

        ApplicationModel model = new ConfigurationLoader().load(config);
        assertFalse(model.objects().contains("cmp-heavy"));
        assertTrue(model.objects().contains("cmp-1"));
    }

    @Test
    @DisplayName("E13: сохранённая конфигурация проходит UiFlowTest-сценарий (presenters)")
    void savedConfigWorksThroughUiPresenters() throws IOException {
        Path project = tempDir.resolve("project8");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);
        ConfigurationDraft draft = new DraftYamlReader().read(config);
        assertTrue(service().save(draft, config, project).saved());

        ApplicationModel model = new ConfigurationLoader().load(config);
        var context = ru.etu.mopis.ui.support.UiTestHarness.context(model, CLOCK);
        try {
            context.sessions().open(model.users().require("ivanov"));
            var view = new FakeObjectView();
            var presenter = new ru.etu.mopis.ui.objects.ObjectPresenter(context, view);

            assertNotNull(presenter.refresh());
            assertEquals(model.objects().all().size(), view.rows.size());
            assertTrue(presenter.createObject("component", "made-by-ui",
                    Map.of("designation", "UI-1")));
            assertTrue(context.objects().find("made-by-ui").isPresent());
        } finally {
            context.close();
        }
    }

    private static final class FakeObjectView implements ru.etu.mopis.ui.objects.ObjectView {
        private java.util.List<ru.etu.mopis.ui.objects.ObjectRow> rows = java.util.List.of();
        private ru.etu.mopis.ui.objects.ObjectCardModel.Card card;
        private String status = "";
        private String error = "";

        @Override
        public void showObjects(java.util.List<ru.etu.mopis.ui.objects.ObjectRow> rows) {
            this.rows = rows;
        }

        @Override
        public void showCard(ru.etu.mopis.ui.objects.ObjectCardModel.Card card) {
            this.card = card;
        }

        @Override
        public void showStatus(String message) {
            status = message;
        }

        @Override
        public void showObjectError(String message) {
            error = message;
        }
    }
}
