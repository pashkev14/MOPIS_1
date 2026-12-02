package ru.etu.mopis.ui.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.GraphicsEnvironment;
import java.awt.event.WindowEvent;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.support.Edt;
import ru.etu.mopis.ui.support.UiTestHarness;

/**
 * Smoke-тест главного окна: сборка компонентов и корректное закрытие.
 * Выполняется только при наличии дисплея.
 */
@DisplayName("Smoke: главное окно")
class MainFrameSmokeTest {

    @Test
    @DisplayName("U12: окно собирается, показывает объекты и закрывает контекст")
    void buildsAndCloses() {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "нет графического дисплея");
        AppContext context = UiTestHarness.context();

        try {
            Edt.run(() -> {
                MainFrame frame = new MainFrame(context);
                try {
                    assertNotNull(frame.getJMenuBar());
                    assertNotNull(frame.getContentPane());
                    assertTrue(frame.getTitle().contains("Процессы и объекты"));
                    assertEquals(context.model().objects().all().size(),
                            frame.objectModel().getRowCount());

                    frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING));

                    assertFalse(frame.isDisplayable());
                } finally {
                    frame.dispose();
                }
            });

            assertTrue(context.isClosed(), "закрытие окна закрывает журнал");
        } finally {
            context.close();
        }
    }
}
