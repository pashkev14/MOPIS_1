package ru.etu.mopis.ui.common;

/**
 * Планировщик отложенных действий. Инжектируется в presenter, чтобы тесты не зависели
 * от реального времени, а UI не вызывал {@code Thread.sleep} на EDT.
 */
@FunctionalInterface
public interface Scheduler {

    /** Выполнить задачу после задержки. */
    void schedule(long delayMillis, Runnable task);
}
