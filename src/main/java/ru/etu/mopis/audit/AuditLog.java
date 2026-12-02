package ru.etu.mopis.audit;

/**
 * Журнал обработки команд. Внедряется в сервис через конструктор, поэтому в тестах
 * подменяется на {@link MemoryLog} без изменения обработчика.
 */
@FunctionalInterface
public interface AuditLog {

    void write(AuditEntry entry);

    /**
     * Закрытие ресурсов журнала. По умолчанию ничего не делает, чтобы функциональный
     * интерфейс и {@code lambda}-журналы оставались совместимыми.
     */
    default void close() {
    }
}
