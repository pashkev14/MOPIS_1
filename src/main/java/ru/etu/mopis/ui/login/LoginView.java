package ru.etu.mopis.ui.login;

import java.util.List;

/**
 * Представление диалога входа. Реализуется Swing-диалогом; в тестах — фейковая вьюха.
 */
public interface LoginView {

    /** Заполнить список пользователей. */
    void showUsers(List<UserItem> users);

    /** Показать текст ошибки (красным). */
    void showError(String message);

    /** Скрыть ошибку. */
    void clearError();

    /** Заблокировать/разблокировать ввод на время проверки. */
    void setBusy(boolean busy);

    /** Закрыть диалог после успешного входа. */
    void closeDialog();
}
