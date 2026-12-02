package ru.etu.mopis.ui.support;

import java.lang.reflect.InvocationTargetException;

import javax.swing.SwingUtilities;

/**
 * Запуск тестового кода на EDT с пробросом исключений в тестовый поток.
 */
public final class Edt {

    private Edt() {
    }

    /** Выполнить действие на EDT; ошибка приходит как {@link AssertionError}. */
    public static void run(Runnable action) {
        try {
            if (SwingUtilities.isEventDispatchThread()) {
                action.run();
            } else {
                SwingUtilities.invokeAndWait(action);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("ожидание EDT прервано", e);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Error error) {
                throw error;
            }
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new AssertionError(cause);
        }
    }
}
