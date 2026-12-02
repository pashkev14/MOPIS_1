package ru.etu.mopis.configeditor;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import ru.etu.mopis.configeditor.common.ConfigEditorDialogService;
import ru.etu.mopis.configeditor.common.SwingConfigEditorDialogService;

/**
 * Точка входа редактора конфигурации.
 *
 * <p>Каталог можно передать первым аргументом; корень проекта — второй аргумент или
 * текущий каталог. Окно создаётся на EDT, ошибки загрузки показываются диалогом.</p>
 */
public final class ConfigEditorLauncher {

    private ConfigEditorLauncher() {
    }

    public static void main(String[] args) {
        java.nio.file.Path configDir = args.length > 0 ? java.nio.file.Path.of(args[0]) : null;
        java.nio.file.Path projectRoot = args.length > 1
                ? java.nio.file.Path.of(args[1]) : java.nio.file.Path.of(".");

        SwingUtilities.invokeLater(() -> {
            installLookAndFeel();
            ConfigEditorDialogService dialogs = new SwingConfigEditorDialogService(null);
            try {
                ConfigEditorFrame frame = new ConfigEditorFrame(projectRoot, dialogs);
                frame.setVisible(true);
                if (configDir != null) {
                    frame.openConfiguration(configDir);
                }
            } catch (RuntimeException e) {
                dialogs.showError("Ошибка редактора",
                        "Не удалось открыть редактор: " + e.getMessage());
            }
        });
    }

    private static void installLookAndFeel() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException e) {
            System.err.println("не удалось применить системный Look & Feel: " + e.getMessage());
        }
    }
}
