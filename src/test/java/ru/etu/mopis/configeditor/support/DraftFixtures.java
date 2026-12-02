package ru.etu.mopis.configeditor.support;

import java.nio.file.Path;
import java.util.List;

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
import ru.etu.mopis.configeditor.yaml.DraftYamlReader;
import ru.etu.mopis.type.ParamType;

/**
 * Синтетические черновики для тестов редактора: минимальный валидный и варианты с ошибками.
 * Доменных идентификаторов варианта 1 здесь нет: только нейтральные имена.
 */
public final class DraftFixtures {

    private DraftFixtures() {
    }

    /** Минимальный валидный черновик: один класс, параметр, объект, роль, пользователь, шаблон. */
    public static ConfigurationDraft minimal() {
        ConfigurationDraft draft = new ConfigurationDraft();

        ClassDraft base = new ClassDraft("base", "Базовый", null);
        base.addParameter(param("code", "Код", ParamType.STRING));
        ParamDraft weight = param("weight", "Вес", ParamType.DECIMAL);
        weight.setMin("0");
        weight.setMax("100");
        weight.withDefault("1.5");
        base.addParameter(weight);
        draft.getClasses().add(base);

        ClassDraft derived = new ClassDraft("derived", "Производный", "base");
        ParamDraft override = param("weight", "Вес", ParamType.DECIMAL);
        override.setMin("0");
        override.setMax("10");
        override.withDefault("0.5");
        derived.addParameter(override);
        draft.getClasses().add(derived);

        ObjectDraft object = new ObjectDraft("obj-1", "derived");
        object.putValue("code", "A-1");
        draft.getObjects().add(object);

        draft.getRoles().add(new RoleDraft("worker", "Исполнитель"));
        UserDraft user = new UserDraft("user-1", "Пользователь");
        user.setRoles(List.of("worker"));
        draft.getUsers().add(user);

        ProcessDraft process = new ProcessDraft();
        process.setProcessId("flow");
        process.setTitle("Поток");
        process.setClassId("derived");
        process.setCreateRoles(List.of("worker"));

        process.getActions().add(new ActionDraft("go", "Выполнить"));

        PredicateDraft filled = new PredicateDraft("code_filled");
        filled.setParameter("code");
        filled.setOperator("filled");
        process.getPredicates().add(filled);

        PredicateDraft inRange = new PredicateDraft("weight_range");
        inRange.setParameter("weight");
        inRange.setOperator("in_range");
        process.getPredicates().add(inRange);

        StateDraft start = new StateDraft("start", "Начало");
        start.setInitial(true);
        start.setRoles(List.of("worker"));
        process.getStates().add(start);
        StateDraft done = new StateDraft("done", "Готово");
        done.setRoles(List.of("worker"));
        process.getStates().add(done);

        TransitionDraft transition = new TransitionDraft("start", "go", "done");
        transition.getCondition().add(new java.util.ArrayList<>(List.of(
                new PredicateRef("code_filled", false))));
        transition.getCondition().add(new java.util.ArrayList<>(List.of(
                new PredicateRef("weight_range", true))));
        process.getTransitions().add(transition);

        draft.setProcess(process);
        return draft;
    }

    /** Параметр с заданным типом. */
    public static ParamDraft param(String id, String title, ParamType type) {
        return new ParamDraft(id, title, type.wireName());
    }

    /** Прочитать стандартную конфигурацию проекта. */
    public static ConfigurationDraft standard() {
        return new DraftYamlReader().read(Path.of("config"));
    }
}
