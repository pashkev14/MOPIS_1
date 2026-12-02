package ru.etu.mopis.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.ObjectMapper;

import ru.etu.mopis.command.CommandMessage;
import ru.etu.mopis.command.ProcessService;
import ru.etu.mopis.error.CommandOutcome;
import ru.etu.mopis.support.TestHarness;

@DisplayName("Композиция журналов: файл + память")
class TeeAuditLogTest {

    @TempDir
    Path tempDir;

    private static AuditEntry entry(String objectId) {
        return new AuditEntry("action", "user", objectId, "go", "before", "after",
                CommandOutcome.ACCEPTED, null);
    }

    @Test
    @DisplayName("P3: запись попадает во все делегаты в одном порядке")
    void writeReachesAllDelegates() {
        MemoryLog first = new MemoryLog();
        MemoryLog second = new MemoryLog();
        TeeAuditLog tee = new TeeAuditLog(first, second);

        tee.write(entry("one"));
        tee.write(entry("two"));

        assertEquals(2, first.size());
        assertEquals(2, second.size());
        assertEquals(List.of("one", "two"), first.entries().stream().map(AuditEntry::objectId).toList());
        assertEquals(first.entries(), second.entries());
        assertEquals(2, tee.delegates().size());
        assertThrows(UnsupportedOperationException.class,
                () -> tee.delegates().add(new MemoryLog()));
    }

    @Test
    @DisplayName("P3/P4: через tee на команду ровно одна запись в памяти и в файле")
    void exactlyOneEntryPerCommand() throws IOException {
        TestHarness harness = TestHarness.standard();
        MemoryLog memory = new MemoryLog();
        Path logFile = tempDir.resolve("logs").resolve("audit.jsonl");
        try (JsonLinesLog file = new JsonLinesLog(logFile, new ObjectMapper());
             TeeAuditLog tee = new TeeAuditLog(file, memory)) {
            ProcessService service = new ProcessService(harness.engine(), tee);

            service.send(CommandMessage.start("ivanov", "cmp-1"));
            service.send(CommandMessage.start("ivanov", "cmp-1"));
        }

        assertEquals(2, memory.size());
        List<String> lines = Files.readAllLines(logFile);
        assertEquals(2, lines.size());
        assertEquals(CommandOutcome.ACCEPTED, memory.entries().get(0).result());
        assertEquals(CommandOutcome.REJECTED, memory.entries().get(1).result());
        assertTrue(lines.get(0).contains("\"accepted\""));
        assertTrue(lines.get(1).contains("\"rejected\""));
    }

    @Test
    @DisplayName("P3: падение делегата не мешает остальным, исключение пробрасывается")
    void failingDelegateDoesNotBlockOthers() {
        MemoryLog memory = new MemoryLog();
        AuditLog failing = ignored -> {
            throw new IllegalStateException("disk full");
        };
        TeeAuditLog tee = new TeeAuditLog(failing, memory);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> tee.write(entry("one")));

        assertEquals("disk full", error.getMessage());
        assertEquals(1, memory.size());
    }

    @Test
    @DisplayName("P3: несколько падений объединяются в suppressed")
    void multipleFailuresAreSuppressed() {
        AuditLog first = ignored -> {
            throw new IllegalStateException("first");
        };
        AuditLog second = ignored -> {
            throw new IllegalStateException("second");
        };
        TeeAuditLog tee = new TeeAuditLog(first, second);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> tee.write(entry("one")));

        assertEquals("first", error.getMessage());
        assertEquals(1, error.getSuppressed().length);
        assertEquals("second", error.getSuppressed()[0].getMessage());
    }

    @Test
    @DisplayName("P7: close закрывает все делегаты")
    void closeClosesAllDelegates() {
        List<String> closed = new ArrayList<>();
        AuditLog first = new ClosingLog("first", closed);
        AuditLog second = new ClosingLog("second", closed);
        TeeAuditLog tee = new TeeAuditLog(first, second);

        tee.close();

        assertEquals(List.of("first", "second"), closed);
    }

    @Test
    @DisplayName("P7: функциональный интерфейс и close по умолчанию не ломаются")
    void functionalInterfaceWorks() {
        AuditLog memory = new MemoryLog();
        memory.write(entry("one"));
        memory.close();
        memory.write(entry("two"));
        assertEquals(2, ((MemoryLog) memory).size());
    }

    @Test
    @DisplayName("TeeAuditLog требует хотя бы один не-null делегат")
    void constructorValidates() {
        assertThrows(IllegalArgumentException.class, TeeAuditLog::new);
        assertThrows(NullPointerException.class, () -> new TeeAuditLog(new MemoryLog(), null));
    }

    private static final class ClosingLog implements AuditLog {

        private final String name;
        private final List<String> closed;

        private ClosingLog(String name, List<String> closed) {
            this.name = name;
            this.closed = closed;
        }

        @Override
        public void write(AuditEntry entry) {
        }

        @Override
        public void close() {
            closed.add(name);
        }
    }
}
