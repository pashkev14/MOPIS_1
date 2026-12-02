package ru.etu.mopis.configeditor.draft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Редактируемый переход: {@code from → action → target} и условие в ДНФ.
 *
 * <p>Пустой список дизъюнктов означает «всегда» (переход без условия). Внутри дизъюнкта
 * элементы соединяются «И», дизъюнкты — «ИЛИ».</p>
 */
public final class TransitionDraft {

    private String from = "";
    private String action = "";
    private String target = "";
    private final List<List<PredicateRef>> condition = new ArrayList<>();
    private final Map<String, Object> extra = new LinkedHashMap<>();

    public TransitionDraft() {
    }

    public TransitionDraft(String from, String action, String to) {
        this.from = from;
        this.action = action;
        this.target = to;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = Objects.requireNonNullElse(from, "");
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = Objects.requireNonNullElse(action, "");
    }

    public String getTo() {
        return target;
    }

    public void setTo(String targetStateId) {
        this.target = Objects.requireNonNullElse(targetStateId, "");
    }

    /** Дизъюнкты условия; изменяемый список. */
    public List<List<PredicateRef>> getCondition() {
        return condition;
    }

    public boolean hasCondition() {
        return !condition.isEmpty();
    }

    public List<PredicateRef> addClause() {
        List<PredicateRef> clause = new ArrayList<>();
        condition.add(clause);
        return clause;
    }

    public void addRef(int clauseIndex, PredicateRef ref) {
        condition.get(clauseIndex).add(Objects.requireNonNull(ref, "ref"));
    }

    /** Предпросмотр формулы: {@code (a И НЕ b) ИЛИ (c)}, пусто — «всегда». */
    public String preview() {
        if (condition.isEmpty()) {
            return "всегда";
        }
        return condition.stream()
                .map(clause -> clause.stream()
                        .map(ref -> (ref.negated() ? "НЕ " : "") + ref.id())
                        .collect(Collectors.joining(" И ", "(", ")")))
                .collect(Collectors.joining(" ИЛИ "));
    }

    public Map<String, Object> getExtra() {
        return extra;
    }
}
