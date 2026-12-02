package ru.etu.mopis.configeditor.validate;

import java.util.List;

import javax.swing.table.AbstractTableModel;

/**
 * Модель таблицы панели проверки: уровень, путь и сообщение каждого замечания.
 * Логики проверки здесь нет — только отображение готового списка.
 */
public final class ValidationTableModel extends AbstractTableModel {

    private static final String[] COLUMNS = {"Уровень", "Где", "Сообщение"};

    private List<ValidationIssue> issues = List.of();

    public void setIssues(List<ValidationIssue> issues) {
        this.issues = issues == null ? List.of() : List.copyOf(issues);
        fireTableDataChanged();
    }

    public List<ValidationIssue> issues() {
        return issues;
    }

    public ValidationIssue issueAt(int row) {
        return issues.get(row);
    }

    @Override
    public int getRowCount() {
        return issues.size();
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
        ValidationIssue issue = issues.get(rowIndex);
        return switch (columnIndex) {
            case 0 -> issue.severity().label();
            case 1 -> issue.path();
            default -> issue.message();
        };
    }

    /** Количество ошибок (главный индикатор блокировки сохранения). */
    public long errorCount() {
        return issues.stream().filter(ValidationIssue::isError).count();
    }

    public long warningCount() {
        return issues.size() - errorCount();
    }
}
