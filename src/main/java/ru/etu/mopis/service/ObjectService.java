package ru.etu.mopis.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

import ru.etu.mopis.error.ConfigurationException;
import ru.etu.mopis.fsm.ProcessEngine;
import ru.etu.mopis.type.ClassRegistry;
import ru.etu.mopis.type.Obj;
import ru.etu.mopis.type.ObjectRepository;
import ru.etu.mopis.type.Param;

/**
 * Единственная точка создания, изменения и удаления объектов.
 *
 * <p>Значения нормализуются по действующим параметрам класса: присутствующий ключ
 * приводится к типу параметра (явный {@code null} сохраняется), пропущенный получает
 * {@code default}, если он есть, иначе {@code null}. Лишние ключи отклоняются — в отличие
 * от загрузчика, который их игнорирует. Границы {@code min/max} сохранение не блокируют.</p>
 *
 * <p>{@link Obj} остаётся неизменяемым: изменение создаёт новый объект и вызывает
 * {@link ObjectRepository#replace}, поэтому движок видит изменения без пересоздания.</p>
 */
public final class ObjectService {

    private static final Pattern OBJECT_ID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private final ClassRegistry classes;
    private final ObjectRepository repository;
    private final ProcessEngine engine;
    private final List<ObjectChangeListener> listeners = new CopyOnWriteArrayList<>();

    public ObjectService(ClassRegistry classes, ObjectRepository repository, ProcessEngine engine) {
        this.classes = Objects.requireNonNull(classes, "classes");
        this.repository = Objects.requireNonNull(repository, "repository");
        this.engine = Objects.requireNonNull(engine, "engine");
    }

    /**
     * Создать объект.
     *
     * @throws ObjectValidationException если класс неизвестен, id недопустим/занят или
     *                                   значения не соответствуют параметрам
     */
    public Obj create(String classId, String id, Map<String, Object> values) {
        Objects.requireNonNull(classId, "classId");
        if (classes.find(classId).isEmpty()) {
            throw new ObjectValidationException("class", "неизвестный класс: " + classId);
        }
        String objectId = requireValidId(id);
        if (repository.contains(objectId)) {
            throw new ObjectValidationException("id", "объект с id уже существует: " + objectId);
        }
        Map<String, Object> resolved = resolveValues(classId, values);
        Obj object = new Obj(objectId, classId, resolved);
        repository.add(object);
        notifyCreated(object);
        return object;
    }

    /**
     * Заменить набор значений существующего объекта. Класс объекта не меняется;
     * значения заменяются целиком (форма содержит все поля).
     */
    public Obj update(String id, Map<String, Object> values) {
        Obj previous = requireExisting(id);
        Map<String, Object> resolved = resolveValues(previous.classId(), values);
        Obj updated = new Obj(previous.id(), previous.classId(), resolved);
        repository.replace(updated);
        notifyUpdated(previous, updated);
        return updated;
    }

    /**
     * Удалить объект.
     *
     * @throws ObjectValidationException если объекта нет или для него запущен процесс
     */
    public void delete(String id) {
        Obj existing = requireExisting(id);
        if (engine.instanceOf(existing.id()).isPresent()) {
            throw new ObjectValidationException("id",
                    "нельзя удалить объект с запущенным процессом: " + existing.id());
        }
        repository.remove(existing.id());
        notifyDeleted(existing.id());
    }

    /** Копия объекта с новым уникальным id; исходный объект не меняется. */
    public Obj duplicate(String id, String newId) {
        Obj source = requireExisting(id);
        String copyId = requireValidId(newId);
        if (repository.contains(copyId)) {
            throw new ObjectValidationException("id", "объект с id уже существует: " + copyId);
        }
        Obj copy = new Obj(copyId, source.classId(), source.values());
        repository.add(copy);
        notifyCreated(copy);
        return copy;
    }

    /** Снимок всех объектов в порядке вставки. */
    public List<Obj> all() {
        return repository.all();
    }

    public Optional<Obj> find(String id) {
        return repository.find(id);
    }

    public void addListener(ObjectChangeListener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void removeListener(ObjectChangeListener listener) {
        listeners.remove(listener);
    }

    private Obj requireExisting(String id) {
        return repository.find(id).orElseThrow(
                () -> new ObjectValidationException("id", "объект не найден: " + id));
    }

    private static String requireValidId(String id) {
        if (id == null || !OBJECT_ID.matcher(id).matches()) {
            throw new ObjectValidationException("id",
                    "id объекта должен соответствовать [A-Za-z0-9._-]{1,64}: " + id);
        }
        return id;
    }

    private Map<String, Object> resolveValues(String classId, Map<String, Object> values) {
        Map<String, Param> params = classes.params(classId);
        Map<String, Object> raw = values == null ? Map.of() : values;

        List<String> extra = raw.keySet().stream()
                .filter(key -> !params.containsKey(key))
                .sorted()
                .toList();
        if (!extra.isEmpty()) {
            throw new ObjectValidationException(extra.getFirst(),
                    "лишние поля объекта: " + String.join(", ", extra));
        }

        Map<String, Object> resolved = new LinkedHashMap<>();
        for (Param param : params.values()) {
            if (raw.containsKey(param.id())) {
                resolved.put(param.id(), coerce(param, raw.get(param.id())));
            } else if (param.hasDefault()) {
                resolved.put(param.id(), param.effectiveDefault());
            } else {
                resolved.put(param.id(), null);
            }
        }
        return resolved;
    }

    private static Object coerce(Param param, Object raw) {
        try {
            return param.coerce(raw);
        } catch (ConfigurationException e) {
            throw new ObjectValidationException(param.id(), e.getMessage(), e);
        }
    }

    private void notifyCreated(Obj object) {
        for (ObjectChangeListener listener : listeners) {
            try {
                listener.onCreated(object);
            } catch (RuntimeException e) {
                reportListenerFailure(e);
            }
        }
    }

    private void notifyUpdated(Obj previous, Obj updated) {
        for (ObjectChangeListener listener : listeners) {
            try {
                listener.onUpdated(previous, updated);
            } catch (RuntimeException e) {
                reportListenerFailure(e);
            }
        }
    }

    private void notifyDeleted(String objectId) {
        for (ObjectChangeListener listener : listeners) {
            try {
                listener.onDeleted(objectId);
            } catch (RuntimeException e) {
                reportListenerFailure(e);
            }
        }
    }

    private static void reportListenerFailure(RuntimeException e) {
        System.err.println("ошибка слушателя объектов: " + e.getMessage());
    }
}
