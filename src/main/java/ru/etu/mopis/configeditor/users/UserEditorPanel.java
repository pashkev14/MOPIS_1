package ru.etu.mopis.configeditor.users;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;

import ru.etu.mopis.auth.PasswordHasher;
import ru.etu.mopis.configeditor.common.StringTableModel;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.UserDraft;

/**
 * Вкладка «Пользователи и роли»: две таблицы, роли multi-select и задание пароля.
 * Пароль вводится дважды и сразу хешируется; открытый текст не остаётся ни в черновике,
 * ни в компонентах.
 */
public final class UserEditorPanel extends JPanel implements UserEditorPresenter.View {

    private final Runnable onChange;
    private final StringTableModel roleModel = new StringTableModel("id", "название", "ссылок");
    private final JTable roleTable = new JTable(roleModel);
    private final StringTableModel userModel =
            new StringTableModel("id", "имя", "роли", "пароль");
    private final JTable userTable = new JTable(userModel);
    private final DefaultListModel<String> rolesModel = new DefaultListModel<>();
    private final JList<String> rolesList = new JList<>(rolesModel);
    private final JTextField idField = new JTextField(16);
    private final JTextField nameField = new JTextField(20);
    private final JLabel messageLabel = new JLabel(" ");

    private ConfigurationDraft draft;
    private UserEditorPresenter presenter;

    public UserEditorPanel(Runnable onChange) {
        super(new BorderLayout(6, 6));
        setName("editor.users");
        this.onChange = onChange;
        buildUi();
    }

    private void buildUi() {
        roleTable.setName("roles.table");
        roleTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        JPanel rolePanel = new JPanel(new BorderLayout(4, 4));
        rolePanel.setBorder(BorderFactory.createTitledBorder("Роли"));
        rolePanel.add(new JScrollPane(roleTable), BorderLayout.CENTER);
        JPanel roleButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        roleButtons.add(button("Добавить", "roles.add", this::addRole));
        roleButtons.add(button("Переименовать", "roles.rename", this::renameRole));
        roleButtons.add(button("Удалить", "roles.remove", this::removeRole));
        rolePanel.add(roleButtons, BorderLayout.SOUTH);

        userTable.setName("users.table");
        userTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        userTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                onUserSelected();
            }
        });
        JPanel userPanel = new JPanel(new BorderLayout(4, 4));
        userPanel.setBorder(BorderFactory.createTitledBorder("Пользователи"));
        userPanel.add(new JScrollPane(userTable), BorderLayout.CENTER);
        JPanel userButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        userButtons.add(button("Добавить", "users.add", this::addUser));
        userButtons.add(button("Изменить", "users.edit", this::editUser));
        userButtons.add(button("Удалить", "users.remove", this::removeUser));
        userButtons.add(button("Задать пароль…", "users.password", this::setPassword));
        userPanel.add(userButtons, BorderLayout.SOUTH);

        rolesList.setName("user.roles");
        rolesList.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        JPanel selection = new JPanel(new BorderLayout(4, 4));
        selection.setBorder(BorderFactory.createTitledBorder("Роли пользователя"));
        selection.add(new JScrollPane(rolesList), BorderLayout.CENTER);

        JPanel form = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
        form.setBorder(BorderFactory.createTitledBorder("Пользователь"));
        idField.setName("user.id");
        nameField.setName("user.name");
        form.add(new JLabel("id:"));
        form.add(idField);
        form.add(new JLabel("имя:"));
        form.add(nameField);
        form.add(button("Применить", "user.apply", this::applyUser));

        JPanel right = new JPanel(new BorderLayout(4, 4));
        right.add(form, BorderLayout.NORTH);
        right.add(selection, BorderLayout.CENTER);

        JPanel usersAndForm = new JPanel(new BorderLayout(4, 4));
        usersAndForm.add(userPanel, BorderLayout.CENTER);
        usersAndForm.add(right, BorderLayout.EAST);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, rolePanel, usersAndForm);
        split.setResizeWeight(0.4);
        rolePanel.setMinimumSize(new Dimension(400, 140));
        add(split, BorderLayout.CENTER);
        messageLabel.setName("users.message");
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
        this.presenter = new UserEditorPresenter(newDraft, this, new PasswordHasher(), onChange);
        presenter.refresh();
        rolesList.setListData(newDraft.getRoles().stream()
                .map(role -> role.getId()).toArray(String[]::new));
    }

    private void onUserSelected() {
        int row = userTable.getSelectedRow();
        if (row < 0 || draft == null) {
            return;
        }
        String userId = String.valueOf(userModel.getValueAt(row, 0));
        UserDraft user = draft.findUser(userId).orElse(null);
        if (user == null) {
            return;
        }
        idField.setText(user.getId());
        nameField.setText(user.getName());
        List<String> roles = new ArrayList<>(user.getRoles());
        rolesList.clearSelection();
        for (int i = 0; i < rolesList.getModel().getSize(); i++) {
            if (roles.contains(rolesList.getModel().getElementAt(i))) {
                rolesList.addSelectionInterval(i, i);
            }
        }
    }

    private void applyUser() {
        if (presenter == null) {
            return;
        }
        String userId = idField.getText().trim();
        List<String> selected = rolesList.getSelectedValuesList();
        if (draft.findUser(userId).isPresent()) {
            presenter.updateUser(userId, nameField.getText(), selected);
        } else {
            presenter.addUser(userId, nameField.getText(), selected);
        }
    }

    private void addRole() {
        String id = JOptionPane.showInputDialog(this, "id роли:", "Новая роль",
                JOptionPane.PLAIN_MESSAGE);
        if (id == null) {
            return;
        }
        String title = JOptionPane.showInputDialog(this, "название роли:", id);
        presenter.addRole(id, title == null ? id : title);
        reloadRoles();
    }

    private void renameRole() {
        int row = roleTable.getSelectedRow();
        if (row < 0) {
            return;
        }
        String roleId = String.valueOf(roleModel.getValueAt(row, 0));
        String title = JOptionPane.showInputDialog(this, "название роли:",
                String.valueOf(roleModel.getValueAt(row, 1)));
        if (title != null) {
            presenter.renameRole(roleId, title);
        }
    }

    private void removeRole() {
        int row = roleTable.getSelectedRow();
        if (row < 0) {
            return;
        }
        presenter.removeRole(String.valueOf(roleModel.getValueAt(row, 0)));
        reloadRoles();
    }

    private void addUser() {
        idField.setText("");
        nameField.setText("");
        rolesList.clearSelection();
    }

    private void editUser() {
        onUserSelected();
    }

    private void removeUser() {
        int row = userTable.getSelectedRow();
        if (row < 0) {
            return;
        }
        presenter.removeUser(String.valueOf(userModel.getValueAt(row, 0)));
    }

    private void setPassword() {
        int row = userTable.getSelectedRow();
        if (row < 0) {
            return;
        }
        String userId = String.valueOf(userModel.getValueAt(row, 0));
        char[] password = prompt("Пароль для " + userId + ":");
        if (password == null) {
            return;
        }
        char[] confirmation = prompt("Повторите пароль:");
        try {
            presenter.setPassword(userId, password, confirmation == null ? new char[0] : confirmation);
        } finally {
            PasswordHasher.clear(password);
            PasswordHasher.clear(confirmation);
        }
    }

    private char[] prompt(String message) {
        javax.swing.JPasswordField field = new javax.swing.JPasswordField(20);
        int result = JOptionPane.showConfirmDialog(this, field, message,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return null;
        }
        return field.getPassword();
    }

    private void reloadRoles() {
        if (draft == null) {
            return;
        }
        String[] ids = draft.getRoles().stream().map(role -> role.getId()).toArray(String[]::new);
        rolesList.setListData(ids);
        presenter.refresh();
    }

    // ------------------------------------------------------------------ view

    @Override
    public void showRoles(List<UserEditorPresenter.RoleRow> rows) {
        List<List<String>> data = new ArrayList<>();
        for (UserEditorPresenter.RoleRow row : rows) {
            data.add(List.of(row.id(), row.title(), String.valueOf(row.usageCount())));
        }
        roleModel.setData(data);
    }

    @Override
    public void showUsers(List<UserEditorPresenter.UserRow> rows) {
        List<List<String>> data = new ArrayList<>();
        for (UserEditorPresenter.UserRow row : rows) {
            data.add(List.of(row.id(), row.name(), String.join(", ", row.roles()),
                    row.passwordSet() ? "задан" : "не задан"));
        }
        userModel.setData(data);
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
