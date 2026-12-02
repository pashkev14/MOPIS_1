package ru.etu.mopis.configeditor.draft;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Редактируемое описание класса объектов: только собственные параметры.
 *
 * <p>Наследованные параметры не дублируются в черновике — их действующий набор вычисляет
 * {@link DraftGraph}. {@code parentId == null} означает «родителя нет».</p>
 */
public final class ClassDraft {

    private String id = "";
    private String title = "";
    private String parentId;
    private final List<ParamDraft> parameters = new ArrayList<>();
    private final Map<String, Object> extra = new LinkedHashMap<>();

    public ClassDraft() {
    }

    public ClassDraft(String id, String title, String parentId) {
        this.id = id;
        this.title = title;
        this.parentId = parentId;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = Objects.requireNonNullElse(id, "");
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = Objects.requireNonNullElse(title, "");
    }

    public Optional<String> getParentId() {
        return Optional.ofNullable(parentId);
    }

    public void setParentId(String parentId) {
        this.parentId = parentId == null || parentId.isBlank() ? null : parentId.trim();
    }

    /** Собственные параметры в порядке объявления. */
    public List<ParamDraft> getParameters() {
        return parameters;
    }

    public Optional<ParamDraft> param(String paramId) {
        return parameters.stream().filter(param -> param.getId().equals(paramId)).findFirst();
    }

    public ParamDraft addParameter(ParamDraft param) {
        parameters.add(Objects.requireNonNull(param, "param"));
        return param;
    }

    public boolean removeParameter(String paramId) {
        return parameters.removeIf(param -> param.getId().equals(paramId));
    }

    /** Неизвестные YAML-поля класса. */
    public Map<String, Object> getExtra() {
        return extra;
    }
}
