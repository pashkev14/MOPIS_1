package ru.etu.mopis.ui.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.audit.AuditEntry;
import ru.etu.mopis.error.CommandOutcome;
import ru.etu.mopis.ui.common.UiText;

@DisplayName("Таблица журнала")
class AuditTableModelTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-02T09:00:00Z"), ZoneOffset.UTC);

    private AuditEntry start;
    private AuditEntry rejected;
    private AuditEntry accepted;
    private AuditTableModel model;

    @BeforeEach
    void setUp() {
        start = new AuditEntry("start", "ivanov", "cmp-1", null,
                null, "declared", CommandOutcome.ACCEPTED, null);
        rejected = new AuditEntry("action", "petrov", "cmp-1", "declare",
                "declared", "declared", CommandOutcome.REJECTED, "требуется роль");
        accepted = new AuditEntry("action", "ivanov", "cmp-2", "submit",
                "editing", "review_kb", CommandOutcome.ACCEPTED, null);
        model = new AuditTableModel(CLOCK);
        model.setEntries(List.of(start, rejected, accepted));
    }

    @Test
    @DisplayName("U8: записи и время отображаются")
    void showsEntries() {
        assertEquals(3, model.getRowCount());
        assertEquals(9, model.getColumnCount());
        assertEquals(1, model.getValueAt(0, 0));
        assertEquals("09:00:00", model.getValueAt(0, 1));
        assertEquals("start", model.getValueAt(0, 2));
        assertEquals("ivanov", model.getValueAt(0, 3));
        assertEquals("cmp-1", model.getValueAt(0, 4));
        assertEquals(UiText.EMPTY, model.getValueAt(0, 5));
        assertEquals(UiText.EMPTY + " → declared", model.getValueAt(0, 6));
        assertEquals("accepted", model.getValueAt(0, 7));
        assertEquals(UiText.EMPTY, model.getValueAt(0, 8));
    }

    @Test
    @DisplayName("U8: фильтры по объекту, пользователю, результату и причине")
    void filtersRows() {
        model.setObjectFilter("cmp-1");
        assertEquals(2, model.getRowCount());

        model.clearFilters();
        model.setUserFilter("petrov");
        assertEquals(1, model.getRowCount());
        assertEquals("petrov", model.visibleRows().getFirst().user());

        model.clearFilters();
        model.setResultFilter("rejected");
        assertEquals(1, model.getRowCount());

        model.clearFilters();
        model.setReasonQuery("РОЛЬ");
        assertEquals(1, model.getRowCount());

        model.clearFilters();
        assertEquals(3, model.getRowCount());
    }

    @Test
    @DisplayName("U8: списки значений для фильтров без дубликатов")
    void filterValuesDistinct() {
        assertEquals(List.of("cmp-1", "cmp-2"), model.objectValues());
        assertEquals(List.of("ivanov", "petrov"), model.userValues());
        assertEquals(List.of("accepted", "rejected"), model.resultValues());
    }

    @Test
    @DisplayName("U8: время записи не меняется при повторном обновлении")
    void timeIsStable() {
        String first = model.rowAt(0).time();

        model.setEntries(List.of(start, rejected, accepted));

        assertEquals(first, model.rowAt(0).time());
        assertEquals(3, model.totalCount());
    }

    @Test
    @DisplayName("U8: новые записи добавляются, старые сохраняются")
    void appendEntries() {
        AuditEntry next = new AuditEntry("action", "ivanov", "cmp-1", "declare",
                "declared", "editing", CommandOutcome.ACCEPTED, null);

        model.setEntries(List.of(start, rejected, accepted, next));

        assertEquals(4, model.getRowCount());
        assertFalse(model.visibleRows().getLast().stateAfter().isBlank());
    }
}
