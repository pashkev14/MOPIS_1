package ru.etu.mopis.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.fsm.ActionPreview;
import ru.etu.mopis.fsm.StartAvailability;
import ru.etu.mopis.support.TestHarness;
import ru.etu.mopis.user.User;

@DisplayName("Фасад авторизации делегирует предпросмотру движка")
class AuthorizationServiceTest {

    @Test
    @DisplayName("A4: canStart совпадает с previewStart движка")
    void canStartDelegates() {
        TestHarness harness = TestHarness.standard();
        AuthorizationService authorization = new AuthorizationService(harness.engine());
        User ivanov = harness.model().users().require("ivanov");
        User petrov = harness.model().users().require("petrov");

        StartAvailability allowed = authorization.canStart(ivanov, "cmp-1");
        assertTrue(allowed.allowed());
        assertNull(allowed.reason());
        assertEquals(harness.engine().previewStart(ivanov, "cmp-1"), allowed);

        StartAvailability denied = authorization.canStart(petrov, "cmp-1");
        assertFalse(denied.allowed());
        assertTrue(denied.reason().contains("требуется роль"));
        assertEquals(harness.engine().previewStart(petrov, "cmp-1"), denied);
    }

    @Test
    @DisplayName("A4: availableActions совпадает с previewActions после запуска")
    void availableActionsDelegate() {
        TestHarness harness = TestHarness.standard();
        AuthorizationService authorization = new AuthorizationService(harness.engine());
        User ivanov = harness.model().users().require("ivanov");
        assertTrue(authorization.availableActions(ivanov, "cmp-1").isEmpty(),
                "до запуска процесса действий нет");

        harness.start(ivanov.id(), "cmp-1");

        assertEquals(harness.engine().previewActions(ivanov, "cmp-1"),
                authorization.availableActions(ivanov, "cmp-1"));
    }

    @Test
    @DisplayName("A4: availability возвращает действие с причиной и целью")
    void availabilityFindsAction() {
        TestHarness harness = TestHarness.standard();
        AuthorizationService authorization = new AuthorizationService(harness.engine());
        User ivanov = harness.model().users().require("ivanov");
        harness.start(ivanov.id(), "cmp-1");

        ActionPreview declare = authorization.availability(ivanov, "cmp-1", "declare");

        assertTrue(declare.executable());
        assertEquals("editing", declare.targetStateId());
        assertNull(declare.reason());
    }

    @Test
    @DisplayName("A4: unavailable-действие не найдено в текущем состоянии")
    void availabilityRejectsUnknownAction() {
        TestHarness harness = TestHarness.standard();
        AuthorizationService authorization = new AuthorizationService(harness.engine());
        User ivanov = harness.model().users().require("ivanov");
        harness.start(ivanov.id(), "cmp-1");

        assertThrows(IllegalArgumentException.class,
                () -> authorization.availability(ivanov, "cmp-1", "submit"));
        assertTrue(authorization.findAvailability(ivanov, "cmp-1", "submit").isEmpty());
        assertTrue(authorization.findAvailability(ivanov, "cmp-1", "declare").isPresent());
    }

    @Test
    @DisplayName("A4: предпросмотр не запускает процесс и не меняет состояние")
    void previewDoesNotMutate() {
        TestHarness harness = TestHarness.standard();
        AuthorizationService authorization = new AuthorizationService(harness.engine());
        User ivanov = harness.model().users().require("ivanov");

        assertTrue(authorization.canStart(ivanov, "cmp-1").allowed());
        assertNull(harness.state("cmp-1"), "canStart не запускает процесс");
        assertTrue(harness.log().entries().isEmpty(), "предпросмотр не пишет журнал");

        harness.start(ivanov.id(), "cmp-1");
        authorization.availableActions(ivanov, "cmp-1");
        assertEquals("declared", harness.state("cmp-1"));
        assertEquals(1, harness.log().size(), "предпросмотр не добавляет записей журнала");
    }
}
