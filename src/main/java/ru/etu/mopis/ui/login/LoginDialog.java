package ru.etu.mopis.ui.login;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.KeyStroke;

import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.common.SwingScheduler;

/**
 * Диалог входа: пользователь и пароль. Не содержит бизнес-правил — делегирует
 * {@link LoginPresenter}. Пароль очищается после попытки.
 */
public final class LoginDialog extends JDialog implements LoginView {

    private final LoginPresenter presenter;
    private final JComboBox<UserItem> userBox = new JComboBox<>();
    private final JPasswordField passwordField = new JPasswordField(20);
    private final JButton submitButton = new JButton("Войти");
    private final JButton cancelButton = new JButton("Отмена");
    private final JLabel errorLabel = new JLabel(" ");

    public LoginDialog(Frame owner, AppContext context) {
        super(owner, "Вход в систему", true);
        this.presenter = new LoginPresenter(context.model().users(), context.authenticator(),
                context.sessions(), this, new SwingScheduler());
        buildUi();
        presenter.init();
        setLocationRelativeTo(owner);
    }

    public LoginDialog(Dialog owner, AppContext context) {
        super(owner, "Вход в систему", true);
        this.presenter = new LoginPresenter(context.model().users(), context.authenticator(),
                context.sessions(), this, new SwingScheduler());
        buildUi();
        presenter.init();
        setLocationRelativeTo(owner);
    }

    private void buildUi() {
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setResizable(false);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(BorderFactory.createEmptyBorder(12, 16, 8, 16));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1;

        gbc.gridx = 0;
        gbc.gridy = 0;
        form.add(new JLabel("Пользователь:"), gbc);

        gbc.gridx = 1;
        userBox.setName("login.user");
        userBox.getAccessibleContext().setAccessibleName("Пользователь");
        userBox.addActionListener(event -> presenter.userChanged());
        form.add(userBox, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        form.add(new JLabel("Пароль:"), gbc);

        gbc.gridx = 1;
        passwordField.setName("login.password");
        passwordField.getAccessibleContext().setAccessibleName("Пароль");
        form.add(passwordField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.gridwidth = 2;
        errorLabel.setName("login.error");
        errorLabel.setForeground(new Color(0xB0_00_20));
        errorLabel.setVisible(false);
        form.add(errorLabel, gbc);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        submitButton.setName("login.submit");
        submitButton.getAccessibleContext().setAccessibleName("Войти");
        cancelButton.setName("login.cancel");
        cancelButton.getAccessibleContext().setAccessibleName("Отмена");
        buttons.add(cancelButton);
        buttons.add(submitButton);

        submitButton.addActionListener(event -> submit());
        cancelButton.addActionListener(event -> {
            presenter.cancel();
            dispose();
        });
        passwordField.addActionListener(event -> submit());

        getRootPane().setDefaultButton(submitButton);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "close");
        getRootPane().getActionMap().put("close", new AbstractAction() {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent event) {
                presenter.cancel();
                dispose();
            }
        });

        JPanel content = new JPanel(new BorderLayout());
        content.add(form, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        setContentPane(content);
        setPreferredSize(new Dimension(420, 190));
        pack();
    }

    private void submit() {
        if (!submitButton.isEnabled()) {
            return;
        }
        char[] password = passwordField.getPassword();
        try {
            presenter.attempt(selectedUserId(), password);
        } finally {
            passwordField.setText("");
        }
    }

    private String selectedUserId() {
        Object selected = userBox.getSelectedItem();
        return selected instanceof UserItem selectedUser ? selectedUser.id() : null;
    }

    /** {@code true}, если вход выполнен. */
    public boolean authenticated() {
        return presenter.isAuthenticated();
    }

    LoginPresenter presenter() {
        return presenter;
    }

    @Override
    public void showUsers(List<UserItem> users) {
        userBox.setModel(new DefaultComboBoxModel<>(users.toArray(UserItem[]::new)));
    }

    @Override
    public void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        pack();
    }

    @Override
    public void clearError() {
        errorLabel.setText(" ");
        errorLabel.setVisible(false);
    }

    @Override
    public void setBusy(boolean busy) {
        submitButton.setEnabled(!busy);
        userBox.setEnabled(!busy);
        passwordField.setEnabled(!busy);
        setCursor(busy ? java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR)
                : java.awt.Cursor.getDefaultCursor());
    }

    @Override
    public void closeDialog() {
        dispose();
    }

    /** Доступ к компонентам для smoke-тестов. */
    public JComponent namedComponent(String name) {
        if ("login.user".equals(name)) {
            return userBox;
        }
        if ("login.password".equals(name)) {
            return passwordField;
        }
        if ("login.submit".equals(name)) {
            return submitButton;
        }
        if ("login.cancel".equals(name)) {
            return cancelButton;
        }
        if ("login.error".equals(name)) {
            return errorLabel;
        }
        return null;
    }

    Component cancelComponent() {
        return cancelButton;
    }
}
