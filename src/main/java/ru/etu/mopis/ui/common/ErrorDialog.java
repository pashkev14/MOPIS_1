package ru.etu.mopis.ui.common;

import java.awt.Component;

import javax.swing.JOptionPane;

/**
 * Модальный диалог ошибки. Вызывается только из представлений (Swing-слой),
 * но не из presenters.
 */
public final class ErrorDialog {

    private ErrorDialog() {
    }

    /** Показать сообщение об ошибке. */
    public static void show(Component parent, String title, String message) {
        JOptionPane.showMessageDialog(parent, message, title, JOptionPane.ERROR_MESSAGE);
    }
}
