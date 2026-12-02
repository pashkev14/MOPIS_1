package ru.etu.mopis.configeditor.common;

import java.awt.Component;
import java.awt.GridLayout;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;

/**
 * Реализация {@link ConfigEditorDialogService} на стандартных диалогах Swing.
 */
public final class SwingConfigEditorDialogService implements ConfigEditorDialogService {

    private final Component parent;

    public SwingConfigEditorDialogService(Component parent) {
        this.parent = parent;
    }

    @Override
    public void showError(String title, String message) {
        JOptionPane.showMessageDialog(parent, message, title, JOptionPane.ERROR_MESSAGE);
    }

    @Override
    public void showInfo(String title, String message) {
        JOptionPane.showMessageDialog(parent, message, title, JOptionPane.INFORMATION_MESSAGE);
    }

    @Override
    public boolean confirm(String title, String message) {
        return JOptionPane.showConfirmDialog(parent, message, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION;
    }

    @Override
    public Optional<Path> chooseDirectory(String title, Path initial) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (initial != null) {
            chooser.setCurrentDirectory(initial.toFile());
        }
        if (chooser.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return Optional.empty();
        }
        return Optional.of(chooser.getSelectedFile().toPath());
    }

    @Override
    public Optional<String> prompt(String title, String message, String initialValue) {
        Object value = JOptionPane.showInputDialog(parent, message, title,
                JOptionPane.PLAIN_MESSAGE, null, null, initialValue);
        if (value == null) {
            return Optional.empty();
        }
        return Optional.of(String.valueOf(value).trim());
    }

    @Override
    public Optional<String> choose(String title, String message, List<String> options,
                                   String initialValue) {
        Object value = JOptionPane.showInputDialog(parent, message, title,
                JOptionPane.PLAIN_MESSAGE, null, options.toArray(), initialValue);
        if (value == null) {
            return Optional.empty();
        }
        return Optional.of(String.valueOf(value));
    }

    @Override
    public Optional<char[]> promptPassword(String title, String message) {
        JPasswordField first = new JPasswordField(20);
        JPasswordField second = new JPasswordField(20);
        JPanel panel = new JPanel(new GridLayout(0, 1, 4, 4));
        panel.add(new JLabel(message));
        panel.add(new JLabel("Пароль:"));
        panel.add(first);
        panel.add(new JLabel("Повторите пароль:"));
        panel.add(second);
        int result = JOptionPane.showConfirmDialog(parent, panel, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        char[] password = first.getPassword();
        char[] confirmation = second.getPassword();
        if (result != JOptionPane.OK_OPTION) {
            java.util.Arrays.fill(password, '\0');
            java.util.Arrays.fill(confirmation, '\0');
            return Optional.empty();
        }
        if (!java.util.Arrays.equals(password, confirmation)) {
            java.util.Arrays.fill(password, '\0');
            java.util.Arrays.fill(confirmation, '\0');
            return Optional.empty();
        }
        java.util.Arrays.fill(confirmation, '\0');
        return Optional.of(password);
    }
}
