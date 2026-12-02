package ru.etu.mopis.ui.objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.GraphicsEnvironment;
import java.awt.Window;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JTextField;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.support.Edt;
import ru.etu.mopis.ui.support.UiTestHarness;

/**
 * Smoke-тест диалога объекта: режим изменения, поля по параметрам, отмена.
 * Выполняется только при наличии дисплея.
 */
@DisplayName("Smoke: диалог объекта")
class ObjectEditorDialogSmokeTest {

    @Test
    @DisplayName("U5: диалог показывает параметры существующего объекта")
    void editModeShowsFields() {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "нет графического дисплея");
        AppContext context = UiTestHarness.context();

        try {
            Edt.run(() -> {
                ObjectEditorDialog dialog = new ObjectEditorDialog((Window) null, context,
                        "cmp-1", null, null);
                try {
                    JTextField id = (JTextField) dialog.namedComponent("object.id");
                    JComboBox<?> classBox = (JComboBox<?>) dialog.namedComponent("object.class");
                    JTextField designation =
                            (JTextField) dialog.namedComponent("object.value.designation");
                    JButton cancel = (JButton) dialog.namedComponent("object.cancel");

                    assertNotNull(id);
                    assertNotNull(classBox);
                    assertNotNull(designation);
                    assertNotNull(cancel);
                    assertEquals("cmp-1", id.getText());
                    assertFalse(id.isEnabled(), "id нельзя менять в режиме изменения");
                    assertFalse(classBox.isEnabled(), "класс нельзя менять в режиме изменения");
                    assertFalse(designation.getText().isBlank());

                    cancel.doClick();

                    assertFalse(dialog.isDisplayable());
                } finally {
                    dialog.dispose();
                }
            });
            assertTrue(context.objects().find("cmp-1").isPresent(), "отмена не меняет объект");
        } finally {
            context.close();
        }
    }
}
