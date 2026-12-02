package ru.etu.mopis.ui.objects;

import java.util.ArrayList;
import java.util.List;

import ru.etu.mopis.config.ApplicationModel;
import ru.etu.mopis.fsm.ActionPreview;
import ru.etu.mopis.fsm.ProcessEngine;
import ru.etu.mopis.fsm.ProcessInstance;
import ru.etu.mopis.fsm.State;
import ru.etu.mopis.fsm.StateMachine;
import ru.etu.mopis.type.Obj;
import ru.etu.mopis.type.ObjectClass;
import ru.etu.mopis.user.User;

/**
 * Построение строк таблицы объектов из модели и состояния процессов. Не зависит от Swing.
 */
public final class ObjectRows {

    private ObjectRows() {
    }

    /** Все объекты в порядке конфигурации. */
    public static List<ObjectRow> build(ApplicationModel model, ProcessEngine engine, User user) {
        List<ObjectRow> rows = new ArrayList<>();
        for (Obj object : model.objects().all()) {
            ObjectClass objectClass = model.classes().require(object.classId());
            ProcessInstance instance = engine.instanceOf(object.id()).orElse(null);
            String stateId = instance == null ? null : instance.stateId();
            String stateTitle = null;
            String processId = instance == null ? null : instance.processId();
            int actionCount = 0;
            if (instance != null) {
                StateMachine machine = model.templates().forClass(instance.classId()).orElse(null);
                if (machine != null) {
                    State state = machine.state(instance.stateId());
                    stateTitle = state.title();
                }
                if (user != null) {
                    actionCount = (int) engine.previewActions(user, object.id()).stream()
                            .filter(ActionPreview::executable)
                            .count();
                }
            }
            rows.add(new ObjectRow(object.id(), object.classId(), objectClass.title(),
                    stateId, stateTitle, processId, actionCount, instance != null));
        }
        return List.copyOf(rows);
    }
}
