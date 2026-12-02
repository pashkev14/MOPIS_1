package ru.etu.mopis.configeditor.yaml;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import ru.etu.mopis.auth.PasswordHash;
import ru.etu.mopis.config.YamlScalars;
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
 * Запись черновика в четыре YAML-файла конфигурации.
 *
 * <p>Ключи идут в фиксированном порядке, порядок элементов списков сохраняется.
 * Опасные для YAML 1.1 строки цитируются через {@link YamlScalars}; {@code default}
 * пишется только при {@code hasDefault}, {@code password_hash} — только при заданном хеше;
 * неизвестные поля ({@code extra}) пишутся после известных с сохранением типа.
 * Якоря, алиасы и многострочные блоки не используются.</p>
 */
public final class DraftYamlWriter {

    private static final String INDENT = "  ";

    private static final java.util.Set<String> CLASS_KEYS =
            java.util.Set.of("id", "title", "parent", "parameters");
    private static final java.util.Set<String> PARAM_KEYS =
            java.util.Set.of("id", "title", "type", "min", "max", "default");
    private static final java.util.Set<String> OBJECT_KEYS =
            java.util.Set.of("id", "class");
    private static final java.util.Set<String> ROLE_KEYS = java.util.Set.of("id", "title");
    private static final java.util.Set<String> USER_KEYS =
            java.util.Set.of("id", "name", "roles", "password_hash");
    private static final java.util.Set<String> ACTION_KEYS = java.util.Set.of("id", "title");
    private static final java.util.Set<String> PREDICATE_KEYS =
            java.util.Set.of("id", "parameter", "class_id", "operator", "value");
    private static final java.util.Set<String> STATE_KEYS =
            java.util.Set.of("id", "title", "initial", "final", "roles");
    private static final java.util.Set<String> TRANSITION_KEYS =
            java.util.Set.of("from", "action", "to", "condition");
    private static final java.util.Set<String> PROCESS_KEYS = java.util.Set.of("process", "title",
            "class", "create_roles", "actions", "predicates", "states", "transitions");

    /** Записать все четыре файла в каталог (каталог создаётся при необходимости). */
    public void write(ConfigurationDraft draft, Path directory) {
        try {
            Files.createDirectories(directory);
            Files.writeString(directory.resolve(DraftYamlReader.CLASSES_FILE), classes(draft),
                    StandardCharsets.UTF_8);
            Files.writeString(directory.resolve(DraftYamlReader.OBJECTS_FILE), objects(draft),
                    StandardCharsets.UTF_8);
            Files.writeString(directory.resolve(DraftYamlReader.USERS_FILE), users(draft),
                    StandardCharsets.UTF_8);
            Files.writeString(directory.resolve(DraftYamlReader.PROCESS_FILE), process(draft),
                    StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DraftYamlException("не удалось записать конфигурацию в " + directory
                    + ": " + e.getMessage(), e);
        }
    }

    // ------------------------------------------------------------------ files

    String classes(ConfigurationDraft draft) {
        StringBuilder out = new StringBuilder();
        out.append("# Файл создан редактором конфигурации.\n");
        out.append("classes:");
        if (draft.getClasses().isEmpty()) {
            out.append(" []\n");
        } else {
            out.append('\n');
            for (ClassDraft element : draft.getClasses()) {
                out.append(INDENT).append("- id: ").append(YamlScalars.scalar(element.getId())).append('\n');
                out.append(INDENT).append(INDENT).append("title: ")
                        .append(YamlScalars.scalar(element.getTitle())).append('\n');
                element.getParentId().ifPresent(parent -> out.append(INDENT).append(INDENT)
                        .append("parent: ").append(YamlScalars.scalar(parent)).append('\n'));
                List<ParamDraft> params = element.getParameters();
                if (params.isEmpty()) {
                    out.append(INDENT).append(INDENT).append("parameters: []\n");
                } else {
                    out.append(INDENT).append(INDENT).append("parameters:\n");
                    for (ParamDraft param : params) {
                        writeParam(out, param);
                    }
                }
                writeExtra(out, element.getExtra(), 2, CLASS_KEYS);
            }
        }
        writeRootExtra(out, draft, DraftYamlReader.CLASSES_FILE);
        return out.toString();
    }

    private static void writeParam(StringBuilder out, ParamDraft param) {
        String base = INDENT.repeat(3);
        out.append(base).append("- id: ").append(YamlScalars.scalar(param.getId())).append('\n');
        out.append(base).append(INDENT).append("title: ")
                .append(YamlScalars.scalar(param.getTitle())).append('\n');
        out.append(base).append(INDENT).append("type: ")
                .append(YamlScalars.scalar(param.getType())).append('\n');
        if (param.getMin() != null) {
            out.append(base).append(INDENT).append("min: ")
                    .append(YamlScalars.scalar(numeric(param.getMin()))).append('\n');
        }
        if (param.getMax() != null) {
            out.append(base).append(INDENT).append("max: ")
                    .append(YamlScalars.scalar(numeric(param.getMax()))).append('\n');
        }
        if (param.isHasDefault()) {
            out.append(base).append(INDENT).append("default: ")
                    .append(scalarValue(param.getDefaultValue())).append('\n');
        }
        writeExtra(out, param.getExtra(), 3, PARAM_KEYS);
    }

    String objects(ConfigurationDraft draft) {
        StringBuilder out = new StringBuilder();
        out.append("# Файл создан редактором конфигурации.\n");
        out.append("objects:");
        if (draft.getObjects().isEmpty()) {
            out.append(" []\n");
        } else {
            out.append('\n');
            for (ObjectDraft element : draft.getObjects()) {
                out.append(INDENT).append("- id: ").append(YamlScalars.scalar(element.getId())).append('\n');
                out.append(INDENT).append(INDENT).append("class: ")
                        .append(YamlScalars.scalar(element.getClassId())).append('\n');
                Map<String, Object> values = element.getValues();
                if (values.isEmpty()) {
                    out.append(INDENT).append(INDENT).append("values: {}\n");
                } else {
                    out.append(INDENT).append(INDENT).append("values:\n");
                    values.forEach((param, value) -> out.append(INDENT.repeat(3))
                            .append(YamlScalars.key(param)).append(": ")
                            .append(scalarValue(value)).append('\n'));
                }
                writeExtra(out, element.getExtra(), 2, OBJECT_KEYS);
            }
        }
        writeRootExtra(out, draft, DraftYamlReader.OBJECTS_FILE);
        return out.toString();
    }

    String users(ConfigurationDraft draft) {
        StringBuilder out = new StringBuilder();
        out.append("# Файл создан редактором конфигурации. Пароли хранятся только как PHC-хеш.\n");
        out.append("roles:");
        if (draft.getRoles().isEmpty()) {
            out.append(" []\n");
        } else {
            out.append('\n');
            for (RoleDraft role : draft.getRoles()) {
                out.append(INDENT).append("- id: ").append(YamlScalars.scalar(role.getId())).append('\n');
                out.append(INDENT).append(INDENT).append("title: ")
                        .append(YamlScalars.scalar(role.getTitle())).append('\n');
                writeExtra(out, role.getExtra(), 2, ROLE_KEYS);
            }
        }

        out.append('\n').append("users:");
        if (draft.getUsers().isEmpty()) {
            out.append(" []\n");
        } else {
            out.append('\n');
            for (UserDraft user : draft.getUsers()) {
                out.append(INDENT).append("- id: ").append(YamlScalars.scalar(user.getId())).append('\n');
                out.append(INDENT).append(INDENT).append("name: ")
                        .append(YamlScalars.scalar(user.getName())).append('\n');
                out.append(INDENT).append(INDENT).append("roles: ")
                        .append(flowList(user.getRoles())).append('\n');
                // Хеш цитируется всегда: он похож на Base64 и не должен терять символы.
                user.getPasswordHash().map(PasswordHash::toPhc).ifPresent(phc ->
                        out.append(INDENT).append(INDENT).append("password_hash: ")
                                .append(YamlScalars.string(phc)).append('\n'));
                writeExtra(out, user.getExtra(), 2, USER_KEYS);
            }
        }
        writeRootExtra(out, draft, DraftYamlReader.USERS_FILE);
        return out.toString();
    }

    String process(ConfigurationDraft draft) {
        ProcessDraft process = draft.getProcess();
        StringBuilder out = new StringBuilder();
        out.append("# Файл создан редактором конфигурации.\n");
        out.append("process: ").append(YamlScalars.scalar(process.getProcessId())).append('\n');
        out.append("title: ").append(YamlScalars.scalar(process.getTitle())).append('\n');
        out.append("class: ").append(YamlScalars.scalar(process.getClassId())).append('\n');
        out.append("create_roles: ").append(flowList(process.getCreateRoles())).append('\n');

        out.append('\n').append("actions:");
        if (process.getActions().isEmpty()) {
            out.append(" []\n");
        } else {
            out.append('\n');
            for (ActionDraft action : process.getActions()) {
                out.append(INDENT).append("- id: ").append(YamlScalars.scalar(action.getId())).append('\n');
                out.append(INDENT).append(INDENT).append("title: ")
                        .append(YamlScalars.scalar(action.getTitle())).append('\n');
                writeExtra(out, action.getExtra(), 2, ACTION_KEYS);
            }
        }

        out.append('\n').append("predicates:");
        if (process.getPredicates().isEmpty()) {
            out.append(" []\n");
        } else {
            out.append('\n');
            for (PredicateDraft predicate : process.getPredicates()) {
                out.append(INDENT).append("- id: ")
                        .append(YamlScalars.scalar(predicate.getId())).append('\n');
                predicate.getParameter().ifPresent(parameter -> out.append(INDENT).append(INDENT)
                        .append("parameter: ").append(YamlScalars.scalar(parameter)).append('\n'));
                predicate.getClassId().ifPresent(classId -> out.append(INDENT).append(INDENT)
                        .append("class_id: ").append(YamlScalars.scalar(classId)).append('\n'));
                if (!predicate.getOperator().isBlank()) {
                    out.append(INDENT).append(INDENT).append("operator: ")
                            .append(YamlScalars.scalar(predicate.getOperator())).append('\n');
                }
                if (predicate.isHasValue()) {
                    out.append(INDENT).append(INDENT).append("value: ")
                            .append(scalarValue(predicate.getValue())).append('\n');
                }
                writeExtra(out, predicate.getExtra(), 2, PREDICATE_KEYS);
            }
        }

        out.append('\n').append("states:");
        if (process.getStates().isEmpty()) {
            out.append(" []\n");
        } else {
            out.append('\n');
            for (StateDraft state : process.getStates()) {
                out.append(INDENT).append("- id: ").append(YamlScalars.scalar(state.getId())).append('\n');
                out.append(INDENT).append(INDENT).append("title: ")
                        .append(YamlScalars.scalar(state.getTitle())).append('\n');
                if (state.isInitial()) {
                    out.append(INDENT).append(INDENT).append("initial: true\n");
                }
                if (state.isFinal()) {
                    out.append(INDENT).append(INDENT).append("final: true\n");
                }
                out.append(INDENT).append(INDENT).append("roles: ")
                        .append(flowList(state.getRoles())).append('\n');
                writeExtra(out, state.getExtra(), 2, STATE_KEYS);
            }
        }

        out.append('\n').append("transitions:");
        if (process.getTransitions().isEmpty()) {
            out.append(" []\n");
        } else {
            out.append('\n');
            for (TransitionDraft transition : process.getTransitions()) {
                out.append(INDENT).append("- from: ")
                        .append(YamlScalars.scalar(transition.getFrom())).append('\n');
                out.append(INDENT).append(INDENT).append("action: ")
                        .append(YamlScalars.scalar(transition.getAction())).append('\n');
                out.append(INDENT).append(INDENT).append("to: ")
                        .append(YamlScalars.scalar(transition.getTo())).append('\n');
                if (transition.hasCondition()) {
                    out.append(INDENT).append(INDENT).append("condition:\n");
                    for (List<PredicateRef> clause : transition.getCondition()) {
                        out.append(INDENT.repeat(3)).append("- [");
                        for (int i = 0; i < clause.size(); i++) {
                            if (i > 0) {
                                out.append(", ");
                            }
                            out.append(YamlScalars.scalar(clause.get(i).format()));
                        }
                        out.append("]\n");
                    }
                }
                writeExtra(out, transition.getExtra(), 2, TRANSITION_KEYS);
            }
        }
        writeExtra(out, process.getExtra(), 0, PROCESS_KEYS);
        return out.toString();
    }

    // ------------------------------------------------------------------ helpers

    private static String flowList(Iterable<String> values) {
        StringBuilder out = new StringBuilder("[");
        boolean first = true;
        for (String value : values) {
            if (!first) {
                out.append(", ");
            }
            out.append(YamlScalars.scalar(value));
            first = false;
        }
        return out.append(']').toString();
    }

    /**
     * Значение {@code default}/{@code value}/{@code extra}. Скаляры экранируются по типу,
     * вложенные списки и словари пишутся блочно.
     */
    private static String scalarValue(Object value) {
        return YamlScalars.scalar(value);
    }

    /** Числовая граница пишется числом, если разбирается, иначе строкой. */
    private static Object numeric(String text) {
        try {
            return new java.math.BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            return text;
        }
    }

    private static void writeExtra(StringBuilder out, Map<String, Object> extra, int level,
                                   java.util.Set<String> known) {
        if (extra == null || extra.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Object> entry : extra.entrySet()) {
            if (known.contains(entry.getKey())) {
                // Совпадающее с известным поле уже записано; дубликат сломал бы YAML.
                continue;
            }
            writeValue(out, INDENT.repeat(level) + YamlScalars.key(entry.getKey()) + ":",
                    entry.getValue(), level);
        }
    }

    private static void writeValue(StringBuilder out, String prefix, Object value, int level) {
        if (value instanceof Map<?, ?> map && !map.isEmpty()) {
            out.append(prefix).append('\n');
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                writeValue(out, INDENT.repeat(level + 1)
                        + YamlScalars.key(String.valueOf(entry.getKey())) + ":",
                        entry.getValue(), level + 1);
            }
            return;
        }
        if (value instanceof List<?> list && !list.isEmpty()) {
            out.append(prefix).append('\n');
            for (Object element : list) {
                writeValue(out, INDENT.repeat(level + 1) + "-", element, level + 1);
            }
            return;
        }
        if (value instanceof Map<?, ?>) {
            out.append(prefix).append(" {}\n");
            return;
        }
        if (value instanceof List<?>) {
            out.append(prefix).append(" []\n");
            return;
        }
        out.append(prefix).append(' ').append(YamlScalars.scalar(value)).append('\n');
    }

    private static void writeRootExtra(StringBuilder out, ConfigurationDraft draft, String fileName) {
        String prefix = fileName + "/";
        Map<String, Object> extra = new java.util.LinkedHashMap<>();
        draft.getExtra().forEach((key, value) -> {
            if (key.startsWith(prefix)) {
                extra.put(key.substring(prefix.length()), value);
            }
        });
        writeExtra(out, extra, 0, java.util.Set.of());
    }
}
