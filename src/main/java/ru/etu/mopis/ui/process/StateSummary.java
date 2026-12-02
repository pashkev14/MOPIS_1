package ru.etu.mopis.ui.process;

/**
 * Состояние шаблона для отображения прогресса.
 */
public record StateSummary(String id, String title, boolean initial, boolean finalState, boolean current) {
}
