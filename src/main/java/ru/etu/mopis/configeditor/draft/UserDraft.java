package ru.etu.mopis.configeditor.draft;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import ru.etu.mopis.auth.PasswordHash;

/**
 * Редактируемый пользователь.
 *
 * <p>Открытый пароль здесь не хранится никогда: только {@link PasswordHash}. {@code null}
 * означает «пароль не задан», и тогда writer не пишет {@code password_hash}.</p>
 */
public final class UserDraft {

    private String id = "";
    private String name = "";
    private final Set<String> roles = new LinkedHashSet<>();
    private PasswordHash passwordHash;
    private final Map<String, Object> extra = new LinkedHashMap<>();

    public UserDraft() {
    }

    public UserDraft(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = Objects.requireNonNullElse(id, "");
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = Objects.requireNonNullElse(name, "");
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

    public Optional<PasswordHash> getPasswordHash() {
        return Optional.ofNullable(passwordHash);
    }

    /** Задать готовый хеш (открытый пароль в черновик не попадает). */
    public void setPasswordHash(PasswordHash passwordHash) {
        this.passwordHash = passwordHash;
    }

    public void clearPassword() {
        this.passwordHash = null;
    }

    public boolean hasPassword() {
        return passwordHash != null;
    }

    public Map<String, Object> getExtra() {
        return extra;
    }
}
