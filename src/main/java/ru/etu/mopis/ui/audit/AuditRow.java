package ru.etu.mopis.ui.audit;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

import ru.etu.mopis.audit.AuditEntry;

/**
 * Строка таблицы журнала: неизменяемое представление записи для UI.
 *
 * <p>Формат JSONL не меняется. Время берётся из {@link Clock} в момент первого
 * отображения и существует только в UI; {@code null} значения показываются прочерком.</p>
 *
 * <p>Класс не зависит от Swing и тестируется headless.</p>
 */
public record AuditRow(String time,
                       String command,
                       String user,
                       String object,
                       String action,
                       String stateBefore,
                       String stateAfter,
                       String result,
                       String reason) {

    /** Прочерк для отсутствующего значения. */
    public static final String EMPTY = "—";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    public AuditRow {
        Objects.requireNonNull(time, "time");
    }

    /** Строка журнала с временем из часов. */
    public static AuditRow of(AuditEntry entry, Clock clock) {
        Objects.requireNonNull(entry, "entry");
        Objects.requireNonNull(clock, "clock");
        return of(entry, clock.instant(), clock);
    }

    /** Строка журнала с явно заданным временем (для тестов и повторного отображения). */
    public static AuditRow of(AuditEntry entry, Instant receivedAt, Clock clock) {
        Objects.requireNonNull(entry, "entry");
        Objects.requireNonNull(receivedAt, "receivedAt");
        Objects.requireNonNull(clock, "clock");
        String formatted = TIME.withZone(clock.getZone()).format(receivedAt);
        return new AuditRow(
                formatted,
                dash(entry.commandType()),
                dash(entry.userId()),
                dash(entry.objectId()),
                dash(entry.actionId()),
                dash(entry.stateBefore()),
                dash(entry.stateAfter()),
                entry.result() == null ? EMPTY : entry.result().wireName(),
                dash(entry.reason()));
    }

    private static String dash(String value) {
        return value == null || value.isBlank() ? EMPTY : value;
    }
}
