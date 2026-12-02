package ru.etu.mopis.configeditor.process;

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
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;

import ru.etu.mopis.configeditor.common.StringTableModel;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.StateDraft;

/**
 * Вкладка «Процесс»: секции шаблона, действий, состояний, предикатов и переходов.
 * Вся логика — в {@link ProcessEditorPresenter}.
 */
public final class ProcessEditorPanel extends JPanel implements ProcessEditorPresenter.View {

    private final Runnable onChange;
    private final JTextField processIdField = new JTextField(18);
    private final JTextField processTitleField = new JTextField(28);
    private final JComboBox<String> classCombo = new JComboBox<>();
    private final DefaultListModel<String> createRolesModel = new DefaultListModel<>();
    private final JList<String> createRolesList = new JList<>(createRolesModel);

    private final StringTableModel actionModel = new StringTableModel("id", "название");
    private final JTable actionTable = new JTable(actionModel);
    private final StringTableModel stateModel =
            new StringTableModel("id", "название", "начальное", "конечное", "роли");
    private final JTable stateTable = new JTable(stateModel);
    private final StringTableModel predicateModel =
            new StringTableModel("id", "источник", "оператор", "значение");
    private final JTable predicateTable = new JTable(predicateModel);
    private final StringTableModel transitionModel =
            new StringTableModel("из", "действие", "в", "условие");
    private final JTable transitionTable = new JTable(transitionModel);
    private final JLabel messageLabel = new JLabel(" ");

    private ConfigurationDraft draft;
    private ProcessEditorPresenter presenter;

    public ProcessEditorPanel(Runnable onChange) {
        super(new BorderLayout(6, 6));
        setName("editor.process");
        this.onChange = onChange;
        buildUi();
    }

    private void buildUi() {
        JPanel template = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        template.setBorder(BorderFactory.createTitledBorder("Шаблон"));
        processIdField.setName("process.id");
        processTitleField.setName("process.title");
        classCombo.setName("process.class");
        template.add(new JLabel("process:"));
        template.add(processIdField);
        template.add(new JLabel("название:"));
        template.add(processTitleField);
        template.add(new JLabel("класс:"));
        template.add(classCombo);
        template.add(new JLabel("роли запуска:"));
        createRolesList.setName("process.createRoles");
        createRolesList.setVisibleRowCount(4);
        template.add(new JScrollPane(createRolesList));
        template.add(button("Применить", "process.apply", this::applyTemplate));

        actionTable.setName("actions.table");
        stateTable.setName("states.table");
        predicateTable.setName("predicates.table");
        transitionTable.setName("transitions.table");

        JTabbedPane inner = new JTabbedPane();
        inner.setName("process.sections");
        inner.addTab("Действия", tableSection(actionTable, new JButton[]{
                button("Добавить", "actions.add", this::addAction),
                button("Изменить", "actions.rename", this::renameAction),
                button("Удалить", "actions.remove", this::removeAction)}));
        inner.addTab("Состояния", tableSection(stateTable, new JButton[]{
                button("Добавить", "states.add", this::addState),
                button("Начальное", "states.initial", this::setInitial),
                button("Изменить", "states.edit", this::editState),
                button("Удалить", "states.remove", this::removeState)}));
        inner.addTab("Предикаты", tableSection(predicateTable, new JButton[]{
                button("Добавить", "predicates.add", this::addPredicate),
                button("Удалить", "predicates.remove", this::removePredicate)}));
        inner.addTab("Переходы", tableSection(transitionTable, new JButton[]{
                button("Добавить", "transitions.add", this::addTransition),
                button("Условие (ДНФ)", "transitions.dnf", this::editCondition),
                button("Удалить", "transitions.remove", this::removeTransition)}));

        add(template, BorderLayout.NORTH);
        add(inner, BorderLayout.CENTER);
        messageLabel.setName("process.message");
        add(messageLabel, BorderLayout.SOUTH);
    }

    private JPanel tableSection(JTable table, JButton[] buttons) {
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JPanel panel = new JPanel(new BorderLayout(4, 4));
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        JPanel bar = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        for (JButton button : buttons) {
            bar.add(button);
        }
        panel.add(bar, BorderLayout.SOUTH);
        panel.setMinimumSize(new Dimension(400, 140));
        return panel;
    }

    private static JButton button(String title, String name, Runnable action) {
        JButton button = new JButton(title);
        button.setName(name);
        button.addActionListener(event -> action.run());
        return button;
    }

    public void bind(ConfigurationDraft newDraft) {
        this.draft = newDraft;
        this.presenter = new ProcessEditorPresenter(newDraft, this, onChange);
        classCombo.removeAllItems();
        newDraft.getClasses().forEach(role -> classCombo.addItem(role.getId()));
        createRolesModel.clear();
        newDraft.getRoles().forEach(role -> createRolesModel.addElement(role.getId()));
        presenter.refresh();
    }

    private void applyTemplate() {
        if (presenter == null) {
            return;
        }
        Object selectedClass = classCombo.getSelectedItem();
        presenter.updateTemplate(processIdField.getText(), processTitleField.getText(),
                selectedClass == null ? "" : String.valueOf(selectedClass),
                createRolesList.getSelectedValuesList());
    }

    private void addAction() {
        String id = ask("id действия:");
        if (id == null) {
            return;
        }
        String title = ask("название действия:");
        presenter.addAction(id, title == null ? id : title);
    }

    private void renameAction() {
        int row = actionTable.getSelectedRow();
        if (row < 0) {
            return;
        }
        String id = String.valueOf(actionModel.getValueAt(row, 0));
        String title = ask("название действия:");
        if (title != null) {
            presenter.renameAction(id, title);
        }
    }

    private void removeAction() {
        int row = actionTable.getSelectedRow();
        if (row >= 0) {
            presenter.removeAction(String.valueOf(actionModel.getValueAt(row, 0)));
        }
    }

    private void addState() {
        String id = ask("id состояния:");
        if (id == null) {
            return;
        }
        String title = ask("название состояния:");
        presenter.addState(id, title == null ? id : title);
    }

    private void setInitial() {
        int row = stateTable.getSelectedRow();
        if (row >= 0) {
            presenter.setInitial(String.valueOf(stateModel.getValueAt(row, 0)));
        }
    }

    private void editState() {
        int row = stateTable.getSelectedRow();
        if (row < 0) {
            return;
        }
        String id = String.valueOf(stateModel.getValueAt(row, 0));
        StateDraft state = draft.getProcess().state(id).orElse(null);
        if (state == null) {
            return;
        }
        String title = ask("название состояния:");
        if (title == null) {
            return;
        }
        boolean isFinal = JOptionPane.showConfirmDialog(this,
                "Состояние конечное?", "Состояние",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
        List<String> selected = chooseRoles(state.getRoles());
        presenter.updateState(id, title, isFinal, selected);
    }

    private List<String> chooseRoles(java.util.Set<String> initial) {
        javax.swing.JList<String> list = new javax.swing.JList<>(
                draft.getRoles().stream().map(role -> role.getId()).toArray(String[]::new));
        for (int i = 0; i < list.getModel().getSize(); i++) {
            if (initial.contains(list.getModel().getElementAt(i))) {
                list.addSelectionInterval(i, i);
            }
        }
        int result = JOptionPane.showConfirmDialog(this, new JScrollPane(list),
                "Роли состояния", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        return result == JOptionPane.OK_OPTION ? list.getSelectedValuesList() : List.copyOf(initial);
    }

    private void removeState() {
        int row = stateTable.getSelectedRow();
        if (row >= 0) {
            presenter.removeState(String.valueOf(stateModel.getValueAt(row, 0)));
        }
    }

    private void addPredicate() {
        PredicateDialog.PredicateInput input = PredicateDialog.show(this,
                presenter.classParamIds(), presenter.classIds(), presenter.roleIds());
        if (input != null) {
            presenter.addPredicate(input.toPredicate());
        }
    }

    private void removePredicate() {
        int row = predicateTable.getSelectedRow();
        if (row >= 0) {
            presenter.removePredicate(String.valueOf(predicateModel.getValueAt(row, 0)));
        }
    }

    private void addTransition() {
        TransitionDialog.TransitionInput input = TransitionDialog.show(this,
                presenter.stateTitles(), presenter.actions());
        if (input == null) {
            return;
        }
        presenter.addTransition(input.toTransition());
    }

    private void editCondition() {
        int row = transitionTable.getSelectedRow();
        if (row < 0) {
            return;
        }
        presenter.transition(row).ifPresent(transition -> {
            TransitionDnfDialog.show(this, draft.getProcess(), transition, onChange);
            presenter.refresh();
        });
    }

    private void removeTransition() {
        int row = transitionTable.getSelectedRow();
        if (row >= 0) {
            presenter.removeTransition(row);
        }
    }

    private String ask(String message) {
        return JOptionPane.showInputDialog(this, message, "Процесс", JOptionPane.PLAIN_MESSAGE);
    }

    // ------------------------------------------------------------------ view

    @Override
    public void showTemplate(String processId, String title, String classId,
                             List<String> createRoles) {
        processIdField.setText(processId);
        processTitleField.setText(title);
        classCombo.setSelectedItem(classId);
        List<Integer> selected = new ArrayList<>();
        for (int i = 0; i < createRolesModel.size(); i++) {
            if (createRoles.contains(createRolesModel.get(i))) {
                selected.add(i);
            }
        }
        createRolesList.clearSelection();
        for (int index : selected) {
            createRolesList.addSelectionInterval(index, index);
        }
    }

    @Override
    public void showActions(List<ProcessEditorPresenter.ActionRow> actions) {
        List<List<String>> data = new ArrayList<>();
        for (ProcessEditorPresenter.ActionRow row : actions) {
            data.add(List.of(row.id(), row.title()));
        }
        actionModel.setData(data);
    }

    @Override
    public void showStates(List<ProcessEditorPresenter.StateRow> states) {
        List<List<String>> data = new ArrayList<>();
        for (ProcessEditorPresenter.StateRow row : states) {
            data.add(List.of(row.id(), row.title(), row.initial() ? "да" : "",
                    row.isFinal() ? "да" : "", String.join(", ", row.roles())));
        }
        stateModel.setData(data);
    }

    @Override
    public void showPredicates(List<ProcessEditorPresenter.PredicateRow> predicates) {
        List<List<String>> data = new ArrayList<>();
        for (ProcessEditorPresenter.PredicateRow row : predicates) {
            data.add(List.of(row.id(), row.source(), row.operator(), row.value()));
        }
        predicateModel.setData(data);
    }

    @Override
    public void showTransitions(List<ProcessEditorPresenter.TransitionRow> transitions) {
        List<List<String>> data = new ArrayList<>();
        for (ProcessEditorPresenter.TransitionRow row : transitions) {
            data.add(List.of(row.from(), row.action(), row.target(), row.condition()));
        }
        transitionModel.setData(data);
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
