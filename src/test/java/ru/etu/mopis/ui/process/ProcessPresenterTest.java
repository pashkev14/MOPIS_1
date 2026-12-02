package ru.etu.mopis.ui.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.fsm.ActionPreview;
import ru.etu.mopis.fsm.StateMachine;
import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.support.UiTestHarness;

@DisplayName("Presenter процесса")
class ProcessPresenterTest {

    private AppContext context;
    private FakeView view;
    private ProcessPresenter presenter;

    @BeforeEach
    void setUp() {
        context = UiTestHarness.context();
        context.sessions().open(context.model().users().require("ivanov"));
        view = new FakeView();
        presenter = new ProcessPresenter(context, view);
    }

    @Test
    @DisplayName("U6: до запуска показывается шаблон и причина доступности")
    void showsTemplateBeforeStart() {
        presenter.selectObject("cmp-1");

        assertNotNull(view.state);
        assertFalse(view.state.running());
        assertTrue(view.state.startAllowed());
        assertEquals(machine().title(), view.state.processTitle());
        assertEquals(null, view.state.processId());
        assertEquals(machine().states().size(), view.state.states().size());
    }

    @Test
    @DisplayName("U6: запуск процесса и выполнение действия идут через ProcessService")
    void startsAndExecutes() {
        presenter.selectObject("cmp-1");

        assertTrue(presenter.startProcess());
        assertTrue(view.state.running());
        assertEquals(machine().initialState().id(), view.state.stateId());

        ActionPreview executable = presenter.currentActions().stream()
                .filter(ActionPreview::executable).findFirst().orElseThrow();
        String target = executable.targetStateId();

        assertTrue(presenter.execute(executable.actionId()));

        assertEquals(target, view.state.stateId());
        assertTrue(view.status.contains("Выполнено"));
        assertEquals(2, context.memoryLog().size(), "по одной записи журнала на команду");
    }

    @Test
    @DisplayName("U6: отказ по роли не меняет состояние и показывается баннером")
    void roleRejectionKeepsState() {
        presenter.selectObject("cmp-1");
        presenter.startProcess();
        String stateAfterStart = view.state.stateId();

        context.sessions().open(context.model().users().require("petrov"));
        presenter.selectObject("cmp-1");
        ActionPreview denied = presenter.currentActions().stream()
                .filter(preview -> !preview.executable()).findFirst().orElseThrow();
        assertTrue(denied.reason().contains("роль"));

        assertFalse(presenter.execute(denied.actionId()));

        assertEquals(stateAfterStart, view.state.stateId());
        assertTrue(view.rejected.contains("роль"));
        assertEquals(2, context.memoryLog().size());
    }

    @Test
    @DisplayName("U6: без сессии команды не отправляются")
    void noSessionRejectsWithoutCommand() {
        presenter.selectObject("cmp-1");
        context.sessions().logout();

        assertFalse(presenter.startProcess());

        assertEquals("вход не выполнен", view.rejected);
        assertEquals(0, context.memoryLog().size());
    }

    @Test
    @DisplayName("U6: для класса без шаблона запуск недоступен с причиной")
    void noTemplateDenied() {
        presenter.selectObject("itm-1");

        assertNotNull(view.state);
        assertFalse(view.state.startAllowed());
        assertTrue(view.state.startReason().contains("нет шаблона"));
        assertFalse(presenter.startProcess());
        assertTrue(view.rejected.contains("нет шаблона"));
    }

    @Test
    @DisplayName("U6: неизвестный объект очищает панель")
    void missingObjectShowsRejection() {
        presenter.selectObject("missing");

        assertEquals(null, view.state);
        assertTrue(view.rejected.contains("не найден"));
    }

    private StateMachine machine() {
        return context.model().templates().requireForClass("component");
    }

    private static final class FakeView implements ProcessView {

        private ProcessViewState state;
        private List<ActionPreview> actions = new ArrayList<>();
        private String status = "";
        private String rejected = "";
        private String error = "";

        @Override
        public void showProcess(ProcessViewState state, List<ActionPreview> actions) {
            this.state = state;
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
            this.error = message;
        }
    }
}
