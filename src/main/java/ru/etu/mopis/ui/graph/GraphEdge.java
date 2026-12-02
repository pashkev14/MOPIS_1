package ru.etu.mopis.ui.graph;

/**
 * Ребро схемы: переход между состояниями по действию с человекочитаемым условием.
 */
public record GraphEdge(String fromId,
                        String toId,
                        String actionId,
                        String actionTitle,
                        String condition,
                        boolean available) {
}
