package ru.etu.mopis.configeditor.draft;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Редактируемая роль.
 */
public final class RoleDraft {

    private String id = "";
    private String title = "";
    private final Map<String, Object> extra = new LinkedHashMap<>();

    public RoleDraft() {
    }

    public RoleDraft(String id, String title) {
        this.id = id;
        this.title = title;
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

    public Map<String, Object> getExtra() {
        return extra;
    }
}
