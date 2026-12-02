package ru.etu.mopis.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.audit.AuditEntry;
import ru.etu.mopis.auth.Authenticator;
import ru.etu.mopis.error.CommandOutcome;
import ru.etu.mopis.fsm.ActionPreview;
import ru.etu.mopis.ui.audit.AuditTableModel;
import ru.etu.mopis.ui.graph.StateGraphModel;
import ru.etu.mopis.ui.login.LoginPresenter;
import ru.etu.mopis.ui.login.LoginView;
import ru.etu.mopis.ui.login.UserItem;
import ru.etu.mopis.ui.main.MainPresenter;
import ru.etu.mopis.ui.main.MainView;
import ru.etu.mopis.ui.objects.ObjectCardModel;
import ru.etu.mopis.ui.objects.ObjectPresenter;
import ru.etu.mopis.ui.objects.ObjectRow;
import ru.etu.mopis.ui.objects.ObjectView;
import ru.etu.mopis.ui.process.ProcessPresenter;
import ru.etu.mopis.ui.process.ProcessView;
import ru.etu.mopis.ui.process.ProcessViewState;
import ru.etu.mopis.ui.support.UiTestHarness;
import ru.etu.mopis.user.UserDirectory;

/**
 * Сквозной сценарий основного приложения без Swing: вход → список объектов → карточка →
 * запуск процесса → выполнение действия → журнал → схема.
 *
 * <p>Сценарий проверяет только публичное поведение presenters и сервисов; окна и диалоги
 * покрываются отдельными smoke-тестами.</p>
 */
@DisplayName("Сквозной сценарий UI")
class UiFlowTest {

    private static final String PASSWORD = "ui-flow-password";

    private AppContext context;
    private UserDirectory users;
    private FakeLoginView loginView;
    private FakeView view;
    private LoginPresenter login;
    private MainPresenter main;
    private ObjectPresenter objects;
    private ProcessPresenter process;

    @BeforeEach
    void setUp() {
        context = UiTestHarness.context();
        users = UiTestHarness.hashedUsers(context.model(), PASSWORD);
        loginView = new FakeLoginView();
        view = new FakeView();
        login = new LoginPresenter(users, new Authenticator(users, context.hasher()),
                context.sessions(), loginView, new UiTestHarness.FakeScheduler());
        main = new MainPresenter(context, view);
        objects = new ObjectPresenter(context, view);
        process = new ProcessPresenter(context, view);
    }

    @Test
    @DisplayName("U7: вход, объект, запуск, действие, журнал и схема работают вместе")
    void fullHappyPath() {
        login.init();
        assertTrue(login.attempt("ivanov", PASSWORD.toCharArray()));
        assertTrue(context.sessions().currentUser().isPresent());
        assertEquals("ivanov", context.sessions().requireUser().id());

        main.refresh();
        assertTrue(view.user.contains("ivanov"));
        ObjectRow row = view.rows.stream()
                .filter(item -> item.id().equals("cmp-1"))
                .findFirst().orElseThrow();
        assertEquals("component", row.classId());
        assertFalse(row.running());

        ObjectCardModel.Card card = objects.select("cmp-1").orElseThrow();
        assertEquals("cmp-1", card.objectId());
        assertNotNull(view.card);

        process.selectObject("cmp-1");
        assertTrue(view.processState.startAllowed());
        assertFalse(view.processState.running());

        assertTrue(process.startProcess());
        assertTrue(view.processState.running());
        assertEquals("declared", view.processState.stateId());
        assertEquals(1, context.memoryLog().size());

        ActionPreview action = process.currentActions().stream()
                .filter(ActionPreview::executable)
                .findFirst().orElseThrow();
        assertTrue(process.execute(action.actionId()));
        assertEquals("editing", view.processState.stateId());
        assertTrue(view.status.contains("Выполнено"));
        assertEquals(2, context.memoryLog().size(), "ровно одна запись на команду");

        AuditTableModel audit = new AuditTableModel(context.clock());
        audit.setEntries(context.memoryLog().entries());
        assertEquals(2, audit.getRowCount());
        AuditEntry startEntry = audit.entryAt(0);
        assertEquals("start", startEntry.commandType());
        assertEquals("ivanov", startEntry.userId());
        assertEquals("cmp-1", startEntry.objectId());
        assertEquals(CommandOutcome.ACCEPTED, startEntry.result());
        AuditEntry actionEntry = audit.entryAt(1);
        assertEquals("action", actionEntry.commandType());
        assertEquals(action.actionId(), actionEntry.actionId());

        StateGraphModel graph = StateGraphModel.build(
                context.model().templates().requireForClass("component"),
                context.model().classes(), view.processState.stateId(),
                process.executableActionIds());
        assertEquals("editing", graph.currentStateId());
        assertTrue(graph.currentNode().isPresent());
        assertTrue(graph.edges().stream().anyMatch(edge -> edge.actionId().equals("submit")));
    }

    @Test
    @DisplayName("U7: отказ по роли не меняет состояние и записывается в журнал")
    void roleRejectionKeepsProcessAndIsAudited() {
        context.sessions().open(context.model().users().require("ivanov"));
        process.selectObject("cmp-1");
        assertTrue(process.startProcess());

        context.sessions().open(context.model().users().require("petrov"));
        process.selectObject("cmp-1");

        ActionPreview denied = process.currentActions().stream()
                .filter(preview -> !preview.executable())
                .findFirst().orElseThrow();
        assertTrue(denied.reason().contains("роль"));
        assertFalse(process.execute(denied.actionId()));

        assertEquals("declared", view.processState.stateId());
        assertTrue(view.rejected.contains("роль"));
        assertEquals(2, context.memoryLog().size());
        AuditEntry last = context.memoryLog().last();
        assertEquals(CommandOutcome.REJECTED, last.result());
        assertEquals("declared", last.stateAfter());
        assertNotNull(last.reason());
    }

    @Test
    @DisplayName("U7: выход из сессии блокирует команды до нового входа")
    void logoutBlocksCommands() {
        context.sessions().open(context.model().users().require("ivanov"));
        process.selectObject("cmp-1");
        assertTrue(process.startProcess());

        context.sessions().logout();
        main.onLogout();
        process.clear();

        assertEquals(0, process.currentActions().size());
        assertFalse(process.startProcess());
        assertEquals("вход не выполнен", view.rejected);
        assertEquals(1, context.memoryLog().size(), "после выхода новых записей нет");
        assertTrue(main.selectedObjectId().isEmpty());
    }

    private static final class FakeLoginView implements LoginView {

        private final List<UserItem> users = new ArrayList<>();
        private String error = "";
        private boolean busy;
        private boolean closed;

        @Override
        public void showUsers(List<UserItem> users) {
            this.users.clear();
            this.users.addAll(users);
        }

        @Override
        public void showError(String message) {
            this.error = message;
        }

        @Override
        public void clearError() {
            this.error = "";
        }

        @Override
        public void setBusy(boolean busy) {
            this.busy = busy;
        }

        @Override
        public void closeDialog() {
            this.closed = true;
        }
    }

    private static final class FakeView implements MainView, ObjectView, ProcessView {

        private List<ObjectRow> rows = List.of();
        private ObjectCardModel.Card card;
        private ProcessViewState processState;
        private List<ActionPreview> actions = List.of();
        private String status = "";
        private String user = "";
        private String rejected = "";

        @Override
        public void showObjects(List<ObjectRow> rows) {
            this.rows = new ArrayList<>(rows);
        }

        @Override
        public void showCard(ObjectCardModel.Card card) {
            this.card = card;
        }

        @Override
        public void showStatus(String message) {
            this.status = message;
        }

        @Override
        public void showUser(String label) {
            this.user = label;
        }

        @Override
        public void showObjectError(String message) {
            this.status = message;
        }

        @Override
        public void showProcess(ProcessViewState state, List<ActionPreview> actions) {
            this.processState = state;
            this.actions = new ArrayList<>(actions);
        }

        @Override
        public void showProcessStatus(String message) {
            this.status = message;
        }

        @Override
        public void showProcessRejected(String reason) {
            this.rejected = reason;
        }

        @Override
        public void showProcessError(String title, String message) {
            this.status = title + ": " + message;
        }
    }
}
