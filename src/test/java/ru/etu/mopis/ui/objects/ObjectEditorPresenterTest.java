package ru.etu.mopis.ui.objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.service.ObjectValidationException;
import ru.etu.mopis.type.Obj;
import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.support.UiTestHarness;

@DisplayName("Presenter редактора объекта")
class ObjectEditorPresenterTest {

    private AppContext context;
    private ObjectEditorPresenter presenter;

    @BeforeEach
    void setUp() {
        context = UiTestHarness.context();
        presenter = new ObjectEditorPresenter(context.objects(), context.model().classes());
    }

    @Test
    @DisplayName("U5: поля строятся по действующим параметрам, default показан")
    void buildsFieldsWithDefaults() {
        presenter.startCreate("component");

        assertFalse(presenter.isEditMode());
        assertEquals("component", presenter.classId());
        ObjectEditorPresenter.Field mass = presenter.field("mass").orElseThrow();
        assertTrue(mass.hasDefault());
        assertEquals("0.5", mass.defaultText());
        assertEquals("0.001..250", ru.etu.mopis.ui.common.Formatters.range(
                context.model().classes().param("component", "mass").orElseThrow()));
    }

    @Test
    @DisplayName("U5: пропущенное числовое поле получает default")
    void missingFieldUsesDefault() {
        presenter.startCreate("component");
        presenter.setId("tmp-1");
        presenter.setValue("designation", "X");

        Obj created = presenter.save();

        assertEquals(0, new BigDecimal("0.5").compareTo((BigDecimal) created.value("mass")));
    }

    @Test
    @DisplayName("U5: явный null сохраняется и не заменяется default")
    void explicitNullIsKept() {
        presenter.startCreate("component");
        presenter.setId("tmp-2");
        presenter.setValue("designation", "X");
        presenter.setNull("mass", true);

        Obj created = presenter.save();

        assertNull(created.value("mass"));
    }

    @Test
    @DisplayName("U5: пустая строка — заданное значение")
    void emptyStringIsValue() {
        presenter.startCreate("component");
        presenter.setId("tmp-3");
        presenter.setValue("designation", "");

        Obj created = presenter.save();

        assertEquals("", created.value("designation"));
    }

    @Test
    @DisplayName("U5: некорректное число блокирует сохранение")
    void invalidNumberBlocksSave() {
        presenter.startCreate("component");
        presenter.setId("tmp-4");
        presenter.setValue("suppliers_count", "abc");

        ObjectValidationException error = assertThrows(ObjectValidationException.class, presenter::save);

        assertEquals("suppliers_count", error.field().orElseThrow());
        assertTrue(context.objects().find("tmp-4").isEmpty());
    }

    @Test
    @DisplayName("U5: выход за min/max даёт предупреждение, но сохраняется")
    void outOfRangeWarnsButSaves() {
        presenter.startCreate("component");
        presenter.setId("tmp-5");
        presenter.setValue("designation", "X");
        presenter.setValue("mass", "9999");

        assertFalse(presenter.warnings().isEmpty());

        Obj created = presenter.save();
        assertEquals(0, new BigDecimal("9999").compareTo((BigDecimal) created.value("mass")));
    }

    @Test
    @DisplayName("U5: изменение существующего объекта и запрет смены класса")
    void editExistingObject() {
        presenter.startEdit("cmp-1");

        assertTrue(presenter.isEditMode());
        assertEquals("cmp-1", presenter.objectId().orElseThrow());
        assertEquals("АБВГ.757412.001",
                presenter.field("designation").orElseThrow().valueText());
        assertThrows(ObjectValidationException.class, () -> presenter.setClass("item"));

        presenter.setValue("suppliers_count", "7");
        Obj updated = presenter.save();

        assertEquals(7L, ((Number) updated.value("suppliers_count")).longValue());
    }

    @Test
    @DisplayName("U5: занятый id отклоняется")
    void duplicateIdRejected() {
        presenter.startCreate("component");
        presenter.setId("cmp-1");
        presenter.setValue("designation", "X");

        ObjectValidationException error = assertThrows(ObjectValidationException.class, presenter::save);

        assertEquals("id", error.field().orElseThrow());
    }
}
