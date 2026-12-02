package ru.etu.mopis.fsm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.audit.MemoryLog;
import ru.etu.mopis.command.CommandMessage;
import ru.etu.mopis.command.CommandResult;
import ru.etu.mopis.command.ProcessService;
import ru.etu.mopis.config.ApplicationModel;
import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.support.TestHarness;
import ru.etu.mopis.user.User;

@DisplayName("Предпросмотр совпадает с фактическим решением act")
class ActionPreviewMatchesActTest {

    private static final ApplicationModel MODEL =
            new ConfigurationLoader().load(TestHarness.CONFIG_DIR);

    @Test
    @DisplayName("P2: executable() истинно тогда и только тогда, когда act принимает команду")
    void previewMatchesActForEveryStateActionAndUser() {
        for (Map.Entry<String, Route> entry : routes().entrySet()) {
            Route route = entry.getValue();
            StateMachine machine = MODEL.templates().requireForClass(
                    MODEL.objects().require(route.objectId()).classId());
            for (User user : MODEL.users().users().values()) {
                for (ActionDef action : machine.actions().values()) {
                    assertMatches(entry.getKey(), route, user, action.id());
                }
            }
        }
    }

    private static void assertMatches(String stateName, Route route, User user, String actionId) {
        String context = stateName + "/" + user.id() + "/" + actionId;
        ProcessEngine engine = new ProcessEngine(
                MODEL.classes(), MODEL.objects(), MODEL.users(), MODEL.templates());
        ProcessService service = new ProcessService(engine, new MemoryLog());

        CommandResult start = service.send(CommandMessage.start("ivanov", route.objectId()));
        assertTrue(start.accepted(), () -> context + ": старт отклонён: " + start.reason());
        for (Step step : route.steps()) {
            CommandResult result = service.send(
                    CommandMessage.action(step.user(), route.objectId(), step.action()));
            assertTrue(result.accepted(), () -> context + ": шаг " + step
                    + " отклонён: " + result.reason());
        }
        assertEquals(route.expectedState(), engine.stateOf(route.objectId()), context);

        List<ActionPreview> previews = engine.previewActions(user, route.objectId());
        assertEquals(route.expectedState(), engine.stateOf(route.objectId()),
                () -> context + ": предпросмотр не меняет состояние");

        CommandResult result = service.send(
                CommandMessage.action(user.id(), route.objectId(), actionId));
        boolean expected = result.accepted();
        ActionPreview preview = previews.stream()
                .filter(item -> item.actionId().equals(actionId))
                .findFirst()
                .orElse(null);

        if (preview == null) {
            assertFalse(expected, () -> context + ": действие вне preview исполнилось");
            return;
        }
        assertTrue(preview.known(), context);
        assertEquals(expected, preview.executable(), () -> context + ": preview=" + preview
                + ", act=" + result.outcome() + " (" + result.reason() + ")");
        if (expected) {
            assertNull(preview.reason(), context);
            assertEquals(result.stateAfter(), preview.targetStateId(), context);
        } else {
            assertNotNull(preview.reason(), context);
            assertFalse(preview.reason().isBlank(), context);
            assertNull(preview.targetStateId(), context);
        }
    }

    private static Map<String, Route> routes() {
        Map<String, Route> routes = new LinkedHashMap<>();
        routes.put("declared", new Route("cmp-1", "declared", List.of()));
        routes.put("editing", new Route("cmp-1", "editing", List.of(
                step("ivanov", "declare"))));
        routes.put("review_kb", new Route("cmp-1", "review_kb", List.of(
                step("ivanov", "declare"), step("ivanov", "submit"))));
        routes.put("review_to", new Route("cmp-1", "review_to", List.of(
                step("ivanov", "declare"), step("ivanov", "submit"),
                step("petrov", "approve_kb"))));
        routes.put("suppliers", new Route("cmp-1", "suppliers", List.of(
                step("ivanov", "declare"), step("ivanov", "submit"),
                step("petrov", "approve_kb"), step("sokolova", "approve_to"))));
        routes.put("permission", new Route("cmp-1", "permission", List.of(
                step("ivanov", "declare"), step("ivanov", "submit"),
                step("petrov", "approve_kb"), step("sokolova", "approve_to"),
                step("kuznetsov", "find_suppliers"))));
        routes.put("allowed", new Route("cmp-1", "allowed", List.of(
                step("ivanov", "declare"), step("ivanov", "submit"),
                step("petrov", "approve_kb"), step("sokolova", "approve_to"),
                step("kuznetsov", "find_suppliers"), step("sidorov", "allow"))));
        routes.put("requirements", new Route("cmp-custom", "requirements", List.of(
                step("ivanov", "declare"), step("ivanov", "submit"),
                step("petrov", "approve_kb"), step("sokolova", "approve_to"),
                step("kuznetsov", "no_production"))));
        return routes;
    }

    private static Step step(String user, String action) {
        return new Step(user, action);
    }

    private record Step(String user, String action) {
    }

    private record Route(String objectId, String expectedState, List<Step> steps) {
    }
}
