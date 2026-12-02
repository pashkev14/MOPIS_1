package ru.etu.mopis.ui.login;

import java.util.List;
import java.util.Objects;

import ru.etu.mopis.auth.AuthResult;
import ru.etu.mopis.auth.AuthStatus;
import ru.etu.mopis.auth.Authenticator;
import ru.etu.mopis.auth.PasswordHasher;
import ru.etu.mopis.auth.SessionService;
import ru.etu.mopis.ui.common.Scheduler;
import ru.etu.mopis.user.UserDirectory;

/**
 * Логика входа: список пользователей, проверка пароля, блокировка после серии неудач.
 *
 * <p>Не зависит от Swing и не создаёт таймеров: планировщик инжектируется. Пароль
 * существует только как {@code char[]} и обнуляется после каждой попытки. Статусы
 * {@code INVALID} и {@code UNKNOWN} показываются одинаково, чтобы не раскрывать
 * существование пользователя.</p>
 */
public final class LoginPresenter {

    /** Число неудачных попыток до задержки. */
    public static final int MAX_FAILURES = 5;

    /** Задержка после серии неудач, мс. */
    public static final long LOCKOUT_MILLIS = 2_000L;

    private static final String INVALID_MESSAGE = "Неверный пользователь или пароль";
    private static final String NO_PASSWORD_MESSAGE =
            "Для пользователя не задан пароль. Задайте его в редакторе конфигурации";
    private static final String LOCKOUT_MESSAGE =
            "Слишком много неудачных попыток. Подождите немного и повторите вход";
    private static final String NO_USER_MESSAGE = "Выберите пользователя";

    private final UserDirectory users;
    private final Authenticator authenticator;
    private final SessionService sessions;
    private final LoginView view;
    private final Scheduler scheduler;

    private int failures;
    private boolean busy;
    private boolean lockedOut;
    private boolean authenticated;

    public LoginPresenter(UserDirectory users,
                          Authenticator authenticator,
                          SessionService sessions,
                          LoginView view,
                          Scheduler scheduler) {
        this.users = Objects.requireNonNull(users, "users");
        this.authenticator = Objects.requireNonNull(authenticator, "authenticator");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.view = Objects.requireNonNull(view, "view");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
    }

    /** Заполнить список пользователей (вызывается диалогом после сборки компонентов). */
    public void init() {
        List<UserItem> items = users.users().values().stream().map(UserItem::of).toList();
        view.showUsers(items);
        view.clearError();
    }

    /**
     * Попытка входа. Массив пароля обнуляется в любом случае.
     *
     * @return {@code true}, если вход выполнен
     */
    public boolean attempt(String userId, char[] password) {
        if (busy || lockedOut) {
            PasswordHasher.clear(password);
            return false;
        }
        if (userId == null || userId.isBlank()) {
            PasswordHasher.clear(password);
            view.showError(NO_USER_MESSAGE);
            return false;
        }
        busy = true;
        view.setBusy(true);
        try {
            AuthResult result = authenticator.authenticate(userId, password);
            if (result.status() == AuthStatus.OK) {
                sessions.open(result.user());
                failures = 0;
                authenticated = true;
                view.clearError();
                view.closeDialog();
                return true;
            }
            if (result.status() == AuthStatus.NO_PASSWORD) {
                view.showError(NO_PASSWORD_MESSAGE);
                return false;
            }
            registerFailure();
            return false;
        } finally {
            PasswordHasher.clear(password);
            busy = false;
            if (!lockedOut) {
                view.setBusy(false);
            }
        }
    }

    /** Смена пользователя в списке сбрасывает счётчик неудач. */
    public void userChanged() {
        if (!lockedOut) {
            failures = 0;
            view.clearError();
        }
    }

    /** Отмена входа: диалог закрывается без сессии. */
    public void cancel() {
        authenticated = false;
        view.closeDialog();
    }

    private void registerFailure() {
        failures++;
        if (failures >= MAX_FAILURES) {
            failures = 0;
            lockedOut = true;
            view.showError(LOCKOUT_MESSAGE);
            view.setBusy(true);
            scheduler.schedule(LOCKOUT_MILLIS, () -> {
                lockedOut = false;
                view.setBusy(false);
            });
            return;
        }
        view.showError(INVALID_MESSAGE);
    }

    public boolean isAuthenticated() {
        return authenticated;
    }

    public boolean isBusy() {
        return busy;
    }

    public boolean isLockedOut() {
        return lockedOut;
    }

    public int failures() {
        return failures;
    }
}
