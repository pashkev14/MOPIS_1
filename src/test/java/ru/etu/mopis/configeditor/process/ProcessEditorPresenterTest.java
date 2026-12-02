package ru.etu.mopis.configeditor.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.PredicateDraft;
import ru.etu.mopis.configeditor.draft.StateDraft;
import ru.etu.mopis.configeditor.draft.TransitionDraft;
import ru.etu.mopis.configeditor.support.DraftFixtures;

@DisplayName("E10: presenter процесса")
class ProcessEditorPresenterTest {

    private ConfigurationDraft draft;
    private FakeView view;
    private ProcessEditorPresenter presenter;
    private int changeCount;

    @BeforeEach
    void setUp() {
        draft = DraftFixtures.minimal();
        view = new FakeView();
        changeCount = 0;
        presenter = new ProcessEditorPresenter(draft, view, () -> changeCount++);
        presenter.refresh();
    }

    @Test
    @DisplayName("E10: вкладка показывает шаблон, действия, состояния, предикаты и переходы")
    void showsProcess() {
        assertEquals("flow", view.processId);
        assertEquals("derived", view.classId);
        assertEquals(List.of("worker"), view.createRoles);
        assertEquals(1, view.actions.size());
        assertEquals(2, view.states.size());
        assertEquals(2, view.predicates.size());
        assertEquals(1, view.transitions.size());
    }

    @Test
    @DisplayName("E10: шаблон обновляется целиком")
    void updateTemplate() {
        presenter.updateTemplate("flow2", "Новый поток", "base", List.of("worker"));

        assertEquals("flow2", draft.getProcess().getProcessId());
        assertEquals("base", draft.getProcess().getClassId());
        assertEquals(1, changeCount);
    }

    @Test
    @DisplayName("E10: действия добавляются, переименовываются и удаляются")
    void actionLifecycle() {
        assertTrue(presenter.addAction("stop", "Остановить").ok());
        assertTrue(presenter.renameAction("stop", "Стоп").ok());
        assertEquals("Стоп", draft.getProcess().action("stop").orElseThrow().getTitle());

        assertTrue(presenter.removeAction("stop").ok());
        assertFalse(presenter.addAction("go", "Дубль").ok());
        assertFalse(presenter.renameAction("ghost", "X").ok());
    }

    @Test
    @DisplayName("E10: используемое действие удалить нельзя")
    void usedActionCannotBeRemoved() {
        ProcessEditorPresenter.Result result = presenter.removeAction("go");

        assertFalse(result.ok());
        assertTrue(result.message().contains("переходах"));
        assertTrue(draft.getProcess().action("go").isPresent());
    }

    @Test
    @DisplayName("E10: состояния добавляются, первое становится начальным")
    void addStateMakesFirstInitial() {
        ConfigurationDraft empty = new ConfigurationDraft();
        ProcessEditorPresenter other = new ProcessEditorPresenter(empty, view, () -> { });

        assertTrue(other.addState("only", "Единственное").ok());
        StateDraft state = empty.getProcess().getStates().getFirst();

        assertTrue(state.isInitial());
    }

    @Test
    @DisplayName("E10: ровно одно начальное состояние — установка снимает прежний флаг")
    void setInitialIsExclusive() {
        assertTrue(presenter.setInitial("done").ok());

        assertFalse(draft.getProcess().state("start").orElseThrow().isInitial());
        assertTrue(draft.getProcess().state("done").orElseThrow().isInitial());
        assertTrue(presenter.setInitial("ghost").ok() == false);
    }

    @Test
    @DisplayName("E10: используемое состояние удалить нельзя")
    void usedStateCannotBeRemoved() {
        assertFalse(presenter.removeState("start").ok());
        assertFalse(presenter.removeState("done").ok());
        assertTrue(draft.getProcess().state("start").isPresent());
    }

    @Test
    @DisplayName("E10: роли состояния обновляются, конечное состояние может быть без ролей")
    void updateStateRoles() {
        assertTrue(presenter.updateState("done", "Завершено", true, List.of()).ok());

        StateDraft state = draft.getProcess().state("done").orElseThrow();
        assertEquals("Завершено", state.getTitle());
        assertTrue(state.isFinal());
        assertTrue(state.getRoles().isEmpty());
    }

    @Test
    @DisplayName("E10: предикаты добавляются, изменяются и удаляются")
    void predicateLifecycle() {
        PredicateDraft predicate = new PredicateDraft("by_class");
        predicate.setClassId("derived");
        predicate.setOperator("filled");
        assertTrue(presenter.addPredicate(predicate).ok());

        PredicateDraft changed = new PredicateDraft("by_class");
        changed.setClassId("base");
        changed.setOperator("filled");
        assertTrue(presenter.updatePredicate(changed).ok());
        assertEquals("base", draft.getProcess().predicate("by_class").orElseThrow()
                .getClassId().orElseThrow());

        assertTrue(presenter.removePredicate("by_class").ok());
        assertTrue(presenter.addPredicate(new PredicateDraft("by_class")).ok());
    }

    @Test
    @DisplayName("E10: используемый в ДНФ предикат удалить нельзя")
    void usedPredicateCannotBeRemoved() {
        ProcessEditorPresenter.Result result = presenter.removePredicate("code_filled");

        assertFalse(result.ok());
        assertTrue(result.message().contains("ссылаются"));
        assertTrue(draft.getProcess().predicate("code_filled").isPresent());
    }

    @Test
    @DisplayName("E10: переходы добавляются и удаляются")
    void transitionLifecycle() {
        assertTrue(presenter.addTransition(
                new TransitionDraft("done", "go", "start")).ok());
        assertEquals(2, draft.getProcess().getTransitions().size());

        assertTrue(presenter.removeTransition(1).ok());
        assertEquals(1, draft.getProcess().getTransitions().size());

        assertFalse(presenter.addTransition(new TransitionDraft("", "go", "done")).ok());
        assertFalse(presenter.removeTransition(5).ok());
    }

    @Test
    @DisplayName("E10: параметры класса шаблона доступны предикатам")
    void classParamsForPredicates() {
        assertEquals(List.of("code", "weight"), presenter.classParamIds());

        presenter.updateTemplate("flow", "Поток", "missing", List.of("worker"));
        assertTrue(presenter.classParamIds().isEmpty());
    }

    @Test
    @DisplayName("E10: замечания вкладки относятся к процессу")
    void issuesBelongToProcessTab() {
        draft.getProcess().getStates().forEach(state -> state.setInitial(false));

        assertTrue(presenter.issues().stream().allMatch(issue ->
                issue.tab() == ru.etu.mopis.configeditor.validate.ValidationIssue.Tab.PROCESS));
        assertFalse(presenter.issues().isEmpty());
    }

    @Test
    @DisplayName("E10: предпросмотр условия попадает в строку перехода")
    void transitionRowShowsCondition() {
        ProcessEditorPresenter.TransitionRow row = presenter.transitions().getFirst();

        assertEquals("start", row.from());
        assertEquals("go", row.action());
        assertEquals("done", row.target());
        assertTrue(row.condition().contains("code_filled"));
        assertTrue(row.condition().contains("НЕ weight_range"));
    }

    @Test
    @DisplayName("E10: таблица предикатов показывает источник, оператор и значение")
    void predicateRows() {
        ProcessEditorPresenter.PredicateRow filled = presenter.predicates().get(0);
        assertEquals("параметр code", filled.source());
        assertEquals("filled", filled.operator());
        assertEquals("—", filled.value());
        assertEquals("—", presenter.predicates().get(1).value());
    }

    @Test
    @DisplayName("E10: названия состояний доступны для подсказок")
    void stateTitles() {
        assertEquals("Начало", presenter.stateTitles().get("start"));
        assertTrue(presenter.roleIds().contains("worker"));
        assertEquals(List.of("base", "derived"), presenter.classIds());
    }

    private static final class FakeView implements ProcessEditorPresenter.View {
        private String processId = "";
        private String title = "";
        private String classId = "";
        private List<String> createRoles = List.of();
        private List<ProcessEditorPresenter.ActionRow> actions = List.of();
        private List<ProcessEditorPresenter.StateRow> states = List.of();
        private List<ProcessEditorPresenter.PredicateRow> predicates = List.of();
        private List<ProcessEditorPresenter.TransitionRow> transitions = List.of();
        private String message = "";
        private String error = "";

        @Override
        public void showTemplate(String processId, String title, String classId,
                                 List<String> createRoles) {
            this.processId = processId;
            this.title = title;
            this.classId = classId;
            this.createRoles = createRoles;
        }

        @Override
        public void showActions(List<ProcessEditorPresenter.ActionRow> rows) {
            actions = rows;
        }

        @Override
        public void showStates(List<ProcessEditorPresenter.StateRow> rows) {
            states = rows;
        }

        @Override
        public void showPredicates(List<ProcessEditorPresenter.PredicateRow> rows) {
            predicates = rows;
        }

        @Override
        public void showTransitions(List<ProcessEditorPresenter.TransitionRow> rows) {
            transitions = rows;
        }

        @Override
        public void showMessage(String message) {
            this.message = message;
        }

        @Override
        public void showError(String message) {
            this.error = message;
        }
    }
}
