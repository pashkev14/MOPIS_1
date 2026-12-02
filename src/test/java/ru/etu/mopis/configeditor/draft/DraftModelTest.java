package ru.etu.mopis.configeditor.draft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.configeditor.support.DraftFixtures;

@DisplayName("E1: модель черновика")
class DraftModelTest {

    @Test
    @DisplayName("E1: параметр различает отсутствующий default и явный null")
    void defaultPresenceIsDistinguishable() {
        ParamDraft param = new ParamDraft("p", "P", "string");

        assertFalse(param.isHasDefault());
        param.withDefault(null);
        assertTrue(param.isHasDefault());
        assertNull(param.getDefaultValue());
    }

    @Test
    @DisplayName("E1: добавление, поиск и удаление собственных параметров")
    void ownParameterLifecycle() {
        ClassDraft item = new ClassDraft("a", "A", null);
        item.addParameter(new ParamDraft("one", "1", "string"));
        item.addParameter(new ParamDraft("two", "2", "integer"));

        assertTrue(item.param("two").isPresent());
        assertTrue(item.removeParameter("one"));
        assertFalse(item.removeParameter("one"));
        assertEquals(1, item.getParameters().size());
    }

    @Test
    @DisplayName("E1: смена класса объекта сбрасывает чужие значения")
    void changingClassClearsValues() {
        ObjectDraft object = new ObjectDraft("o", "a");
        object.putValue("x", 1);
        object.putValue("y", 2);

        object.setClassId("b");

        assertEquals("b", object.getClassId());
        assertTrue(object.getValues().isEmpty());
    }

    @Test
    @DisplayName("E1: процесс находит начальное состояние только когда оно одно")
    void initialStateOnlyWhenUnique() {
        ProcessDraft process = new ProcessDraft();
        assertTrue(process.initialState().isEmpty());

        StateDraft first = new StateDraft("s1", "S1");
        first.setInitial(true);
        StateDraft second = new StateDraft("s2", "S2");
        process.getStates().add(first);
        process.getStates().add(second);
        assertTrue(process.initialState().isPresent());

        second.setInitial(true);
        assertTrue(process.initialState().isEmpty(), "два начальных состояния — неоднозначно");
    }

    @Test
    @DisplayName("E1: разбор и формат ссылки «not <id>»")
    void predicateRefFormat() {
        PredicateRef ref = PredicateRef.parse("not ready");

        assertEquals("ready", ref.id());
        assertTrue(ref.negated());
        assertEquals("not ready", ref.format());
        assertEquals("ready", ref.toggle().format());
        assertEquals("", PredicateRef.parse(null).id());
    }

    @Test
    @DisplayName("E1: предпросмотр ДНФ")
    void transitionPreview() {
        TransitionDraft transition = new TransitionDraft("a", "go", "b");
        assertEquals("всегда", transition.preview());

        transition.getCondition().add(new java.util.ArrayList<>(List.of(
                new PredicateRef("x", false), new PredicateRef("y", true))));
        transition.getCondition().add(new java.util.ArrayList<>(List.of(
                new PredicateRef("z", false))));

        assertEquals("(x И НЕ y) ИЛИ (z)", transition.preview());
    }

    @Test
    @DisplayName("E1: у предиката ровно один источник — параметр или класс")
    void predicateSourceIsExclusive() {
        PredicateDraft predicate = new PredicateDraft("p");
        predicate.setParameter("param");
        assertTrue(predicate.getClassId().isEmpty());

        predicate.setClassId("cls");
        assertTrue(predicate.getParameter().isEmpty());
        assertEquals("cls", predicate.getClassId().orElseThrow());
    }

    @Test
    @DisplayName("E1: значение предиката требуется только для бинарных операторов")
    void predicateValueOnlyForBinaryOperators() {
        assertTrue(PredicateDraft.isBinaryOperator(">="));
        assertFalse(PredicateDraft.isBinaryOperator("filled"));
        assertFalse(PredicateDraft.isBinaryOperator("in_range"));

        PredicateDraft predicate = new PredicateDraft("p");
        predicate.setOperator("filled");
        predicate.setValueIfApplicable(5);
        assertFalse(predicate.isHasValue());

        predicate.setOperator("=");
        predicate.setValueIfApplicable(5);
        assertTrue(predicate.isHasValue());
    }

    @Test
    @DisplayName("E1: пользователь хранит только хеш, а не открытый пароль")
    void userStoresOnlyHash() {
        UserDraft user = new UserDraft("u", "U");
        assertFalse(user.hasPassword());

        user.setPasswordHash(new ru.etu.mopis.auth.PasswordHasher(1_000)
                .hash("secret-password".toCharArray()));
        assertTrue(user.hasPassword());

        user.clearPassword();
        assertFalse(user.hasPassword());
    }

    @Test
    @DisplayName("E1: происхождение параметров и запрет циклов")
    void graphOriginAndCycles() {
        var draft = DraftFixtures.minimal();
        DraftGraph graph = new DraftGraph(draft.getClasses());

        Map<String, DraftGraph.EffectiveParam> base = graph.effective("base");
        assertEquals(DraftGraph.Origin.OWN, base.get("weight").origin());
        Map<String, DraftGraph.EffectiveParam> derived = graph.effective("derived");
        assertEquals(DraftGraph.Origin.INHERITED, derived.get("code").origin());
        assertEquals(DraftGraph.Origin.OVERRIDDEN, derived.get("weight").origin());
        assertEquals("base", derived.get("code").declaredIn());

        assertTrue(graph.wouldCreateCycle("base", "derived"));
        assertFalse(graph.wouldCreateCycle("derived", "base"));
        assertTrue(graph.hasCycle("derived") == false);

        List<ClassDraft> candidates = graph.parentCandidates("base");
        assertTrue(candidates.stream().noneMatch(item -> item.getId().equals("base")
                || item.getId().equals("derived")));
    }

    @Test
    @DisplayName("E1: параметр приводится к описанию типа")
    void paramToParam() {
        ParamDraft draft = new ParamDraft("m", "M", "decimal");
        draft.setMin("0.5");
        draft.setMax("2");
        draft.withDefault("1");

        var param = draft.toParam();

        assertEquals("decimal", param.type().wireName());
        assertEquals(0, new BigDecimal("0.5").compareTo(param.min().orElseThrow()));
        assertEquals(0, new BigDecimal("1").compareTo((BigDecimal) param.effectiveDefault()));
        assertEquals(Optional.of(new BigDecimal("2")), draft.parsedMax());
    }
}
