package ru.etu.mopis.configeditor.yaml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.etu.mopis.config.ApplicationModel;
import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.ObjectDraft;
import ru.etu.mopis.configeditor.draft.ParamDraft;
import ru.etu.mopis.configeditor.support.DraftFixtures;
import ru.etu.mopis.support.TestHarness;
import ru.etu.mopis.type.Param;

@DisplayName("E4: round-trip черновик → YAML → загрузчик → runtime")
class DraftRoundTripTest {

    @TempDir
    Path tempDir;

    private ApplicationModel roundTrip(Path source) {
        ConfigurationDraft draft = new DraftYamlReader().read(source);
        Path target = tempDir.resolve("round-trip");
        new DraftYamlWriter().write(draft, target);
        return new ConfigurationLoader().load(target);
    }

    private ApplicationModel roundTrip(ConfigurationDraft draft) {
        Path target = tempDir.resolve("round-trip");
        new DraftYamlWriter().write(draft, target);
        return new ConfigurationLoader().load(target);
    }

    @Test
    @DisplayName("E4: стандартная конфигурация сохраняет классы, параметры и override")
    void standardConfigKeepsClasses() {
        ApplicationModel before = new ConfigurationLoader().load(Path.of("config"));
        ApplicationModel after = roundTrip(Path.of("config"));

        assertEquals(before.classes().ids(), after.classes().ids());
        for (String classId : before.classes().ids()) {
            Map<String, Param> expected = before.classes().params(classId);
            Map<String, Param> actual = after.classes().params(classId);
            assertEquals(expected.keySet(), actual.keySet(), "параметры класса " + classId);
            for (String paramId : expected.keySet()) {
                Param left = expected.get(paramId);
                Param right = actual.get(paramId);
                assertEquals(left.type(), right.type(), classId + "." + paramId + " тип");
                assertEquals(left.min(), right.min(), classId + "." + paramId + " min");
                assertEquals(left.max(), right.max(), classId + "." + paramId + " max");
                assertEquals(left.hasDefault(), right.hasDefault(),
                        classId + "." + paramId + " наличие default");
                assertEquals(left.defaultValue().map(String::valueOf).orElse(null),
                        right.defaultValue().map(String::valueOf).orElse(null),
                        classId + "." + paramId + " default");
            }
        }
    }

    @Test
    @DisplayName("E4: стандартная конфигурация сохраняет объекты, null и default")
    void standardConfigKeepsObjects() {
        ApplicationModel before = new ConfigurationLoader().load(Path.of("config"));
        ApplicationModel after = roundTrip(Path.of("config"));

        assertEquals(before.objects().all().size(), after.objects().all().size());
        for (var expected : before.objects().all()) {
            var actual = after.objects().require(expected.id());
            assertEquals(expected.classId(), actual.classId());
            assertEquals(expected.values().keySet(), actual.values().keySet());
            for (String paramId : expected.values().keySet()) {
                assertEquals(String.valueOf(expected.value(paramId)),
                        String.valueOf(actual.value(paramId)),
                        expected.id() + "." + paramId);
            }
        }
        assertNull(after.objects().require("cmp-explicit-null").value("suppliers_count"),
                "явный null остаётся null");
        assertNotNull(after.objects().require("cmp-undefined").value("mass"));
    }

    @Test
    @DisplayName("E4: стандартная конфигурация сохраняет роли, пользователей и шаблон")
    void standardConfigKeepsProcess() {
        ApplicationModel before = new ConfigurationLoader().load(Path.of("config"));
        ApplicationModel after = roundTrip(Path.of("config"));

        assertEquals(before.users().roles().keySet(), after.users().roles().keySet());
        assertEquals(before.users().users().keySet(), after.users().users().keySet());
        for (var expected : before.users().users().values()) {
            var actual = after.users().require(expected.id());
            assertEquals(expected.roles(), actual.roles());
            assertEquals(expected.name(), actual.name());
            assertFalse(actual.passwordHash().isPresent(), "пароль не добавляется сам");
        }

        var machineBefore = before.templates().requireForClass("component");
        var machineAfter = after.templates().requireForClass("component");
        assertEquals(machineBefore.processId(), machineAfter.processId());
        assertEquals(machineBefore.title(), machineAfter.title());
        assertEquals(machineBefore.createRoles(), machineAfter.createRoles());
        assertEquals(machineBefore.states().keySet(), machineAfter.states().keySet());
        assertEquals(machineBefore.actions().keySet(), machineAfter.actions().keySet());
        assertEquals(machineBefore.transitions().size(), machineAfter.transitions().size());
        assertEquals(machineBefore.initialState().id(), machineAfter.initialState().id());

        for (int i = 0; i < machineBefore.transitions().size(); i++) {
            var left = machineBefore.transitions().get(i);
            var right = machineAfter.transitions().get(i);
            assertEquals(left.sourceId(), right.sourceId());
            assertEquals(left.actionId(), right.actionId());
            assertEquals(left.targetId(), right.targetId());
            assertEquals(left.condition().toString(), right.condition().toString());
        }
    }

    @Test
    @DisplayName("E4: сохранённая конфигурация проходит полный сценарий движка")
    void savedConfigRunsProcess() {
        ApplicationModel model = roundTrip(Path.of("config"));
        TestHarness harness = TestHarness.of(model);

        TestHarness.assertAccepted(harness.start("ivanov", "cmp-1"), "declared");
        TestHarness.assertAccepted(harness.action("ivanov", "cmp-1", "declare"), "editing");
        TestHarness.assertAccepted(harness.action("ivanov", "cmp-1", "submit"), "review_kb");
        TestHarness.assertAccepted(harness.action("petrov", "cmp-1", "approve_kb"), "review_to");
        TestHarness.assertAccepted(harness.action("sokolova", "cmp-1", "approve_to"), "suppliers");
        TestHarness.assertAccepted(harness.action("kuznetsov", "cmp-1", "find_suppliers"),
                "permission");
        TestHarness.assertAccepted(harness.action("sidorov", "cmp-1", "allow"), "allowed");
    }

    @Test
    @DisplayName("E4: синтетический черновик с extra и явным null выживает round-trip")
    void syntheticDraftWithExtraAndNull() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getClasses().getFirst().getExtra().put("owner", "team");
        draft.getExtra().put("classes.yaml/comment", "hello");
        ObjectDraft object = draft.getObjects().getFirst();
        object.putValue("weight", null);
        object.getExtra().put("tag", "value");

        Path target = tempDir.resolve("synthetic");
        new DraftYamlWriter().write(draft, target);
        ConfigurationDraft reread = new DraftYamlReader().read(target);

        assertEquals("team", reread.getClasses().getFirst().getExtra().get("owner"));
        assertEquals("value", reread.getObjects().getFirst().getExtra().get("tag"));
        assertTrue(reread.getObjects().getFirst().getValues().containsKey("weight"));
        assertNull(reread.getObjects().getFirst().getValues().get("weight"));
        assertEquals("hello", reread.getExtra().get("classes.yaml/comment"));

        ApplicationModel model = new ConfigurationLoader().load(target);
        assertNull(model.objects().require("obj-1").value("weight"));
    }

    @Test
    @DisplayName("E4: числовые строки и YAML-1.1 booleans не меняют тип")
    void ambiguousStringsKeepType() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        ParamDraft stringParam = DraftFixtures.param("flag", "Флаг", ru.etu.mopis.type.ParamType.STRING);
        stringParam.withDefault("yes");
        draft.getClasses().getFirst().addParameter(stringParam);
        ObjectDraft object = draft.getObjects().getFirst();
        object.putValue("flag", "no");

        Path target = tempDir.resolve("strings");
        new DraftYamlWriter().write(draft, target);
        ApplicationModel model = new ConfigurationLoader().load(target);

        assertEquals("yes", model.classes().param("base", "flag").orElseThrow()
                .defaultValue().orElseThrow());
        assertEquals("no", model.objects().require("obj-1").value("flag"));
    }

    @Test
    @DisplayName("E4: именованные скаляры с числами остаются строками")
    void numericStringsStayStrings() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getClasses().getFirst().addParameter(
                DraftFixtures.param("code2", "Код 2", ru.etu.mopis.type.ParamType.STRING));
        draft.getObjects().getFirst().putValue("code2", "00123");

        Path target = tempDir.resolve("numeric");
        new DraftYamlWriter().write(draft, target);
        ApplicationModel model = new ConfigurationLoader().load(target);

        assertEquals("00123", model.objects().require("obj-1").value("code2"));
    }

    @Test
    @DisplayName("E4: password_hash сохраняется и проверяется verify, а не строкой")
    void passwordHashRoundTrip() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        char[] password = "secret-password".toCharArray();
        var hasher = new ru.etu.mopis.auth.PasswordHasher(1_000);
        var hash = hasher.hash(password);
        draft.getUsers().getFirst().setPasswordHash(hash);

        Path target = tempDir.resolve("password");
        new DraftYamlWriter().write(draft, target);
        ApplicationModel model = new ConfigurationLoader().load(target);

        var stored = model.users().require("user-1").passwordHash().orElseThrow();
        assertTrue(hasher.verify("secret-password".toCharArray(), stored));
        assertFalse(hasher.verify("wrong-password".toCharArray(), stored));
        assertEquals(hash.toPhc(), stored.toPhc());
    }

    @Test
    @DisplayName("E4: повторный round-trip идемпотентен")
    void secondRoundTripIsStable() throws IOException {
        Path first = tempDir.resolve("first");
        new DraftYamlWriter().write(new DraftYamlReader().read(Path.of("config")), first);
        Path second = tempDir.resolve("second");
        new DraftYamlWriter().write(new DraftYamlReader().read(first), second);

        for (String name : DraftYamlReader.FILES) {
            assertEquals(java.nio.file.Files.readString(first.resolve(name)),
                    java.nio.file.Files.readString(second.resolve(name)),
                    "файл " + name + " стабилен");
        }
    }

    @Test
    @DisplayName("E4: BigDecimal-границы не теряют точность")
    void boundariesKeepPrecision() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        ParamDraft param = draft.getClasses().get(1).getParameters().getFirst();
        param.setMin("0.0010");
        param.setMax("250.500");

        Path target = tempDir.resolve("bounds");
        new DraftYamlWriter().write(draft, target);
        ApplicationModel model = new ConfigurationLoader().load(target);
        Param actual = model.classes().param("derived", "weight").orElseThrow();

        assertEquals(0, new BigDecimal("0.0010").compareTo(actual.min().orElseThrow()));
        assertEquals(0, new BigDecimal("250.500").compareTo(actual.max().orElseThrow()));
    }

    @Test
    @DisplayName("E4: шаблон без условия остаётся «всегда»")
    void transitionsWithoutConditionSurvive() {
        ApplicationModel model = roundTrip(Path.of("config"));
        var machine = model.templates().requireForClass("component");

        var withoutCondition = machine.transitions().stream()
                .filter(transition -> transition.actionId().equals("return_kb"))
                .findFirst().orElseThrow();
        assertEquals("Always", withoutCondition.condition().getClass().getSimpleName());

        var withCondition = machine.transitions().stream()
                .filter(transition -> transition.actionId().equals("allow"))
                .findFirst().orElseThrow();
        assertFalse("Always".equals(withCondition.condition().getClass().getSimpleName()));
        assertTrue(withCondition.condition().toString().contains("OR"),
                "два дизъюнкта сохраняются как ИЛИ: " + withCondition.condition());
    }

    @Test
    @DisplayName("E4: список переходов и их порядок сохраняются")
    void transitionOrderSurvives() {
        ConfigurationDraft draft = new DraftYamlReader().read(Path.of("config"));
        List<String> expected = draft.getProcess().getTransitions().stream()
                .map(transition -> transition.getFrom() + "/" + transition.getAction())
                .toList();

        ApplicationModel model = roundTrip(Path.of("config"));
        List<String> actual = model.templates().requireForClass("component").transitions().stream()
                .map(transition -> transition.sourceId() + "/" + transition.actionId())
                .toList();

        assertEquals(expected, actual);
    }
}
