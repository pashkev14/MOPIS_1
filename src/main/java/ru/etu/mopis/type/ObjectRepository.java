package ru.etu.mopis.type;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Хранилище готовых объектов. Начальный набор загружается из конфигурации, дальнейшее
 * изменение — только управляемыми операциями {@link #add}, {@link #replace},
 * {@link #remove} через сервис объектов.
 *
 * <p>Мутируется <b>тот же</b> экземпляр, который получил движок процессов: замена
 * репозитория сделала бы движок слепым к изменениям. {@link #all()} возвращает снимок.</p>
 */
public final class ObjectRepository {

    private final Map<String, Obj> objects = new LinkedHashMap<>();

    public ObjectRepository(List<Obj> objects) {
        Objects.requireNonNull(objects, "objects");
        for (Obj obj : objects) {
            if (this.objects.putIfAbsent(obj.id(), obj) != null) {
                throw new IllegalArgumentException("дублирующийся id объекта: " + obj.id());
            }
        }
    }

    public synchronized Obj require(String id) {
        Obj obj = objects.get(id);
        if (obj == null) {
            throw new IllegalArgumentException("объект не найден: " + id);
        }
        return obj;
    }

    public synchronized Optional<Obj> find(String id) {
        return Optional.ofNullable(objects.get(id));
    }

    public synchronized boolean contains(String id) {
        return objects.containsKey(id);
    }

    /** Неизменяемый снимок в порядке вставки. */
    public synchronized List<Obj> all() {
        return Collections.unmodifiableList(new ArrayList<>(objects.values()));
    }

    /**
     * Добавить новый объект.
     *
     * @throws IllegalArgumentException если объект с таким id уже существует
     */
    public synchronized void add(Obj obj) {
        Objects.requireNonNull(obj, "obj");
        if (objects.putIfAbsent(obj.id(), obj) != null) {
            throw new IllegalArgumentException("объект уже существует: " + obj.id());
        }
    }

    /**
     * Заменить существующий объект (id не меняется).
     *
     * @throws IllegalArgumentException если объекта с таким id нет
     */
    public synchronized void replace(Obj obj) {
        Objects.requireNonNull(obj, "obj");
        if (!objects.containsKey(obj.id())) {
            throw new IllegalArgumentException("объект не найден: " + obj.id());
        }
        objects.put(obj.id(), obj);
    }

    /**
     * Удалить объект.
     *
     * @throws IllegalArgumentException если объекта с таким id нет
     */
    public synchronized void remove(String id) {
        if (objects.remove(id) == null) {
            throw new IllegalArgumentException("объект не найден: " + id);
        }
    }
}
