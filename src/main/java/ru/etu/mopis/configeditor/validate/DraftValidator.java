package ru.etu.mopis.configeditor.validate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import ru.etu.mopis.auth.AuthException;
import ru.etu.mopis.auth.PasswordHash;
import ru.etu.mopis.config.YamlScalars;
import ru.etu.mopis.configeditor.draft.ActionDraft;
import ru.etu.mopis.configeditor.draft.ClassDraft;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.DraftGraph;
import ru.etu.mopis.configeditor.draft.ObjectDraft;
import ru.etu.mopis.configeditor.draft.ParamDraft;
import ru.etu.mopis.configeditor.draft.PredicateDraft;
import ru.etu.mopis.configeditor.draft.PredicateRef;
import ru.etu.mopis.configeditor.draft.ProcessDraft;
import ru.etu.mopis.configeditor.draft.RoleDraft;
import ru.etu.mopis.configeditor.draft.StateDraft;
import ru.etu.mopis.configeditor.draft.TransitionDraft;
import ru.etu.mopis.configeditor.draft.UserDraft;
import ru.etu.mopis.configeditor.validate.ValidationIssue.Tab;
import ru.etu.mopis.type.Param;
import ru.etu.mopis.type.ParamType;

/**
 * Структурная и семантическая проверка черновика конфигурации.
 *
 * <p>Возвращает список {@link ValidationIssue}: ошибки блокируют сохранение, предупреждения —
 * нет. Каждое замечание содержит путь до поля в YAML и вкладку/поле редактора, поэтому
 * панель проверки умеет перейти к нарушению. Правила — {@code docs/spec.md} §15.3.</p>
 */
public final class DraftValidator {

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private static final Set<String> OPERATORS =
            Set.of("filled", "in_range", "=", "!=", "<", "<=", ">", ">=");

    /** Минимальная длина нового пароля (проверяется до хеширования). */
    public static final int MIN_PASSWORD_LENGTH = 8;

    private final List<ValidationIssue> issues = new ArrayList<>();

    /** Проверить черновик; список замечаний в порядке обнаружения. */
    public List<ValidationIssue> validate(ConfigurationDraft draft) {
        issues.clear();
        if (draft == null) {
            error(Tab.ROOT, "", "", "черновик не задан");
            return result();
        }
        DraftGraph graph = new DraftGraph(draft.getClasses());
        validateClasses(draft, graph);
        validateObjects(draft, graph);
        validateUsers(draft);
        validateProcess(draft, graph);
        validateExtra(draft);
        return result();
    }

    /** Истинно, если ошибок нет (предупреждения не мешают сохранению). */
    public boolean isValid(ConfigurationDraft draft) {
        return validate(draft).stream().noneMatch(ValidationIssue::isError);
    }

    /** Только ошибки. */
    public List<ValidationIssue> errors(ConfigurationDraft draft) {
        return validate(draft).stream().filter(ValidationIssue::isError).toList();
    }

    // ------------------------------------------------------------------ classes

    private void validateClasses(ConfigurationDraft draft, DraftGraph graph) {
        Set<String> seen = new LinkedHashSet<>();
        for (int i = 0; i < draft.getClasses().size(); i++) {
            ClassDraft classDraft = draft.getClasses().get(i);
            String path = "classes[" + i + "]";
            requireId(classDraft.getId(), path + ".id", Tab.CLASSES);
            requireTitle(classDraft.getTitle(), path + ".title", Tab.CLASSES);
            if (!seen.add(classDraft.getId())) {
                error(Tab.CLASSES, path + ".id", "id", "дублирующийся id класса: " + classDraft.getId());
            }
            validateParent(graph, classDraft, path);
            validateParams(graph, classDraft, path);
        }
        if (draft.getClasses().isEmpty()) {
            error(Tab.CLASSES, "classes", "classes", "не описано ни одного класса");
        }
    }

    private void validateParent(DraftGraph graph, ClassDraft classDraft, String path) {
        Optional<String> parentId = classDraft.getParentId();
        if (parentId.isEmpty()) {
            return;
        }
        String parent = parentId.get();
        if (parent.equals(classDraft.getId())) {
            error(Tab.CLASSES, path + ".parent", "parent", "класс не может наследовать сам себя: " + parent);
            return;
        }
        if (graph.find(parent).isEmpty()) {
            error(Tab.CLASSES, path + ".parent", "parent", "неизвестный родительский класс: " + parent);
            return;
        }
        if (graph.wouldCreateCycle(classDraft.getId(), parent)) {
            error(Tab.CLASSES, path + ".parent", "parent",
                    "циклическое наследование классов: " + classDraft.getId() + " → " + parent);
        }
    }

    private void validateParams(DraftGraph graph, ClassDraft classDraft, String path) {
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < classDraft.getParameters().size(); i++) {
            ParamDraft param = classDraft.getParameters().get(i);
            String paramPath = path + ".parameters[" + i + "]";
            requireId(param.getId(), paramPath + ".id", Tab.CLASSES);
            requireTitle(param.getTitle(), paramPath + ".title", Tab.CLASSES);
            if (!ids.add(param.getId())) {
                error(Tab.CLASSES, paramPath + ".id", "parameters",
                        "дублирующийся параметр '" + param.getId() + "' в классе '" + classDraft.getId() + "'");
            }
            validateParamType(param, paramPath);
            validateParamBounds(param, paramPath);
            validateParamDefault(param, paramPath);
            validateParamOverride(graph, classDraft, param, paramPath);
        }
    }

    private void validateParamType(ParamDraft param, String path) {
        if (param.resolvedType().isEmpty()) {
            error(Tab.CLASSES, path + ".type", "type",
                    "неизвестный тип параметра '" + param.getId() + "': " + param.getType()
                            + " (допустимы integer, decimal, string)");
        }
    }

    private void validateParamBounds(ParamDraft param, String path) {
        ParamType type = param.resolvedType().orElse(null);
        boolean hasMin = param.getMin() != null;
        boolean hasMax = param.getMax() != null;
        if (type != null && !type.isNumeric() && (hasMin || hasMax)) {
            error(Tab.CLASSES, path + (hasMin ? ".min" : ".max"), hasMin ? "min" : "max",
                    "у строкового параметра '" + param.getId() + "' не может быть границ min/max");
            return;
        }
        if (hasMin && param.parsedMin().isEmpty()) {
            error(Tab.CLASSES, path + ".min", "min",
                    "min параметра '" + param.getId() + "' не является числом: " + param.getMin());
        }
        if (hasMax && param.parsedMax().isEmpty()) {
            error(Tab.CLASSES, path + ".max", "max",
                    "max параметра '" + param.getId() + "' не является числом: " + param.getMax());
        }
        Optional<BigDecimal> min = param.parsedMin();
        Optional<BigDecimal> max = param.parsedMax();
        if (min.isPresent() && max.isPresent() && min.get().compareTo(max.get()) > 0) {
            error(Tab.CLASSES, path + ".max", "max",
                    "min больше max у параметра '" + param.getId() + "': "
                            + min.get().toPlainString() + " > " + max.get().toPlainString());
        }
    }

    private void validateParamDefault(ParamDraft param, String path) {
        if (!param.isHasDefault()) {
            return;
        }
        ParamType type = param.resolvedType().orElse(null);
        if (type == null || param.getDefaultValue() == null) {
            return;
        }
        if (param.getDefaultValue() instanceof Boolean) {
            error(Tab.CLASSES, path + ".default", "default",
                    "default параметра '" + param.getId()
                            + "' прочитан как boolean — заключите строку в кавычки");
            return;
        }
        if (type == ParamType.STRING) {
            return;
        }
        try {
            coerce(param.getDefaultValue(), type);
        } catch (RuntimeException e) {
            error(Tab.CLASSES, path + ".default", "default",
                    "default параметра '" + param.getId() + "' не приводится к типу "
                            + type.wireName() + ": " + param.getDefaultValue());
        }
    }

    private void validateParamOverride(DraftGraph graph, ClassDraft classDraft, ParamDraft param, String path) {
        ClassDraft parent = classDraft.getParentId().flatMap(graph::find).orElse(null);
        if (parent == null) {
            return;
        }
        DraftGraph.EffectiveParam inherited = graph.effective(parent.getId()).get(param.getId());
        if (inherited == null) {
            return;
        }
        Optional<ParamType> ownType = param.resolvedType();
        Optional<ParamType> inheritedType = inherited.param().resolvedType();
        if (ownType.isPresent() && inheritedType.isPresent() && ownType.get() != inheritedType.get()) {
            error(Tab.CLASSES, path + ".type", "type",
                    "параметр '" + param.getId() + "' переопределён с другим типом: "
                            + inheritedType.get().wireName() + " → " + ownType.get().wireName());
        }
    }

    // ------------------------------------------------------------------ objects

    private void validateObjects(ConfigurationDraft draft, DraftGraph graph) {
        Set<String> seen = new LinkedHashSet<>();
        Set<String> classIds = new LinkedHashSet<>();
        draft.getClasses().forEach(classDraft -> classIds.add(classDraft.getId()));

        for (int i = 0; i < draft.getObjects().size(); i++) {
            ObjectDraft object = draft.getObjects().get(i);
            String path = "objects[" + i + "]";
            requireId(object.getId(), path + ".id", Tab.OBJECTS);
            if (!seen.add(object.getId())) {
                error(Tab.OBJECTS, path + ".id", "id", "дублирующийся id объекта: " + object.getId());
            }
            if (object.getClassId().isBlank()) {
                error(Tab.OBJECTS, path + ".class", "class", "у объекта '" + object.getId() + "' не задан класс");
                continue;
            }
            if (!classIds.contains(object.getClassId())) {
                error(Tab.OBJECTS, path + ".class", "class",
                        "неизвестный класс объекта: " + object.getClassId());
                continue;
            }
            Map<String, DraftGraph.EffectiveParam> params = graph.effective(object.getClassId());
            for (Map.Entry<String, Object> entry : object.getValues().entrySet()) {
                String valuePath = path + ".values." + entry.getKey();
                DraftGraph.EffectiveParam effective = params.get(entry.getKey());
                if (effective == null) {
                    error(Tab.OBJECTS, valuePath, "values",
                            "у класса '" + object.getClassId() + "' нет параметра '" + entry.getKey() + "'");
                    continue;
                }
                validateObjectValue(object, effective, entry.getValue(), valuePath);
            }
        }
    }

    private void validateObjectValue(ObjectDraft object,
                                     DraftGraph.EffectiveParam effective,
                                     Object value,
                                     String path) {
        ParamDraft draftParam = effective.param();
        if (value == null) {
            return;
        }
        if (value instanceof Boolean && isStringParam(draftParam)) {
            error(Tab.OBJECTS, path, "values",
                    "значение прочитано как boolean — заключите строку в кавычки: " + value);
            return;
        }
        ParamType type = draftParam.resolvedType().orElse(null);
        if (type == null) {
            return;
        }
        Object coerced;
        try {
            coerced = coerce(value, type);
        } catch (RuntimeException e) {
            error(Tab.OBJECTS, path, "values",
                    "значение не приводится к типу " + type.wireName() + ": " + value);
            return;
        }
        if (coerced == null || !type.isNumeric()) {
            return;
        }
        BigDecimal number = toDecimal(coerced);
        if (number == null) {
            return;
        }
        draftParam.parsedMin().filter(min -> number.compareTo(min) < 0).ifPresent(min ->
                warning(Tab.OBJECTS, path, "values", "значение " + number.toPlainString()
                        + " меньше минимума " + min.toPlainString() + " у объекта '" + object.getId() + "'"));
        draftParam.parsedMax().filter(max -> number.compareTo(max) > 0).ifPresent(max ->
                warning(Tab.OBJECTS, path, "values", "значение " + number.toPlainString()
                        + " больше максимума " + max.toPlainString() + " у объекта '" + object.getId() + "'"));
    }

    private static boolean isStringParam(ParamDraft param) {
        return param.resolvedType().filter(type -> type == ParamType.STRING).isPresent();
    }

    // ------------------------------------------------------------------ users

    private void validateUsers(ConfigurationDraft draft) {
        Set<String> roleIds = new LinkedHashSet<>();
        for (int i = 0; i < draft.getRoles().size(); i++) {
            RoleDraft role = draft.getRoles().get(i);
            String path = "roles[" + i + "]";
            requireId(role.getId(), path + ".id", Tab.USERS);
            requireTitle(role.getTitle(), path + ".title", Tab.USERS);
            if (!roleIds.add(role.getId())) {
                error(Tab.USERS, path + ".id", "roles", "дублирующийся id роли: " + role.getId());
            }
        }
        if (draft.getRoles().isEmpty()) {
            error(Tab.USERS, "roles", "roles", "не описано ни одной роли");
        }

        Set<String> userIds = new LinkedHashSet<>();
        for (int i = 0; i < draft.getUsers().size(); i++) {
            UserDraft user = draft.getUsers().get(i);
            String path = "users[" + i + "]";
            requireId(user.getId(), path + ".id", Tab.USERS);
            requireTitle(user.getName(), path + ".name", Tab.USERS);
            if (!userIds.add(user.getId())) {
                error(Tab.USERS, path + ".id", "users", "дублирующийся id пользователя: " + user.getId());
            }
            if (user.getRoles().isEmpty()) {
                error(Tab.USERS, path + ".roles", "roles",
                        "у пользователя '" + user.getId() + "' не задано ни одной роли");
            }
            int roleIndex = 0;
            for (String role : user.getRoles()) {
                if (!roleIds.contains(role)) {
                    error(Tab.USERS, path + ".roles[" + roleIndex + "]", "roles",
                            "у пользователя '" + user.getId() + "' неизвестная роль: " + role);
                }
                roleIndex++;
            }
            if (user.hasPassword()) {
                validateStoredPassword(user, path);
            }
        }
    }

    private void validateStoredPassword(UserDraft user, String path) {
        try {
            PasswordHash.parse(user.getPasswordHash().orElseThrow().toPhc());
        } catch (AuthException e) {
            error(Tab.USERS, path + ".password_hash", "password",
                    "неверный формат хеша пароля пользователя '" + user.getId() + "'");
        }
    }

    /**
     * Проверка нового пароля до хеширования. Открытый пароль не сохраняется и не возвращается.
     *
     * @return пустая строка, если пароль допустим, иначе текст ошибки
     */
    public static String checkNewPassword(char[] password, char[] confirmation) {
        if (password == null || password.length == 0) {
            return "пароль не задан";
        }
        if (password.length < MIN_PASSWORD_LENGTH) {
            return "пароль короче " + MIN_PASSWORD_LENGTH + " символов";
        }
        if (confirmation == null || !java.util.Arrays.equals(password, confirmation)) {
            return "пароли не совпадают";
        }
        return "";
    }

    // ------------------------------------------------------------------ process

    private void validateProcess(ConfigurationDraft draft, DraftGraph graph) {
        ProcessDraft process = draft.getProcess();
        requireId(process.getProcessId(), "process", Tab.PROCESS);
        requireTitle(process.getTitle(), "process.title", Tab.PROCESS);

        Set<String> roleIds = new LinkedHashSet<>();
        draft.getRoles().forEach(role -> roleIds.add(role.getId()));

        if (process.getClassId().isBlank()) {
            error(Tab.PROCESS, "class", "class", "не задан класс шаблона процесса");
        } else if (graph.find(process.getClassId()).isEmpty()) {
            error(Tab.PROCESS, "class", "class", "неизвестный класс шаблона процесса: " + process.getClassId());
        }
        if (process.getCreateRoles().isEmpty()) {
            error(Tab.PROCESS, "create_roles", "create_roles",
                    "не задано ни одной роли, которой разрешён запуск процесса");
        }
        checkRoles(process.getCreateRoles(), roleIds, "create_roles", "create_roles", "create_roles");

        validateActions(process);
        // Не более одного шаблона на класс: один process.yaml — один шаблон по построению.
        validateStates(process, roleIds);
        Map<String, PredicateDraft> predicates = validatePredicates(process, graph);
        validateTransitions(process, predicates);
    }

    private void validateActions(ProcessDraft process) {
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < process.getActions().size(); i++) {
            ActionDraft action = process.getActions().get(i);
            String path = "actions[" + i + "]";
            requireId(action.getId(), path + ".id", Tab.PROCESS);
            requireTitle(action.getTitle(), path + ".title", Tab.PROCESS);
            if (!ids.add(action.getId())) {
                error(Tab.PROCESS, path + ".id", "actions", "дублирующийся id действия: " + action.getId());
            }
        }
        if (process.getActions().isEmpty()) {
            error(Tab.PROCESS, "actions", "actions", "не описано ни одного действия");
        }
    }

    private void validateStates(ProcessDraft process, Set<String> roleIds) {
        Set<String> ids = new LinkedHashSet<>();
        int initialCount = 0;
        for (int i = 0; i < process.getStates().size(); i++) {
            StateDraft state = process.getStates().get(i);
            String path = "states[" + i + "]";
            requireId(state.getId(), path + ".id", Tab.PROCESS);
            requireTitle(state.getTitle(), path + ".title", Tab.PROCESS);
            if (!ids.add(state.getId())) {
                error(Tab.PROCESS, path + ".id", "states", "дублирующийся id состояния: " + state.getId());
            }
            if (state.isInitial()) {
                initialCount++;
            }
            if (state.getRoles().isEmpty() && !state.isFinal()) {
                error(Tab.PROCESS, path + ".roles", "roles",
                        "у неконечного состояния '" + state.getId() + "' не задано ни одной роли");
            }
            checkRoles(state.getRoles(), roleIds, path + ".roles", "roles", "roles");
        }
        if (process.getStates().isEmpty()) {
            error(Tab.PROCESS, "states", "states", "не описано ни одного состояния");
        } else if (initialCount != 1) {
            error(Tab.PROCESS, "states", "states",
                    "начальное состояние должно быть ровно одно, найдено: " + initialCount);
        }
    }

    private Map<String, PredicateDraft> validatePredicates(ProcessDraft process, DraftGraph graph) {
        Map<String, PredicateDraft> predicates = new LinkedHashMap<>();
        Set<String> classParams = effectiveParamIds(graph, process.getClassId());

        for (int i = 0; i < process.getPredicates().size(); i++) {
            PredicateDraft predicate = process.getPredicates().get(i);
            String path = "predicates[" + i + "]";
            requireId(predicate.getId(), path + ".id", Tab.PROCESS);
            if (predicates.putIfAbsent(predicate.getId(), predicate) != null) {
                error(Tab.PROCESS, path + ".id", "predicates",
                        "дублирующийся id предиката: " + predicate.getId());
            }
            boolean hasParameter = predicate.getParameter().isPresent();
            boolean hasClass = predicate.getClassId().isPresent();
            if (hasParameter == hasClass) {
                error(Tab.PROCESS, path, "predicates", "у предиката '" + predicate.getId()
                        + "' должно быть ровно одно из полей parameter / class_id");
            }
            predicate.getParameter().ifPresent(parameter -> {
                if (parameter.contains(".")) {
                    error(Tab.PROCESS, path + ".parameter", "predicates",
                            "предикат '" + predicate.getId()
                                    + "': пути вида 'состав.параметр' не поддерживаются");
                }
                if (!process.getClassId().isBlank() && !classParams.contains(parameter)) {
                    error(Tab.PROCESS, path + ".parameter", "predicates",
                            "у класса '" + process.getClassId() + "' нет параметра '" + parameter
                                    + "' (предикат '" + predicate.getId() + "')");
                }
            });
            predicate.getClassId().ifPresent(classId -> {
                if (graph.find(classId).isEmpty()) {
                    error(Tab.PROCESS, path + ".class_id", "predicates",
                            "предикат '" + predicate.getId() + "': неизвестный класс " + classId);
                }
            });
            validateOperator(predicate, path);
            validatePredicateValue(predicate, path);
        }
        return predicates;
    }

    private static Set<String> effectiveParamIds(DraftGraph graph, String classId) {
        if (classId == null || classId.isBlank() || graph.find(classId).isEmpty()) {
            return Set.of();
        }
        return graph.effective(classId).keySet();
    }

    private void validateOperator(PredicateDraft predicate, String path) {
        String operator = predicate.getOperator() == null
                ? "" : predicate.getOperator().trim().toLowerCase(Locale.ROOT);
        if (!OPERATORS.contains(operator)) {
            error(Tab.PROCESS, path + ".operator", "predicates",
                    "неподдерживаемый оператор предиката '" + predicate.getId() + "': "
                            + predicate.getOperator());
        }
    }

    private void validatePredicateValue(PredicateDraft predicate, String path) {
        if (!PredicateDraft.isBinaryOperator(predicate.getOperator())) {
            return;
        }
        if (!predicate.isHasValue() || predicate.getValue() == null) {
            error(Tab.PROCESS, path + ".value", "predicates",
                    "для оператора '" + predicate.getOperator() + "' предиката '"
                            + predicate.getId() + "' требуется значение");
        }
    }

    private void validateTransitions(ProcessDraft process, Map<String, PredicateDraft> predicates) {
        Set<String> stateIds = new LinkedHashSet<>();
        process.getStates().forEach(state -> stateIds.add(state.getId()));
        Set<String> actionIds = new LinkedHashSet<>();
        process.getActions().forEach(action -> actionIds.add(action.getId()));

        Set<String> seen = new HashSet<>();
        for (int i = 0; i < process.getTransitions().size(); i++) {
            TransitionDraft transition = process.getTransitions().get(i);
            String path = "transitions[" + i + "]";
            if (!stateIds.contains(transition.getFrom())) {
                error(Tab.PROCESS, path + ".from", "transitions",
                        "переход ссылается на неизвестное состояние: " + transition.getFrom());
            }
            if (!stateIds.contains(transition.getTo())) {
                error(Tab.PROCESS, path + ".to", "transitions",
                        "переход ссылается на неизвестное состояние: " + transition.getTo());
            }
            if (!actionIds.contains(transition.getAction())) {
                error(Tab.PROCESS, path + ".action", "transitions",
                        "переход ссылается на неизвестное действие: " + transition.getAction());
            }
            if (!seen.add(transition.getFrom() + '\u0000' + transition.getAction()
                    + '\u0000' + transition.getTo())) {
                error(Tab.PROCESS, path, "transitions", "полностью совпадающий переход: "
                        + transition.getFrom() + " → " + transition.getAction()
                        + " → " + transition.getTo());
            }
            validateCondition(transition, path, predicates);
        }
        warnUnreachableStates(process);
        warnOverlappingConditions(process);
    }

    private void validateCondition(TransitionDraft transition, String path,
                                   Map<String, PredicateDraft> predicates) {
        int clauseIndex = 0;
        for (List<PredicateRef> clause : transition.getCondition()) {
            int refIndex = 0;
            for (PredicateRef ref : clause) {
                String refPath = path + ".condition[" + clauseIndex + "][" + refIndex + "]";
                if (ref.id().isBlank()) {
                    error(Tab.PROCESS, refPath, "condition", "пустая ссылка на предикат в условии");
                } else if (!predicates.containsKey(ref.id())) {
                    error(Tab.PROCESS, refPath, "condition",
                            "условие ссылается на неизвестный предикат: " + ref.id());
                }
                refIndex++;
            }
            clauseIndex++;
        }
    }

    private void warnUnreachableStates(ProcessDraft process) {
        Optional<StateDraft> initial = process.initialState();
        if (initial.isEmpty()) {
            return;
        }
        Set<String> reachable = new LinkedHashSet<>();
        reachable.add(initial.get().getId());
        boolean changed = true;
        while (changed) {
            changed = false;
            for (TransitionDraft transition : process.getTransitions()) {
                if (reachable.contains(transition.getFrom()) && reachable.add(transition.getTo())) {
                    changed = true;
                }
            }
        }
        for (int i = 0; i < process.getStates().size(); i++) {
            StateDraft state = process.getStates().get(i);
            if (!reachable.contains(state.getId())) {
                warning(Tab.PROCESS, "states[" + i + "]", "states",
                        "состояние '" + state.getId() + "' недостижимо из начального");
            }
        }
    }

    /**
     * Предупреждение о переходах из одного состояния по одному действию с потенциально
     * пересекающимися условиями. Точный анализ выполнимости не требуется: если условий
     * нет или они совпадают, движок действительно может увидеть два кандидата.
     */
    private void warnOverlappingConditions(ProcessDraft process) {
        Map<String, List<TransitionDraft>> byStateAction = new LinkedHashMap<>();
        for (TransitionDraft transition : process.getTransitions()) {
            byStateAction.computeIfAbsent(transition.getFrom() + '\u0000' + transition.getAction(),
                    ignored -> new ArrayList<>()).add(transition);
        }
        for (List<TransitionDraft> candidates : byStateAction.values()) {
            if (candidates.size() < 2) {
                continue;
            }
            for (int i = 0; i < candidates.size(); i++) {
                for (int j = i + 1; j < candidates.size(); j++) {
                    TransitionDraft left = candidates.get(i);
                    TransitionDraft right = candidates.get(j);
                    if (left.preview().equals(right.preview())) {
                        warning(Tab.PROCESS, "transitions", "transitions",
                                "переходы из '" + left.getFrom() + "' по действию '" + left.getAction()
                                        + "' имеют одинаковое условие и могут быть неоднозначны");
                    } else if (!left.hasCondition() || !right.hasCondition()) {
                        warning(Tab.PROCESS, "transitions", "transitions",
                                "переход без условия из '" + left.getFrom() + "' по действию '"
                                        + left.getAction() + "' может пересекаться с другим переходом");
                    } else {
                        warning(Tab.PROCESS, "transitions", "transitions",
                                "условия переходов из '" + left.getFrom() + "' по действию '"
                                        + left.getAction() + "' могут пересекаться");
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ extra

    private void validateExtra(ConfigurationDraft draft) {
        if (!draft.getExtra().isEmpty()) {
            warning(Tab.ROOT, "", "extra", "неизвестные поля верхнего уровня сохранены: "
                    + String.join(", ", draft.getExtra().keySet()));
        }
        warnExtra(draft.getClasses(), "classes", Tab.CLASSES);
        warnExtra(draft.getObjects(), "objects", Tab.OBJECTS);
        warnExtra(draft.getRoles(), "roles", Tab.USERS);
        warnExtra(draft.getUsers(), "users", Tab.USERS);
        ProcessDraft process = draft.getProcess();
        if (!process.getExtra().isEmpty()) {
            warning(Tab.PROCESS, "process", "extra", "неизвестные поля шаблона сохранены: "
                    + String.join(", ", process.getExtra().keySet()));
        }
        warnExtra(process.getActions(), "actions", Tab.PROCESS);
        warnExtra(process.getPredicates(), "predicates", Tab.PROCESS);
        warnExtra(process.getStates(), "states", Tab.PROCESS);
        warnExtra(process.getTransitions(), "transitions", Tab.PROCESS);
        for (ClassDraft classDraft : draft.getClasses()) {
            for (ParamDraft param : classDraft.getParameters()) {
                if (!param.getExtra().isEmpty()) {
                    warning(Tab.CLASSES, "classes." + classDraft.getId() + ".parameters." + param.getId(),
                            "extra", "неизвестные поля параметра '" + param.getId() + "' сохранены: "
                                    + String.join(", ", param.getExtra().keySet()));
                }
            }
        }
    }

    private void warnExtra(List<?> nodes, String collection, Tab tab) {
        for (int i = 0; i < nodes.size(); i++) {
            Map<String, Object> extra = extraOf(nodes.get(i));
            if (!extra.isEmpty()) {
                warning(tab, collection + "[" + i + "]", "extra",
                        "неизвестные поля сохранены: " + String.join(", ", extra.keySet()));
            }
        }
    }

    private static Map<String, Object> extraOf(Object node) {
        return switch (node) {
            case ClassDraft value -> value.getExtra();
            case ObjectDraft value -> value.getExtra();
            case RoleDraft value -> value.getExtra();
            case UserDraft value -> value.getExtra();
            case ActionDraft value -> value.getExtra();
            case PredicateDraft value -> value.getExtra();
            case StateDraft value -> value.getExtra();
            case TransitionDraft value -> value.getExtra();
            default -> Map.of();
        };
    }

    // ------------------------------------------------------------------ helpers

    private void checkRoles(Set<String> roles, Set<String> known,
                            String path, String fieldId, String where) {
        int index = 0;
        for (String role : roles) {
            if (!known.contains(role)) {
                error(Tab.PROCESS, path + "[" + index + "]", fieldId,
                        "неизвестная роль в " + where + ": " + role);
            }
            index++;
        }
    }

    private void requireId(String id, String path, Tab tab) {
        if (id == null || id.isBlank()) {
            error(tab, path, "id", "не задан обязательный id");
        } else if (!ID.matcher(id).matches()) {
            error(tab, path, "id", "недопустимый id '" + id + "' (разрешено [A-Za-z0-9._-]{1,64})");
        }
    }

    private void requireTitle(String title, String path, Tab tab) {
        if (title == null || title.isBlank()) {
            error(tab, path, "title", "не задано обязательное название");
        } else if (YamlScalars.isBooleanLike(title)) {
            error(tab, path, "title", "название прочитано как boolean — заключите строку в кавычки");
        }
    }

    private static Object coerce(Object raw, ParamType type) {
        Param param = new Param("value", "value", type, null, null, null, false);
        return param.coerce(raw);
    }

    private static BigDecimal toDecimal(Object value) {
        try {
            return value instanceof BigDecimal decimal
                    ? decimal : new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void error(Tab tab, String path, String fieldId, String message) {
        issues.add(ValidationIssue.error(tab, path, fieldId, message));
    }

    private void warning(Tab tab, String path, String fieldId, String message) {
        issues.add(ValidationIssue.warning(tab, path, fieldId, message));
    }

    private List<ValidationIssue> result() {
        List<ValidationIssue> copy = List.copyOf(issues);
        issues.clear();
        return copy;
    }
}
