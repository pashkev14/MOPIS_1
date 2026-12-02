package ru.etu.mopis.configeditor.objects;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;

import ru.etu.mopis.configeditor.common.StringTableModel;
import ru.etu.mopis.configeditor.draft.ClassDraft;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;

/**
 * Вкладка «Объекты»: таблица объектов и редактор значений. Логика — в
 * {@link ObjectEditorPresenter}; панель только отображает поля и делегирует ввод.
 */
public final class ObjectEditorPanel extends JPanel implements ObjectEditorPresenter.View {

    private final Runnable onChange;
    private final StringTableModel objectModel =
            new StringTableModel("id", "класс", "задано значений");
    private final JTable objectTable = new JTable(objectModel);
    private final JComboBox<String> classCombo = new JComboBox<>();
    private final JTextField idField = new JTextField(16);
    private final StringTableModel valueModel =
            new StringTableModel("параметр", "тип", "значение", "default", "предупреждение");
    private final JTable valueTable = new JTable(valueModel);
    private final JLabel messageLabel = new JLabel(" ");

    private ConfigurationDraft draft;
    private ObjectEditorPresenter presenter;

    public ObjectEditorPanel(Runnable onChange) {
        super(new BorderLayout(6, 6));
        setName("editor.objects");
        this.onChange = onChange;
        buildUi();
    }

    private void buildUi() {
        objectTable.setName("objects.table");
        objectTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        objectTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                onObjectSelected();
            }
        });
        JPanel tablePanel = new JPanel(new BorderLayout(4, 4));
        tablePanel.setBorder(BorderFactory.createTitledBorder("Объекты"));
        tablePanel.add(new JScrollPane(objectTable), BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        buttons.add(button("Добавить", "objects.add", this::createObject));
        buttons.add(button("Изменить", "objects.edit", this::editObject));
        buttons.add(button("Дублировать", "objects.duplicate", this::duplicateObject));
        buttons.add(button("Удалить", "objects.remove", this::deleteObject));
        tablePanel.add(buttons, BorderLayout.SOUTH);

        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        form.setBorder(BorderFactory.createTitledBorder("Объект"));
        idField.setName("object.id");
        classCombo.setName("object.class");
        form.add(new JLabel("id:"));
        form.add(idField);
        form.add(new JLabel("класс:"));
        form.add(classCombo);
        form.add(button("Применить", "object.apply", this::applyObject));

        valueTable.setName("object.values");
        valueTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JPanel valuesPanel = new JPanel(new BorderLayout(4, 4));
        valuesPanel.setBorder(BorderFactory.createTitledBorder("Значения"));
        valuesPanel.add(new JScrollPane(valueTable), BorderLayout.CENTER);
        JPanel valueButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        valueButtons.add(button("Изменить значение", "object.value.edit", this::editValue));
        valueButtons.add(button("Явный null", "object.value.null", this::setNullValue));
        valuesPanel.add(valueButtons, BorderLayout.SOUTH);

        JPanel right = new JPanel(new BorderLayout(4, 4));
        right.add(form, BorderLayout.NORTH);
        right.add(valuesPanel, BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tablePanel, right);
        split.setResizeWeight(0.4);
        tablePanel.setMinimumSize(new Dimension(320, 200));
        add(split, BorderLayout.CENTER);
        messageLabel.setName("objects.message");
        add(messageLabel, BorderLayout.SOUTH);
    }

    private static JButton button(String title, String name, Runnable action) {
        JButton button = new JButton(title);
        button.setName(name);
        button.addActionListener(event -> action.run());
        return button;
    }

    public void bind(ConfigurationDraft newDraft) {
        this.draft = newDraft;
        this.presenter = new ObjectEditorPresenter(newDraft, this, onChange);
        classCombo.removeAllItems();
        for (ClassDraft classDraft : newDraft.getClasses()) {
            classCombo.addItem(classDraft.getId());
        }
        presenter.refresh();
    }

    private void onObjectSelected() {
        int row = objectTable.getSelectedRow();
        if (row < 0 || presenter == null) {
            return;
        }
        String objectId = String.valueOf(objectModel.getValueAt(row, 0));
        presenter.startEdit(objectId);
        idField.setText(objectId);
        classCombo.setSelectedItem(presenter.classId());
        classCombo.setEnabled(false);
    }

    private void createObject() {
        Object selected = classCombo.getSelectedItem();
        presenter.startCreate(selected == null ? null : String.valueOf(selected));
        idField.setText("");
        classCombo.setEnabled(true);
    }

    private void editObject() {
        onObjectSelected();
    }

    private void applyObject() {
        if (presenter == null) {
            return;
        }
        if (!presenter.isEditMode()) {
            presenter.setId(idField.getText());
            Object selected = classCombo.getSelectedItem();
            if (selected != null && !String.valueOf(selected).equals(presenter.classId())) {
                presenter.setClass(String.valueOf(selected));
                presenter.setId(idField.getText());
            }
        }
        presenter.save();
    }

    private void duplicateObject() {
        int row = objectTable.getSelectedRow();
        if (row < 0 || presenter == null) {
            return;
        }
        String objectId = String.valueOf(objectModel.getValueAt(row, 0));
        String newId = JOptionPane.showInputDialog(this, "id копии:", objectId + "-copy");
        if (newId == null) {
            return;
        }
        presenter.duplicate(objectId, newId);
    }

    private void deleteObject() {
        int row = objectTable.getSelectedRow();
        if (row < 0 || presenter == null) {
            return;
        }
        presenter.delete(String.valueOf(objectModel.getValueAt(row, 0)));
        idField.setText("");
    }

    private void editValue() {
        int row = valueTable.getSelectedRow();
        if (row < 0 || presenter == null) {
            return;
        }
        String paramId = String.valueOf(valueModel.getValueAt(row, 0));
        Object current = valueModel.getValueAt(row, 2);
        String input = JOptionPane.showInputDialog(this, "значение " + paramId + ":",
                "не задано".equals(current) ? "" : String.valueOf(current));
        if (input != null) {
            presenter.setValue(paramId, input);
            showFields(presenter.objectId().orElse(null), presenter.fields());
        }
    }

    private void setNullValue() {
        int row = valueTable.getSelectedRow();
        if (row < 0 || presenter == null) {
            return;
        }
        String paramId = String.valueOf(valueModel.getValueAt(row, 0));
        presenter.setNull(paramId, true);
        showFields(presenter.objectId().orElse(null), presenter.fields());
    }

    // ------------------------------------------------------------------ view

    @Override
    public void showObjects(List<ObjectEditorPresenter.ObjectRow> rows) {
        List<List<String>> data = new ArrayList<>();
        for (ObjectEditorPresenter.ObjectRow row : rows) {
            data.add(List.of(row.id(), row.classId(), String.valueOf(row.givenValues())));
        }
        objectModel.setData(data);
    }

    @Override
    public void showFields(String objectId, List<ObjectEditorPresenter.Field> fields) {
        List<List<String>> data = new ArrayList<>();
        for (ObjectEditorPresenter.Field field : fields) {
            String value = field.nullSelected() ? "null (явно)"
                    : field.valueText().isBlank() ? "не задано" : field.valueText();
            data.add(List.of(field.id(), field.type(), value,
                    field.defaultText(), field.warning() == null ? "" : field.warning()));
        }
        valueModel.setData(data);
    }

    @Override
    public void showMessage(String message) {
        messageLabel.setText(message);
    }

    @Override
    public void showError(String message) {
        messageLabel.setText(message);
    }
}
