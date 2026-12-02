package ru.etu.mopis.ui.objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.support.UiTestHarness;

@DisplayName("Карточка объекта")
class ObjectCardModelTest {

    @Test
    @DisplayName("U4: происхождение параметров: собственный, унаследованный, переопределённый")
    void computesOrigins() {
        AppContext context = UiTestHarness.context();

        ObjectCardModel.Card card = ObjectCardModel.build(context.model(), "cmp-1");

        assertEquals("cmp-1", card.objectId());
        assertEquals(ObjectCardModel.Origin.INHERITED, row(card, "designation").origin());
        assertEquals(ObjectCardModel.Origin.OVERRIDDEN, row(card, "mass").origin());
        assertEquals(ObjectCardModel.Origin.OWN, row(card, "suppliers_count").origin());
    }

    @Test
    @DisplayName("U4: значение вне диапазона даёт предупреждение")
    void warnsOutsideRange() {
        AppContext context = UiTestHarness.context();

        ObjectCardModel.Card card = ObjectCardModel.build(context.model(), "cmp-heavy");

        ObjectCardModel.Row mass = row(card, "mass");
        assertNotNull(mass.warning());
        assertTrue(mass.warning().contains("максимум"));
    }

    @Test
    @DisplayName("U4: null-значение показывается как «не задано»")
    void nullValueFormatted() {
        AppContext context = UiTestHarness.context();

        ObjectCardModel.Card card = ObjectCardModel.build(context.model(), "cmp-undefined");
        ObjectCardModel.Row designation = row(card, "designation");

        assertFalse(Boolean.TRUE.equals(designation.value()));
        assertEquals(ru.etu.mopis.ui.common.UiText.NOT_SET, designation.valueText());
    }

    private static ObjectCardModel.Row row(ObjectCardModel.Card card, String id) {
        return card.rows().stream().filter(row -> row.id().equals(id)).findFirst().orElseThrow();
    }
}
