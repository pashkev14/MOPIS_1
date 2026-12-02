package ru.etu.mopis.configeditor.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.configeditor.draft.PredicateRef;
import ru.etu.mopis.configeditor.draft.TransitionDraft;
import ru.etu.mopis.configeditor.support.DraftFixtures;

@DisplayName("E11: редактор ДНФ перехода")
class TransitionDnfEditorTest {

    private FakeView view;
    private TransitionDraft transition;
    private TransitionDnfEditorPresenter presenter;

    @BeforeEach
    void setUp() {
        view = new FakeView();
        transition = new TransitionDraft("start", "go", "done");
        presenter = new TransitionDnfEditorPresenter(DraftFixtures.minimal().getProcess(),
                transition, view, () -> { });
        presenter.refresh();
    }

    @Test
    @DisplayName("E11: пустое условие — «всегда»")
    void emptyConditionIsAlways() {
        assertTrue(presenter.clauses().isEmpty());
        assertEquals("всегда", presenter.preview());
        assertTrue(view.refs.isEmpty());
    }

    @Test
    @DisplayName("E11: дизъюнкты добавляются и отображаются")
    void addClause() {
        int index = presenter.addClause();

        assertEquals(0, index);
        assertEquals(1, presenter.clauses().size());
        assertEquals("пусто", presenter.clauses().getFirst().text());
    }

    @Test
    @DisplayName("E11: предикат добавляется со ссылкой на существующий")
    void addRef() {
        presenter.addClause();

        assertTrue(presenter.addRef(0, "code_filled", false));
        assertEquals(1, view.refs.size());
        assertEquals("code_filled", view.refs.getFirst().predicateId());
        assertFalse(view.refs.getFirst().negated());
    }

    @Test
    @DisplayName("E11: ссылка на неизвестный предикат отклоняется")
    void unknownRefRejected() {
        presenter.addClause();

        assertFalse(presenter.addRef(0, "ghost", false));
        assertTrue(view.error.contains("неизвестный предикат"));
    }

    @Test
    @DisplayName("E11: пустая ссылка отклоняется")
    void blankRefRejected() {
        assertFalse(presenter.addRef(0, "  ", false));
        assertTrue(view.error.contains("не выбран"));
    }

    @Test
    @DisplayName("E11: без дизъюнкта предикат не добавляется")
    void refNeedsClause() {
        assertFalse(presenter.addRef(0, "code_filled", false));
        assertTrue(view.error.contains("дизъюнкт"));
    }

    @Test
    @DisplayName("E11: отрицание переключается")
    void toggleNegation() {
        presenter.addClause();
        presenter.addRef(0, "code_filled", false);

        assertTrue(presenter.toggleNegation(0, 0));
        assertTrue(presenter.refs(0).getFirst().negated());
        assertEquals("НЕ code_filled", presenter.clauses().getFirst().text());

        assertTrue(presenter.toggleNegation(0, 0));
        assertFalse(presenter.refs(0).getFirst().negated());
    }

    @Test
    @DisplayName("E11: предпросмотр формулы с И/ИЛИ/НЕ")
    void previewFormula() {
        presenter.addClause();
        presenter.addClause();
        presenter.addRef(0, "code_filled", false);
        presenter.addRef(0, "weight_range", true);
        presenter.addRef(1, "code_filled", true);

        assertEquals("(code_filled И НЕ weight_range) ИЛИ (НЕ code_filled)", presenter.preview());
    }

    @Test
    @DisplayName("E11: удаление предиката и дизъюнкта")
    void removeRefAndClause() {
        presenter.addClause();
        presenter.addRef(0, "code_filled", false);
        presenter.addRef(0, "weight_range", false);

        assertTrue(presenter.removeRef(0, 0));
        assertEquals(1, presenter.refs(0).size());

        assertTrue(presenter.removeClause(0));
        assertTrue(presenter.clauses().isEmpty());
        assertEquals("всегда", presenter.preview());
    }

    @Test
    @DisplayName("E11: неверные индексы не меняют состояние")
    void invalidIndexesAreSafe() {
        assertFalse(presenter.removeClause(5));
        assertFalse(presenter.removeRef(0, 0));
        assertFalse(presenter.toggleNegation(0, 0));
        assertTrue(presenter.refs(5).isEmpty());
    }

    @Test
    @DisplayName("E11: выбор дизъюнкта обновляет таблицу предикатов")
    void selectClause() {
        presenter.addClause();
        presenter.addClause();
        presenter.addRef(1, "weight_range", false);

        presenter.selectClause(1);

        assertEquals(1, presenter.selectedClause().orElseThrow());
        assertEquals("weight_range", view.refs.getFirst().predicateId());
    }

    @Test
    @DisplayName("E11: выборка дизъюнкта после удаления корректируется")
    void selectedClauseAfterRemoval() {
        presenter.addClause();
        presenter.addClause();
        presenter.selectClause(1);

        presenter.removeClause(1);

        assertEquals(0, presenter.selectedClause().orElseThrow(),
                "выбор сдвигается на последний существующий дизъюнкт");
    }

    @Test
    @DisplayName("E11: существующее условие читается как список")
    void existingCondition() {
        transition.getCondition().add(new java.util.ArrayList<>(List.of(
                new PredicateRef("code_filled", false))));
        presenter.refresh();

        assertEquals(1, presenter.clauses().size());
        assertEquals("code_filled", presenter.clauses().getFirst().text());
    }

    @Test
    @DisplayName("E11: выбор предикатов содержит описания")
    void predicateChoices() {
        assertTrue(presenter.predicateChoices().containsKey("code_filled"));
        assertTrue(presenter.predicateChoices().get("code_filled").contains("code"));
    }

    private static final class FakeView implements TransitionDnfEditorPresenter.View {
        private List<TransitionDnfEditorPresenter.ClauseRow> clauses = List.of();
        private List<TransitionDnfEditorPresenter.RefRow> refs = List.of();
        private String preview = "";
        private String error = "";

        @Override
        public void showClauses(List<TransitionDnfEditorPresenter.ClauseRow> rows) {
            clauses = rows;
        }

        @Override
        public void showRefs(int clauseIndex,
                             List<TransitionDnfEditorPresenter.RefRow> rows) {
            refs = rows;
        }

        @Override
        public void showPreview(String preview) {
            this.preview = preview;
        }

        @Override
        public void showError(String message) {
            error = message;
        }
    }
}
