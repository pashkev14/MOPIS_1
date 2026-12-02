package ru.etu.mopis.ui.main;

import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;

import javax.swing.AbstractAction;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.KeyStroke;

/**
 * Главное меню приложения с горячими клавишами. Действия передаются из окна как {@link Runnable}.
 */
public final class MenuBar extends JMenuBar {

    public MenuBar(Runnable openConfig,
                   Runnable refresh,
                   Runnable newObject,
                   Runnable editObject,
                   Runnable deleteObject,
                   Runnable startProcess,
                   Runnable switchUser,
                   Runnable exit,
                   Runnable about) {
        setName("main.menu");

        JMenu file = new JMenu("Файл");
        file.setMnemonic(KeyEvent.VK_F);
        file.add(menuEntry("Открыть конфигурацию", KeyStroke.getKeyStroke("control O"), openConfig));
        file.add(menuEntry("Обновить", KeyStroke.getKeyStroke(KeyEvent.VK_F5, 0), refresh));
        file.addSeparator();
        file.add(menuEntry("Выход", KeyStroke.getKeyStroke("control Q"), exit));
        add(file);

        JMenu edit = new JMenu("Объект");
        edit.setMnemonic(KeyEvent.VK_O);
        edit.add(menuEntry("Создать", KeyStroke.getKeyStroke("control N"), newObject));
        edit.add(menuEntry("Изменить", KeyStroke.getKeyStroke("control E"), editObject));
        edit.add(menuEntry("Удалить", KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), deleteObject));
        edit.addSeparator();
        edit.add(menuEntry("Запустить процесс", KeyStroke.getKeyStroke("control R"), startProcess));
        add(edit);

        JMenu user = new JMenu("Пользователь");
        user.setMnemonic(KeyEvent.VK_P);
        user.add(menuEntry("Сменить пользователя", KeyStroke.getKeyStroke("control L"), switchUser));
        add(user);

        JMenu help = new JMenu("Справка");
        help.setMnemonic(KeyEvent.VK_S);
        help.add(menuEntry("О программе", KeyStroke.getKeyStroke(KeyEvent.VK_F1, 0), about));
        add(help);
    }

    private static JMenuItem menuEntry(String title, KeyStroke accelerator, Runnable action) {
        JMenuItem menuEntry = new JMenuItem(new AbstractAction(title) {
            @Override
            public void actionPerformed(ActionEvent event) {
                action.run();
            }
        });
        menuEntry.setText(title);
        menuEntry.setAccelerator(accelerator);
        return menuEntry;
    }
}
