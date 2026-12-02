package ru.etu.mopis.ui.login;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Frame;
import java.awt.GraphicsEnvironment;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPasswordField;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.support.Edt;
import ru.etu.mopis.ui.support.UiTestHarness;

/**
 * Smoke-тест диалога входа: список пользователей, поле пароля, ошибка и отмена.
 * Выполняется только при наличии дисплея.
 */
@DisplayName("Smoke: диалог входа")
class LoginDialogSmokeTest {

    @Test
    @DisplayName("U1: компоненты диалога связаны с presenter")
    void buildsAndReportsMissingPassword() {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "нет графического дисплея");
        AppContext context = UiTestHarness.context();

        try {
            Edt.run(() -> {
                LoginDialog dialog = new LoginDialog((Frame) null, context);
                try {
                    JComboBox<?> userBox = (JComboBox<?>) dialog.namedComponent("login.user");
                    JPasswordField password = (JPasswordField) dialog.namedComponent("login.password");
                    JButton submit = (JButton) dialog.namedComponent("login.submit");
                    JButton cancel = (JButton) dialog.namedComponent("login.cancel");
                    JLabel error = (JLabel) dialog.namedComponent("login.error");

                    assertNotNull(userBox);
                    assertNotNull(password);
                    assertNotNull(submit);
                    assertNotNull(cancel);
                    assertNotNull(error);
                    assertEquals(context.model().users().users().size(), userBox.getItemCount());
                    assertFalse(dialog.authenticated());

                    password.setText("secret");
                    submit.doClick();

                    assertTrue(error.isVisible());
                    assertTrue(error.getText().contains("не задан пароль"));
                    assertFalse(dialog.authenticated());

                    cancel.doClick();

                    assertFalse(dialog.isDisplayable());
                } finally {
                    dialog.dispose();
                }
            });
        } finally {
            context.close();
        }
    }
}
