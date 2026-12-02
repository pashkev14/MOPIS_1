package ru.etu.mopis.configeditor.draft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Редактируемый шаблон процесса (один на {@code process.yaml}).
 *
 * <p>Порядок действий, предикатов, состояний и переходов сохраняется: он совпадает
 * с порядком отображения в редакторе и с порядком в записанном YAML.</p>
 */
public final class ProcessDraft {

    private String processId = "";
    private String title = "";
    private String classId = "";
    private final Set<String> createRoles = new LinkedHashSet<>();
    private final List<ActionDraft> actions = new ArrayList<>();
    private final List<PredicateDraft> predicates = new ArrayList<>();
    private final List<StateDraft> states = new ArrayList<>();
    private final List<TransitionDraft> transitions = new ArrayList<>();
    private final Map<String, Object> extra = new LinkedHashMap<>();

    public String getProcessId() {
        return processId;
    }

    public void setProcessId(String processId) {
        this.processId = Objects.requireNonNullElse(processId, "");
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = Objects.requireNonNullElse(title, "");
    }

    public String getClassId() {
        return classId;
    }

    public void setClassId(String classId) {
        this.classId = Objects.requireNonNullElse(classId, "");
    }

    public Set<String> getCreateRoles() {
        return createRoles;
    }

    public void setCreateRoles(Iterable<String> roles) {
        createRoles.clear();
        if (roles != null) {
            for (String role : roles) {
                if (role != null && !role.isBlank()) {
                    createRoles.add(role.trim());
                }
            }
        }
    }

    public List<ActionDraft> getActions() {
        return actions;
    }

    public List<PredicateDraft> getPredicates() {
        return predicates;
    }

    public List<StateDraft> getStates() {
        return states;
    }

    public List<TransitionDraft> getTransitions() {
        return transitions;
    }

    public Map<String, Object> getExtra() {
        return extra;
    }

    public Optional<ActionDraft> action(String actionId) {
        return actions.stream().filter(action -> action.getId().equals(actionId)).findFirst();
    }

    public Optional<PredicateDraft> predicate(String predicateId) {
        return predicates.stream()
                .filter(predicate -> predicate.getId().equals(predicateId))
                .findFirst();
    }

    public Optional<StateDraft> state(String stateId) {
        return states.stream().filter(state -> state.getId().equals(stateId)).findFirst();
    }

    /** Начальное состояние, если оно ровно одно (иначе пусто — ошибку покажет валидатор). */
    public Optional<StateDraft> initialState() {
        List<StateDraft> initial = states.stream().filter(StateDraft::isInitial).toList();
        return initial.size() == 1 ? Optional.of(initial.getFirst()) : Optional.empty();
    }
}
