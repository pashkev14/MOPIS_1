package ru.etu.mopis.ui.audit;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import ru.etu.mopis.audit.AuditEntry;
import ru.etu.mopis.audit.MemoryLog;

/**
 * Панель журнала: таблица записей, фильтры, обновление и просмотр полной записи.
 */
public final class AuditPanel extends JPanel {

    private static final String ALL = "Все";

    private final MemoryLog log;
    private final AuditTableModel model;
    private final JTable table;
    private final JComboBox<String> objectFilter = new JComboBox<>();
    private final JComboBox<String> userFilter = new JComboBox<>();
    private final JComboBox<String> resultFilter = new JComboBox<>();
    private final JTextField reasonSearch = new JTextField(14);
    private final JButton refreshButton = new JButton("Обновить");
    private final ObjectMapper mapper = new ObjectMapper();

    private boolean updating;

    public AuditPanel(MemoryLog log, Clock clock) {
        super(new BorderLayout(4, 4));
        setName("audit.panel");
        this.log = log;
        this.model = new AuditTableModel(clock);
        this.table = new JTable(model);
        buildUi();
        refresh();
    }

    private void buildUi() {
        objectFilter.setName("audit.filter.object");
        userFilter.setName("audit.filter.user");
        resultFilter.setName("audit.filter.result");
        reasonSearch.setName("audit.filter.reason");
        refreshButton.setName("audit.refresh");

        objectFilter.addActionListener(event -> applyFilters());
        userFilter.addActionListener(event -> applyFilters());
        resultFilter.addActionListener(event -> applyFilters());
        reasonSearch.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent event) {
                applyFilters();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent event) {
                applyFilters();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent event) {
                applyFilters();
            }
        });
        refreshButton.addActionListener(event -> refresh());

        JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        filters.add(new JLabel("Объект:"));
        filters.add(objectFilter);
        filters.add(new JLabel("Пользователь:"));
        filters.add(userFilter);
        filters.add(new JLabel("Результат:"));
        filters.add(resultFilter);
        filters.add(new JLabel("Причина:"));
        filters.add(reasonSearch);
        filters.add(refreshButton);

        table.setName("audit.table");
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setFillsViewportHeight(true);
        int[] widths = {40, 80, 70, 110, 120, 120, 160, 90, 260};
        for (int i = 0; i < widths.length; i++) {
            table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        }
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2) {
                    showSelectedEntry();
                }
            }
        });

        JScrollPane scroll = new JScrollPane(table);
        scroll.setPreferredSize(new Dimension(760, 320));

        add(filters, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
    }

    /** Перечитать журнал из памяти и обновить фильтры. */
    public void refresh() {
        List<AuditEntry> entries = log.entries();
        model.setEntries(entries);
        updating = true;
        try {
            fill(objectFilter, model.objectValues(), (String) objectFilter.getSelectedItem());
            fill(userFilter, model.userValues(), (String) userFilter.getSelectedItem());
            fill(resultFilter, model.resultValues(), (String) resultFilter.getSelectedItem());
        } finally {
            updating = false;
        }
    }

    private static void fill(JComboBox<String> box, List<String> values, String selected) {
        DefaultComboBoxModel<String> valuesModel = new DefaultComboBoxModel<>();
        valuesModel.addElement(ALL);
        values.forEach(valuesModel::addElement);
        box.setModel(valuesModel);
        if (selected != null) {
            for (int i = 0; i < valuesModel.getSize(); i++) {
                if (valuesModel.getElementAt(i).equals(selected)) {
                    box.setSelectedIndex(i);
                    return;
                }
            }
        }
        box.setSelectedIndex(0);
    }

    private void applyFilters() {
        if (updating) {
            return;
        }
        model.setObjectFilter(selected(objectFilter));
        model.setUserFilter(selected(userFilter));
        model.setResultFilter(selected(resultFilter));
        model.setReasonQuery(reasonSearch.getText());
    }

    private static String selected(JComboBox<String> box) {
        Object value = box.getSelectedItem();
        if (value == null || ALL.equals(value)) {
            return "";
        }
        return String.valueOf(value);
    }

    private void showSelectedEntry() {
        int row = table.getSelectedRow();
        if (row < 0) {
            return;
        }
        AuditEntry entry = model.entryAt(row);
        JTextArea area = new JTextArea(toJson(entry), 12, 48);
        area.setEditable(false);
        area.setName("audit.json");
        JOptionPane.showMessageDialog(this, new JScrollPane(area),
                "Запись журнала", JOptionPane.INFORMATION_MESSAGE);
    }

    private String toJson(AuditEntry entry) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("command", entry.commandType());
        json.put("user", entry.userId());
        json.put("object", entry.objectId());
        json.put("action", entry.actionId());
        json.put("state_before", entry.stateBefore());
        json.put("state_after", entry.stateAfter());
        json.put("result", entry.result() == null ? null : entry.result().wireName());
        json.put("reason", entry.reason());
        try {
            return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(json);
        } catch (JsonProcessingException e) {
            return String.valueOf(json);
        }
    }

    public AuditTableModel model() {
        return model;
    }

    public JTable table() {
        return table;
    }

    public JComboBox<String> objectFilter() {
        return objectFilter;
    }

    public JComboBox<String> userFilter() {
        return userFilter;
    }

    public JComboBox<String> resultFilter() {
        return resultFilter;
    }

    public JTextField reasonSearch() {
        return reasonSearch;
    }
}
