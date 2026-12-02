package ru.etu.mopis.ui.audit;

import java.time.Clock;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.swing.table.AbstractTableModel;

import ru.etu.mopis.audit.AuditEntry;

/**
 * Таблица журнала: фильтры по объекту/пользователю/результату и поиск по причине.
 * Время присваивается записи один раз (по идентичности экземпляра {@link AuditEntry}),
 * поэтому обновление таблицы не меняет уже показанное время.
 */
public final class AuditTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {
        "#", "Время", "Команда", "Пользователь", "Объект", "Действие", "Состояние", "Результат", "Причина"
    };

    private record NumberedRow(int number, AuditEntry entry, AuditRow row) {
    }

    private final Clock clock;
    private final Map<AuditEntry, AuditRow> assigned = new IdentityHashMap<>();
    private List<NumberedRow> allRows = List.of();
    private List<NumberedRow> rows = List.of();

    private String objectFilter = "";
    private String userFilter = "";
    private String resultFilter = "";
    private String reasonQuery = "";

    public AuditTableModel(Clock clock) {
        this.clock = clock;
    }

    /** Заменить записи журнала; время уже показанных записей сохраняется. */
    public void setEntries(List<AuditEntry> entries) {
        List<AuditEntry> source = entries == null ? List.of() : entries;
        List<NumberedRow> numbered = new ArrayList<>(source.size());
        int number = 1;
        for (AuditEntry entry : source) {
            AuditRow row = assigned.get(entry);
            if (row == null) {
                row = AuditRow.of(entry, clock);
                assigned.put(entry, row);
            }
            numbered.add(new NumberedRow(number++, entry, row));
        }
        this.allRows = List.copyOf(numbered);
        applyFilters();
    }

    public void setObjectFilter(String objectId) {
        objectFilter = normalize(objectId);
        applyFilters();
    }

    public void setUserFilter(String userId) {
        userFilter = normalize(userId);
        applyFilters();
    }

    public void setResultFilter(String result) {
        resultFilter = normalize(result);
        applyFilters();
    }

    public void setReasonQuery(String query) {
        reasonQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        applyFilters();
    }

    /** Сбросить все фильтры. */
    public void clearFilters() {
        objectFilter = "";
        userFilter = "";
        resultFilter = "";
        reasonQuery = "";
        applyFilters();
    }

    private void applyFilters() {
        List<NumberedRow> filtered = new ArrayList<>();
        for (NumberedRow row : allRows) {
            if (!matches(objectFilter, row.entry().objectId())
                    || !matches(userFilter, row.entry().userId())
                    || !matches(resultFilter, row.entry().result() == null
                            ? null : row.entry().result().wireName())) {
                continue;
            }
            String reason = row.entry().reason() == null ? "" : row.entry().reason().toLowerCase(Locale.ROOT);
            if (!reasonQuery.isEmpty() && !reason.contains(reasonQuery)) {
                continue;
            }
            filtered.add(row);
        }
        rows = List.copyOf(filtered);
        fireTableDataChanged();
    }

    private static boolean matches(String filter, String value) {
        return filter.isEmpty() || (value != null && value.equals(filter));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }

    /** Видимые строки журнала. */
    public List<AuditRow> visibleRows() {
        return rows.stream().map(NumberedRow::row).toList();
    }

    public AuditEntry entryAt(int rowIndex) {
        return rows.get(rowIndex).entry();
    }

    public AuditRow rowAt(int rowIndex) {
        return rows.get(rowIndex).row();
    }

    /** Уникальные значения объектов для фильтра. */
    public List<String> objectValues() {
        return distinct(NumberedRow::entry, AuditEntry::objectId);
    }

    /** Уникальные значения пользователей для фильтра. */
    public List<String> userValues() {
        return distinct(NumberedRow::entry, AuditEntry::userId);
    }

    /** Уникальные результаты для фильтра. */
    public List<String> resultValues() {
        return distinct(NumberedRow::entry,
                entry -> entry.result() == null ? null : entry.result().wireName());
    }

    private List<String> distinct(java.util.function.Function<NumberedRow, AuditEntry> entryOf,
                                  java.util.function.Function<AuditEntry, String> valueOf) {
        Set<String> values = new LinkedHashSet<>();
        for (NumberedRow row : allRows) {
            String value = valueOf.apply(entryOf.apply(row));
            if (value != null && !value.isBlank()) {
                values.add(value);
            }
        }
        return List.copyOf(values);
    }

    public int totalCount() {
        return allRows.size();
    }

    @Override
    public int getRowCount() {
        return rows.size();
    }

    @Override
    public int getColumnCount() {
        return COLUMNS.length;
    }

    @Override
    public String getColumnName(int column) {
        return COLUMNS[column];
    }

    @Override
    public Class<?> getColumnClass(int column) {
        return column == 0 ? Integer.class : String.class;
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        NumberedRow numberedRow = rows.get(rowIndex);
        AuditRow row = numberedRow.row();
        return switch (columnIndex) {
            case 0 -> numberedRow.number();
            case 1 -> row.time();
            case 2 -> row.command();
            case 3 -> row.user();
            case 4 -> row.object();
            case 5 -> row.action();
            case 6 -> state(row);
            case 7 -> row.result();
            case 8 -> row.reason();
            default -> "";
        };
    }

    private static String state(AuditRow row) {
        if (AuditRow.EMPTY.equals(row.stateBefore()) && AuditRow.EMPTY.equals(row.stateAfter())) {
            return AuditRow.EMPTY;
        }
        return row.stateBefore() + " → " + row.stateAfter();
    }
}
