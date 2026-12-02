package ru.etu.mopis.ui.main;

import java.util.List;

import ru.etu.mopis.ui.objects.ObjectCardModel;
import ru.etu.mopis.ui.objects.ObjectRow;

/**
 * Главное представление: список объектов, карточка, статус и текущий пользователь.
 */
public interface MainView {

    /** Показать строки таблицы объектов. */
    void showObjects(List<ObjectRow> rows);

    /** Показать карточку объекта; {@code null} очищает карточку. */
    void showCard(ObjectCardModel.Card card);

    /** Показать сообщение в статусной строке. */
    void showStatus(String message);

    /** Показать текущего пользователя в статусной строке. */
    void showUser(String label);
}
