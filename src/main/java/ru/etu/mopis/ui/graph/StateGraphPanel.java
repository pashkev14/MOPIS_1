package ru.etu.mopis.ui.graph;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.JPanel;

import ru.etu.mopis.ui.common.UiText;

/**
 * Java2D-панель схемы состояний: узлы, стрелки переходов, текущее состояние и
 * доступные переходы. Клик по ребру показывает условие через инжектированный обработчик.
 */
public final class StateGraphPanel extends JPanel {

    private static final Color BACKGROUND = new Color(0xFA_FA_FA);
    private static final Color NODE = new Color(0xF1_F3_F4);
    private static final Color NODE_CURRENT = new Color(0xC8_E6_C9);
    private static final Color NODE_BORDER = new Color(0x55_5F_66);
    private static final Color EDGE_AVAILABLE = new Color(0x2E_7D_32);
    private static final Color EDGE_UNAVAILABLE = new Color(0x9E_9E_9E);
    private static final Color TEXT = new Color(0x21_21_21);

    private StateGraphModel model;
    private Consumer<String> conditionHandler = text -> { };
    private int selectedEdge = -1;

    public StateGraphPanel() {
        setName("graph.panel");
        setBackground(BACKGROUND);
        setPreferredSize(new Dimension(720, 400));
        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                selectEdge(event);
            }
        });
    }

    /** Установить модель схемы. */
    public void setModel(StateGraphModel model) {
        this.model = model;
        this.selectedEdge = -1;
        setPreferredSize(new Dimension(model == null ? 720 : Math.max(720, model.width()),
                model == null ? 400 : Math.max(300, model.height())));
        revalidate();
        repaint();
    }

    public StateGraphModel model() {
        return model;
    }

    /** Обработчик текста условия выбранного перехода. */
    public void setConditionHandler(Consumer<String> conditionHandler) {
        this.conditionHandler = conditionHandler == null ? text -> { } : conditionHandler;
    }

    public int selectedEdge() {
        return selectedEdge;
    }

    private void selectEdge(MouseEvent event) {
        if (model == null) {
            return;
        }
        List<GraphEdge> edges = model.edges();
        double bestDistance = 10;
        int best = -1;
        for (int i = 0; i < edges.size(); i++) {
            GraphEdge edge = edges.get(i);
            GraphNode from = model.node(edge.fromId()).orElse(null);
            GraphNode target = model.node(edge.toId()).orElse(null);
            if (from == null || target == null || edge.fromId().equals(edge.toId())) {
                continue;
            }
            Line2D line = lineBetween(from, target);
            double distance = line.ptSegDist(event.getPoint());
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        selectedEdge = best;
        repaint();
        if (best >= 0) {
            GraphEdge edge = edges.get(best);
            conditionHandler.accept(edge.actionTitle() + ": " + edge.condition());
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (model == null) {
            return;
        }
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            paintEdges(g);
            paintNodes(g);
        } finally {
            g.dispose();
        }
    }

    private void paintEdges(Graphics2D g) {
        List<GraphEdge> edges = model.edges();
        for (int i = 0; i < edges.size(); i++) {
            GraphEdge edge = edges.get(i);
            GraphNode from = model.node(edge.fromId()).orElse(null);
            GraphNode target = model.node(edge.toId()).orElse(null);
            if (from == null || target == null) {
                continue;
            }
            Color color = edge.available() ? EDGE_AVAILABLE : EDGE_UNAVAILABLE;
            g.setColor(i == selectedEdge ? new Color(0x15_65_C0) : color);
            g.setStroke(new BasicStroke(i == selectedEdge ? 2.6f : 1.6f));
            if (edge.fromId().equals(edge.toId())) {
                paintSelfLoop(g, from);
            } else {
                paintArrow(g, from, target);
            }
            String label = edge.actionTitle();
            g.setFont(getFont().deriveFont(Font.PLAIN, Math.max(10f, getFont().getSize2D() - 2f)));
            g.setColor(i == selectedEdge ? new Color(0x15_65_C0) : TEXT);
            if (!edge.fromId().equals(edge.toId())) {
                int textX = (edgeCenterX(from, target));
                int textY = (edgeCenterY(from, target)) - 4;
                g.drawString(trim(label, 26), textX, textY);
            }
        }
    }

    private static int edgeCenterX(GraphNode from, GraphNode target) {
        return (from.centerX() + target.centerX()) / 2;
    }

    private static int edgeCenterY(GraphNode from, GraphNode target) {
        return (from.centerY() + target.centerY()) / 2;
    }

    private void paintArrow(Graphics2D g, GraphNode from, GraphNode target) {
        double startX = from.centerX();
        double startY = from.centerY();
        double endX = target.centerX();
        double endY = target.centerY();
        double dx = endX - startX;
        double dy = endY - startY;
        double length = Math.hypot(dx, dy);
        if (length < 1) {
            return;
        }
        double ux = dx / length;
        double uy = dy / length;
        double fromRadius = Math.min(from.width() / 2.0, from.height() / 2.0);
        double targetRadius = Math.min(target.width() / 2.0, target.height() / 2.0);
        double x1 = startX + ux * fromRadius;
        double y1 = startY + uy * fromRadius;
        double x2 = endX - ux * targetRadius;
        double y2 = endY - uy * targetRadius;
        g.draw(new Line2D.Double(x1, y1, x2, y2));
        paintHead(g, x2, y2, ux, uy);
    }

    private void paintSelfLoop(Graphics2D g, GraphNode node) {
        int x = node.centerX();
        int y = node.y();
        Path2D path = new Path2D.Double();
        path.moveTo(x - 18, y);
        path.curveTo(x - 60, y - 60, x + 60, y - 60, x + 18, y);
        g.draw(path);
        paintHead(g, x + 18, y, 0, 1);
    }

    private static void paintHead(Graphics2D g, double x, double y, double ux, double uy) {
        double size = 8;
        double px = -uy;
        double py = ux;
        Path2D head = new Path2D.Double();
        head.moveTo(x, y);
        head.lineTo(x - ux * size + px * size / 2, y - uy * size + py * size / 2);
        head.lineTo(x - ux * size - px * size / 2, y - uy * size - py * size / 2);
        head.closePath();
        g.fill(head);
    }

    private void paintNodes(Graphics2D g) {
        for (GraphNode node : model.nodes()) {
            g.setColor(node.current() ? NODE_CURRENT : NODE);
            g.fillRoundRect(node.x(), node.y(), node.width(), node.height(), 14, 14);
            g.setColor(NODE_BORDER);
            g.setStroke(new BasicStroke(node.current() ? 2.4f : 1.2f));
            g.drawRoundRect(node.x(), node.y(), node.width(), node.height(), 14, 14);

            g.setColor(TEXT);
            g.setFont(getFont().deriveFont(Font.BOLD, Math.max(11f, getFont().getSize2D())));
            String title = trim(UiText.title(node.title(), node.id()), 30);
            int titleWidth = g.getFontMetrics().stringWidth(title);
            g.drawString(title, node.x() + Math.max(6, (node.width() - titleWidth) / 2),
                    node.y() + node.height() / 2 - 2);
            g.setFont(getFont().deriveFont(Font.PLAIN, Math.max(9f, getFont().getSize2D() - 2f)));
            int idWidth = g.getFontMetrics().stringWidth(node.id());
            g.setColor(new Color(0x60_60_60));
            g.drawString(node.id(), node.x() + Math.max(6, (node.width() - idWidth) / 2),
                    node.y() + node.height() / 2 + 14);
        }
    }

    private static Line2D lineBetween(GraphNode from, GraphNode target) {
        return new Line2D.Double(from.centerX(), from.centerY(), target.centerX(), target.centerY());
    }

    private static String trim(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }
}
