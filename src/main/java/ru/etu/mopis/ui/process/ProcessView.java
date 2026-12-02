package ru.etu.mopis.ui.process;

import java.util.List;

import ru.etu.mopis.fsm.ActionPreview;

/**
 * Представление панели процесса. Реализуется Swing-панелью; в тестах — фейковая вьюха.
 */
public interface ProcessView {

    /** Показать снимок процесса и действия из текущего состояния. */
    void showProcess(ProcessViewState state, List<ActionPreview> actions);

    /** Сообщение об успешном выполнении. */
    void showProcessStatus(String message);

    /** Ожидаемый отказ: жёлтый баннер, состояние не изменилось. */
    void showProcessRejected(String reason);

    /** Ошибка выполнения: заметный баннер/диалог. */
    void showProcessError(String title, String message);
}
