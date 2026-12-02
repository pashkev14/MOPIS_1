package ru.etu.mopis.service;

import ru.etu.mopis.type.Obj;

/**
 * Уведомления об изменении объектов (для UI). Слушатели вызываются после успешной
 * мутации репозитория; исключение слушателя не откатывает изменение, а пишется в stderr.
 */
public interface ObjectChangeListener {

    void onCreated(Obj object);

    void onUpdated(Obj previous, Obj updated);

    void onDeleted(String objectId);
}
