package ru.etu.mopis.configeditor.draft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Изменяемая модель конфигурации, независимая от runtime-модели приложения.
 *
 * <p>Черновик хранит ровно то, что редактор показывает и записывает: классы, объекты,
 * роли, пользователей и один шаблон процесса. Runtime-модель ({@code ApplicationModel})
 * не изменяется — её собирает {@code ConfigurationLoader} только для проверки.</p>
 *
 * <p>Неизвестные YAML-поля сохраняются в {@code extra} каждого узла: это единственный
 * способ не потерять данные, которые редактор не понимает.</p>
 */
public final class ConfigurationDraft {

    private final List<ClassDraft> classes = new ArrayList<>();
    private final List<ObjectDraft> objects = new ArrayList<>();
    private final List<RoleDraft> roles = new ArrayList<>();
    private final List<UserDraft> users = new ArrayList<>();
    private ProcessDraft process = new ProcessDraft();
    private final Map<String, Object> extra = new LinkedHashMap<>();

    public List<ClassDraft> getClasses() {
        return classes;
    }

    public List<ObjectDraft> getObjects() {
        return objects;
    }

    public List<RoleDraft> getRoles() {
        return roles;
    }

    public List<UserDraft> getUsers() {
        return users;
    }

    public ProcessDraft getProcess() {
        return process;
    }

    public void setProcess(ProcessDraft process) {
        this.process = Objects.requireNonNull(process, "process");
    }

    /** Неизвестные ключи верхнего уровня всех четырёх файлов. */
    public Map<String, Object> getExtra() {
        return extra;
    }

    public Optional<ClassDraft> findClass(String classId) {
        return classes.stream().filter(entry -> entry.getId().equals(classId)).findFirst();
    }

    public Optional<ObjectDraft> findObject(String objectId) {
        return objects.stream().filter(entry -> entry.getId().equals(objectId)).findFirst();
    }

    public Optional<RoleDraft> findRole(String roleId) {
        return roles.stream().filter(entry -> entry.getId().equals(roleId)).findFirst();
    }

    public Optional<UserDraft> findUser(String userId) {
        return users.stream().filter(entry -> entry.getId().equals(userId)).findFirst();
    }
}
