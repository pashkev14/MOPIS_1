package ru.etu.mopis.fsm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.support.TestHarness;
import ru.etu.mopis.type.ClassRegistry;
import ru.etu.mopis.type.Obj;
import ru.etu.mopis.type.ObjectClass;
import ru.etu.mopis.type.ObjectRepository;
import ru.etu.mopis.user.User;
import ru.etu.mopis.user.UserDirectory;

@DisplayName("Предпросмотр действий")
class ActionPreviewTest {

    @Test
    @DisplayName("P1: до запуска процесса предпросмотр пуст")
    void previewWithoutProcessIsEmpty() {
        TestHarness harness = TestHarness.standard();
        User ivanov = harness.model().users().require("ivanov");

        assertTrue(harness.engine().previewActions(ivanov, "cmp-1").isEmpty());
    }

    @Test
    @DisplayName("P1: доступное действие содержит цель и не имеет причины")
    void executableActionHasTarget() {
        TestHarness harness = TestHarness.standard();
        User ivanov = harness.model().users().require("ivanov");
        harness.start(ivanov.id(), "cmp-1");

        List<ActionPreview> previews = harness.engine().previewActions(ivanov, "cmp-1");

        assertEquals(1, previews.size(), "из declared есть переход только по declare");
        ActionPreview declare = previews.getFirst();
        assertEquals("declare", declare.actionId());
        assertEquals("Завершить объявление", declare.title());
        assertTrue(declare.known());
        assertTrue(declare.roleAllowed());
        assertTrue(declare.conditionMatched());
        assertFalse(declare.ambiguous());
        assertEquals("editing", declare.targetStateId());
        assertNull(declare.reason());
        assertTrue(declare.executable());
    }

    @Test
    @DisplayName("P1: роль проверяется раньше условия; условия не вычисляются")
    void roleDeniedHasPriority() {
        TestHarness harness = TestHarness.standard();
        User petrov = harness.model().users().require("petrov");
        harness.start("ivanov", "cmp-1");

        ActionPreview declare = harness.engine().previewActions(petrov, "cmp-1").getFirst();

        assertFalse(declare.roleAllowed());
        assertFalse(declare.conditionMatched(), "при отказе по роли условие не вычисляется");
        assertNull(declare.targetStateId());
        assertTrue(declare.reason().contains("требуется роль"));
        assertFalse(declare.executable());
    }

    @Test
    @DisplayName("P1: неизвестный пользователь получает причину, а не исключение")
    void unknownUserGetsReason() {
        TestHarness harness = TestHarness.standard();
        harness.start("ivanov", "cmp-1");

        ActionPreview preview = harness.engine()
                .previewActions(new User("nobody", "Nobody", Set.of("developer")), "cmp-1")
                .getFirst();

        assertFalse(preview.roleAllowed());
        assertTrue(preview.reason().contains("пользователь не найден"));
        assertFalse(preview.executable());
    }

    @Test
    @DisplayName("P1: невыполненное условие даёт причину и не мутирует состояние")
    void conditionFailureDoesNotMutate() {
        TestHarness harness = TestHarness.standard();
        User ivanov = harness.model().users().require("ivanov");
        harness.start(ivanov.id(), "cmp-undefined");

        ActionPreview declare = harness.engine().previewActions(ivanov, "cmp-undefined").getFirst();

        assertTrue(declare.roleAllowed());
        assertFalse(declare.conditionMatched());
        assertNull(declare.targetStateId());
        assertEquals("условие перехода не выполнено", declare.reason());
        assertFalse(declare.executable());
        assertEquals("declared", harness.state("cmp-undefined"));
    }

    @Test
    @DisplayName("P1: предпросмотр не пишет журнал и не меняет состояние")
    void previewDoesNotWriteAudit() {
        TestHarness harness = TestHarness.standard();
        User ivanov = harness.model().users().require("ivanov");
        harness.start(ivanov.id(), "cmp-1");
        int entriesAfterStart = harness.log().size();

        harness.engine().previewActions(ivanov, "cmp-1");
        harness.engine().previewActions(ivanov, "cmp-1");

        assertEquals(entriesAfterStart, harness.log().size());
        assertEquals("declared", harness.state("cmp-1"));
    }

    @Test
    @DisplayName("P1: неоднозначный переход помечен, цель не выбрана")
    void ambiguousTransitionIsReported() {
        ProcessEngine engine = coreEngine(true, false);
        User user = engine.users().require("user");
        engine.start(user, "obj");

        ActionPreview preview = engine.previewActions(user, "obj").getFirst();

        assertTrue(preview.roleAllowed());
        assertTrue(preview.conditionMatched());
        assertTrue(preview.ambiguous());
        assertNull(preview.targetStateId());
        assertTrue(preview.reason().contains("неоднозначный"));
        assertFalse(preview.executable());
    }

    @Test
    @DisplayName("P1: из конечного состояния предпросмотр пуст")
    void finalStateHasNoActions() {
        ProcessEngine engine = coreEngine(false, true);
        User user = engine.users().require("user");
        engine.start(user, "obj");
        engine.act(user, "obj", "go");
        assertEquals("end", engine.stateOf("obj"));

        assertTrue(engine.previewActions(user, "obj").isEmpty());
    }

    /** Минимальный движок без файлов: одна связка пользователь/класс/объект/шаблон. */
    private static ProcessEngine coreEngine(boolean ambiguous, boolean finalState) {
        ObjectClass objectClass = new ObjectClass("kind", "Kind", null, Map.of());
        ClassRegistry classes = new ClassRegistry(Map.of("kind", objectClass));
        UserDirectory users = new UserDirectory(
                Map.of("role", "Role"),
                Map.of("user", new User("user", "User", Set.of("role"))));
        ObjectRepository objects = new ObjectRepository(List.of(new Obj("obj", "kind", Map.of())));

        Map<String, State> states = new LinkedHashMap<>();
        states.put("start", new State("start", "Start", true, false, Set.of("role")));
        states.put("end", new State("end", "End", false, finalState, Set.of()));
        Map<String, ActionDef> actions = Map.of("go", new ActionDef("go", "Go"));
        List<Transition> transitions = ambiguous
                ? List.of(
                        new Transition("start", "go", "end", new ru.etu.mopis.expr.Always()),
                        new Transition("start", "go", "end", new ru.etu.mopis.expr.Always()))
                : List.of(new Transition("start", "go", "end", new ru.etu.mopis.expr.Always()));
        StateMachine machine = new StateMachine("process", "Process", "kind", Set.of("role"),
                states, actions, transitions);
        TemplateCatalog catalog = new TemplateCatalog();
        catalog.register(machine);
        return new ProcessEngine(classes, objects, users, catalog);
    }
}
