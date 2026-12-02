package ru.etu.mopis.configeditor.users;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import ru.etu.mopis.auth.PasswordHash;
import ru.etu.mopis.auth.PasswordHasher;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.RoleDraft;
import ru.etu.mopis.configeditor.draft.UserDraft;
import ru.etu.mopis.configeditor.validate.DraftValidator;
import ru.etu.mopis.configeditor.validate.ValidationIssue;
import ru.etu.mopis.configeditor.validate.ValidationIssue.Tab;

/**
 * Логика вкладки «Пользователи и роли».
 *
 * <p>Пароль задаётся отдельной операцией: он проверяется на длину, сразу хешируется
 * PBKDF2 и сохраняется только как {@link PasswordHash}. Открытый пароль не хранится в
 * черновике и не возвращается наружу; переданный {@code char[]} обнуляется.</p>
 */
public final class UserEditorPresenter {

    /** Строка таблицы ролей. */
    public record RoleRow(String id, String title, int usageCount) {
    }

    /** Строка таблицы пользователей. */
    public record UserRow(String id, String name, List<String> roles, boolean passwordSet) {
    }

    /** Результат операции. */
    public record Result(boolean ok, String message) {

        static Result ok(String message) {
            return new Result(true, message);
        }

        static Result fail(String message) {
            return new Result(false, message);
        }
    }

    /** Представление вкладки; в тестах — фейк. */
    public interface View {
        void showRoles(List<RoleRow> roles);

        void showUsers(List<UserRow> users);

        void showMessage(String message);

        void showError(String message);
    }

    private final ConfigurationDraft draft;
    private final View view;
    private final PasswordHasher hasher;
    private final Runnable onChange;

    public UserEditorPresenter(ConfigurationDraft draft, View view, PasswordHasher hasher,
                               Runnable onChange) {
        this.draft = Objects.requireNonNull(draft, "draft");
        this.view = Objects.requireNonNull(view, "view");
        this.hasher = Objects.requireNonNull(hasher, "hasher");
        this.onChange = onChange == null ? () -> { } : onChange;
    }

    public void refresh() {
        view.showRoles(roles());
        view.showUsers(users());
    }

    public List<RoleRow> roles() {
        List<RoleRow> rows = new ArrayList<>();
        for (RoleDraft role : draft.getRoles()) {
            rows.add(new RoleRow(role.getId(), role.getTitle(), usages(role.getId()).size()));
        }
        return List.copyOf(rows);
    }

    public List<UserRow> users() {
        List<UserRow> rows = new ArrayList<>();
        for (UserDraft user : draft.getUsers()) {
            rows.add(new UserRow(user.getId(), user.getName(), List.copyOf(user.getRoles()),
                    user.hasPassword()));
        }
        return List.copyOf(rows);
    }

    /** Где используется роль: для запрета удаления и подсказки пользователю. */
    public List<String> usages(String roleId) {
        List<String> usages = new ArrayList<>();
        for (UserDraft user : draft.getUsers()) {
            if (user.getRoles().contains(roleId)) {
                usages.add("пользователь " + user.getId());
            }
        }
        if (draft.getProcess().getCreateRoles().contains(roleId)) {
            usages.add("create_roles");
        }
        for (var state : draft.getProcess().getStates()) {
            if (state.getRoles().contains(roleId)) {
                usages.add("состояние " + state.getId());
            }
        }
        return usages;
    }

    public Result addRole(String id, String title) {
        String roleId = id == null ? "" : id.trim();
        if (roleId.isEmpty()) {
            return fail("не задан id роли");
        }
        if (draft.findRole(roleId).isPresent()) {
            return fail("роль уже существует: " + roleId);
        }
        draft.getRoles().add(new RoleDraft(roleId, title == null ? roleId : title.trim()));
        changed("Роль добавлена: " + roleId);
        return Result.ok("Роль добавлена: " + roleId);
    }

    public Result renameRole(String roleId, String newTitle) {
        RoleDraft role = draft.findRole(roleId).orElse(null);
        if (role == null) {
            return fail("роль не найдена: " + roleId);
        }
        if (newTitle == null || newTitle.isBlank()) {
            return fail("название роли не может быть пустым");
        }
        role.setTitle(newTitle.trim());
        changed("Роль изменена: " + roleId);
        return Result.ok("Роль изменена: " + roleId);
    }

    /** Удаление используемой роли запрещено; возвращается список ссылок. */
    public Result removeRole(String roleId) {
        RoleDraft role = draft.findRole(roleId).orElse(null);
        if (role == null) {
            return fail("роль не найдена: " + roleId);
        }
        List<String> usages = usages(roleId);
        if (!usages.isEmpty()) {
            return fail("нельзя удалить роль '" + roleId + "': она используется ("
                    + String.join(", ", usages) + ")");
        }
        draft.getRoles().remove(role);
        changed("Роль удалена: " + roleId);
        return Result.ok("Роль удалена: " + roleId);
    }

    public Result addUser(String id, String name, List<String> roles) {
        String userId = id == null ? "" : id.trim();
        if (userId.isEmpty()) {
            return fail("не задан id пользователя");
        }
        if (draft.findUser(userId).isPresent()) {
            return fail("пользователь уже существует: " + userId);
        }
        UserDraft user = new UserDraft(userId, name == null ? userId : name.trim());
        user.setRoles(roles);
        draft.getUsers().add(user);
        changed("Пользователь добавлен: " + userId);
        return Result.ok("Пользователь добавлен: " + userId);
    }

    public Result updateUser(String userId, String name, List<String> roles) {
        UserDraft user = draft.findUser(userId).orElse(null);
        if (user == null) {
            return fail("пользователь не найден: " + userId);
        }
        user.setName(name == null ? "" : name.trim());
        user.setRoles(roles);
        changed("Пользователь изменён: " + userId);
        return Result.ok("Пользователь изменён: " + userId);
    }

    public Result removeUser(String userId) {
        UserDraft user = draft.findUser(userId).orElse(null);
        if (user == null) {
            return fail("пользователь не найден: " + userId);
        }
        draft.getUsers().remove(user);
        changed("Пользователь удалён: " + userId);
        return Result.ok("Пользователь удалён: " + userId);
    }

    /**
     * Задать пароль: проверка длины и совпадения, затем PBKDF2-хеш.
     * Переданные массивы обнуляются в любом случае; открытый пароль нигде не остаётся.
     */
    public Result setPassword(String userId, char[] password, char[] confirmation) {
        try {
            UserDraft user = draft.findUser(userId).orElse(null);
            if (user == null) {
                return fail("пользователь не найден: " + userId);
            }
            String problem = DraftValidator.checkNewPassword(password, confirmation);
            if (!problem.isEmpty()) {
                return fail(problem);
            }
            PasswordHash hash = hasher.hash(password);
            user.setPasswordHash(hash);
            changed("Пароль задан: " + userId);
            return Result.ok("Пароль задан: " + userId);
        } finally {
            PasswordHasher.clear(password);
            PasswordHasher.clear(confirmation);
        }
    }

    public Result clearPassword(String userId) {
        UserDraft user = draft.findUser(userId).orElse(null);
        if (user == null) {
            return fail("пользователь не найден: " + userId);
        }
        user.clearPassword();
        changed("Пароль сброшен: " + userId);
        return Result.ok("Пароль сброшен: " + userId);
    }

    /** Роли, допустимые для выбора у пользователя. */
    public Set<String> roleIds() {
        Set<String> ids = new LinkedHashSet<>();
        draft.getRoles().forEach(role -> ids.add(role.getId()));
        return ids;
    }

    public Optional<UserDraft> user(String userId) {
        return draft.findUser(userId);
    }

    /** Замечания валидатора по вкладке пользователей. */
    public List<ValidationIssue> issues() {
        return new DraftValidator().validate(draft).stream()
                .filter(issue -> issue.tab() == Tab.USERS)
                .toList();
    }

    /** Карта «id → название» для отображения ролей. */
    public Map<String, String> roleTitles() {
        Map<String, String> titles = new LinkedHashMap<>();
        draft.getRoles().forEach(role -> titles.put(role.getId(), role.getTitle()));
        return titles;
    }

    private Result fail(String message) {
        view.showError(message);
        return Result.fail(message);
    }

    private void changed(String message) {
        onChange.run();
        view.showMessage(message);
        refresh();
    }
}
