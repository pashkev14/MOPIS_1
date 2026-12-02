package ru.etu.mopis.ui.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.audit.AuditEntry;
import ru.etu.mopis.error.CommandOutcome;

@DisplayName("Строка журнала для UI")
class AuditRowTest {

    private static final Instant NOW = Instant.parse("2026-12-02T03:04:05Z");

    @Test
    @DisplayName("P5: поля записи форматируются, время берётся из часов")
    void formatsEntry() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        AuditEntry entry = new AuditEntry("action", "ivanov", "cmp-1", "declare",
                "declared", "editing", CommandOutcome.ACCEPTED, null);

        AuditRow row = AuditRow.of(entry, clock);

        assertEquals("03:04:05", row.time());
        assertEquals("action", row.command());
        assertEquals("ivanov", row.user());
        assertEquals("cmp-1", row.object());
        assertEquals("declare", row.action());
        assertEquals("declared", row.stateBefore());
        assertEquals("editing", row.stateAfter());
        assertEquals("accepted", row.result());
        assertEquals(AuditRow.EMPTY, row.reason());
    }

    @Test
    @DisplayName("P5: null-значения показываются прочерком")
    void nullsBecomeDash() {
        AuditEntry entry = new AuditEntry("start", "ivanov", "cmp-1", null,
                null, "declared", CommandOutcome.REJECTED, "причина");

        AuditRow row = AuditRow.of(entry, Clock.fixed(NOW, ZoneOffset.UTC));

        assertEquals(AuditRow.EMPTY, row.action());
        assertEquals(AuditRow.EMPTY, row.stateBefore());
        assertEquals("declared", row.stateAfter());
        assertEquals("rejected", row.result());
        assertEquals("причина", row.reason());
    }

    @Test
    @DisplayName("P5: время учитывает часовой пояс часов")
    void timeUsesClockZone() {
        Clock clock = Clock.fixed(NOW, ZoneId.of("Europe/Moscow"));
        AuditEntry entry = new AuditEntry("start", "u", "o", null,
                null, "s", CommandOutcome.ACCEPTED, null);

        assertEquals("06:04:05", AuditRow.of(entry, clock).time());
    }

    @Test
    @DisplayName("P5: null-результат и пустые строки показываются прочерком")
    void emptyResultAndBlankValues() {
        AuditEntry entry = new AuditEntry("action", " ", "o", null,
                "s", "s", null, "");

        AuditRow row = AuditRow.of(entry, NOW, Clock.fixed(NOW, ZoneOffset.UTC));

        assertEquals("03:04:05", row.time());
        assertEquals(AuditRow.EMPTY, row.user());
        assertEquals(AuditRow.EMPTY, row.result());
        assertEquals(AuditRow.EMPTY, row.reason());
    }
}
