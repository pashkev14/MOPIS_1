package ru.etu.mopis.configeditor.yaml;

/**
 * Ошибка чтения/записи черновика конфигурации. Сообщение всегда содержит путь до поля.
 */
public class DraftYamlException extends RuntimeException {

    public DraftYamlException(String message) {
        super(message);
    }

    public DraftYamlException(String message, Throwable cause) {
        super(message, cause);
    }
}
