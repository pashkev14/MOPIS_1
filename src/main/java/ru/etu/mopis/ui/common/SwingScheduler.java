package ru.etu.mopis.ui.common;

import javax.swing.Timer;

/**
 * Планировщик на {@link Timer} Swing: задача выполняется на EDT, диалог не блокируется.
 */
public final class SwingScheduler implements Scheduler {

    @Override
    public void schedule(long delayMillis, Runnable task) {
        Timer timer = new Timer((int) Math.max(0, delayMillis), event -> task.run());
        timer.setRepeats(false);
        timer.start();
    }
}
