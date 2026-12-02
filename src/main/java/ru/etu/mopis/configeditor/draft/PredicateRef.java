package ru.etu.mopis.configeditor.draft;

/**
 * Ссылка на предикат внутри дизъюнкта ДНФ: {@code id} и признак отрицания.
 *
 * <p>Текстовое представление — {@code id} или {@code not id}; разбор и запись
 * выполняются здесь, чтобы формат не дублировался в reader/writer/UI.</p>
 */
public record PredicateRef(String id, boolean negated) {

    private static final String NOT_PREFIX = "not ";

    public PredicateRef {
        id = id == null ? "" : id.trim();
    }

    /** Разобрать элемент условия: {@code a}, {@code "not b"}. */
    public static PredicateRef parse(String raw) {
        String text = raw == null ? "" : raw.trim();
        if (text.startsWith(NOT_PREFIX)) {
            return new PredicateRef(text.substring(NOT_PREFIX.length()).trim(), true);
        }
        return new PredicateRef(text, false);
    }

    /** Текст для записи в YAML. */
    public String format() {
        return negated ? NOT_PREFIX + id : id;
    }

    /** Копия с инвертированным отрицанием. */
    public PredicateRef toggle() {
        return new PredicateRef(id, !negated);
    }
}
