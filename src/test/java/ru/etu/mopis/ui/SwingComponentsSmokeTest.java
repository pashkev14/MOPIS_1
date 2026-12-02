package ru.etu.mopis.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JLabel;
import javax.swing.JMenu;
import javax.swing.JMenuItem;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.audit.AuditEntry;
import ru.etu.mopis.audit.MemoryLog;
import ru.etu.mopis.error.CommandOutcome;
import ru.etu.mopis.fsm.ActionPreview;
import ru.etu.mopis.support.TestHarness;
import ru.etu.mopis.ui.audit.AuditPanel;
import ru.etu.mopis.ui.common.BusyOverlay;
import ru.etu.mopis.ui.graph.StateGraphModel;
import ru.etu.mopis.ui.graph.StateGraphPanel;
import ru.etu.mopis.ui.main.MenuBar;
import ru.etu.mopis.ui.objects.ObjectCardModel;
import ru.etu.mopis.ui.objects.ObjectCardPanel;
import ru.etu.mopis.ui.process.ProcessPanel;
import ru.etu.mopis.ui.process.ProcessViewState;
import ru.etu.mopis.ui.process.StateSummary;

/**
 * Smoke-тесты Swing-панелей без показа окон: сборка, передача данных и обработчики.
 * Не требуют дисплея, поэтому выполняются в headless-режиме.
 */
@DisplayName("Smoke: панели Swing")
class SwingComponentsSmokeTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-02T09:00:00Z"), ZoneOffset.UTC);

    @Test
    @DisplayName("U6: панель процесса показывает состояния и вызывает обработчики")
    void processPanelWiresHandlers() {
        ProcessPanel panel = new ProcessPanel();
        AtomicInteger starts = new AtomicInteger();
        AtomicReference<String> executed = new AtomicReference<>();
        panel.setStartHandler(starts::incrementAndGet);
        panel.setExecuteHandler(executed::set);

        List<StateSummary> states = List.of(
                new StateSummary("declared", "Объявление", true, false, false),
                new StateSummary("editing", "Редактирование", false, false, true));
        ActionPreview preview = new ActionPreview("declare", "Завершить объявление",
                true, true, true, false, "editing", null);
        ProcessViewState state = new ProcessViewState("cmp-1", "component", null,
                "Процесс", false, "editing", "Редактирование", true, null, states);

        panel.showProcess(state, List.of(preview));

        assertTrue(panel.startButton().isEnabled());
        panel.startButton().doClick();
        assertEquals(1, starts.get());

        assertEquals(1, panel.model().getRowCount());
        panel.table().setRowSelectionInterval(0, 0);
        assertTrue(panel.executeButton().isEnabled());
        panel.executeButton().doClick();
        assertEquals("declare", executed.get());

        panel.showProcess(null, List.of());
        assertFalse(panel.startButton().isEnabled());
        assertEquals(0, panel.model().getRowCount());
    }

    @Test
    @DisplayName("U6: отказ показывается баннером, состояние не подменяется")
    void processPanelShowsRejectedBanner() {
        ProcessPanel panel = new ProcessPanel();
        panel.showProcessRejected("требуется роль");

        JLabel banner = (JLabel) find(panel, "process.banner");
        assertNotNull(banner);
        assertTrue(banner.isVisible());
        assertTrue(banner.getText().contains("требуется роль"));
    }

    @Test
    @DisplayName("U2: карточка объекта показывает параметры и очищается")
    void objectCardPanelShowsRows() {
        ObjectCardPanel panel = new ObjectCardPanel();
        ObjectCardModel.Card card = ObjectCardModel.build(TestHarness.standard().model(), "cmp-1");

        panel.showCard(card);

        assertFalse(panel.rows().isEmpty());
        assertEquals(card.rows().size(), panel.table().getRowCount());
        assertEquals(card.rows().size(), panel.rows().size());

        panel.showCard(null);
        assertTrue(panel.rows().isEmpty());
        assertEquals(0, panel.table().getRowCount());
    }

    @Test
    @DisplayName("U8: панель журнала обновляется и фильтрует записи")
    void auditPanelRefreshesAndFilters() {
        MemoryLog log = new MemoryLog();
        log.write(new AuditEntry("start", "ivanov", "cmp-1", null,
                null, "declared", CommandOutcome.ACCEPTED, null));
        log.write(new AuditEntry("action", "petrov", "cmp-2", "declare",
                "declared", "declared", CommandOutcome.REJECTED, "требуется роль"));
        AuditPanel panel = new AuditPanel(log, CLOCK);

        assertEquals(2, panel.model().getRowCount());
        assertTrue(panel.objectFilter().getItemCount() >= 3, "«Все» + значения объектов");

        panel.objectFilter().setSelectedItem("cmp-1");
        assertEquals(1, panel.model().getRowCount());
        assertEquals("cmp-1", panel.model().entryAt(0).objectId());

        panel.objectFilter().setSelectedItem("Все");
        panel.resultFilter().setSelectedItem("rejected");
        assertEquals(1, panel.model().getRowCount());
        assertEquals(CommandOutcome.REJECTED, panel.model().entryAt(0).result());
    }

    @Test
    @DisplayName("U11: схема строится и рисуется без исключений")
    void graphPanelPaints() {
        StateGraphModel model = StateGraphModel.build(
                TestHarness.standard().model().templates().requireForClass("component"),
                TestHarness.standard().model().classes(), "declared", List.of("declare"));
        StateGraphPanel panel = new StateGraphPanel();
        panel.setModel(model);
        panel.setSize(800, 500);

        BufferedImage image = new BufferedImage(800, 500, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            panel.paint(graphics);
        } finally {
            graphics.dispose();
        }

        assertEquals(model, panel.model());
        assertTrue(panel.getPreferredSize().width >= model.width());

        panel.setModel(null);
        assertEquals(null, panel.model());
    }

    @Test
    @DisplayName("U12: меню содержит команды и вызывает переданные действия")
    void menuBarInvokesActions() {
        AtomicInteger created = new AtomicInteger();
        MenuBar menu = new MenuBar(() -> { }, () -> { }, created::incrementAndGet,
                () -> { }, () -> { }, () -> { }, () -> { }, () -> { }, () -> { });

        assertEquals(4, menu.getMenuCount());

        JMenu objectMenu = menu.getMenu(1);
        JMenuItem create = objectMenu.getItem(0);
        assertEquals("Создать", create.getText());
        create.doClick();

        assertEquals(1, created.get());
    }

    @Test
    @DisplayName("U12: индикатор занятости показывает текст и скрывается")
    void busyOverlayToggles() {
        BusyOverlay overlay = new BusyOverlay();
        assertFalse(overlay.isBusy());

        overlay.setBusy(true, "Загрузка конфигурации");

        assertTrue(overlay.isBusy());
        assertTrue(overlay.text().contains("Загрузка"));

        overlay.setBusy(false, null);

        assertFalse(overlay.isBusy());
        assertEquals(" ", overlay.text());
    }

    private static java.awt.Component find(java.awt.Container root, String name) {
        for (java.awt.Component component : root.getComponents()) {
            if (name.equals(component.getName())) {
                return component;
            }
            if (component instanceof java.awt.Container container) {
                java.awt.Component found = find(container, name);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
}
