package ru.etu.mopis.auth;

/**
 * Слушатель изменения сессии. Вызывается сервисом синхронно в потоке, который выполнил
 * {@code open}/{@code logout} (в UI это EDT).
 */
public interface SessionListener {

    /** Открыта новая сессия (вход или смена пользователя). */
    default void onSessionChanged(Session session) {
    }

    /** Текущая сессия закрыта. */
    default void onLogout() {
    }
}
