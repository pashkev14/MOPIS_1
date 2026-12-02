package ru.etu.mopis.fsm;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.support.TestHarness;
import ru.etu.mopis.user.User;

@DisplayName("Предпросмотр запуска процесса")
class StartAvailabilityTest {

    @Test
    @DisplayName("P6: успешный запуск разрешён, состояние не меняется")
    void allowedStartDoesNotStart() {
        TestHarness harness = TestHarness.standard();
        User ivanov = harness.model().users().require("ivanov");

        StartAvailability availability = harness.engine().previewStart(ivanov, "cmp-1");

        assertTrue(availability.allowed());
        assertNull(availability.reason());
        assertNull(harness.state("cmp-1"));
        assertTrue(harness.log().entries().isEmpty());
    }

    @Test
    @DisplayName("P6: нет роли — отказ с причиной")
    void missingRoleIsDenied() {
        TestHarness harness = TestHarness.standard();
        User petrov = harness.model().users().require("petrov");

        StartAvailability availability = harness.engine().previewStart(petrov, "cmp-1");

        assertFalse(availability.allowed());
        assertTrue(availability.reason().contains("требуется роль"));
    }

    @Test
    @DisplayName("P6: неизвестный объект и неизвестный пользователь")
    void unknownObjectAndUserAreDenied() {
        TestHarness harness = TestHarness.standard();
        User ivanov = harness.model().users().require("ivanov");

        assertFalse(harness.engine().previewStart(ivanov, "missing").allowed());
        assertTrue(harness.engine().previewStart(ivanov, "missing").reason().contains("объект не найден"));

        User stranger = new User("stranger", "Stranger", java.util.Set.of("developer"));
        assertFalse(harness.engine().previewStart(stranger, "cmp-1").allowed());
        assertTrue(harness.engine().previewStart(stranger, "cmp-1").reason().contains("пользователь не найден"));
        assertFalse(harness.engine().previewStart(null, "cmp-1").allowed());
    }

    @Test
    @DisplayName("P6: без шаблона для класса запуск запрещён")
    void missingTemplateIsDenied() {
        TestHarness harness = TestHarness.standard();
        User ivanov = harness.model().users().require("ivanov");

        StartAvailability availability = harness.engine().previewStart(ivanov, "itm-1");

        assertFalse(availability.allowed());
        assertTrue(availability.reason().contains("нет шаблона процесса"));
    }

    @Test
    @DisplayName("P6: повторный запуск запрещён, но start после preview работает")
    void repeatedStartIsDenied() {
        TestHarness harness = TestHarness.standard();
        User ivanov = harness.model().users().require("ivanov");

        assertTrue(harness.engine().previewStart(ivanov, "cmp-1").allowed());
        harness.start(ivanov.id(), "cmp-1");

        StartAvailability repeated = harness.engine().previewStart(ivanov, "cmp-1");
        assertFalse(repeated.allowed());
        assertTrue(repeated.reason().contains("уже запущен"));
    }

    @Test
    @DisplayName("StartAvailability: успех без причины, отказ с причиной")
    void factoryInvariants() {
        assertTrue(StartAvailability.permit().allowed());
        assertNull(StartAvailability.permit().reason());
        assertFalse(StartAvailability.deny("причина").allowed());
        assertThrows(IllegalArgumentException.class, () -> new StartAvailability(true, "причина"));
        assertThrows(IllegalArgumentException.class, () -> StartAvailability.deny(" "));
    }
}
