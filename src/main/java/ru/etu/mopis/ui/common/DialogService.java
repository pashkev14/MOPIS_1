package ru.etu.mopis.ui.common;

import java.util.Optional;

/**
 * Диалоги, инжектируемые в presenters. Presenter не вызывает {@code JOptionPane}
 * напрямую и не создаёт окон; в тестах используется фейковая реализация.
 */
public interface DialogService {

    /** Показать ошибку. */
    void showError(String title, String message);

    /** Запросить подтверждение. */
    boolean confirm(String title, String message);

    /** Запросить строку; пусто — отмена. */
    Optional<String> promptText(String title, String message, String initialValue);
}
