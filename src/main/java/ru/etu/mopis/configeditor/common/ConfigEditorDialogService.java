package ru.etu.mopis.configeditor.common;

import java.nio.file.Path;
import java.util.Optional;

/**
 * Диалоги редактора, инжектируемые в окно и presenters.
 *
 * <p>Позволяет тестировать логику без дисплея и без {@code JOptionPane}. Открытый пароль
 * передаётся только как {@code char[]} и обнуляется вызывающим кодом.</p>
 */
public interface ConfigEditorDialogService {

    /** Показать ошибку. */
    void showError(String title, String message);

    /** Показать информацию. */
    void showInfo(String title, String message);

    /** Запросить подтверждение. */
    boolean confirm(String title, String message);

    /** Выбрать каталог; пусто — отмена. */
    Optional<Path> chooseDirectory(String title, Path initial);

    /** Ввести строку; пусто — отмена. */
    Optional<String> prompt(String title, String message, String initialValue);

    /** Выбрать значение из списка; пусто — отмена. */
    Optional<String> choose(String title, String message, java.util.List<String> options,
                            String initialValue);

    /** Запросить пароль дважды; пусто — отмена. Массивы обнуляет вызывающий код. */
    Optional<char[]> promptPassword(String title, String message);
}
