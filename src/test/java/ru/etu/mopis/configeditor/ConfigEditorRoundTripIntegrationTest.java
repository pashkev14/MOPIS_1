package ru.etu.mopis.configeditor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.etu.mopis.config.ApplicationModel;
import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.ObjectDraft;
import ru.etu.mopis.configeditor.draft.ParamDraft;
import ru.etu.mopis.configeditor.validate.DraftValidator;
import ru.etu.mopis.configeditor.yaml.DraftYamlReader;
import ru.etu.mopis.configeditor.yaml.DraftYamlWriter;
import ru.etu.mopis.support.TestHarness;
import ru.etu.mopis.type.Param;

/**
 * Сквозной сценарий этапа 3: редактор открывает настоящий {@code config/}, меняет
 * классы/объекты/пользователей/процесс, сохраняет и основная программа загружает результат.
 */
@DisplayName("E13: редактор изменяет все четыре файла и приложение это видит")
class ConfigEditorRoundTripIntegrationTest {

    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-02T15:30:00Z"), ZoneOffset.UTC);

    @TempDir
    Path tempDir;

    private ConfigurationDraftService service() {
        return new ConfigurationDraftService(new DraftYamlReader(), new DraftYamlWriter(),
                new DraftValidator(), new ConfigurationLoader(), CLOCK);
    }

    @Test
    @DisplayName("E13: правки классов, объектов, ролей, пользователей и процесса сохраняются вместе")
    void allFourFilesEditedAtOnce() throws IOException {
        Path project = tempDir.resolve("project");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);

        ConfigurationDraft draft = service().load(config);

        // classes.yaml: новый класс-наследник и переопределение параметра
        var base = draft.findClass("item").orElseThrow();
        var derived = new ru.etu.mopis.configeditor.draft.ClassDraft("kit", "Комплект", "item");
        ParamDraft mass = new ParamDraft("mass", "Масса, кг", "decimal");
        mass.setMin("0.001");
        mass.setMax("50");
        mass.withDefault("2.5");
        derived.addParameter(mass);
        draft.getClasses().add(derived);

        // objects.yaml: объект нового класса
        ObjectDraft object = new ObjectDraft("kit-1", "kit");
        object.putValue("designation", "KIT-1");
        draft.getObjects().add(object);

        // users.yaml: новая роль и пользователь с хешем
        draft.getRoles().add(new ru.etu.mopis.configeditor.draft.RoleDraft("auditor", "Аудитор"));
        var auditor = new ru.etu.mopis.configeditor.draft.UserDraft("auditor-1", "Аудитор А. А.");
        auditor.setRoles(java.util.List.of("auditor"));
        auditor.setPasswordHash(new ru.etu.mopis.auth.PasswordHasher(1_000)
                .hash("auditor-password".toCharArray()));
        draft.getUsers().add(auditor);

        // process.yaml: роль в create_roles и состояние с новой ролью
        draft.getProcess().getCreateRoles().add("auditor");
        var state = new ru.etu.mopis.configeditor.draft.StateDraft("audit", "Аудит");
        state.setRoles(java.util.List.of("auditor"));
        draft.getProcess().getStates().add(state);

        var result = service().save(draft, config, project);
        assertTrue(result.saved(), result::message);

        ApplicationModel model = new ConfigurationLoader().load(config);

        // класс и переопределение
        assertEquals("item", model.classes().require("kit").parentId().orElseThrow());
        assertEquals(2, model.classes().params("kit").size());
        Param overridden = model.classes().param("kit", "mass").orElseThrow();
        assertEquals(0, new java.math.BigDecimal("50").compareTo(overridden.max().orElseThrow()));
        assertEquals(0, new java.math.BigDecimal("2.5").compareTo(
                (java.math.BigDecimal) overridden.effectiveDefault()));

        // объект
        assertTrue(model.objects().contains("kit-1"));
        assertEquals("KIT-1", model.objects().require("kit-1").value("designation"));

        // роль и пользователь с паролем
        assertTrue(model.users().hasRole("auditor"));
        var stored = model.users().require("auditor-1");
        assertTrue(stored.hasAnyRole(java.util.List.of("auditor")));
        assertTrue(new ru.etu.mopis.auth.PasswordHasher(1_000)
                .verify("auditor-password".toCharArray(), stored.passwordHash().orElseThrow()));

        // процесс
        var machine = model.templates().requireForClass("component");
        assertTrue(machine.createRoles().contains("auditor"));
        assertTrue(machine.states().containsKey("audit"));
        assertEquals(java.util.Set.of("auditor"), machine.states().get("audit").roles());
    }

    @Test
    @DisplayName("E13: сохранённая конфигурация повторно открывается без изменений")
    void savedConfigReopensIdentically() throws IOException {
        Path project = tempDir.resolve("project2");
        Path config = project.resolve("config");
        TestHarness.copyStandardConfig(config);

        ConfigurationDraft draft = service().load(config);
        assertTrue(service().save(draft, config, project).saved());

        ConfigurationDraft again = service().load(config);
        Map<String, String> values = new LinkedHashMap<>();
        for (var object : again.getObjects()) {
            values.put(object.getId(), object.getClassId());
        }

        assertEquals(draft.getObjects().size(), values.size());
        assertEquals(2, again.getClasses().size());
        assertEquals(14, again.getProcess().getTransitions().size());
        assertTrue(again.getProcess().getExtra().isEmpty());
    }
}
