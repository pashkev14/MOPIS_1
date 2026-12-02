package ru.etu.mopis.configeditor.validate;

/**
 * Замечание проверки конфигурации.
 *
 * <p>{@code path} — путь до поля в YAML ({@code classes[2].parameters[1].min}),
 * {@code tab} — вкладка редактора, {@code fieldId} — имя поля для подсветки.
 * Ошибки блокируют сохранение, предупреждения — нет.</p>
 */
public record ValidationIssue(Severity severity, String path, String message, Tab tab, String fieldId) {

    /** Уровень замечания. */
    public enum Severity {
        ERROR("Ошибка"),
        WARNING("Предупреждение");

        private final String label;

        Severity(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** Вкладка редактора, к которой относится замечание. */
    public enum Tab {
        CLASSES("Классы"),
        OBJECTS("Объекты"),
        USERS("Пользователи"),
        PROCESS("Процесс"),
        ROOT("Общее");

        private final String label;

        Tab(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public ValidationIssue {
        severity = severity == null ? Severity.ERROR : severity;
        path = path == null ? "" : path;
        message = message == null ? "" : message;
        tab = tab == null ? Tab.ROOT : tab;
        fieldId = fieldId == null ? "" : fieldId;
    }

    public static ValidationIssue error(Tab tab, String path, String fieldId, String message) {
        return new ValidationIssue(Severity.ERROR, path, message, tab, fieldId);
    }

    public static ValidationIssue warning(Tab tab, String path, String fieldId, String message) {
        return new ValidationIssue(Severity.WARNING, path, message, tab, fieldId);
    }

    public boolean isError() {
        return severity == Severity.ERROR;
    }

    @Override
    public String toString() {
        return severity.label() + ": " + path + " — " + message;
    }
}
