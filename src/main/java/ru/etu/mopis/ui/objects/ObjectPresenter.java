package ru.etu.mopis.ui.objects;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import ru.etu.mopis.service.ObjectValidationException;
import ru.etu.mopis.type.Obj;
import ru.etu.mopis.type.ObjectClass;
import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.user.User;

/**
 * Сценарии работы с объектами: список, выбор, создание, изменение, удаление, копирование.
 * Вся запись идёт через {@link ru.etu.mopis.service.ObjectService}; view получает только
 * готовые данные.
 */
public final class ObjectPresenter {

    private final AppContext context;
    private final ObjectView view;
    private String selectedObjectId;

    public ObjectPresenter(AppContext context, ObjectView view) {
        this.context = Objects.requireNonNull(context, "context");
        this.view = Objects.requireNonNull(view, "view");
    }

    /** Перечитать список объектов. */
    public List<ObjectRow> refresh() {
        List<ObjectRow> rows = ObjectRows.build(context.model(), context.engine(),
                context.sessions().currentUser().orElse(null));
        view.showObjects(rows);
        return rows;
    }

    /** Выбрать объект и показать карточку. */
    public Optional<ObjectCardModel.Card> select(String objectId) {
        selectedObjectId = objectId;
        if (objectId == null) {
            view.showCard(null);
            return Optional.empty();
        }
        try {
            ObjectCardModel.Card card = ObjectCardModel.build(context.model(), objectId);
            view.showCard(card);
            return Optional.of(card);
        } catch (IllegalArgumentException e) {
            selectedObjectId = null;
            view.showCard(null);
            view.showObjectError(e.getMessage());
            return Optional.empty();
        }
    }

    /** Создать объект. */
    public boolean createObject(String classId, String id, Map<String, Object> values) {
        try {
            Obj created = context.objects().create(classId, id, values);
            refresh();
            select(created.id());
            view.showStatus("Объект создан: " + created.id());
            return true;
        } catch (ObjectValidationException e) {
            view.showObjectError(e.getMessage());
            return false;
        }
    }

    /** Изменить значения существующего объекта. */
    public boolean updateObject(String id, Map<String, Object> values) {
        try {
            Obj updated = context.objects().update(id, values);
            refresh();
            select(updated.id());
            view.showStatus("Объект изменён: " + updated.id());
            return true;
        } catch (ObjectValidationException e) {
            view.showObjectError(e.getMessage());
            return false;
        }
    }

    /** Удалить объект; объект с запущенным процессом удалить нельзя. */
    public boolean deleteObject(String id) {
        try {
            context.objects().delete(id);
            if (Objects.equals(selectedObjectId, id)) {
                selectedObjectId = null;
                view.showCard(null);
            }
            refresh();
            view.showStatus("Объект удалён: " + id);
            return true;
        } catch (ObjectValidationException e) {
            view.showObjectError(e.getMessage());
            return false;
        }
    }

    /** Скопировать объект под новым id. */
    public boolean duplicateObject(String id, String newId) {
        try {
            Obj copy = context.objects().duplicate(id, newId);
            refresh();
            select(copy.id());
            view.showStatus("Создана копия объекта: " + copy.id());
            return true;
        } catch (ObjectValidationException e) {
            view.showObjectError(e.getMessage());
            return false;
        }
    }

    public Optional<String> selectedObjectId() {
        return Optional.ofNullable(selectedObjectId);
    }

    /** Классы, доступные для создания объекта. */
    public List<ObjectClass> classes() {
        List<ObjectClass> classes = new ArrayList<>();
        for (String id : context.model().classes().ids()) {
            classes.add(context.model().classes().require(id));
        }
        return List.copyOf(classes);
    }

    /** Текущий пользователь сессии (для подсказок и проверок). */
    public Optional<User> currentUser() {
        return context.sessions().currentUser();
    }
}
