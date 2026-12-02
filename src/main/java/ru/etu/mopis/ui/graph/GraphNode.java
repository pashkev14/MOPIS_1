package ru.etu.mopis.ui.graph;

/**
 * Узел схемы состояний.
 */
public record GraphNode(String id, String title, int x, int y, int width, int height, boolean current) {

    public int centerX() {
        return x + width / 2;
    }

    public int centerY() {
        return y + height / 2;
    }
}
