package ru.etu.mopis.user;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

import ru.etu.mopis.auth.PasswordHash;

/**
 * Пользователь системы с одной или несколькими ролями.
 *
 * <p>Хеш пароля необязателен и хранится отдельно от ролей; отсутствие хеша запрещает
 * GUI-вход, но не меняет роли и исполнение процесса по явно указанному пользователю.
 * {@link #toString()} не раскрывает хеш.</p>
 */
public final class User {

    private final String id;
    private final String name;
    private final Set<String> roles;
    private final PasswordHash passwordHash;

    public User(String id, String name, Collection<String> roles) {
        this(id, name, roles, null);
    }

    public User(String id, String name, Collection<String> roles, PasswordHash passwordHash) {
        this.id = id;
        this.name = name;
        this.roles = Collections.unmodifiableSet(new LinkedHashSet<>(roles));
        this.passwordHash = passwordHash;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public Set<String> roles() {
        return roles;
    }

    /** Сохранённый хеш пароля; пусто, если пароль не задан. */
    public Optional<PasswordHash> passwordHash() {
        return Optional.ofNullable(passwordHash);
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public boolean hasAnyRole(Collection<String> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return false;
        }
        for (String role : candidates) {
            if (roles.contains(role)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String toString() {
        return "User[" + id + ":" + roles + "]";
    }
}
