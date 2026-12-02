package ru.etu.mopis.ui.login;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.auth.Authenticator;
import ru.etu.mopis.auth.PasswordHash;
import ru.etu.mopis.auth.PasswordHasher;
import ru.etu.mopis.auth.SessionService;
import ru.etu.mopis.ui.support.UiTestHarness;
import ru.etu.mopis.user.User;
import ru.etu.mopis.user.UserDirectory;

@DisplayName("Presenter входа")
class LoginPresenterTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-02T09:00:00Z"), ZoneOffset.UTC);
    private static final String PASSWORD = "correct horse battery";

    private FakeView view;
    private UiTestHarness.FakeScheduler scheduler;
    private SessionService sessions;
    private UserDirectory users;
    private LoginPresenter presenter;

    @BeforeEach
    void setUp() {
        PasswordHasher hasher = new PasswordHasher(1_000);
        char[] chars = PASSWORD.toCharArray();
        PasswordHash hash;
        try {
            hash = hasher.hash(chars);
        } finally {
            PasswordHasher.clear(chars);
        }
        User withPassword = new User("user-a", "Пользователь А", List.of("role-a"), hash);
        User withoutPassword = new User("user-b", "Пользователь Б", List.of("role-a"));
        Map<String, String> roles = new LinkedHashMap<>();
        roles.put("role-a", "Роль А");
        Map<String, User> entries = new LinkedHashMap<>();
        entries.put(withPassword.id(), withPassword);
        entries.put(withoutPassword.id(), withoutPassword);
        users = new UserDirectory(roles, entries);

        view = new FakeView();
        scheduler = new UiTestHarness.FakeScheduler();
        sessions = new SessionService(CLOCK, () -> java.util.UUID.fromString(
                "00000000-0000-0000-0000-0000000000aa"));
        presenter = new LoginPresenter(users, new Authenticator(users, hasher), sessions, view, scheduler);
        presenter.init();
    }

    @Test
    @DisplayName("U1: список пользователей заполняется, пароль и хеш не раскрываются")
    void listsUsers() {
        assertEquals(2, view.users.size());
        assertEquals("Пользователь А (user-a)", view.users.getFirst().display());
        assertFalse(view.users.getFirst().display().contains("pbkdf2"));
    }

    @Test
    @DisplayName("U1: верный пароль открывает сессию и закрывает диалог")
    void successfulLogin() {
        char[] password = PASSWORD.toCharArray();

        boolean result = presenter.attempt("user-a", password);

        assertTrue(result);
        assertTrue(presenter.isAuthenticated());
        assertEquals("user-a", sessions.requireUser().id());
        assertTrue(view.closed);
        assertEquals("", view.error);
        assertTrue(allZero(password), "переданный массив пароля обнуляется");
    }

    @Test
    @DisplayName("U1: неверный пароль показывает общую ошибку и не открывает сессию")
    void invalidPassword() {
        char[] password = "wrong".toCharArray();

        boolean result = presenter.attempt("user-a", password);

        assertFalse(result);
        assertEquals("Неверный пользователь или пароль", view.error);
        assertTrue(sessions.current().isEmpty());
        assertEquals(1, presenter.failures());
        assertTrue(allZero(password));
    }

    @Test
    @DisplayName("U1: неизвестный пользователь показывается как неверный пароль")
    void unknownUser() {
        assertFalse(presenter.attempt("missing", "wrong".toCharArray()));

        assertEquals("Неверный пользователь или пароль", view.error);
        assertTrue(sessions.current().isEmpty());
    }

    @Test
    @DisplayName("U1: пользователь без пароля получает отдельное сообщение")
    void userWithoutPassword() {
        assertFalse(presenter.attempt("user-b", PASSWORD.toCharArray()));

        assertTrue(view.error.contains("не задан пароль"));
        assertTrue(sessions.current().isEmpty());
    }

    @Test
    @DisplayName("U1: после пяти неудач включается задержка через планировщик")
    void locksAfterFiveFailures() {
        for (int i = 0; i < LoginPresenter.MAX_FAILURES; i++) {
            assertFalse(presenter.attempt("user-a", "wrong".toCharArray()));
        }

        assertTrue(presenter.isLockedOut());
        assertTrue(view.busy);
        assertEquals(1, scheduler.scheduled());
        assertEquals(LoginPresenter.LOCKOUT_MILLIS, scheduler.delay());
        assertFalse(presenter.attempt("user-a", PASSWORD.toCharArray()),
                "во время задержки вход заблокирован");

        scheduler.runNext();

        assertFalse(presenter.isLockedOut());
        assertFalse(view.busy);
        assertTrue(presenter.attempt("user-a", PASSWORD.toCharArray()));
    }

    @Test
    @DisplayName("U1: смена пользователя сбрасывает счётчик неудач")
    void userChangedResetsFailures() {
        presenter.attempt("user-a", "wrong".toCharArray());
        presenter.attempt("user-a", "wrong".toCharArray());
        assertEquals(2, presenter.failures());

        presenter.userChanged();

        assertEquals(0, presenter.failures());
    }

    @Test
    @DisplayName("U1: без выбранного пользователя вход отклоняется")
    void blankUserRejected() {
        assertFalse(presenter.attempt("  ", PASSWORD.toCharArray()));
        assertEquals("Выберите пользователя", view.error);
    }

    private static boolean allZero(char[] value) {
        for (char item : value) {
            if (item != '\0') {
                return false;
            }
        }
        return true;
    }

    private static final class FakeView implements LoginView {

        private final List<UserItem> users = new ArrayList<>();
        private String error = "";
        private boolean busy;
        private boolean closed;

        @Override
        public void showUsers(List<UserItem> users) {
            this.users.clear();
            this.users.addAll(users);
        }

        @Override
        public void showError(String message) {
            this.error = message;
        }

        @Override
        public void clearError() {
            this.error = "";
        }

        @Override
        public void setBusy(boolean busy) {
            this.busy = busy;
        }

        @Override
        public void closeDialog() {
            this.closed = true;
        }
    }
}
