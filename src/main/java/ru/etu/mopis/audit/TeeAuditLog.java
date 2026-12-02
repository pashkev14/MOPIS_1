package ru.etu.mopis.audit;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Композиция журналов: одна запись последовательно попадает во все делегаты
 * (например, файл и память). Обработчик команд не меняется; на команду создаётся
 * ровно один {@link AuditEntry}, поэтому и в каждом делегате ровно одна запись.
 *
 * <p>Если делегат падает, остальные всё равно получают запись, а вызывающему
 * пробрасывается первое исключение. {@link #close()} закрывает все делегаты.</p>
 */
public final class TeeAuditLog implements AuditLog, AutoCloseable {

    private final List<AuditLog> delegates;

    public TeeAuditLog(AuditLog... delegates) {
        Objects.requireNonNull(delegates, "delegates");
        List<AuditLog> copy = new ArrayList<>(delegates.length);
        for (AuditLog delegate : delegates) {
            copy.add(Objects.requireNonNull(delegate, "delegate"));
        }
        if (copy.isEmpty()) {
            throw new IllegalArgumentException("нужен хотя бы один журнал");
        }
        this.delegates = List.copyOf(copy);
    }

    @Override
    public void write(AuditEntry entry) {
        RuntimeException failure = null;
        for (AuditLog delegate : delegates) {
            try {
                delegate.write(entry);
            } catch (RuntimeException e) {
                failure = append(failure, e);
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    @Override
    public void close() {
        RuntimeException failure = null;
        for (AuditLog delegate : delegates) {
            try {
                delegate.close();
            } catch (RuntimeException e) {
                failure = append(failure, e);
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    public List<AuditLog> delegates() {
        return delegates;
    }

    private static RuntimeException append(RuntimeException first, RuntimeException next) {
        if (first == null) {
            return next;
        }
        first.addSuppressed(next);
        return first;
    }
}
