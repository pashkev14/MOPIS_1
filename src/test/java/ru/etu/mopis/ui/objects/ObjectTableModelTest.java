package ru.etu.mopis.ui.objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.command.CommandMessage;
import ru.etu.mopis.error.CommandOutcome;
import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.common.UiText;
import ru.etu.mopis.ui.support.UiTestHarness;

@DisplayName("Таблица объектов")
class ObjectTableModelTest {

    private AppContext context;
    private ObjectTableModel model;

    @BeforeEach
    void setUp() {
        context = UiTestHarness.context();
        context.sessions().open(context.model().users().require("ivanov"));
        model = new ObjectTableModel(context);
    }

    @Test
    @DisplayName("U3: все объекты и колонки отображаются")
    void listsAllObjects() {
        assertEquals(context.model().objects().all().size(), model.getRowCount());
        assertEquals(5, model.getColumnCount());
        ObjectRow row = model.findRow("cmp-1");
        assertNotNull(row);
        assertEquals("component", row.classId());
        assertFalse(row.running());
        assertEquals(UiText.NOT_RUNNING, value(row.id(), 2));
    }

    @Test
    @DisplayName("U3: фильтр по id, классу и состоянию регистронезависим")
    void filtersBySubstring() {
        model.setFilter("CMP-1");
        assertEquals(1, model.getRowCount());
        assertEquals("cmp-1", model.rowAt(0).id());

        model.setFilter("component");
        assertTrue(model.getRowCount() >= 1);
        for (int i = 0; i < model.getRowCount(); i++) {
            assertEquals("component", model.rowAt(i).classId());
        }

        model.setFilter("  ");
        assertEquals(context.model().objects().all().size(), model.getRowCount());
    }

    @Test
    @DisplayName("U3: после запуска процесса показываются состояние и число действий")
    void reflectsRunningProcess() {
        assertEquals(CommandOutcome.ACCEPTED,
                context.service().send(CommandMessage.start("ivanov", "cmp-1")).outcome());

        model.refresh();

        ObjectRow row = model.findRow("cmp-1");
        assertNotNull(row);
        assertTrue(row.running());
        assertNotNull(row.stateId());
        assertNotNull(row.processId());
        assertTrue(row.actionCount() > 0);
    }

    @Test
    @DisplayName("U3: без сессии число действий равно нулю")
    void noSessionMeansZeroActions() {
        context.sessions().logout();
        assertEquals(CommandOutcome.ACCEPTED,
                context.service().send(CommandMessage.start("ivanov", "cmp-1")).outcome());

        model.refresh();

        ObjectRow row = model.findRow("cmp-1");
        assertTrue(row.running());
        assertEquals(0, row.actionCount());
    }

    private Object value(String objectId, int column) {
        for (int i = 0; i < model.getRowCount(); i++) {
            if (model.rowAt(i).id().equals(objectId)) {
                return model.getValueAt(i, column);
            }
        }
        throw new AssertionError("строка не найдена: " + objectId);
    }
}
