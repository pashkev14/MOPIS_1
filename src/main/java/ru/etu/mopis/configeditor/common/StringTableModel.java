package ru.etu.mopis.configeditor.common;

import javax.swing.table.AbstractTableModel;

/**
 * Простая табличная модель на массиве строк: используется вкладками редактора
 * для списков без собственной логики (роли, объекты, действия и т. п.).
 */
public final class StringTableModel extends AbstractTableModel {

    private final String[] columns;
    private Object[][] rows = new Object[0][];

    public StringTableModel(String... columns) {
        this.columns = columns.clone();
    }

    public void setRows(Object[][] newRows) {
        rows = newRows == null ? new Object[0][] : newRows.clone();
        fireTableDataChanged();
    }

    /** Удобная перегрузка: строки из списка списков значений. */
    public void setData(java.util.List<? extends java.util.List<?>> data) {
        Object[][] table = new Object[data.size()][];
        for (int i = 0; i < data.size(); i++) {
            table[i] = data.get(i).toArray();
        }
        setRows(table);
    }

    public Object[] row(int index) {
        return rows[index];
    }

    public int rowIndex(String value) {
        for (int i = 0; i < rows.length; i++) {
            if (rows[i].length > 0 && value.equals(String.valueOf(rows[i][0]))) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public int getRowCount() {
        return rows.length;
    }

    @Override
    public int getColumnCount() {
        return columns.length;
    }

    @Override
    public String getColumnName(int column) {
        return columns[column];
    }

    @Override
    public Object getValueAt(int rowIndex, int columnIndex) {
        return rowIndex < rows[rowIndex].length ? rows[rowIndex][columnIndex] : "";
    }
}
