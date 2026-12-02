package ru.etu.mopis.fsm;

/**
 * Результат предпросмотра запуска процесса.
 *
 * <p>Статические фабрики названы {@link #permit()} и {@link #deny(String)}, потому что
 * имя {@code allowed} занято аксессором record-компонента.</p>
 *
 * @param allowed разрешён ли запуск
 * @param reason  причина отказа или {@code null} при успехе
 */
public record StartAvailability(boolean allowed, String reason) {

    public StartAvailability {
        if (allowed && reason != null) {
            throw new IllegalArgumentException("у разрешённого запуска нет причины отказа");
        }
        if (!allowed && (reason == null || reason.isBlank())) {
            throw new IllegalArgumentException("у отказа должна быть причина");
        }
    }

    public static StartAvailability permit() {
        return new StartAvailability(true, null);
    }

    public static StartAvailability deny(String reason) {
        return new StartAvailability(false, reason);
    }
}
