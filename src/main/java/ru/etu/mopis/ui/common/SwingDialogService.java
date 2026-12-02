package ru.etu.mopis.ui.common;

import java.awt.Component;
import java.util.Optional;

import javax.swing.JOptionPane;

/**
 * Реализация {@link DialogService} на стандартных диалогах Swing.
 */
public final class SwingDialogService implements DialogService {

    private final Component parent;

    public SwingDialogService(Component parent) {
        this.parent = parent;
    }

    @Override
    public void showError(String title, String message) {
        ErrorDialog.show(parent, title, message);
    }

    @Override
    public boolean confirm(String title, String message) {
        return JOptionPane.showConfirmDialog(parent, message, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE) == JOptionPane.OK_OPTION;
    }

    @Override
    public Optional<String> promptText(String title, String message, String initialValue) {
        Object value = JOptionPane.showInputDialog(parent, message, title,
                JOptionPane.PLAIN_MESSAGE, null, null, initialValue);
        if (value == null) {
            return Optional.empty();
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? Optional.empty() : Optional.of(text);
    }
}
