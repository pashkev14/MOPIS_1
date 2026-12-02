package ru.etu.mopis.ui.objects;

import java.awt.BorderLayout;
import java.util.List;

import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;

import ru.etu.mopis.ui.common.UiText;

/**
 * Карточка объекта: действующие параметры с происхождением и значениями.
 */
public final class ObjectCardPanel extends JPanel {

    private static final String[] COLUMNS = {
        "Параметр", "Название", "Тип", "Происхождение", "Значение", "По умолчанию", "Диапазон", "Предупреждение"
    };

    private final JLabel titleLabel = new JLabel("Объект не выбран");
    private final CardTableModel model = new CardTableModel();
    private final JTable table = new JTable(model);

    public ObjectCardPanel() {
        super(new BorderLayout(4, 4));
        setName("object.card");
        titleLabel.setName("object.card.title");
        titleLabel.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 8, 4, 8));
        table.setName("object.card.table");
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        add(titleLabel, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    /** Показать карточку; {@code null} очищает панель. */
    public void showCard(ObjectCardModel.Card card) {
        if (card == null) {
            titleLabel.setText("Объект не выбран");
            model.setRows(List.of());
            return;
        }
        titleLabel.setText(card.objectId() + " — " + card.classTitle());
        model.setRows(card.rows());
    }

    public List<ObjectCardModel.Row> rows() {
        return model.rows();
    }

    public JTable table() {
        return table;
    }

    private static final class CardTableModel extends AbstractTableModel {

        private List<ObjectCardModel.Row> rows = List.of();

        private void setRows(List<ObjectCardModel.Row> newRows) {
            rows = newRows == null ? List.of() : List.copyOf(newRows);
            fireTableDataChanged();
        }

        private List<ObjectCardModel.Row> rows() {
            return rows;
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
        public Object getValueAt(int rowIndex, int columnIndex) {
            ObjectCardModel.Row row = rows.get(rowIndex);
            return switch (columnIndex) {
                case 0 -> row.id();
                case 1 -> row.title();
                case 2 -> row.type().wireName();
                case 3 -> row.origin().label();
                case 4 -> row.valueText();
                case 5 -> row.defaultText();
                case 6 -> UiText.orDash(row.range());
                case 7 -> UiText.orDash(row.warning());
                default -> "";
            };
        }
    }
}
