package ru.etu.mopis.configeditor.objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.ObjectDraft;
import ru.etu.mopis.configeditor.support.DraftFixtures;

@DisplayName("E8: presenter объектов редактора")
class ObjectEditorPresenterTest {

    private ConfigurationDraft draft;
    private FakeView view;
    private ObjectEditorPresenter presenter;
    private int changeCount;

    @BeforeEach
    void setUp() {
        draft = DraftFixtures.minimal();
        view = new FakeView();
        changeCount = 0;
        presenter = new ObjectEditorPresenter(draft, view, () -> changeCount++);
        presenter.refresh();
    }

    @Test
    @DisplayName("E8: таблица объектов показывает id, класс и число значений")
    void showsObjectTable() {
        assertEquals(1, view.objects.size());
        assertEquals("obj-1", view.objects.getFirst().id());
        assertEquals("derived", view.objects.getFirst().classId());
        assertEquals(1, view.objects.getFirst().givenValues());
    }

    @Test
    @DisplayName("E8: поля строятся по действующим параметрам, включая унаследованные")
    void fieldsComeFromEffectiveParams() {
        presenter.startCreate("derived");

        List<ObjectEditorPresenter.Field> fields = presenter.fields();
        assertEquals(List.of("code", "weight"),
                fields.stream().map(ObjectEditorPresenter.Field::id).toList());
        ObjectEditorPresenter.Field weight = fields.get(1);
        assertTrue(weight.hasDefault());
        assertEquals("0.5", weight.defaultText());
        assertEquals("10", weight.max());
    }

    @Test
    @DisplayName("E8: создание объекта записывает значения с приведением типа")
    void createObjectConvertsTypes() {
        presenter.startCreate("derived");
        presenter.setId("obj-2");
        presenter.setValue("code", "B-2");
        presenter.setValue("weight", "2.75");

        ObjectEditorPresenter.Result result = presenter.save();

        assertTrue(result.ok(), result::message);
        ObjectDraft object = draft.findObject("obj-2").orElseThrow();
        assertEquals("B-2", object.getValues().get("code"));
        assertEquals(new BigDecimal("2.75"), object.getValues().get("weight"));
        assertEquals(1, changeCount);
    }

    @Test
    @DisplayName("E8: пустое числовое поле пропускается — сработает default")
    void blankNumericFieldIsSkipped() {
        presenter.startCreate("derived");
        presenter.setId("obj-3");
        presenter.setValue("code", "C-3");

        presenter.save();

        ObjectDraft object = draft.findObject("obj-3").orElseThrow();
        assertFalse(object.getValues().containsKey("weight"),
                "пропущенный ключ означает подстановку default");
        assertEquals("C-3", object.getValues().get("code"));
    }

    @Test
    @DisplayName("E8: явный null сохраняется как присутствующий ключ")
    void explicitNullIsKept() {
        presenter.startCreate("derived");
        presenter.setId("obj-4");
        presenter.setValue("code", "D-4");
        presenter.setNull("weight", true);

        presenter.save();

        ObjectDraft object = draft.findObject("obj-4").orElseThrow();
        assertTrue(object.getValues().containsKey("weight"));
        assertNull(object.getValues().get("weight"));
    }

    @Test
    @DisplayName("E8: пустая строка — заданное значение")
    void emptyStringIsValue() {
        presenter.startCreate("derived");
        presenter.setId("obj-5");
        presenter.setValue("code", "");

        presenter.save();

        assertEquals("", draft.findObject("obj-5").orElseThrow().getValues().get("code"));
    }

    @Test
    @DisplayName("E8: редактирование существующего объекта заполняет поля")
    void editFillsFields() {
        presenter.startEdit("obj-1");

        assertTrue(presenter.isEditMode());
        assertEquals("obj-1", presenter.objectId().orElseThrow());
        ObjectEditorPresenter.Field code = presenter.fields().getFirst();
        assertEquals("A-1", code.valueText());
        ObjectEditorPresenter.Field weight = presenter.fields().get(1);
        assertTrue(weight.valueText().isEmpty(), "значение не задано — пустое поле");
    }

    @Test
    @DisplayName("E8: изменение объекта не меняет его класс и id")
    void updateKeepsIdentity() {
        presenter.startEdit("obj-1");
        presenter.setValue("weight", "3");
        presenter.save();

        ObjectDraft object = draft.findObject("obj-1").orElseThrow();
        assertEquals("derived", object.getClassId());
        assertEquals(new BigDecimal("3"), object.getValues().get("weight"));
    }

    @Test
    @DisplayName("E8: класс меняется только у нового объекта")
    void classChangeOnlyForNewObject() {
        presenter.startEdit("obj-1");
        ObjectEditorPresenter.Result result = presenter.setClass("base");

        assertFalse(result.ok());
        assertTrue(view.error.contains("нельзя изменить"));
        assertEquals("derived", presenter.classId());
    }

    @Test
    @DisplayName("E8: у нового объекта класс меняется и поля пересобираются")
    void classChangeForNewObject() {
        presenter.startCreate("base");
        assertTrue(presenter.setClass("derived").ok());

        assertEquals("derived", presenter.classId());
        assertEquals(2, presenter.fields().size());
    }

    @Test
    @DisplayName("E8: дубликат и удаление объекта")
    void duplicateAndDelete() {
        assertTrue(presenter.duplicate("obj-1", "obj-copy").ok());
        ObjectDraft copy = draft.findObject("obj-copy").orElseThrow();
        assertEquals("A-1", copy.getValues().get("code"));

        assertTrue(presenter.delete("obj-copy").ok());
        assertTrue(draft.findObject("obj-copy").isEmpty());
    }

    @Test
    @DisplayName("E8: занятый id объекта отклоняется")
    void duplicateIdRejected() {
        assertFalse(presenter.duplicate("obj-1", "obj-1").ok());
        assertTrue(view.error.contains("уже существует"));
    }

    @Test
    @DisplayName("E8: значение вне диапазона даёт предупреждение, но сохраняется")
    void outOfRangeWarning() {
        presenter.startCreate("derived");
        presenter.setId("obj-6");
        presenter.setValue("weight", "999");

        assertTrue(presenter.warnings().stream().anyMatch(text -> text.contains("максимума")));
        assertTrue(presenter.save().ok());
        assertEquals(new BigDecimal("999"), draft.findObject("obj-6").orElseThrow()
                .getValues().get("weight"));
    }

    @Test
    @DisplayName("E8: объект без id не сохраняется")
    void objectWithoutIdRejected() {
        presenter.startCreate("derived");

        assertFalse(presenter.save().ok());
        assertTrue(view.error.contains("id"));
    }

    @Test
    @DisplayName("E8: замечания вкладки относятся к объектам")
    void issuesBelongToObjectsTab() {
        draft.getObjects().getFirst().putValue("ghost", 1);

        assertTrue(presenter.issues().stream()
                .allMatch(issue -> issue.tab() == ru.etu.mopis.configeditor.validate.ValidationIssue.Tab.OBJECTS));
        assertFalse(presenter.issues().isEmpty());
    }

    @Test
    @DisplayName("E8: коллекция values не зависит от порядка полей")
    void collectValuesKeepsOrder() {
        presenter.startCreate("derived");
        presenter.setId("obj-7");
        presenter.setValue("code", "x");
        presenter.setValue("weight", "1");

        Map<String, Object> values = presenter.collectValues();
        assertEquals(List.of("code", "weight"), List.copyOf(values.keySet()));
    }

    @Test
    @DisplayName("E8: неизвестный объект даёт ошибку, а не исключение")
    void unknownObjectIsReported() {
        presenter.startEdit("ghost");

        assertTrue(view.error.contains("не найден"));
        assertFalse(presenter.issues().stream().anyMatch(issue -> issue.isError()
                && issue.path().contains("ghost")));
    }

    @Test
    @DisplayName("E8: классы черновика доступны для выбора")
    void classesAreListed() {
        assertEquals(2, presenter.classes().size());
    }

    private static final class FakeView implements ObjectEditorPresenter.View {
        private List<ObjectEditorPresenter.ObjectRow> objects = List.of();
        private List<ObjectEditorPresenter.Field> fields = List.of();
        private String message = "";
        private String error = "";

        @Override
        public void showObjects(List<ObjectEditorPresenter.ObjectRow> rows) {
            objects = rows;
        }

        @Override
        public void showFields(String objectId, List<ObjectEditorPresenter.Field> rows) {
            fields = rows;
        }

        @Override
        public void showMessage(String message) {
            this.message = message;
        }

        @Override
        public void showError(String message) {
            this.error = message;
        }
    }
}
