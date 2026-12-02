package ru.etu.mopis.configeditor.yaml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.ObjectDraft;
import ru.etu.mopis.configeditor.support.DraftFixtures;

@DisplayName("E3: запись YAML из черновика")
class DraftYamlWriterTest {

    @TempDir
    Path tempDir;

    private final ObjectMapper yaml = new ObjectMapper(new YAMLFactory());

    @Test
    @DisplayName("E3: yes/no/on/off, числа-строки, пустые строки и null цитируются")
    void ambiguousValuesAreQuoted() throws IOException {
        ConfigurationDraft draft = DraftFixtures.minimal();
        ObjectDraft object = draft.getObjects().getFirst();
        object.putValue("code", "yes");
        object.putValue("weight", 1.5);
        object.putValue("extraNull", null);

        new DraftYamlWriter().write(draft, tempDir);
        String objects = Files.readString(tempDir.resolve("objects.yaml"));

        assertTrue(objects.contains("\"yes\""), "строка yes должна быть в кавычках: " + objects);
        assertTrue(objects.contains("\"extraNull\": null"));
        assertEquals("yes", yaml.readTree(objects).get("objects").get(0)
                .get("values").get("code").asText());
        assertTrue(yaml.readTree(objects).get("objects").get(0)
                .get("values").get("extraNull").isNull());
    }

    @Test
    @DisplayName("E3: default пишется только при hasDefault, null сохраняется")
    void defaultNullIsWritten() throws IOException {
        ConfigurationDraft draft = DraftFixtures.minimal();
        var param = draft.getClasses().getFirst().getParameters().get(1);
        param.withDefault(null);

        new DraftYamlWriter().write(draft, tempDir);
        String classes = Files.readString(tempDir.resolve("classes.yaml"));

        assertTrue(classes.contains("default: null"));
        var parsed = yaml.readTree(classes).get("classes").get(0).get("parameters").get(1);
        assertTrue(parsed.has("default"));
        assertTrue(parsed.get("default").isNull());
    }

    @Test
    @DisplayName("E3: password_hash пишется только при заданном хеше и всегда в кавычках")
    void passwordHashIsWrittenQuoted() throws IOException {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getUsers().getFirst().setPasswordHash(new ru.etu.mopis.auth.PasswordHasher(1_000)
                .hash("secret-password".toCharArray()));

        new DraftYamlWriter().write(draft, tempDir);
        String users = Files.readString(tempDir.resolve("users.yaml"));

        assertTrue(users.contains("password_hash: \"pbkdf2-sha256$"));
    }

    @Test
    @DisplayName("E3: без пароля строка password_hash отсутствует")
    void noPasswordNoKey() throws IOException {
        new DraftYamlWriter().write(DraftFixtures.minimal(), tempDir);
        String users = Files.readString(tempDir.resolve("users.yaml"));

        assertTrue(!users.contains("password_hash"));
    }

    @Test
    @DisplayName("E3: extra пишется после известных полей, включая вложенные структуры")
    void extraIsWrittenLast() throws IOException {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getClasses().getFirst().getExtra().put("owner", "team");
        draft.getClasses().getFirst().getExtra().put("nested",
                Map.of("a", 1L, "b", java.util.List.of("x", "y")));

        new DraftYamlWriter().write(draft, tempDir);
        String classes = Files.readString(tempDir.resolve("classes.yaml"));
        var classNode = yaml.readTree(classes).get("classes").get(0);

        assertTrue(classes.indexOf("owner") > classes.indexOf("parameters"));
        assertEquals("team", classNode.get("owner").asText());
        assertEquals(1L, classNode.get("nested").get("a").asLong());
        assertEquals("x", classNode.get("nested").get("b").get(0).asText());
    }

    @Test
    @DisplayName("E3: ключи идут в фиксированном порядке")
    void keysOrder() throws IOException {
        new DraftYamlWriter().write(DraftFixtures.minimal(), tempDir);
        String process = Files.readString(tempDir.resolve("process.yaml"));

        int processIndex = process.indexOf("process:");
        int titleIndex = process.indexOf("title:");
        int classIndex = process.indexOf("class:");
        int rolesIndex = process.indexOf("create_roles:");
        int actionsIndex = process.indexOf("actions:");
        int predicatesIndex = process.indexOf("predicates:");
        int statesIndex = process.indexOf("states:");
        int transitionsIndex = process.indexOf("transitions:");

        assertTrue(processIndex < titleIndex);
        assertTrue(titleIndex < classIndex);
        assertTrue(classIndex < rolesIndex);
        assertTrue(rolesIndex < actionsIndex);
        assertTrue(actionsIndex < predicatesIndex);
        assertTrue(predicatesIndex < statesIndex);
        assertTrue(statesIndex < transitionsIndex);
    }

    @Test
    @DisplayName("E3: ДНФ пишется с not и читается обратно")
    void dnfIsWritten() throws IOException {
        new DraftYamlWriter().write(DraftFixtures.minimal(), tempDir);
        String process = Files.readString(tempDir.resolve("process.yaml"));

        assertTrue(process.contains("condition:"));
        var condition = yaml.readTree(process).get("transitions").get(0).get("condition");
        assertEquals("code_filled", condition.get(0).get(0).asText());
        assertEquals("not weight_range", condition.get(1).get(0).asText());
    }

    @Test
    @DisplayName("E3: writer требует каталог и создаёт его")
    void createsDirectory() {
        Path nested = tempDir.resolve("a/b/c");
        new DraftYamlWriter().write(DraftFixtures.minimal(), nested);

        assertTrue(Files.isRegularFile(nested.resolve("classes.yaml")));
        assertTrue(Files.isRegularFile(nested.resolve("objects.yaml")));
        assertTrue(Files.isRegularFile(nested.resolve("users.yaml")));
        assertTrue(Files.isRegularFile(nested.resolve("process.yaml")));
    }

    @Test
    @DisplayName("E3: пустые списки пишутся как []")
    void emptyLists() throws IOException {
        ConfigurationDraft draft = new ConfigurationDraft();
        new DraftYamlWriter().write(draft, tempDir);

        assertTrue(Files.readString(tempDir.resolve("classes.yaml")).contains("classes: []"));
        assertTrue(Files.readString(tempDir.resolve("objects.yaml")).contains("objects: []"));
        assertTrue(Files.readString(tempDir.resolve("users.yaml")).contains("roles: []"));
        assertTrue(Files.readString(tempDir.resolve("process.yaml")).contains("actions: []"));
    }

    @Test
    @DisplayName("E3: YAML-1.1 booleans в строковых полях остаются строками после чтения")
    void booleanLikeStringsSurvive() throws IOException {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getClasses().getFirst().getParameters().getFirst().setTitle("on");

        new DraftYamlWriter().write(draft, tempDir);
        ConfigurationDraft reread = new DraftYamlReader().read(tempDir);

        assertEquals("on", reread.getClasses().getFirst().getParameters().getFirst().getTitle());
    }

    @Test
    @DisplayName("E3: известное поле в extra не дублируется при записи")
    void extraDoesNotDuplicateKnownKeys() throws IOException {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getClasses().getFirst().getExtra().put("title", "duplicate");

        // writer пропускает совпадающий с известным ключ, поэтому YAML остаётся валидным.
        new DraftYamlWriter().write(draft, tempDir);
        ConfigurationDraft reread = new DraftYamlReader().read(tempDir);
        assertEquals("Базовый", reread.getClasses().getFirst().getTitle());
    }

    @Test
    @DisplayName("E3: ошибка записи сообщает каталог")
    void writeErrorMentionsDirectory() throws IOException {
        Path file = tempDir.resolve("not-a-directory");
        Files.writeString(file, "x");

        DraftYamlException error = assertThrows(DraftYamlException.class,
                () -> new DraftYamlWriter().write(DraftFixtures.minimal(), file));
        assertTrue(error.getMessage().contains("not-a-directory"));
    }
}
