package ru.etu.mopis.configeditor.validate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.configeditor.draft.ActionDraft;
import ru.etu.mopis.configeditor.draft.ClassDraft;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.ObjectDraft;
import ru.etu.mopis.configeditor.draft.ParamDraft;
import ru.etu.mopis.configeditor.draft.PredicateDraft;
import ru.etu.mopis.configeditor.draft.PredicateRef;
import ru.etu.mopis.configeditor.draft.RoleDraft;
import ru.etu.mopis.configeditor.draft.StateDraft;
import ru.etu.mopis.configeditor.draft.TransitionDraft;
import ru.etu.mopis.configeditor.draft.UserDraft;
import ru.etu.mopis.configeditor.support.DraftFixtures;
import ru.etu.mopis.configeditor.validate.ValidationIssue.Severity;
import ru.etu.mopis.configeditor.validate.ValidationIssue.Tab;
import ru.etu.mopis.type.ParamType;

@DisplayName("E5: валидатор черновика")
class DraftValidatorTest {

    private final DraftValidator validator = new DraftValidator();

    private List<ValidationIssue> validate(ConfigurationDraft draft) {
        return validator.validate(draft);
    }

    private boolean hasError(List<ValidationIssue> issues, String pathFragment) {
        return issues.stream().anyMatch(issue -> issue.isError()
                && issue.path().contains(pathFragment));
    }

    private boolean hasWarning(List<ValidationIssue> issues, String pathFragment) {
        return issues.stream().anyMatch(issue -> issue.severity() == Severity.WARNING
                && issue.path().contains(pathFragment));
    }

    @Test
    @DisplayName("E5: минимальный черновик валиден и сохранение разрешено")
    void minimalDraftIsValid() {
        List<ValidationIssue> issues = validate(DraftFixtures.minimal());

        assertTrue(issues.stream().noneMatch(ValidationIssue::isError),
                () -> "неожиданные ошибки: " + issues);
        assertTrue(validator.isValid(DraftFixtures.minimal()));
    }

    @Test
    @DisplayName("E5: стандартная конфигурация проекта валидна")
    void standardConfigIsValid() {
        List<ValidationIssue> issues = validate(DraftFixtures.standard());

        assertTrue(issues.stream().noneMatch(ValidationIssue::isError),
                () -> "неожиданные ошибки: " + issues);
    }

    @Test
    @DisplayName("E5: обязательный id и формат идентификатора")
    void requiredIdAndFormat() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getClasses().getFirst().setId("");
        assertTrue(hasError(validate(draft), "classes[0].id"));

        ConfigurationDraft bad = DraftFixtures.minimal();
        bad.getClasses().getFirst().setId("bad id!");
        assertTrue(hasError(validate(bad), "classes[0].id"));
    }

    @Test
    @DisplayName("E5: дубликаты id классов, параметров, объектов, ролей, пользователей")
    void duplicateIds() {
        ConfigurationDraft classes = DraftFixtures.minimal();
        classes.getClasses().add(new ClassDraft("base", "Ещё", null));
        assertTrue(hasError(validate(classes), "classes[2].id"));

        ConfigurationDraft params = DraftFixtures.minimal();
        params.getClasses().getFirst().addParameter(
                DraftFixtures.param("code", "Код 2", ParamType.STRING));
        assertTrue(hasError(validate(params), "classes[0].parameters[2].id"));

        ConfigurationDraft objects = DraftFixtures.minimal();
        objects.getObjects().add(new ObjectDraft("obj-1", "base"));
        assertTrue(hasError(validate(objects), "objects[1].id"));

        ConfigurationDraft roles = DraftFixtures.minimal();
        roles.getRoles().add(new RoleDraft("worker", "Дубль"));
        assertTrue(hasError(validate(roles), "roles[1].id"));

        ConfigurationDraft users = DraftFixtures.minimal();
        users.getUsers().add(new UserDraft("user-1", "Дубль"));
        assertTrue(hasError(validate(users), "users[1].id"));
    }

    @Test
    @DisplayName("E5: parent обязан существовать и не образовывать цикл")
    void parentRules() {
        ConfigurationDraft unknown = DraftFixtures.minimal();
        unknown.getClasses().get(1).setParentId("missing");
        assertTrue(hasError(validate(unknown), "classes[1].parent"));

        ConfigurationDraft self = DraftFixtures.minimal();
        self.getClasses().getFirst().setParentId("base");
        assertTrue(hasError(validate(self), "classes[0].parent"));

        ConfigurationDraft cycle = DraftFixtures.minimal();
        cycle.getClasses().getFirst().setParentId("derived");
        assertTrue(hasError(validate(cycle), ".parent"));
    }

    @Test
    @DisplayName("E5: переопределение параметра с другим типом — ошибка")
    void overrideTypeMustMatch() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getClasses().get(1).getParameters().getFirst().setType(ParamType.INTEGER.wireName());

        assertTrue(hasError(validate(draft), "classes[1].parameters[0].type"));
    }

    @Test
    @DisplayName("E5: min больше max — ошибка, неизвестный тип — ошибка")
    void boundsAndTypeRules() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        ParamDraft param = draft.getClasses().getFirst().getParameters().get(1);
        param.setMin("10");
        param.setMax("1");
        assertTrue(hasError(validate(draft), "classes[0].parameters[1].max"));

        ConfigurationDraft unknownType = DraftFixtures.minimal();
        unknownType.getClasses().getFirst().getParameters().getFirst().setType("date");
        assertTrue(hasError(validate(unknownType), "classes[0].parameters[0].type"));

        ConfigurationDraft stringBounds = DraftFixtures.minimal();
        stringBounds.getClasses().getFirst().getParameters().getFirst().setMin("0");
        assertTrue(hasError(validate(stringBounds), "classes[0].parameters[0].min"));
    }

    @Test
    @DisplayName("E5: default обязан приводиться к типу параметра")
    void defaultMustCoerce() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getClasses().getFirst().getParameters().get(1).withDefault("не число");

        assertTrue(hasError(validate(draft), "classes[0].parameters[1].default"));
    }

    @Test
    @DisplayName("E5: boolean в строковом поле — ошибка с подсказкой про кавычки")
    void booleanInStringField() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getObjects().getFirst().putValue("code", Boolean.TRUE);

        List<ValidationIssue> issues = validate(draft);
        assertTrue(hasError(issues, "objects[0].values.code"));
        assertTrue(issues.stream().anyMatch(issue -> issue.message().contains("кавычки")));

        ConfigurationDraft title = DraftFixtures.minimal();
        title.getClasses().getFirst().setTitle("yes");
        assertTrue(hasError(validate(title), "classes[0].title"));
    }

    @Test
    @DisplayName("E5: объект ссылается на существующий класс и только его параметры")
    void objectValuesAreChecked() {
        ConfigurationDraft unknownClass = DraftFixtures.minimal();
        unknownClass.getObjects().getFirst().setClassId("missing");
        assertTrue(hasError(validate(unknownClass), "objects[0].class"));

        ConfigurationDraft extraKey = DraftFixtures.minimal();
        extraKey.getObjects().getFirst().putValue("unknownParam", 1);
        assertTrue(hasError(validate(extraKey), "objects[0].values.unknownParam"));

        ConfigurationDraft wrongType = DraftFixtures.minimal();
        wrongType.getObjects().getFirst().putValue("weight", "не число");
        assertTrue(hasError(validate(wrongType), "objects[0].values.weight"));
    }

    @Test
    @DisplayName("E5: значения вне min/max — предупреждение, не ошибка")
    void outOfRangeIsWarning() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getObjects().getFirst().putValue("weight", 999);

        List<ValidationIssue> issues = validate(draft);
        assertTrue(hasWarning(issues, "objects[0].values.weight"));
        assertTrue(issues.stream().noneMatch(ValidationIssue::isError));
        assertTrue(validator.isValid(draft), "предупреждение не блокирует сохранение");
    }

    @Test
    @DisplayName("E5: роли пользователя непусты и существуют")
    void userRolesAreChecked() {
        ConfigurationDraft empty = DraftFixtures.minimal();
        empty.getUsers().getFirst().setRoles(List.of());
        assertTrue(hasError(validate(empty), "users[0].roles"));

        ConfigurationDraft unknown = DraftFixtures.minimal();
        unknown.getUsers().getFirst().setRoles(List.of("missing"));
        assertTrue(hasError(validate(unknown), "users[0].roles[0]"));
    }

    @Test
    @DisplayName("E5: неверный PHC-хеш в черновике невозможен, но валидатор его проверяет")
    void storedPasswordIsVerified() {
        // PasswordHash нельзя создать с неверной длиной, поэтому проверяем корректный хеш
        // и длину нового пароля.
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getUsers().getFirst().setPasswordHash(new ru.etu.mopis.auth.PasswordHasher(1_000)
                .hash("secret-password".toCharArray()));

        assertTrue(validate(draft).stream().noneMatch(ValidationIssue::isError));
        assertFalse(DraftValidator.checkNewPassword("short".toCharArray(),
                "short".toCharArray()).isEmpty());
        assertFalse(DraftValidator.checkNewPassword("long-password".toCharArray(),
                "other-password".toCharArray()).isEmpty());
        assertTrue(DraftValidator.checkNewPassword("long-password".toCharArray(),
                "long-password".toCharArray()).isEmpty());
    }

    @Test
    @DisplayName("E5: create_roles существует и непуст")
    void createRolesAreChecked() {
        ConfigurationDraft empty = DraftFixtures.minimal();
        empty.getProcess().setCreateRoles(List.of());
        assertTrue(hasError(validate(empty), "create_roles"));

        ConfigurationDraft unknown = DraftFixtures.minimal();
        unknown.getProcess().setCreateRoles(List.of("ghost"));
        assertTrue(hasError(validate(unknown), "create_roles[0]"));
    }

    @Test
    @DisplayName("E5: ровно одно начальное состояние")
    void exactlyOneInitialState() {
        ConfigurationDraft none = DraftFixtures.minimal();
        none.getProcess().getStates().forEach(state -> state.setInitial(false));
        assertTrue(hasError(validate(none), "states"));

        ConfigurationDraft two = DraftFixtures.minimal();
        two.getProcess().getStates().get(1).setInitial(true);
        assertTrue(hasError(validate(two), "states"));
    }

    @Test
    @DisplayName("E5: роли состояния обязательны для неконечных состояний")
    void stateRolesRequired() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getProcess().getStates().get(1).setRoles(List.of());
        assertTrue(hasError(validate(draft), "states[1].roles"));

        ConfigurationDraft isFinal = DraftFixtures.minimal();
        var state = isFinal.getProcess().getStates().get(1);
        state.setFinal(true);
        state.setRoles(List.of());
        assertTrue(validate(isFinal).stream().noneMatch(ValidationIssue::isError),
                "у конечного состояния роли могут быть пустыми");
    }

    @Test
    @DisplayName("E5: предикат имеет ровно одно из parameter/class_id")
    void predicateSourceIsExclusive() {
        ConfigurationDraft neither = DraftFixtures.minimal();
        PredicateDraft noSource = new PredicateDraft("no_source");
        noSource.setOperator("filled");
        neither.getProcess().getPredicates().add(noSource);
        assertTrue(hasError(validate(neither), "predicates[2]"));

        ConfigurationDraft classKind = DraftFixtures.minimal();
        PredicateDraft byClass = new PredicateDraft("by_class");
        byClass.setClassId("base");
        classKind.getProcess().getPredicates().add(byClass);
        assertFalse(validate(classKind).stream().anyMatch(issue -> issue.isError()
                && issue.path().contains("predicates[2]")));
    }

    @Test
    @DisplayName("E5: parameter обязан быть у класса шаблона, class_id существовать")
    void predicateReferencesAreChecked() {
        ConfigurationDraft param = DraftFixtures.minimal();
        param.getProcess().getPredicates().getFirst().setParameter("missing");
        assertTrue(hasError(validate(param), "predicates[0].parameter"));

        ConfigurationDraft cls = DraftFixtures.minimal();
        PredicateDraft predicate = cls.getProcess().getPredicates().get(1);
        predicate.setClassId("missing");
        assertTrue(hasError(validate(cls), "predicates[1].class_id"));

        ConfigurationDraft dotted = DraftFixtures.minimal();
        dotted.getProcess().getPredicates().getFirst().setParameter("part.inner");
        assertTrue(hasError(validate(dotted), "predicates[0].parameter"));
    }

    @Test
    @DisplayName("E5: оператор и значение предиката проверяются")
    void predicateOperatorAndValue() {
        ConfigurationDraft operator = DraftFixtures.minimal();
        operator.getProcess().getPredicates().getFirst().setOperator("~=");
        assertTrue(hasError(validate(operator), "predicates[0].operator"));

        ConfigurationDraft missingValue = DraftFixtures.minimal();
        PredicateDraft predicate = missingValue.getProcess().getPredicates().get(0);
        predicate.setOperator("=");
        assertTrue(hasError(validate(missingValue), "predicates[0].value"));
    }

    @Test
    @DisplayName("E5: переходы ссылаются на существующие состояния и действия")
    void transitionReferences() {
        ConfigurationDraft from = DraftFixtures.minimal();
        from.getProcess().getTransitions().getFirst().setFrom("ghost");
        assertTrue(hasError(validate(from), "transitions[0].from"));

        ConfigurationDraft to = DraftFixtures.minimal();
        to.getProcess().getTransitions().getFirst().setTo("ghost");
        assertTrue(hasError(validate(to), "transitions[0].to"));

        ConfigurationDraft action = DraftFixtures.minimal();
        action.getProcess().getTransitions().getFirst().setAction("ghost");
        assertTrue(hasError(validate(action), "transitions[0].action"));
    }

    @Test
    @DisplayName("E5: ссылка ДНФ на несуществующий предикат — ошибка")
    void dnfReferences() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getProcess().getTransitions().getFirst().getCondition().getFirst()
                .add(new PredicateRef("ghost", false));

        assertTrue(hasError(validate(draft), "transitions[0].condition[0]"));
    }

    @Test
    @DisplayName("E5: дубликаты действий, состояний и переходов")
    void duplicateActionsStatesTransitions() {
        ConfigurationDraft actions = DraftFixtures.minimal();
        actions.getProcess().getActions().add(new ActionDraft("go", "Дубль"));
        assertTrue(hasError(validate(actions), "actions[1].id"));

        ConfigurationDraft states = DraftFixtures.minimal();
        states.getProcess().getStates().add(new StateDraft("start", "Дубль"));
        assertTrue(hasError(validate(states), "states[2].id"));

        ConfigurationDraft transitions = DraftFixtures.minimal();
        transitions.getProcess().getTransitions().add(new TransitionDraft("start", "go", "done"));
        assertTrue(hasError(validate(transitions), "transitions[1]"));
    }

    @Test
    @DisplayName("E5: недостижимое состояние — предупреждение")
    void unreachableStateIsWarning() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        StateDraft orphan = new StateDraft("orphan", "Осиротевшее");
        orphan.setRoles(List.of("worker"));
        draft.getProcess().getStates().add(orphan);

        List<ValidationIssue> issues = validate(draft);
        assertTrue(hasWarning(issues, "states[2]"));
        assertFalse(issues.stream().anyMatch(ValidationIssue::isError));
    }

    @Test
    @DisplayName("E5: потенциально пересекающиеся условия — предупреждение")
    void overlappingConditionsAreWarning() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getProcess().getActions().add(new ActionDraft("second", "Второе"));
        TransitionDraft duplicate = new TransitionDraft("start", "go", "start");
        draft.getProcess().getTransitions().add(duplicate);

        List<ValidationIssue> issues = validate(draft);
        assertTrue(hasWarning(issues, "transitions"));
        assertFalse(issues.stream().anyMatch(ValidationIssue::isError));
    }

    @Test
    @DisplayName("E5: неизвестные поля дают предупреждение и не блокируют сохранение")
    void extraFieldsAreWarnings() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getExtra().put("classes.yaml/future", 1L);
        draft.getClasses().getFirst().getExtra().put("owner", "team");
        draft.getProcess().getExtra().put("priority", "high");

        List<ValidationIssue> issues = validate(draft);
        assertTrue(issues.stream().anyMatch(issue -> issue.severity() == Severity.WARNING
                && issue.message().contains("сохранены")));
        assertTrue(validator.isValid(draft));
    }

    @Test
    @DisplayName("E5: пустой черновик отклоняется с ошибками")
    void emptyDraftHasErrors() {
        List<ValidationIssue> issues = validate(new ConfigurationDraft());

        assertTrue(issues.stream().anyMatch(ValidationIssue::isError));
        assertTrue(hasError(issues, "classes"));
        assertTrue(hasError(issues, "roles"));
        assertFalse(validator.isValid(new ConfigurationDraft()));
    }

    @Test
    @DisplayName("E5: замечание содержит вкладку и поле для перехода")
    void issueCarriesNavigation() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getClasses().getFirst().setId("");

        ValidationIssue issue = validate(draft).stream()
                .filter(ValidationIssue::isError)
                .filter(item -> item.path().contains("classes[0].id"))
                .findFirst().orElseThrow();

        assertTrue(issue.tab() == Tab.CLASSES);
        assertFalse(issue.fieldId().isBlank());
        assertFalse(issue.message().isBlank());
    }

    @Test
    @DisplayName("E5: errors() возвращает только ошибки")
    void errorsOnly() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getObjects().getFirst().putValue("weight", 999);
        draft.getClasses().getFirst().setId("");

        assertTrue(validator.errors(draft).stream().allMatch(ValidationIssue::isError));
        assertFalse(validator.errors(draft).isEmpty());
    }

    @Test
    @DisplayName("E5: null в черновике не считается ошибкой значения")
    void explicitNullValueIsAllowed() {
        ConfigurationDraft draft = DraftFixtures.minimal();
        draft.getObjects().getFirst().putValue("code", null);

        assertFalse(validate(draft).stream().anyMatch(ValidationIssue::isError));
    }
}
