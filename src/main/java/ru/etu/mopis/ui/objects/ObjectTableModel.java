package ru.etu.mopis.ui.objects;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.swing.table.AbstractTableModel;

import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.common.UiText;

/**
 * Таблица объектов: id, класс, состояние, процесс, число доступных действий.
 * Содержит фильтр по подстроке (id, класс, состояние). Не зависит от окон.
 */
public final class ObjectTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"ID", "Класс", "Состояние", "Процесс", "Действий"};

    private final AppContext context;
    private List<ObjectRow> allRows = List.of();
    private List<ObjectRow> rows = List.of();
    private String filter = "";

    public ObjectTableModel(AppContext context) {
        this.context = context;
        refresh();
    }

    /** Перечитать объекты из модели. */
    public void refresh() {
        setRows(ObjectRows.build(context.model(), context.engine(),
                context.sessions().currentUser().orElse(null)));
    }

    /** Заменить строки (используется также presenter-тестами). */
    public void setRows(List<ObjectRow> newRows) {
        this.allRows = newRows == null ? List.of() : List.copyOf(newRows);
        applyFilter();
    }

    /** Фильтр по подстроке; пустая строка — все объекты. */
    public void setFilter(String filter) {
        this.filter = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
        applyFilter();
    }

    public String filter() {
        return filter;
    }

    private void applyFilter() {
        if (filter.isEmpty()) {
            rows = allRows;
        } else {
            List<ObjectRow> filtered = new ArrayList<>();
            for (ObjectRow row : allRows) {
                String haystack = (row.id() + ' ' + row.classTitle() + ' ' + row.classId() + ' '
                        + UiText.orDash(row.stateTitle()) + ' ' + UiText.orDash(row.stateId()))
                        .toLowerCase(Locale.ROOT);
                if (haystack.contains(filter)) {
                    filtered.add(row);
                }
            }
            rows = List.copyOf(filtered);
        }
        fireTableDataChanged();
    }

    public List<ObjectRow> rows() {
        return rows;
    }

    public ObjectRow rowAt(int index) {
        return rows.get(index);
    }

    /** Строка по id или {@code null}. */
    public ObjectRow findRow(String objectId) {
        for (ObjectRow row : rows) {
            if (row.id().equals(objectId)) {
                return row;
            }
        }
        return null;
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
        return column == 4 ? Integer.class : String.class;
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        ObjectRow row = rows.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> row.id();
            case 1 -> UiText.title(row.classTitle(), row.classId());
            case 2 -> row.running() ? UiText.title(row.stateTitle(), row.stateId()) : UiText.NOT_RUNNING;
            case 3 -> UiText.orDash(row.processId());
            case 4 -> row.actionCount();
            default -> "";
        };
    }
}
