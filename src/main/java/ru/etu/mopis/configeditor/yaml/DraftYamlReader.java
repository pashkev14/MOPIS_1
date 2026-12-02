package ru.etu.mopis.configeditor.yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import ru.etu.mopis.auth.AuthException;
import ru.etu.mopis.auth.PasswordHash;
import ru.etu.mopis.configeditor.draft.ActionDraft;
import ru.etu.mopis.configeditor.draft.ClassDraft;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.ObjectDraft;
import ru.etu.mopis.configeditor.draft.ParamDraft;
import ru.etu.mopis.configeditor.draft.PredicateDraft;
import ru.etu.mopis.configeditor.draft.PredicateRef;
import ru.etu.mopis.configeditor.draft.ProcessDraft;
import ru.etu.mopis.configeditor.draft.RoleDraft;
import ru.etu.mopis.configeditor.draft.StateDraft;
import ru.etu.mopis.configeditor.draft.TransitionDraft;
import ru.etu.mopis.configeditor.draft.UserDraft;

/**
 * Чтение четырёх YAML-файлов конфигурации в изменяемый черновик.
 *
 * <p>Порядок элементов сохраняется, {@code null} и отсутствие поля различаются,
 * а неизвестные ключи попадают в {@code extra} соответствующего узла. Ошибки содержат
 * путь до поля ({@code users[1].roles[0]}). {@code demo.yaml} не читается.</p>
 */
public final class DraftYamlReader {

    /** Имя файла с классами. */
    public static final String CLASSES_FILE = "classes.yaml";
    /** Имя файла с объектами. */
    public static final String OBJECTS_FILE = "objects.yaml";
    /** Имя файла с ролями и пользователями. */
    public static final String USERS_FILE = "users.yaml";
    /** Имя файла с шаблоном процесса. */
    public static final String PROCESS_FILE = "process.yaml";

    /** Все четыре обязательных файла в фиксированном порядке. */
    public static final List<String> FILES = List.of(CLASSES_FILE, OBJECTS_FILE, USERS_FILE, PROCESS_FILE);

    private static final Set<String> CLASSES_ROOT = Set.of("classes");
    private static final Set<String> OBJECTS_ROOT = Set.of("objects");
    private static final Set<String> USERS_ROOT = Set.of("roles", "users");
    private static final Set<String> CLASS_KEYS = Set.of("id", "title", "parent", "parameters");
    private static final Set<String> PARAM_KEYS = Set.of("id", "title", "type", "min", "max", "default");
    private static final Set<String> OBJECT_KEYS = Set.of("id", "class", "values");
    private static final Set<String> ROLE_KEYS = Set.of("id", "title");
    private static final Set<String> USER_KEYS = Set.of("id", "name", "roles", "password_hash");
    private static final Set<String> ACTION_KEYS = Set.of("id", "title");
    private static final Set<String> PREDICATE_KEYS =
            Set.of("id", "parameter", "class_id", "operator", "value");
    private static final Set<String> STATE_KEYS = Set.of("id", "title", "initial", "final", "roles");
    private static final Set<String> TRANSITION_KEYS = Set.of("from", "action", "to", "condition");
    private static final Set<String> PROCESS_KEYS = Set.of("process", "title", "class", "create_roles",
            "actions", "predicates", "states", "transitions");

    private final ObjectMapper yaml;

    public DraftYamlReader() {
        // Строгая проверка дубликатов ключей ловит опечатку до валидатора.
        this.yaml = new ObjectMapper(YAMLFactory.builder()
                .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
                .build())
                // Точные десятичные значения: 1.50 не должно превращаться в 1.5.
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
        this.yaml.setNodeFactory(
                com.fasterxml.jackson.databind.node.JsonNodeFactory.withExactBigDecimals(true));
    }

    /**
     * Прочитать каталог конфигурации.
     *
     * @throws DraftYamlException если файл отсутствует или содержит синтаксическую ошибку
     */
    public ConfigurationDraft read(Path configDir) {
        if (configDir == null || !Files.isDirectory(configDir)) {
            throw new DraftYamlException("каталог конфигурации не найден: " + configDir);
        }
        ConfigurationDraft draft = new ConfigurationDraft();
        readClasses(configDir.resolve(CLASSES_FILE), draft);
        readObjects(configDir.resolve(OBJECTS_FILE), draft);
        readUsers(configDir.resolve(USERS_FILE), draft);
        readProcess(configDir.resolve(PROCESS_FILE), draft);
        return draft;
    }

    // ------------------------------------------------------------------ classes

    private void readClasses(Path file, ConfigurationDraft draft) {
        JsonNode root = readTree(file);
        copyRootExtra(root, CLASSES_FILE, CLASSES_ROOT, draft);
        int index = 0;
        for (JsonNode node : DraftNodes.array(root, "classes")) {
            String path = "classes[" + index++ + "]";
            ClassDraft classDraft = new ClassDraft(
                    DraftNodes.text(node, "id"),
                    DraftNodes.text(node, "title"),
                    DraftNodes.present(node, "parent") ? DraftNodes.text(node, "parent") : null);
            classDraft.getExtra().putAll(DraftNodes.extra(node, CLASS_KEYS));

            int paramIndex = 0;
            for (JsonNode paramNode : DraftNodes.array(node, "parameters")) {
                String paramPath = path + ".parameters[" + paramIndex++ + "]";
                if (!paramNode.isObject()) {
                    throw new DraftYamlException(file + ": " + paramPath + " должен быть словарём");
                }
                classDraft.addParameter(readParam(paramNode, paramPath));
            }
            draft.getClasses().add(classDraft);
        }
    }

    private ParamDraft readParam(JsonNode node, String path) {
        ParamDraft param = new ParamDraft(
                DraftNodes.text(node, "id"),
                DraftNodes.text(node, "title"),
                DraftNodes.text(node, "type"));
        param.setMin(DraftNodes.present(node, "min") ? node.get("min").asText() : null);
        param.setMax(DraftNodes.present(node, "max") ? node.get("max").asText() : null);
        if (node.has("default")) {
            // Присутствие ключа (даже со значением null) означает «default задан».
            param.withDefault(DraftNodes.toJava(node.get("default")));
        }
        param.getExtra().putAll(DraftNodes.extra(node, PARAM_KEYS));
        if (param.getId().isBlank()) {
            throw new DraftYamlException("параметр " + path + " без id");
        }
        return param;
    }

    // ------------------------------------------------------------------ objects

    private void readObjects(Path file, ConfigurationDraft draft) {
        JsonNode root = readTree(file);
        copyRootExtra(root, OBJECTS_FILE, OBJECTS_ROOT, draft);
        int index = 0;
        for (JsonNode node : DraftNodes.array(root, "objects")) {
            String path = "objects[" + index++ + "]";
            ObjectDraft object = new ObjectDraft(
                    DraftNodes.text(node, "id"),
                    DraftNodes.text(node, "class"));
            JsonNode values = node.get("values");
            if (values != null && !values.isNull()) {
                if (!values.isObject()) {
                    throw new DraftYamlException(file + ": " + path + ".values должен быть словарём");
                }
                values.fields().forEachRemaining(entry ->
                        object.putValue(entry.getKey(), DraftNodes.toJava(entry.getValue())));
            }
            object.getExtra().putAll(DraftNodes.extra(node, OBJECT_KEYS));
            draft.getObjects().add(object);
        }
    }

    // ------------------------------------------------------------------ users

    private void readUsers(Path file, ConfigurationDraft draft) {
        JsonNode root = readTree(file);
        copyRootExtra(root, USERS_FILE, USERS_ROOT, draft);

        for (JsonNode node : DraftNodes.array(root, "roles")) {
            RoleDraft role = new RoleDraft(
                    DraftNodes.text(node, "id"),
                    DraftNodes.text(node, "title"));
            role.getExtra().putAll(DraftNodes.extra(node, ROLE_KEYS));
            draft.getRoles().add(role);
        }

        int userIndex = 0;
        for (JsonNode node : DraftNodes.array(root, "users")) {
            String path = "users[" + userIndex++ + "]";
            UserDraft user = new UserDraft(
                    DraftNodes.text(node, "id"),
                    DraftNodes.text(node, "name"));
            user.setRoles(DraftNodes.stringList(node, "roles"));
            readPasswordHash(file, user, node, path);
            user.getExtra().putAll(DraftNodes.extra(node, USER_KEYS));
            draft.getUsers().add(user);
        }
    }

    private void readPasswordHash(Path file, UserDraft user, JsonNode node, String path) {
        if (!DraftNodes.present(node, "password_hash")) {
            return;
        }
        String phc = node.get("password_hash").asText();
        try {
            user.setPasswordHash(PasswordHash.parse(phc));
        } catch (AuthException e) {
            throw new DraftYamlException(file + ": " + path
                    + ".password_hash неверного формата: " + e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------------ process

    private void readProcess(Path file, ConfigurationDraft draft) {
        JsonNode root = readTree(file);

        ProcessDraft process = new ProcessDraft();
        // В process.yaml верхний уровень и есть шаблон, поэтому неизвестные ключи — его extra.
        process.getExtra().putAll(DraftNodes.extra(root, PROCESS_KEYS));
        process.setProcessId(DraftNodes.text(root, "process"));
        process.setTitle(DraftNodes.text(root, "title"));
        process.setClassId(DraftNodes.text(root, "class"));
        process.setCreateRoles(DraftNodes.stringList(root, "create_roles"));

        for (JsonNode node : DraftNodes.array(root, "actions")) {
            ActionDraft action = new ActionDraft(
                    DraftNodes.text(node, "id"),
                    DraftNodes.text(node, "title"));
            action.getExtra().putAll(DraftNodes.extra(node, ACTION_KEYS));
            process.getActions().add(action);
        }

        for (JsonNode node : DraftNodes.array(root, "predicates")) {
            PredicateDraft predicate = new PredicateDraft(DraftNodes.text(node, "id"));
            if (DraftNodes.present(node, "parameter")) {
                predicate.setParameter(DraftNodes.text(node, "parameter"));
            } else if (DraftNodes.present(node, "class_id")) {
                predicate.setClassId(DraftNodes.text(node, "class_id"));
            }
            predicate.setOperator(DraftNodes.text(node, "operator", "filled"));
            if (DraftNodes.present(node, "value")) {
                predicate.setValue(DraftNodes.toJava(node.get("value")));
            }
            predicate.getExtra().putAll(DraftNodes.extra(node, PREDICATE_KEYS));
            process.getPredicates().add(predicate);
        }

        for (JsonNode node : DraftNodes.array(root, "states")) {
            StateDraft state = new StateDraft(
                    DraftNodes.text(node, "id"),
                    DraftNodes.text(node, "title"));
            state.setInitial(DraftNodes.bool(node, "initial"));
            state.setFinal(DraftNodes.bool(node, "final"));
            state.setRoles(DraftNodes.stringList(node, "roles"));
            state.getExtra().putAll(DraftNodes.extra(node, STATE_KEYS));
            process.getStates().add(state);
        }

        int index = 0;
        for (JsonNode node : DraftNodes.array(root, "transitions")) {
            String path = "transitions[" + index++ + "]";
            TransitionDraft transition = new TransitionDraft(
                    DraftNodes.text(node, "from"),
                    DraftNodes.text(node, "action"),
                    DraftNodes.text(node, "to"));
            readCondition(file, node, path, transition);
            transition.getExtra().putAll(DraftNodes.extra(node, TRANSITION_KEYS));
            process.getTransitions().add(transition);
        }

        draft.setProcess(process);
    }

    private void readCondition(Path file, JsonNode node, String path, TransitionDraft transition) {
        JsonNode condition = node.get("condition");
        if (condition == null || condition.isNull()) {
            return;
        }
        if (!condition.isArray()) {
            throw new DraftYamlException(file + ": " + path
                    + ".condition должен быть списком дизъюнктов");
        }
        int clauseIndex = 0;
        for (JsonNode clause : condition) {
            String clausePath = path + ".condition[" + clauseIndex++ + "]";
            if (clause.isTextual()) {
                transition.getCondition().add(new java.util.ArrayList<>(List.of(
                        PredicateRef.parse(clause.asText()))));
                continue;
            }
            if (!clause.isArray()) {
                throw new DraftYamlException(file + ": " + clausePath
                        + " должен быть списком предикатов");
            }
            var refs = transition.addClause();
            for (JsonNode element : clause) {
                if (!element.isTextual()) {
                    throw new DraftYamlException(file + ": " + clausePath
                            + " должен содержать идентификаторы предикатов");
                }
                refs.add(PredicateRef.parse(element.asText()));
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void copyRootExtra(JsonNode root, String fileName, Set<String> known,
                                      ConfigurationDraft draft) {
        DraftNodes.extra(root, known).forEach((key, value) ->
                draft.getExtra().put(fileName + "/" + key, value));
    }

    private JsonNode readTree(Path file) {
        if (!Files.isRegularFile(file)) {
            throw new DraftYamlException("файл конфигурации не найден: " + file);
        }
        try (InputStream in = Files.newInputStream(file)) {
            JsonNode root = yaml.readTree(in);
            if (root == null || root.isNull() || root.isMissingNode()) {
                throw new DraftYamlException("пустой файл конфигурации: " + file);
            }
            if (!root.isObject()) {
                throw new DraftYamlException("ожидался словарь верхнего уровня: " + file);
            }
            return root;
        } catch (DraftYamlException e) {
            throw e;
        } catch (IOException e) {
            throw new DraftYamlException("не удалось прочитать " + file + ": " + e.getMessage(), e);
        }
    }
}
