package ru.etu.mopis.configeditor.yaml;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.etu.mopis.auth.PasswordHasher;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.support.TestHarness;

@DisplayName("E2: чтение YAML в черновик")
class DraftYamlReaderTest {

    @TempDir
    Path tempDir;

    private Path write(String name, String content) throws IOException {
        Path file = tempDir.resolve(name);
        TestHarness.write(file, content);
        return file;
    }

    private void writeMinimal() throws IOException {
        write("classes.yaml", """
                classes:
                  - id: c1
                    title: Класс
                    parameters:
                      - id: p1
                        title: Параметр
                        type: string
                """);
        write("objects.yaml", "objects: []\n");
        write("users.yaml", """
                roles:
                  - id: r1
                    title: Роль
                users:
                  - id: u1
                    name: Пользователь
                    roles: [r1]
                """);
        write("process.yaml", """
                process: p
                title: P
                class: c1
                create_roles: [r1]
                actions: []
                predicates: []
                states:
                  - id: s1
                    title: S1
                    initial: true
                    roles: [r1]
                transitions: []
                """);
    }

    @Test
    @DisplayName("E2: стандартная конфигурация читается целиком")
    void readsStandardConfiguration() {
        ConfigurationDraft draft = new DraftYamlReader().read(Path.of("config"));

        assertEquals(2, draft.getClasses().size());
        assertEquals(6, draft.getObjects().size());
        assertEquals(5, draft.getRoles().size());
        assertEquals(5, draft.getUsers().size());
        assertEquals(14, draft.getProcess().getActions().size());
        assertEquals(9, draft.getProcess().getStates().size());
        assertEquals(14, draft.getProcess().getTransitions().size());
    }

    @Test
    @DisplayName("E2: default: null отличается от отсутствия default")
    void nullDefaultIsDistinguishable() throws IOException {
        write("classes.yaml", """
                classes:
                  - id: c1
                    title: Класс
                    parameters:
                      - id: withNull
                        title: A
                        type: string
                        default: null
                      - id: withoutDefault
                        title: B
                        type: string
                """);
        write("objects.yaml", "objects: []\n");
        write("users.yaml", "roles:\n  - id: r1\n    title: R\nusers: []\n");
        write("process.yaml", """
                process: p
                title: P
                class: c1
                create_roles: [r1]
                states:
                  - id: s1
                    title: S1
                    initial: true
                    roles: [r1]
                """);

        ConfigurationDraft draft = new DraftYamlReader().read(tempDir);
        var params = draft.getClasses().getFirst().getParameters();

        assertTrue(params.get(0).isHasDefault());
        assertNull(params.get(0).getDefaultValue());
        assertFalse(params.get(1).isHasDefault());
    }

    @Test
    @DisplayName("E2: неизвестные поля попадают в extra каждого узла")
    void unknownFieldsGoToExtra() throws IOException {
        write("classes.yaml", """
                future: 42
                classes:
                  - id: c1
                    title: Класс
                    owner: someone
                    parameters:
                      - id: p1
                        title: P
                        type: string
                        units: kg
                """);
        write("objects.yaml", """
                objects:
                  - id: o1
                    class: c1
                    tag: t
                """);
        write("users.yaml", """
                roles:
                  - id: r1
                    title: R
                    color: red
                users:
                  - id: u1
                    name: U
                    roles: [r1]
                    note: n
                """);
        write("process.yaml", """
                process: p
                title: P
                class: c1
                create_roles: [r1]
                priority: high
                actions:
                  - id: a1
                    title: A
                    icon: i
                states:
                  - id: s1
                    title: S1
                    initial: true
                    roles: [r1]
                    color: blue
                """);

        ConfigurationDraft draft = new DraftYamlReader().read(tempDir);

        assertEquals(42L, draft.getExtra().get("classes.yaml/future"));        assertEquals("someone", draft.getClasses().getFirst().getExtra().get("owner"));
        assertEquals("kg", draft.getClasses().getFirst().getParameters().getFirst()
                .getExtra().get("units"));
        assertEquals("t", draft.getObjects().getFirst().getExtra().get("tag"));
        assertEquals("red", draft.getRoles().getFirst().getExtra().get("color"));
        assertEquals("n", draft.getUsers().getFirst().getExtra().get("note"));
        // В process.yaml верхний уровень — сам шаблон, поэтому его неизвестные поля в process.extra.
        assertEquals("high", draft.getProcess().getExtra().get("priority"));
        assertEquals("i", draft.getProcess().getActions().getFirst().getExtra().get("icon"));
        assertEquals("blue", draft.getProcess().getStates().getFirst().getExtra().get("color"));
    }

    @Test
    @DisplayName("E2: условие ДНФ читается с отрицанием и без")
    void readsDnfCondition() throws IOException {
        writeMinimal();
        write("process.yaml", """
                process: p
                title: P
                class: c1
                create_roles: [r1]
                predicates:
                  - id: pa
                    parameter: p1
                    operator: filled
                  - id: pb
                    parameter: p1
                    operator: '='
                    value: "yes"
                states:
                  - id: s1
                    title: S1
                    initial: true
                    roles: [r1]
                  - id: s2
                    title: S2
                    roles: [r1]
                transitions:
                  - from: s1
                    action: go
                    to: s2
                    condition:
                      - [pa, "not pb"]
                """);
        write("process.yaml", Files.readString(tempDir.resolve("process.yaml"))
                .replace("actions: []", "actions:\n  - id: go\n    title: Go"));

        ConfigurationDraft draft = new DraftYamlReader().read(tempDir);
        var transition = draft.getProcess().getTransitions().getFirst();

        assertEquals(1, transition.getCondition().size());
        assertEquals("pa", transition.getCondition().getFirst().get(0).id());
        assertEquals("pb", transition.getCondition().getFirst().get(1).id());
        assertTrue(transition.getCondition().getFirst().get(1).negated());
    }

    @Test
    @DisplayName("E2: отсутствующий файл даёт ошибку с путём")
    void missingFileFails() {
        DraftYamlException error = assertThrows(DraftYamlException.class,
                () -> new DraftYamlReader().read(tempDir));
        assertTrue(error.getMessage().contains("classes.yaml"));
    }

    @Test
    @DisplayName("E2: дубликат ключа отклоняется")
    void duplicateKeyFails() throws IOException {
        write("classes.yaml", """
                classes:
                  - id: c1
                    id: c2
                """);
        assertThrows(DraftYamlException.class, () -> new DraftYamlReader().read(tempDir));
    }

    @Test
    @DisplayName("E2: неверный PHC-хеш даёт ошибку с путём до поля")
    void invalidPasswordHashFails() throws IOException {
        writeMinimal();
        write("users.yaml", """
                roles:
                  - id: r1
                    title: R
                users:
                  - id: u1
                    name: U
                    roles: [r1]
                    password_hash: "not-a-phc"
                """);

        DraftYamlException error = assertThrows(DraftYamlException.class,
                () -> new DraftYamlReader().read(tempDir));
        assertTrue(error.getMessage().contains("users[0].password_hash"));
    }

    @Test
    @DisplayName("E2: корректный PHC-хеш читается в PasswordHash")
    void readsPasswordHash() throws IOException {
        writeMinimal();
        String phc = new PasswordHasher(1_000).hash("secret-password".toCharArray()).toPhc();
        write("users.yaml", """
                roles:
                  - id: r1
                    title: R
                users:
                  - id: u1
                    name: U
                    roles: [r1]
                    password_hash: "%s"
                """.formatted(phc));

        ConfigurationDraft draft = new DraftYamlReader().read(tempDir);

        assertEquals(phc, draft.getUsers().getFirst().getPasswordHash().orElseThrow().toPhc());
    }

    @Test
    @DisplayName("E2: порядок элементов и значения scalars сохраняются")
    void preservesOrderAndTypes() throws IOException {
        write("classes.yaml", """
                classes:
                  - id: z
                    title: Z
                  - id: a
                    title: A
                """);
        write("objects.yaml", """
                objects:
                  - id: second
                    class: a
                    values:
                      empty: ""
                      yesString: "yes"
                      number: 7
                      decimal: 1.50
                      explicitNull: null
                """);
        write("users.yaml", "roles:\n  - id: r1\n    title: R\nusers: []\n");
        write("process.yaml", """
                process: p
                title: P
                class: a
                create_roles: [r1]
                states:
                  - id: s1
                    title: S1
                    initial: true
                    roles: [r1]
                """);

        ConfigurationDraft draft = new DraftYamlReader().read(tempDir);
        var values = draft.getObjects().getFirst().getValues();

        assertEquals("z", draft.getClasses().get(0).getId());
        assertEquals("a", draft.getClasses().get(1).getId());
        assertEquals("", values.get("empty"));
        assertEquals("yes", values.get("yesString"));
        assertEquals(7L, values.get("number"));
        assertEquals(new java.math.BigDecimal("1.50"), values.get("decimal"));
        assertTrue(values.containsKey("explicitNull"));
        assertNull(values.get("explicitNull"));
    }

    @Test
    @DisplayName("E2: список предикатов и действий читается с extra")
    void readsActionsAndPredicates() throws IOException {
        writeMinimal();
        write("process.yaml", """
                process: p
                title: P
                class: c1
                create_roles: [r1]
                actions:
                  - id: go
                    title: Go
                predicates:
                  - id: byClass
                    class_id: c1
                  - id: byParam
                    parameter: p1
                    operator: '>='
                    value: 2
                states:
                  - id: s1
                    title: S1
                    initial: true
                    roles: [r1]
                """);

        ConfigurationDraft draft = new DraftYamlReader().read(tempDir);

        assertEquals("c1", draft.getProcess().getPredicates().get(0).getClassId().orElseThrow());
        assertEquals("p1", draft.getProcess().getPredicates().get(1).getParameter().orElseThrow());
        assertEquals(">=", draft.getProcess().getPredicates().get(1).getOperator());
        assertEquals(2L, draft.getProcess().getPredicates().get(1).getValue());
        assertTrue(draft.getProcess().getPredicates().get(1).isHasValue());
    }

    @Test
    @DisplayName("E2: файлы demo.yaml не читаются")
    void demoFileIsIgnored() throws IOException {
        writeMinimal();
        write("demo.yaml", "commands:\n  - {type: start}\n");
        List<String> files = DraftYamlReader.FILES;

        assertFalse(files.contains("demo.yaml"));
        ConfigurationDraft draft = new DraftYamlReader().read(tempDir);
        assertTrue(draft.getExtra().isEmpty());
        assertTrue(draft.getProcess().getExtra().isEmpty());
    }
}
