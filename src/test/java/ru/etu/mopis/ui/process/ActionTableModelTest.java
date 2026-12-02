package ru.etu.mopis.ui.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.command.CommandMessage;
import ru.etu.mopis.fsm.ActionPreview;
import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.common.UiText;
import ru.etu.mopis.ui.support.UiTestHarness;

@DisplayName("Таблица действий")
class ActionTableModelTest {

    @Test
    @DisplayName("U7: доступное действие и целевое состояние отображаются")
    void showsAvailableAction() {
        AppContext context = UiTestHarness.context();
        context.sessions().open(context.model().users().require("ivanov"));
        context.service().send(CommandMessage.start("ivanov", "cmp-1"));
        List<ActionPreview> previews = context.authz().availableActions(
                context.sessions().requireUser(), "cmp-1");
        ActionTableModel model = new ActionTableModel(id -> "Цель " + id);

        model.setPreviews(previews);

        int row = model.indexOf("declare");
        assertTrue(row >= 0);
        assertTrue(model.isExecutable(row));
        assertEquals(UiText.YES, model.getValueAt(row, 1));
        assertEquals("", model.getValueAt(row, 2));
        ActionPreview preview = model.previewAt(row);
        assertEquals("Цель " + preview.targetStateId(), model.getValueAt(row, 3));
    }

    @Test
    @DisplayName("U7: недоступное действие показывает причину и не исполнимо")
    void showsDeniedAction() {
        ActionPreview denied = new ActionPreview("act", "Действие", true, false, false, false,
                null, "требуется роль");
        ActionTableModel model = new ActionTableModel();
        model.setPreviews(List.of(denied));

        assertFalse(model.isExecutable(0));
        assertEquals(UiText.NO, model.getValueAt(0, 1));
        assertEquals("требуется роль", model.getValueAt(0, 2));
        assertEquals(UiText.EMPTY, model.getValueAt(0, 3));
        assertEquals(-1, model.indexOf("other"));
        assertFalse(model.isExecutable(-1));
        assertFalse(model.isExecutable(10));
    }
}
