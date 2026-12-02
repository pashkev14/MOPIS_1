package ru.etu.mopis.ui.objects;

/**
 * Строка таблицы объектов.
 *
 * @param id         идентификатор объекта
 * @param classId    идентификатор класса
 * @param classTitle отображаемое название класса
 * @param stateId    текущее состояние процесса или {@code null}
 * @param stateTitle отображаемое состояние или {@code null}
 * @param processId  идентификатор запущенного процесса или {@code null}
 * @param actionCount число исполнимо доступных действий для текущего пользователя
 * @param running    запущен ли процесс
 */
public record ObjectRow(String id,
                        String classId,
                        String classTitle,
                        String stateId,
                        String stateTitle,
                        String processId,
                        int actionCount,
                        boolean running) {
}
