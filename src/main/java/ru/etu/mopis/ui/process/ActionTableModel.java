package ru.etu.mopis.ui.process;

import java.util.List;
import java.util.function.Function;

import javax.swing.table.AbstractTableModel;

import ru.etu.mopis.fsm.ActionPreview;
import ru.etu.mopis.ui.common.UiText;

/**
 * Таблица действий из текущего состояния: название, доступность, причина, целевое состояние.
 * Недоступные действия показываются, но кнопка выполнения для них disabled.
 */
public final class ActionTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"Действие", "Доступно", "Причина", "Целевое состояние"};

    private List<ActionPreview> previews = List.of();
    private Function<String, String> stateTitles = Function.identity();

    public ActionTableModel() {
    }

    public ActionTableModel(Function<String, String> stateTitles) {
        this.stateTitles = stateTitles == null ? Function.identity() : stateTitles;
    }

    /** Заменить список действий; порядок сохраняется. */
    public void setPreviews(List<ActionPreview> newPreviews) {
        this.previews = newPreviews == null ? List.of() : List.copyOf(newPreviews);
        fireTableDataChanged();
    }

    public List<ActionPreview> previews() {
        return previews;
    }

    public ActionPreview previewAt(int row) {
        return previews.get(row);
    }

    public boolean isExecutable(int row) {
        return row >= 0 && row < previews.size() && previews.get(row).executable();
    }

    /** Индекс действия по id или {@code -1}. */
    public int indexOf(String actionId) {
        for (int i = 0; i < previews.size(); i++) {
            if (previews.get(i).actionId().equals(actionId)) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public int getRowCount() {
        return previews.size();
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
    public Object getValueAt(int rowIndex, int columnIndex) {
        ActionPreview preview = previews.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> preview.title();
            case 1 -> UiText.bool(preview.executable());
            case 2 -> preview.reason() == null ? "" : preview.reason();
            case 3 -> preview.targetStateId() == null
                    ? UiText.EMPTY
                    : stateTitles.apply(preview.targetStateId());
            default -> "";
        };
    }
}
