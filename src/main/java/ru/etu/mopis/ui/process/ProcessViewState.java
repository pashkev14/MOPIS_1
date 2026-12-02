package ru.etu.mopis.ui.process;

import java.util.List;

/**
 * Снимок процесса для панели «Процесс».
 *
 * @param objectId     объект
 * @param classId      класс объекта
 * @param processId    идентификатор запущенного процесса или {@code null}
 * @param processTitle название шаблона
 * @param running      запущен ли процесс
 * @param stateId      текущее состояние или {@code null}
 * @param stateTitle   название текущего состояния или {@code null}
 * @param startAllowed можно ли запустить процесс
 * @param startReason  причина запрета запуска или {@code null}
 * @param states       состояния шаблона по порядку конфигурации
 */
public record ProcessViewState(String objectId,
                               String classId,
                               String processId,
                               String processTitle,
                               boolean running,
                               String stateId,
                               String stateTitle,
                               boolean startAllowed,
                               String startReason,
                               List<StateSummary> states) {

    public ProcessViewState {
        states = states == null ? List.of() : List.copyOf(states);
    }
}
