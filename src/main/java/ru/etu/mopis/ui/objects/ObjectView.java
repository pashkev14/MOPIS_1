package ru.etu.mopis.ui.objects;

import java.util.List;

/**
 * Представление списка объектов и карточки. Реализуется главным окном; в тестах —
 * фейковая вьюха, записывающая вызовы.
 */
public interface ObjectView {

    /** Показать строки таблицы объектов. */
    void showObjects(List<ObjectRow> rows);

    /** Показать карточку объекта; {@code null} очищает карточку. */
    void showCard(ObjectCardModel.Card card);

    /** Показать сообщение в статусной строке. */
    void showStatus(String message);

    /** Показать ошибку операции с объектом. */
    void showObjectError(String message);
}
