package ru.etu.mopis.configeditor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.GraphicsEnvironment;
import java.util.List;

import javax.swing.JTable;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.configeditor.validate.ValidationIssue;
import ru.etu.mopis.configeditor.validate.ValidationTableModel;
import ru.etu.mopis.ui.support.Edt;

@DisplayName("E15: модели и компоненты редактора")
class ConfigEditorComponentsTest {

    @Test
    @DisplayName("E15: таблица проверки показывает уровень, путь и сообщение")
    void validationTableModel() {
        ValidationTableModel model = new ValidationTableModel();
        model.setIssues(List.of(
                ValidationIssue.error(ValidationIssue.Tab.CLASSES, "classes[0].id", "id", "нет id"),
                ValidationIssue.warning(ValidationIssue.Tab.PROCESS, "states[1]", "states",
                        "недостижимо")));

        assertEquals(2, model.getRowCount());
        assertEquals(3, model.getColumnCount());
        assertEquals("Ошибка", model.getValueAt(0, 0));
        assertEquals("classes[0].id", model.getValueAt(0, 1));
        assertEquals("нет id", model.getValueAt(0, 2));
        assertEquals(1, model.errorCount());
        assertEquals(1, model.warningCount());
        assertEquals(ValidationIssue.Tab.PROCESS, model.issueAt(1).tab());
        assertFalse(model.issueAt(0).message().isBlank());
    }

    @Test
    @DisplayName("E15: пустой результат проверки очищает таблицу")
    void validationTableModelEmpty() {
        ValidationTableModel model = new ValidationTableModel();
        model.setIssues(List.of());

        assertEquals(0, model.getRowCount());
        assertEquals(0, model.errorCount());
    }

    @Test
    @DisplayName("E15: таблица строк ищет строку по первому столбцу")
    void stringTableModel() {
        var model = new ru.etu.mopis.configeditor.common.StringTableModel("id", "имя");
        model.setData(List.of(List.of("a", "A"), List.of("b", "B")));

        assertEquals(2, model.getRowCount());
        assertEquals("имя", model.getColumnName(1));
        assertEquals(1, model.rowIndex("b"));
        assertEquals(-1, model.rowIndex("z"));
        assertNotNull(model.row(0));
    }

    @Test
    @DisplayName("E15: окно редактора собирается на EDT и переключает вкладки")
    void frameBuildsOnEdt() {
        Assumptions.assumeFalse(GraphicsEnvironment.isHeadless(), "нужен дисплей");

        Edt.run(() -> {
            FakeDialogs dialogs = new FakeDialogs();
            ConfigEditorFrame frame = new ConfigEditorFrame(java.nio.file.Path.of("."), dialogs);
            try {
                assertNotNull(frame.controller());
                javax.swing.JTabbedPane tabs = findTabs(frame);
                assertNotNull(tabs, "вкладки редактора присутствуют");
                assertEquals(4, tabs.getTabCount());
                assertEquals("Классы", tabs.getTitleAt(0));

                JTable table = findTable(frame);
                assertNotNull(table, "таблица проверки присутствует");
                assertTrue(frame.getTitle().contains("Редактор"));
            } finally {
                frame.dispose();
            }
        });
    }

    private static javax.swing.JTabbedPane findTabs(java.awt.Container container) {
        for (java.awt.Component component : container.getComponents()) {
            if (component instanceof javax.swing.JTabbedPane tabs
                    && "editor.tabs".equals(tabs.getName())) {
                return tabs;
            }
            if (component instanceof java.awt.Container child) {
                javax.swing.JTabbedPane found = findTabs(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JTable findTable(java.awt.Container container) {        for (java.awt.Component component : container.getComponents()) {
            if (component instanceof JTable table && "editor.validation".equals(table.getName())) {
                return table;
            }
            if (component instanceof java.awt.Container child) {
                JTable found = findTable(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static final class FakeDialogs
            implements ru.etu.mopis.configeditor.common.ConfigEditorDialogService {

        @Override
        public void showError(String title, String message) {
            throw new AssertionError("неожиданная ошибка: " + message);
        }

        @Override
        public void showInfo(String title, String message) {
        }

        @Override
        public boolean confirm(String title, String message) {
            return true;
        }

        @Override
        public java.util.Optional<java.nio.file.Path> chooseDirectory(
                String title, java.nio.file.Path initial) {
            return java.util.Optional.empty();
        }

        @Override
        public java.util.Optional<String> prompt(String title, String message,
                                                 String initialValue) {
            return java.util.Optional.empty();
        }

        @Override
        public java.util.Optional<String> choose(String title, String message,
                                                 List<String> options, String initialValue) {
            return java.util.Optional.empty();
        }

        @Override
        public java.util.Optional<char[]> promptPassword(String title, String message) {
            return java.util.Optional.empty();
        }
    }
}
