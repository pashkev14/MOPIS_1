package ru.etu.mopis.configeditor.process;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import ru.etu.mopis.configeditor.draft.PredicateDraft;
import ru.etu.mopis.configeditor.draft.PredicateRef;
import ru.etu.mopis.configeditor.draft.ProcessDraft;
import ru.etu.mopis.configeditor.draft.TransitionDraft;

/**
 * Редактор условия перехода в ДНФ: дизъюнкты («ИЛИ»), внутри — предикаты («И») с
 * отрицанием. Пустое условие означает «всегда».
 *
 * <p>Presenter хранит изменяемый {@link TransitionDraft} и умеет добавить/удалить
 * дизъюнкт и предикат, переключить {@code not} и выдать предпросмотр формулы. Ссылки
 * ограничены существующими предикатами процесса.</p>
 */
public final class TransitionDnfEditorPresenter {

    /** Строка дизъюнкта для таблицы. */
    public record ClauseRow(int clauseIndex, String text) {
    }

    /** Строка элемента дизъюнкта. */
    public record RefRow(int clauseIndex, int refIndex, String predicateId, boolean negated) {
    }

    /** Представление редактора; в тестах — фейк. */
    public interface View {
        void showClauses(List<ClauseRow> clauses);

        void showRefs(int clauseIndex, List<RefRow> refs);

        void showPreview(String preview);

        void showError(String message);
    }

    private final ProcessDraft process;
    private final TransitionDraft transition;
    private final View view;
    private final Runnable onChange;
    private int selectedClause = -1;

    public TransitionDnfEditorPresenter(ProcessDraft process, TransitionDraft transition,
                                        View view, Runnable onChange) {
        this.process = Objects.requireNonNull(process, "process");
        this.transition = Objects.requireNonNull(transition, "transition");
        this.view = Objects.requireNonNull(view, "view");
        this.onChange = onChange == null ? () -> { } : onChange;
    }

    public TransitionDraft transition() {
        return transition;
    }

    public void refresh() {
        view.showClauses(clauses());
        if (selectedClause >= 0 && selectedClause < transition.getCondition().size()) {
            view.showRefs(selectedClause, refs(selectedClause));
        } else {
            view.showRefs(-1, List.of());
        }
        view.showPreview(preview());
    }

    public List<ClauseRow> clauses() {
        List<ClauseRow> rows = new ArrayList<>();
        List<List<PredicateRef>> condition = transition.getCondition();
        for (int i = 0; i < condition.size(); i++) {
            List<PredicateRef> clause = condition.get(i);
            StringBuilder text = new StringBuilder();
            for (int j = 0; j < clause.size(); j++) {
                if (j > 0) {
                    text.append(" И ");
                }
                PredicateRef ref = clause.get(j);
                text.append(ref.negated() ? "НЕ " : "").append(ref.id());
            }
            rows.add(new ClauseRow(i, text.length() == 0 ? "пусто" : text.toString()));
        }
        return List.copyOf(rows);
    }

    public List<RefRow> refs(int clauseIndex) {
        List<List<PredicateRef>> condition = transition.getCondition();
        if (clauseIndex < 0 || clauseIndex >= condition.size()) {
            return List.of();
        }
        List<RefRow> rows = new ArrayList<>();
        List<PredicateRef> clause = condition.get(clauseIndex);
        for (int i = 0; i < clause.size(); i++) {
            PredicateRef ref = clause.get(i);
            rows.add(new RefRow(clauseIndex, i, ref.id(), ref.negated()));
        }
        return List.copyOf(rows);
    }

    public void selectClause(int clauseIndex) {
        selectedClause = clauseIndex;
        refresh();
    }

    public Optional<Integer> selectedClause() {
        return selectedClause < 0 ? Optional.empty() : Optional.of(selectedClause);
    }

    /** Предпросмотр формулы редактора. */
    public String preview() {
        return transition.preview();
    }

    /** Добавить пустой дизъюнкт. */
    public int addClause() {
        transition.addClause();
        selectedClause = transition.getCondition().size() - 1;
        changed();
        return selectedClause;
    }

    /** Удалить дизъюнкт со всеми предикатами. */
    public boolean removeClause(int clauseIndex) {
        List<List<PredicateRef>> condition = transition.getCondition();
        if (clauseIndex < 0 || clauseIndex >= condition.size()) {
            view.showError("дизъюнкт не найден: " + clauseIndex);
            return false;
        }
        condition.remove(clauseIndex);
        if (selectedClause >= condition.size()) {
            selectedClause = condition.size() - 1;
        }
        changed();
        return true;
    }

    /** Добавить предикат в дизъюнкт; {@code not} — с отрицанием. */
    public boolean addRef(int clauseIndex, String predicateId, boolean negated) {
        String id = predicateId == null ? "" : predicateId.trim();
        if (id.isEmpty()) {
            view.showError("не выбран предикат");
            return false;
        }
        if (process.predicate(id).isEmpty()) {
            view.showError("неизвестный предикат: " + id);
            return false;
        }
        List<List<PredicateRef>> condition = transition.getCondition();
        if (clauseIndex < 0 || clauseIndex >= condition.size()) {
            view.showError("сначала добавьте дизъюнкт");
            return false;
        }
        condition.get(clauseIndex).add(new PredicateRef(id, negated));
        selectedClause = clauseIndex;
        changed();
        return true;
    }

    /** Убрать предикат из дизъюнкта. */
    public boolean removeRef(int clauseIndex, int refIndex) {
        List<List<PredicateRef>> condition = transition.getCondition();
        if (clauseIndex < 0 || clauseIndex >= condition.size()) {
            return false;
        }
        List<PredicateRef> clause = condition.get(clauseIndex);
        if (refIndex < 0 || refIndex >= clause.size()) {
            return false;
        }
        clause.remove(refIndex);
        changed();
        return true;
    }

    /** Переключить отрицание у предиката. */
    public boolean toggleNegation(int clauseIndex, int refIndex) {
        List<List<PredicateRef>> condition = transition.getCondition();
        if (clauseIndex < 0 || clauseIndex >= condition.size()) {
            return false;
        }
        List<PredicateRef> clause = condition.get(clauseIndex);
        if (refIndex < 0 || refIndex >= clause.size()) {
            return false;
        }
        clause.set(refIndex, clause.get(refIndex).toggle());
        changed();
        return true;
    }

    /** Предикаты, на которые можно ссылаться. */
    public Map<String, String> predicateChoices() {
        Map<String, String> choices = new LinkedHashMap<>();
        for (PredicateDraft predicate : process.getPredicates()) {
            String detail = predicate.getParameter()
                    .map(parameter -> parameter + " " + predicate.getOperator())
                    .orElseGet(() -> predicate.getClassId()
                            .map(classId -> "класс " + classId).orElse(""));
            choices.put(predicate.getId(), predicate.getId() + " (" + detail.trim() + ")");
        }
        return choices;
    }

    private void changed() {
        onChange.run();
        refresh();
    }
}
