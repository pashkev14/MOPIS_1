package ru.etu.mopis.ui.common;

import java.awt.BorderLayout;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;

/**
 * Индикатор долгой операции: полоса прогресса и подпись. Показывается поверх панели
 * на время загрузки/сохранения, чтобы интерфейс не «замерзал».
 */
public final class BusyOverlay extends JPanel {

    private final JProgressBar progress = new JProgressBar();
    private final JLabel label = new JLabel(" ");

    public BusyOverlay() {
        super(new BorderLayout(8, 8));
        setName("busy.overlay");
        setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        progress.setIndeterminate(true);
        progress.setName("busy.progress");
        label.setName("busy.label");
        add(label, BorderLayout.CENTER);
        add(progress, BorderLayout.EAST);
        setVisible(false);
    }

    /** Включить или выключить индикатор. */
    public void setBusy(boolean busy, String text) {
        label.setText(text == null || text.isBlank() ? " " : text);
        setVisible(busy);
        progress.setVisible(busy);
    }

    public boolean isBusy() {
        return isVisible();
    }

    public String text() {
        return label.getText();
    }
}
