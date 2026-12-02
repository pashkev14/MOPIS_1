package ru.etu.mopis.configeditor.users;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.auth.PasswordHasher;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.draft.RoleDraft;
import ru.etu.mopis.configeditor.draft.UserDraft;
import ru.etu.mopis.configeditor.support.DraftFixtures;

@DisplayName("E9: presenter пользователей и ролей")
class UserEditorPresenterTest {

    private ConfigurationDraft draft;
    private FakeView view;
    private UserEditorPresenter presenter;
    private int changeCount;

    @BeforeEach
    void setUp() {
        draft = DraftFixtures.minimal();
        view = new FakeView();
        changeCount = 0;
        presenter = new UserEditorPresenter(draft, view, new PasswordHasher(1_000),
                () -> changeCount++);
        presenter.refresh();
    }

    @Test
    @DisplayName("E9: таблицы ролей и пользователей заполняются")
    void showsTables() {
        assertEquals(1, view.roles.size());
        assertEquals(4, view.roles.getFirst().usageCount(), "пользователь, старт и состояние");
        assertEquals(1, view.users.size());
        assertEquals(List.of("worker"), view.users.getFirst().roles());
        assertFalse(view.users.getFirst().passwordSet());
    }

    @Test
    @DisplayName("E9: добавление и переименование роли")
    void addAndRenameRole() {
        assertTrue(presenter.addRole("reviewer", "Проверяющий").ok());
        assertTrue(draft.findRole("reviewer").isPresent());

        assertTrue(presenter.renameRole("reviewer", "Проверка").ok());
        assertEquals("Проверка", draft.findRole("reviewer").orElseThrow().getTitle());

        assertFalse(presenter.addRole("reviewer", "Дубль").ok());
        assertFalse(presenter.renameRole("ghost", "X").ok());
    }

    @Test
    @DisplayName("E9: используемую роль удалить нельзя, свободную — можно")
    void roleUsageBlocksRemoval() {
        UserEditorPresenter.Result used = presenter.removeRole("worker");

        assertFalse(used.ok());
        assertTrue(used.message().contains("пользователь user-1"));
        assertTrue(draft.findRole("worker").isPresent());

        presenter.addRole("spare", "Свободная");
        assertTrue(presenter.removeRole("spare").ok());
    }

    @Test
    @DisplayName("E9: роль, используемая в create_roles и состояниях, тоже защищена")
    void roleUsedByProcessIsProtected() {
        draft.getRoles().add(new RoleDraft("process-role", "Роль процесса"));
        draft.getProcess().setCreateRoles(List.of("worker", "process-role"));
        draft.getProcess().getStates().getFirst().setRoles(List.of("worker", "process-role"));

        assertTrue(presenter.usages("process-role").contains("create_roles"));
        assertTrue(presenter.usages("process-role").stream()
                .anyMatch(usage -> usage.startsWith("состояние")));
        assertFalse(presenter.removeRole("process-role").ok());
    }

    @Test
    @DisplayName("E9: добавление, изменение и удаление пользователя")
    void userLifecycle() {
        assertTrue(presenter.addUser("user-2", "Второй", List.of("worker")).ok());
        assertTrue(presenter.updateUser("user-2", "Второй обновлён", List.of("worker")).ok());
        assertEquals("Второй обновлён", draft.findUser("user-2").orElseThrow().getName());

        assertTrue(presenter.removeUser("user-2").ok());
        assertTrue(draft.findUser("user-2").isEmpty());

        assertFalse(presenter.removeUser("user-2").ok());
        assertFalse(presenter.addUser("user-1", "Дубль", List.of("worker")).ok());
    }

    @Test
    @DisplayName("E9: пароль короче 8 символов отклоняется")
    void shortPasswordRejected() {
        UserEditorPresenter.Result result = presenter.setPassword("user-1",
                "short".toCharArray(), "short".toCharArray());

        assertFalse(result.ok());
        assertTrue(result.message().contains("8"));
        assertFalse(draft.findUser("user-1").orElseThrow().hasPassword());
    }

    @Test
    @DisplayName("E9: несовпадение паролей отклоняется")
    void mismatchRejected() {
        UserEditorPresenter.Result result = presenter.setPassword("user-1",
                "long-password".toCharArray(), "other-password".toCharArray());

        assertFalse(result.ok());
        assertTrue(result.message().contains("не совпадают"));
    }

    @Test
    @DisplayName("E9: корректный пароль хешируется, а переданные массивы обнуляются")
    void passwordIsHashedAndCleared() {
        char[] password = "long-password".toCharArray();
        char[] confirmation = "long-password".toCharArray();

        UserEditorPresenter.Result result = presenter.setPassword("user-1", password, confirmation);

        assertTrue(result.ok(), result::message);
        UserDraft user = draft.findUser("user-1").orElseThrow();
        assertTrue(user.hasPassword());
        assertTrue(new PasswordHasher(1_000).verify("long-password".toCharArray(),
                user.getPasswordHash().orElseThrow()));
        assertTrue(allZero(password), "пароль обнулён");
        assertTrue(allZero(confirmation), "подтверждение обнулено");
        assertEquals(1, changeCount);
    }

    @Test
    @DisplayName("E9: хеш не отображается в таблице, только признак «задан»")
    void hashIsNotShown() {
        presenter.setPassword("user-1", "long-password".toCharArray(),
                "long-password".toCharArray());

        assertTrue(view.users.getFirst().passwordSet());
        assertTrue(view.users.getFirst().toString().indexOf("pbkdf2") < 0);
    }

    @Test
    @DisplayName("E9: сброс пароля")
    void clearPassword() {
        presenter.setPassword("user-1", "long-password".toCharArray(),
                "long-password".toCharArray());

        assertTrue(presenter.clearPassword("user-1").ok());
        assertFalse(draft.findUser("user-1").orElseThrow().hasPassword());
    }

    @Test
    @DisplayName("E9: пустой пароль отклоняется, массивы обнуляются")
    void emptyPasswordRejected() {
        char[] password = new char[0];

        assertFalse(presenter.setPassword("user-1", password, password).ok());
        assertTrue(allZero(password));
    }

    @Test
    @DisplayName("E9: неизвестный пользователь не получает пароль")
    void unknownUserPasswordRejected() {
        assertFalse(presenter.setPassword("ghost", "long-password".toCharArray(),
                "long-password".toCharArray()).ok());
    }

    @Test
    @DisplayName("E9: замечания вкладки относятся к пользователям")
    void issuesBelongToUsersTab() {
        draft.getUsers().getFirst().setRoles(List.of());

        assertFalse(presenter.issues().isEmpty());
        assertTrue(presenter.issues().stream().allMatch(issue ->
                issue.tab() == ru.etu.mopis.configeditor.validate.ValidationIssue.Tab.USERS));
    }

    @Test
    @DisplayName("E9: названия ролей доступны для отображения")
    void roleTitles() {
        assertEquals("Исполнитель", presenter.roleTitles().get("worker"));
        assertTrue(presenter.roleIds().contains("worker"));
    }

    @Test
    @DisplayName("E9: имя пользователя не может быть пустым при переименовании роли")
    void blankRoleTitleRejected() {
        assertFalse(presenter.renameRole("worker", "  ").ok());
    }

    private static boolean allZero(char[] array) {
        for (char value : array) {
            if (value != '\0') {
                return false;
            }
        }
        return true;
    }

    private static final class FakeView implements UserEditorPresenter.View {
        private List<UserEditorPresenter.RoleRow> roles = List.of();
        private List<UserEditorPresenter.UserRow> users = List.of();
        private String message = "";
        private String error = "";

        @Override
        public void showRoles(List<UserEditorPresenter.RoleRow> rows) {
            roles = rows;
        }

        @Override
        public void showUsers(List<UserEditorPresenter.UserRow> rows) {
            users = rows;
        }

        @Override
        public void showMessage(String message) {
            this.message = message;
        }

        @Override
        public void showError(String message) {
            this.error = message;
        }
    }
}
