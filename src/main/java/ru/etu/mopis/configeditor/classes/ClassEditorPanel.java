package ru.etu.mopis.configeditor.classes;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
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
import ru.etu.mopis.configeditor.draft.ParamDraft;
import ru.etu.mopis.type.ParamType;

/**
 * Вкладка «Классы и параметры»: список классов, форма класса и таблица действующих
 * параметров с происхождением. Вся логика — в {@link ClassEditorPresenter}.
 */
public final class ClassEditorPanel extends JPanel implements ClassEditorPresenter.View {

    private final Runnable onChange;
    private final DefaultListModel<String> classListModel = new DefaultListModel<>();
    private final JList<String> classList = new JList<>(classListModel);
    private final JTextField idField = new JTextField(16);
    private final JTextField titleField = new JTextField(20);
    private final JComboBox<String> parentCombo = new JComboBox<>();
    private final StringTableModel paramModel =
            new StringTableModel("id", "title", "type", "min", "max", "default", "origin");
    private final JTable paramTable = new JTable(paramModel);
    private final JLabel messageLabel = new JLabel(" ");

    private ConfigurationDraft draft;
    private ClassEditorPresenter presenter;

    public ClassEditorPanel(Runnable onChange) {
        super(new BorderLayout(6, 6));
        setName("editor.classes");
        this.onChange = onChange;
        buildUi();
    }

    private void buildUi() {
        classList.setName("classes.list");
        classList.addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                onClassSelected();
            }
        });
        JPanel listPanel = new JPanel(new BorderLayout(4, 4));
        listPanel.setBorder(BorderFactory.createTitledBorder("Классы"));
        listPanel.add(new JScrollPane(classList), BorderLayout.CENTER);
        JPanel listButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        listButtons.add(button("Добавить класс", "classes.add", this::addClass));
        listButtons.add(button("Удалить класс", "classes.remove", this::removeClass));
        listPanel.add(listButtons, BorderLayout.SOUTH);
        listPanel.setMinimumSize(new Dimension(260, 200));

        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        form.setBorder(BorderFactory.createTitledBorder("Класс"));
        idField.setName("class.id");
        titleField.setName("class.title");
        parentCombo.setName("class.parent");
        form.add(new JLabel("id:"));
        form.add(idField);
        form.add(new JLabel("название:"));
        form.add(titleField);
        form.add(new JLabel("родитель:"));
        form.add(parentCombo);
        form.add(button("Применить", "class.apply", this::applyClass));

        paramTable.setName("class.params");
        paramTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JPanel paramsPanel = new JPanel(new BorderLayout(4, 4));
        paramsPanel.setBorder(BorderFactory.createTitledBorder("Параметры (действующие)"));
        paramsPanel.add(new JScrollPane(paramTable), BorderLayout.CENTER);
        JPanel paramButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        paramButtons.add(button("Добавить параметр", "param.add", this::addParameter));
        paramButtons.add(button("Изменить", "param.edit", this::editParameter));
        paramButtons.add(button("Переопределить", "param.override", this::overrideParameter));
        paramButtons.add(button("Удалить собственный", "param.remove", this::removeParameter));
        paramsPanel.add(paramButtons, BorderLayout.SOUTH);

        JPanel right = new JPanel(new BorderLayout(4, 4));
        right.add(form, BorderLayout.NORTH);
        right.add(paramsPanel, BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, listPanel, right);
        split.setResizeWeight(0.3);
        add(split, BorderLayout.CENTER);
        messageLabel.setName("classes.message");
        add(messageLabel, BorderLayout.SOUTH);
    }

    private static JButton button(String title, String name, Runnable action) {
        JButton button = new JButton(title);
        button.setName(name);
        button.addActionListener(event -> action.run());
        return button;
    }

    /** Привязать новый черновик: presenter создаётся заново, выбор сбрасывается. */
    public void bind(ConfigurationDraft newDraft) {
        this.draft = newDraft;
        this.presenter = new ClassEditorPresenter(newDraft, this, onChange);
        presenter.refresh();
    }

    private void onClassSelected() {
        int index = classList.getSelectedIndex();
        if (index < 0 || draft == null || index >= draft.getClasses().size()) {
            return;
        }
        String classId = draft.getClasses().get(index).getId();
        presenter.select(classId);
        fillForm(classId);
    }

    private void fillForm(String classId) {
        ClassDraft classDraft = draft.findClass(classId).orElse(null);
        if (classDraft == null) {
            return;
        }
        idField.setText(classDraft.getId());
        titleField.setText(classDraft.getTitle());
        parentCombo.removeAllItems();
        parentCombo.addItem("");
        for (ClassEditorPresenter.ClassRow row : presenter.parentCandidates(classId)) {
            parentCombo.addItem(row.id());
        }
        parentCombo.setSelectedItem(classDraft.getParentId().orElse(""));
    }

    private void applyClass() {
        String classId = currentClassId();
        if (classId == null) {
            return;
        }
        ClassDraft classDraft = draft.findClass(classId).orElse(null);
        if (classDraft == null) {
            return;
        }
        classDraft.setTitle(titleField.getText());
        Object parent = parentCombo.getSelectedItem();
        presenter.setParent(classId, parent == null ? null : String.valueOf(parent));
    }

    private void addClass() {
        String id = idField.getText();
        if (id == null || id.isBlank()) {
            id = JOptionPane.showInputDialog(this, "id класса:", "Новый класс",
                    JOptionPane.PLAIN_MESSAGE);
        }
        if (id == null) {
            return;
        }
        presenter.addClass(id, titleField.getText());
    }

    private void removeClass() {
        String classId = currentClassId();
        if (classId != null) {
            presenter.removeClass(classId);
        }
    }

    private void addParameter() {
        String classId = currentClassId();
        if (classId == null) {
            return;
        }
        ParamEditorDialog.ParamInput input = ParamEditorDialog.showCreate(this);
        if (input != null) {
            presenter.addParameter(classId, input.toParam());
        }
    }

    private void editParameter() {
        String classId = currentClassId();
        int row = paramTable.getSelectedRow();
        if (classId == null || row < 0) {
            return;
        }
        String paramId = String.valueOf(paramModel.getValueAt(row, 0));
        presenter.editable(classId, paramId).ifPresent(param -> {
            ParamEditorDialog.ParamInput input = ParamEditorDialog.showEdit(this, param);
            if (input != null) {
                ParamDraft changed = input.toParam();
                ParamType inheritedType = ParamType.fromWire(param.getType());
                // Тип унаследованного параметра фиксирован правилом переопределения.
                if (presenter.params(classId).stream()
                        .anyMatch(classDraft -> classDraft.id().equals(paramId) && classDraft.inherited())) {
                    changed.setType(inheritedType.wireName());
                }
                presenter.putParameter(classId, changed);
            }
        });
    }

    private void overrideParameter() {
        String classId = currentClassId();
        int row = paramTable.getSelectedRow();
        if (classId == null || row < 0) {
            return;
        }
        presenter.overrideParameter(classId, String.valueOf(paramModel.getValueAt(row, 0)));
    }

    private void removeParameter() {
        String classId = currentClassId();
        int row = paramTable.getSelectedRow();
        if (classId == null || row < 0) {
            return;
        }
        presenter.removeParameter(classId, String.valueOf(paramModel.getValueAt(row, 0)));
    }

    private String currentClassId() {
        int index = classList.getSelectedIndex();
        if (index < 0 || draft == null || index >= draft.getClasses().size()) {
            return null;
        }
        return draft.getClasses().get(index).getId();
    }

    // ------------------------------------------------------------------ view

    @Override
    public void showClasses(List<ClassEditorPresenter.ClassRow> rows) {
        int previous = classList.getSelectedIndex();
        List<String> ids = new ArrayList<>();
        classListModel.clear();
        for (ClassEditorPresenter.ClassRow row : rows) {
            ids.add(row.id());
            classListModel.addElement(row.id() + " (" + row.title() + ")");
        }
        if (!classListModel.isEmpty()) {
            classList.setSelectedIndex(Math.max(0, Math.min(previous, classListModel.size() - 1)));
        }
    }

    @Override
    public void showParams(String classId, List<ClassEditorPresenter.ParamRow> rows) {
        List<List<String>> data = new ArrayList<>();
        for (ClassEditorPresenter.ParamRow row : rows) {
            data.add(List.of(row.id(), row.title(), row.type(),
                    row.min() == null ? "—" : row.min(),
                    row.max() == null ? "—" : row.max(),
                    row.defaultText(),
                    switch (row.origin()) {
                        case OWN -> "собственный";
                        case INHERITED -> "унаследован";
                        case OVERRIDDEN -> "переопределён";
                    }));
        }
        paramModel.setData(data);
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
