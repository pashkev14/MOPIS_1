package ru.etu.mopis.auth;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import ru.etu.mopis.fsm.ActionPreview;
import ru.etu.mopis.fsm.ProcessEngine;
import ru.etu.mopis.fsm.StartAvailability;
import ru.etu.mopis.user.User;

/**
 * Тонкий фасад авторизации для UI.
 *
 * <p>Не содержит собственной копии проверок ролей и условий: {@code canStart} и
 * {@code availableActions} только делегируют {@link ProcessEngine#previewStart} и
 * {@link ProcessEngine#previewActions}. Окончательное решение остаётся за движком.</p>
 */
public final class AuthorizationService {

    private final ProcessEngine engine;

    public AuthorizationService(ProcessEngine engine) {
        this.engine = Objects.requireNonNull(engine, "engine");
    }

    /** Может ли пользователь запустить процесс над объектом. */
    public StartAvailability canStart(User user, String objectId) {
        return engine.previewStart(user, objectId);
    }

    /** Все действия из текущего состояния с причинами доступности. */
    public List<ActionPreview> availableActions(User user, String objectId) {
        return engine.previewActions(user, objectId);
    }

    /**
     * Предпросмотр одного действия.
     *
     * @throws IllegalArgumentException если действие отсутствует в текущем состоянии
     */
    public ActionPreview availability(User user, String objectId, String actionId) {
        return availableActions(user, objectId).stream()
                .filter(preview -> preview.actionId().equals(actionId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "действие недоступно в текущем состоянии: " + actionId));
    }

    /** Предпросмотр действия без исключения. */
    public Optional<ActionPreview> findAvailability(User user, String objectId, String actionId) {
        return availableActions(user, objectId).stream()
                .filter(preview -> preview.actionId().equals(actionId))
                .findFirst();
    }
}
