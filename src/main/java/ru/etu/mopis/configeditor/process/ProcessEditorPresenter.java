package ru.etu.mopis.configeditor.process;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import ru.etu.mopis.configeditor.draft.ActionDraft;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.DraftGraph;
import ru.etu.mopis.configeditor.draft.PredicateDraft;
import ru.etu.mopis.configeditor.draft.ProcessDraft;
import ru.etu.mopis.configeditor.draft.StateDraft;
import ru.etu.mopis.configeditor.draft.TransitionDraft;
import ru.etu.mopis.configeditor.validate.DraftValidator;
import ru.etu.mopis.configeditor.validate.ValidationIssue;
import ru.etu.mopis.configeditor.validate.ValidationIssue.Tab;

/**
 * Логика вкладки «Процесс»: шаблон, действия, состояния, предикаты и переходы.
 *
 * <p>Presenter работает только с {@link ProcessDraft}. Правило «ровно одно начальное
 * состояние» проверяется при установке флага и валидатором.</p>
 */
public final class ProcessEditorPresenter {

    /** Строка таблицы действий. */
    public record ActionRow(String id, String title) {
    }

    /** Строка таблицы состояний. */
    public record StateRow(String id, String title, boolean initial, boolean isFinal,
                           List<String> roles) {
    }

    /** Строка таблицы предикатов. */
    public record PredicateRow(String id, String source, String operator, String value) {
    }

    /** Строка таблицы переходов. */
    public record TransitionRow(int index, String from, String action, String target,
                                String condition) {
    }

    /** Результат операции. */
    public record Result(boolean ok, String message) {

        static Result ok(String message) {
            return new Result(true, message);
        }

        static Result fail(String message) {
            return new Result(false, message);
        }
    }

    /** Представление вкладки; в тестах — фейк. */
    public interface View {
        void showTemplate(String processId, String title, String classId, List<String> createRoles);

        void showActions(List<ActionRow> actions);

        void showStates(List<StateRow> states);

        void showPredicates(List<PredicateRow> predicates);

        void showTransitions(List<TransitionRow> transitions);

        void showMessage(String message);

        void showError(String message);
    }

    private final ConfigurationDraft draft;
    private final View view;
    private final Runnable onChange;

    public ProcessEditorPresenter(ConfigurationDraft draft, View view, Runnable onChange) {
        this.draft = Objects.requireNonNull(draft, "draft");
        this.view = Objects.requireNonNull(view, "view");
        this.onChange = onChange == null ? () -> { } : onChange;
    }

    private ProcessDraft process() {
        return draft.getProcess();
    }

    public void refresh() {
        ProcessDraft process = process();
        view.showTemplate(process.getProcessId(), process.getTitle(), process.getClassId(),
                List.copyOf(process.getCreateRoles()));
        view.showActions(actions());
        view.showStates(states());
        view.showPredicates(predicates());
        view.showTransitions(transitions());
    }

    public List<ActionRow> actions() {
        List<ActionRow> rows = new ArrayList<>();
        process().getActions().forEach(action -> rows.add(new ActionRow(action.getId(), action.getTitle())));
        return List.copyOf(rows);
    }

    public List<StateRow> states() {
        List<StateRow> rows = new ArrayList<>();
        process().getStates().forEach(state -> rows.add(new StateRow(state.getId(), state.getTitle(),
                state.isInitial(), state.isFinal(), List.copyOf(state.getRoles()))));
        return List.copyOf(rows);
    }

    public List<PredicateRow> predicates() {
        List<PredicateRow> rows = new ArrayList<>();
        for (PredicateDraft predicate : process().getPredicates()) {
            String source = predicate.getParameter()
                    .map(parameter -> "параметр " + parameter)
                    .orElseGet(() -> predicate.getClassId().map(classId -> "класс " + classId)
                            .orElse("—"));
            String value = predicate.isHasValue() ? String.valueOf(predicate.getValue()) : "—";
            rows.add(new PredicateRow(predicate.getId(), source, predicate.getOperator(), value));
        }
        return List.copyOf(rows);
    }

    public List<TransitionRow> transitions() {
        List<TransitionRow> rows = new ArrayList<>();
        List<TransitionDraft> list = process().getTransitions();
        for (int i = 0; i < list.size(); i++) {
            TransitionDraft transition = list.get(i);
            rows.add(new TransitionRow(i, transition.getFrom(), transition.getAction(),
                    transition.getTo(), transition.preview()));
        }
        return List.copyOf(rows);
    }

    // ------------------------------------------------------------------ template

    public Result updateTemplate(String processId, String title, String classId,
                                 Iterable<String> createRoles) {
        process().setProcessId(processId);
        process().setTitle(title);
        process().setClassId(classId);
        process().setCreateRoles(createRoles);
        changed("Шаблон изменён");
        return Result.ok("Шаблон изменён");
    }

    /** Классы для выбора класса шаблона. */
    public List<String> classIds() {
        return List.copyOf(new DraftGraph(draft.getClasses()).ids());
    }

    public Set<String> roleIds() {
        Set<String> ids = new LinkedHashSet<>();
        draft.getRoles().forEach(role -> ids.add(role.getId()));
        return ids;
    }

    // ------------------------------------------------------------------ actions

    public Result addAction(String id, String title) {
        String actionId = id == null ? "" : id.trim();
        if (actionId.isEmpty()) {
            return fail("не задан id действия");
        }
        if (process().action(actionId).isPresent()) {
            return fail("действие уже существует: " + actionId);
        }
        process().getActions().add(new ActionDraft(actionId, title == null ? actionId : title.trim()));
        changed("Действие добавлено: " + actionId);
        return Result.ok("Действие добавлено: " + actionId);
    }

    public Result renameAction(String actionId, String newTitle) {
        ActionDraft action = process().action(actionId).orElse(null);
        if (action == null) {
            return fail("действие не найдено: " + actionId);
        }
        action.setTitle(newTitle == null ? "" : newTitle.trim());
        changed("Действие изменено: " + actionId);
        return Result.ok("Действие изменено");
    }

    public Result removeAction(String actionId) {
        ActionDraft action = process().action(actionId).orElse(null);
        if (action == null) {
            return fail("действие не найдено: " + actionId);
        }
        List<Integer> referenced = new ArrayList<>();
        for (int i = 0; i < process().getTransitions().size(); i++) {
            if (process().getTransitions().get(i).getAction().equals(actionId)) {
                referenced.add(i);
            }
        }
        if (!referenced.isEmpty()) {
            return fail("нельзя удалить действие '" + actionId + "': оно используется в переходах "
                    + referenced);
        }
        process().getActions().remove(action);
        changed("Действие удалено: " + actionId);
        return Result.ok("Действие удалено: " + actionId);
    }

    // ------------------------------------------------------------------ states

    public Result addState(String id, String title) {
        String stateId = id == null ? "" : id.trim();
        if (stateId.isEmpty()) {
            return fail("не задан id состояния");
        }
        if (process().state(stateId).isPresent()) {
            return fail("состояние уже существует: " + stateId);
        }
        StateDraft state = new StateDraft(stateId, title == null ? stateId : title.trim());
        if (process().getStates().isEmpty()) {
            state.setInitial(true);
        }
        process().getStates().add(state);
        changed("Состояние добавлено: " + stateId);
        return Result.ok("Состояние добавлено: " + stateId);
    }

    public Result removeState(String stateId) {
        StateDraft state = process().state(stateId).orElse(null);
        if (state == null) {
            return fail("состояние не найдено: " + stateId);
        }
        List<Integer> referenced = new ArrayList<>();
        for (int i = 0; i < process().getTransitions().size(); i++) {
            TransitionDraft transition = process().getTransitions().get(i);
            if (transition.getFrom().equals(stateId) || transition.getTo().equals(stateId)) {
                referenced.add(i);
            }
        }
        if (!referenced.isEmpty()) {
            return fail("нельзя удалить состояние '" + stateId + "': оно используется в переходах "
                    + referenced);
        }
        process().getStates().remove(state);
        changed("Состояние удалено: " + stateId);
        return Result.ok("Состояние удалено: " + stateId);
    }

    /** Сделать состояние начальным, сняв флаг у остальных: ровно одно initial. */
    public Result setInitial(String stateId) {
        StateDraft target = process().state(stateId).orElse(null);
        if (target == null) {
            return fail("состояние не найдено: " + stateId);
        }
        process().getStates().forEach(state -> state.setInitial(state.getId().equals(stateId)));
        changed("Начальное состояние: " + stateId);
        return Result.ok("Начальное состояние: " + stateId);
    }

    public Result updateState(String stateId, String title, boolean isFinal,
                              Iterable<String> roles) {
        StateDraft state = process().state(stateId).orElse(null);
        if (state == null) {
            return fail("состояние не найдено: " + stateId);
        }
        state.setTitle(title == null ? "" : title.trim());
        state.setFinal(isFinal);
        state.setRoles(roles);
        changed("Состояние изменено: " + stateId);
        return Result.ok("Состояние изменено: " + stateId);
    }

    // ------------------------------------------------------------------ predicates

    public Result addPredicate(PredicateDraft predicate) {
        Objects.requireNonNull(predicate, "predicate");
        if (predicate.getId().isBlank()) {
            return fail("не задан id предиката");
        }
        if (process().predicate(predicate.getId()).isPresent()) {
            return fail("предикат уже существует: " + predicate.getId());
        }
        process().getPredicates().add(predicate);
        changed("Предикат добавлен: " + predicate.getId());
        return Result.ok("Предикат добавлен: " + predicate.getId());
    }

    public Result updatePredicate(PredicateDraft predicate) {
        Objects.requireNonNull(predicate, "predicate");
        Optional<PredicateDraft> existing = process().predicate(predicate.getId());
        if (existing.isEmpty()) {
            return fail("предикат не найден: " + predicate.getId());
        }
        int index = process().getPredicates().indexOf(existing.get());
        process().getPredicates().set(index, predicate);
        changed("Предикат изменён: " + predicate.getId());
        return Result.ok("Предикат изменён: " + predicate.getId());
    }

    public Result removePredicate(String predicateId) {
        PredicateDraft predicate = process().predicate(predicateId).orElse(null);
        if (predicate == null) {
            return fail("предикат не найден: " + predicateId);
        }
        List<String> referenced = new ArrayList<>();
        for (TransitionDraft transition : process().getTransitions()) {
            boolean used = transition.getCondition().stream()
                    .flatMap(List::stream)
                    .anyMatch(ref -> ref.id().equals(predicateId));
            if (used) {
                referenced.add(transition.getFrom() + "→" + transition.getAction());
            }
        }
        if (!referenced.isEmpty()) {
            return fail("нельзя удалить предикат '" + predicateId + "': на него ссылаются условия "
                    + referenced);
        }
        process().getPredicates().remove(predicate);
        changed("Предикат удалён: " + predicateId);
        return Result.ok("Предикат удалён: " + predicateId);
    }

    /** Параметры класса шаблона — источник предикатов параметра. */
    public List<String> classParamIds() {
        DraftGraph graph = new DraftGraph(draft.getClasses());
        String classId = process().getClassId();
        if (classId == null || classId.isBlank() || graph.find(classId).isEmpty()) {
            return List.of();
        }
        return List.copyOf(graph.effective(classId).keySet());
    }

    // ------------------------------------------------------------------ transitions

    public Result addTransition(TransitionDraft transition) {
        Objects.requireNonNull(transition, "transition");
        if (transition.getFrom().isBlank() || transition.getAction().isBlank()
                || transition.getTo().isBlank()) {
            return fail("у перехода должны быть заданы from, action и to");
        }
        process().getTransitions().add(transition);
        changed("Переход добавлен");
        return Result.ok("Переход добавлен");
    }

    public Result removeTransition(int index) {
        List<TransitionDraft> transitions = process().getTransitions();
        if (index < 0 || index >= transitions.size()) {
            return fail("переход не найден: " + index);
        }
        transitions.remove(index);
        changed("Переход удалён");
        return Result.ok("Переход удалён");
    }

    public Optional<TransitionDraft> transition(int index) {
        List<TransitionDraft> transitions = process().getTransitions();
        return index < 0 || index >= transitions.size()
                ? Optional.empty() : Optional.of(transitions.get(index));
    }

    /** Замечания валидатора по вкладке процесса. */
    public List<ValidationIssue> issues() {
        return new DraftValidator().validate(draft).stream()
                .filter(issue -> issue.tab() == Tab.PROCESS)
                .toList();
    }

    /** Действия и состояния для выпадающих списков редактора перехода. */
    public Map<String, String> stateTitles() {
        Map<String, String> titles = new LinkedHashMap<>();
        process().getStates().forEach(state -> titles.put(state.getId(), state.getTitle()));
        return titles;
    }

    private Result fail(String message) {
        view.showError(message);
        return Result.fail(message);
    }

    private void changed(String message) {
        onChange.run();
        view.showMessage(message);
        refresh();
    }
}
