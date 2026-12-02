package ru.etu.mopis.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.audit.AuditEntry;
import ru.etu.mopis.audit.AuditLog;
import ru.etu.mopis.audit.MemoryLog;
import ru.etu.mopis.auth.PasswordHasher;
import ru.etu.mopis.auth.SessionService;
import ru.etu.mopis.command.CommandMessage;
import ru.etu.mopis.ui.support.UiTestHarness;

@DisplayName("Контекст приложения")
class AppContextTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-02T09:00:00Z"), ZoneOffset.UTC);

    @Test
    @DisplayName("U13: контекст собирает сервисы над одной моделью")
    void composesServices() {
        AppContext context = UiTestHarness.context();

        assertNotNull(context.model());
        assertNotNull(context.service());
        assertNotNull(context.objects());
        assertNotNull(context.authz());
        assertNotNull(context.authenticator());
        assertEquals(context.engine().objects(), context.model().objects(),
                "движок и сервис объектов видят один репозиторий");
    }

    @Test
    @DisplayName("U13: журнал получает ровно одну запись на команду")
    void auditGetsOneEntryPerCommand() {
        AppContext context = UiTestHarness.context();
        context.sessions().open(context.model().users().require("ivanov"));

        context.service().send(CommandMessage.start("ivanov", "cmp-1"));

        assertEquals(1, context.memoryLog().size());
    }

    @Test
    @DisplayName("U13: close закрывает журнал ровно один раз")
    void closesAuditOnce() {
        CountingLog log = new CountingLog();
        MemoryLog memory = new MemoryLog();
        AppContext context = new AppContext(UiTestHarness.context().model(),
                Path.of("config"), Path.of("."), log, memory, CLOCK,
                new SessionService(CLOCK, java.util.UUID::randomUUID), new PasswordHasher(1_000));

        context.close();
        context.close();

        assertEquals(1, log.closes);
        assertTrue(context.isClosed());
    }

    @Test
    @DisplayName("U13: имя нового журнала содержит время из часов")
    void newAuditPathUsesClock() {
        Path path = AppContext.newAuditPath(Path.of("logs"), CLOCK);

        assertEquals(Path.of("logs", "audit-20261202-090000-000.jsonl"), path);
    }

    private static final class CountingLog implements AuditLog {

        private int closes;

        @Override
        public void write(AuditEntry entry) {
        }

        @Override
        public void close() {
            closes++;
        }
    }
}
