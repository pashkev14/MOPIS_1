package ru.etu.mopis.fsm;

import java.util.Objects;

/**
 * Предпросмотр одного действия из текущего состояния процесса.
 *
 * <p>Экземпляр создаётся только {@link ProcessEngine#previewActions} и не меняет состояние.
 * Причина ({@code reason}) равна {@code null} тогда и только тогда, когда действие
 * исполнимо. Приоритет причины: роль → нет перехода → условие → неоднозначность.</p>
 *
 * @param actionId         идентификатор действия
 * @param title            отображаемое название из конфигурации
 * @param known            действие есть в шаблоне (в списке preview всегда {@code true})
 * @param roleAllowed      роль пользователя допускает действие в текущем состоянии
 * @param conditionMatched условие хотя бы одного перехода выполнено
 * @param ambiguous        подходит более одного перехода
 * @param targetStateId    целевое состояние единственного перехода или {@code null}
 * @param reason           причина недоступности или {@code null}
 */
public record ActionPreview(String actionId,
                            String title,
                            boolean known,
                            boolean roleAllowed,
                            boolean conditionMatched,
                            boolean ambiguous,
                            String targetStateId,
                            String reason) {

    public ActionPreview {
        Objects.requireNonNull(actionId, "actionId");
    }

    /** Действие можно выполнить прямо сейчас (совпадает с решением {@link ProcessEngine#act}). */
    public boolean executable() {
        return known && roleAllowed && conditionMatched && !ambiguous && reason == null;
    }
}
