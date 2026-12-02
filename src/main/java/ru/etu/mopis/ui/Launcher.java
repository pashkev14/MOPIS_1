package ru.etu.mopis.ui;

import java.nio.file.Path;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

import ru.etu.mopis.ui.common.ErrorDialog;
import ru.etu.mopis.ui.login.LoginDialog;
import ru.etu.mopis.ui.main.MainFrame;

/**
 * Точка входа основного Swing-приложения.
 *
 * <p>Конфигурация загружается в вызывающем потоке (вне EDT), окна создаются на EDT.
 * При ошибке конфигурации показывается диалог с путём и подсказкой открыть редактор;
 * приложение не завершается через {@code System.exit}.</p>
 */
public final class Launcher {

    private static final Path DEFAULT_CONFIG_DIR = Path.of("config");
    private static final Path DEFAULT_LOG = Path.of("logs", "audit.jsonl");

    private Launcher() {
    }

    public static void main(String[] args) {
        Path configDir = args.length > 0 ? Path.of(args[0]) : DEFAULT_CONFIG_DIR;
        Path logPath = args.length > 1 ? Path.of(args[1]) : DEFAULT_LOG;

        AppContext context;
        try {
            context = AppContext.open(configDir, Path.of("."), logPath,
                    java.time.Clock.systemDefaultZone());
        } catch (RuntimeException e) {
            SwingUtilities.invokeLater(() -> ErrorDialog.show(null, "Ошибка конфигурации",
                    "Не удалось загрузить конфигурацию " + configDir.toAbsolutePath() + ":\n"
                            + e.getMessage()
                            + "\n\nПроверьте файлы и при необходимости откройте редактор конфигурации."));
            return;
        }

        SwingUtilities.invokeLater(() -> {
            installLookAndFeel();
            try {
                LoginDialog login = new LoginDialog((java.awt.Frame) null, context);
                login.setVisible(true);
                if (!login.authenticated()) {
                    context.close();
                    return;
                }
                MainFrame frame = new MainFrame(context);
                frame.setVisible(true);
            } catch (RuntimeException e) {
                context.close();
                ErrorDialog.show(null, "Ошибка запуска", e.getMessage());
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
