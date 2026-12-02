package ru.etu.mopis.ui.main;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import ru.etu.mopis.auth.Session;
import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.common.UiText;
import ru.etu.mopis.ui.objects.ObjectCardModel;
import ru.etu.mopis.ui.objects.ObjectRow;
import ru.etu.mopis.ui.objects.ObjectRows;

/**
 * Координатор главного окна: список объектов, выбранный объект, подпись пользователя.
 * Не хранит состояние процесса и не вызывает движок напрямую.
 */
public final class MainPresenter {

    private final AppContext context;
    private final MainView view;
    private String selectedObjectId;

    public MainPresenter(AppContext context, MainView view) {
        this.context = Objects.requireNonNull(context, "context");
        this.view = Objects.requireNonNull(view, "view");
    }

    /** Обновить список объектов и подпись пользователя. */
    public void refresh() {
        List<ObjectRow> rows = ObjectRows.build(context.model(), context.engine(),
                context.sessions().currentUser().orElse(null));
        view.showObjects(rows);
        view.showUser(UiText.userLabel(context.sessions().currentUser().orElse(null)));
    }

    /** Выбрать объект и показать его карточку. */
    public Optional<ObjectCardModel.Card> selectObject(String objectId) {
        selectedObjectId = objectId;
        if (objectId == null) {
            view.showCard(null);
            return Optional.empty();
        }
        try {
            ObjectCardModel.Card card = ObjectCardModel.build(context.model(), objectId);
            view.showCard(card);
            return Optional.of(card);
        } catch (IllegalArgumentException e) {
            selectedObjectId = null;
            view.showCard(null);
            view.showStatus(e.getMessage());
            return Optional.empty();
        }
    }

    /** Новая сессия: обновить подпись, список и карточку. */
    public void onSessionChanged(Session session) {
        refresh();
        if (selectedObjectId != null) {
            selectObject(selectedObjectId);
        }
        view.showStatus("Вход выполнен: " + UiText.userLabel(session == null ? null : session.user()));
    }

    /** Выход: очистить выбор и показать отсутствие сессии. */
    public void onLogout() {
        selectedObjectId = null;
        view.showCard(null);
        view.showUser(UiText.NO_SESSION);
        view.showStatus("Сеанс завершён");
    }

    public Optional<String> selectedObjectId() {
        return Optional.ofNullable(selectedObjectId);
    }

    /** Установить сообщение статуса. */
    public void status(String message) {
        view.showStatus(message);
    }
}
