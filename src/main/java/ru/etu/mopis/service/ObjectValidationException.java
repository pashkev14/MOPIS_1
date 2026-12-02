package ru.etu.mopis.service;

import java.util.Optional;

/**
 * Ошибка проверки объекта: неизвестный класс, недопустимый id, лишнее поле, неверный тип
 * значения или запрет удаления. Сообщение пригодно для показа пользователю.
 */
public class ObjectValidationException extends RuntimeException {

    private final String field;

    public ObjectValidationException(String message) {
        this(null, message);
    }

    public ObjectValidationException(String field, String message) {
        super(field == null ? message : "поле '" + field + "': " + message);
        this.field = field;
    }

    public ObjectValidationException(String field, String message, Throwable cause) {
        super(field == null ? message : "поле '" + field + "': " + message, cause);
        this.field = field;
    }

    /** Имя поля, если ошибка связана с конкретным параметром. */
    public Optional<String> field() {
        return Optional.ofNullable(field);
    }
}
