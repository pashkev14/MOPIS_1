package ru.etu.mopis.configeditor.draft;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Редактируемое состояние шаблона процесса.
 */
public final class StateDraft {

    private String id = "";
    private String title = "";
    private boolean initial;
    private boolean isFinal;
    private final Set<String> roles = new LinkedHashSet<>();
    private final Map<String, Object> extra = new LinkedHashMap<>();

    public StateDraft() {
    }

    public StateDraft(String id, String title) {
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

    public boolean isInitial() {
        return initial;
    }

    public void setInitial(boolean initial) {
        this.initial = initial;
    }

    public boolean isFinal() {
        return isFinal;
    }

    public void setFinal(boolean isFinal) {
        this.isFinal = isFinal;
    }

    public Set<String> getRoles() {
        return roles;
    }

    public void setRoles(Iterable<String> newRoles) {
        roles.clear();
        if (newRoles != null) {
            for (String role : newRoles) {
                if (role != null && !role.isBlank()) {
                    roles.add(role.trim());
                }
            }
        }
    }

    public Map<String, Object> getExtra() {
        return extra;
    }
}
