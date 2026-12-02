package ru.etu.mopis.ui.process;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import ru.etu.mopis.command.CommandMessage;
import ru.etu.mopis.command.CommandResult;
import ru.etu.mopis.error.CommandOutcome;
import ru.etu.mopis.fsm.ActionPreview;
import ru.etu.mopis.fsm.ProcessInstance;
import ru.etu.mopis.fsm.StartAvailability;
import ru.etu.mopis.fsm.State;
import ru.etu.mopis.fsm.StateMachine;
import ru.etu.mopis.type.Obj;
import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.user.User;

/**
 * Сценарии панели процесса: запуск и выполнение действий.
 *
 * <p>Единственный путь исполнения — {@link ru.etu.mopis.command.ProcessService#send}.
 * Пользователь команды берётся из сессии. Предпросмотр
 * ({@link ru.etu.mopis.auth.AuthorizationService}) только читает и не меняет состояние.</p>
 */
public final class ProcessPresenter {

    private final AppContext context;
    private final ProcessView view;
    private String objectId;
    private ProcessViewState state;
    private List<ActionPreview> actions = List.of();

    public ProcessPresenter(AppContext context, ProcessView view) {
        this.context = Objects.requireNonNull(context, "context");
        this.view = Objects.requireNonNull(view, "view");
    }

    /** Выбрать объект для панели процесса. */
    public void selectObject(String objectId) {
        this.objectId = objectId;
        refresh();
    }

    /** Очистить панель. */
    public void clear() {
        this.objectId = null;
        this.state = null;
        this.actions = List.of();
        view.showProcess(null, List.of());
    }

    /** Перечитать состояние процесса и предпросмотр действий. */
    public void refresh() {
        User user = context.sessions().currentUser().orElse(null);
        if (objectId == null) {
            state = null;
            actions = List.of();
            view.showProcess(null, List.of());
            return;
        }
        Optional<Obj> found = context.objects().find(objectId);
        if (found.isEmpty()) {
            state = null;
            actions = List.of();
            view.showProcess(null, List.of());
            view.showProcessRejected("объект не найден: " + objectId);
            return;
        }
        Obj object = found.get();
        ProcessInstance instance = context.engine().instanceOf(object.id()).orElse(null);
        StateMachine machine = context.model().templates().forClass(object.classId()).orElse(null);

        StartAvailability start = user == null
                ? StartAvailability.deny("вход не выполнен")
                : context.authz().canStart(user, object.id());
        List<ActionPreview> previews = user == null
                ? List.of()
                : context.authz().availableActions(user, object.id());

        String stateId = instance == null ? null : instance.stateId();
        String stateTitle = null;
        if (instance != null && machine != null) {
            stateTitle = machine.state(instance.stateId()).title();
        }
        List<StateSummary> states = summaries(machine, stateId);
        state = new ProcessViewState(
                object.id(),
                object.classId(),
                instance == null ? null : instance.processId(),
                machine == null ? "нет шаблона процесса" : machine.title(),
                instance != null,
                stateId,
                stateTitle,
                start.allowed(),
                start.reason(),
                states);
        actions = previews;
        view.showProcess(state, actions);
    }

    private static List<StateSummary> summaries(StateMachine machine, String currentStateId) {
        if (machine == null) {
            return List.of();
        }
        List<StateSummary> summaries = new ArrayList<>();
        for (State stateItem : machine.states().values()) {
            summaries.add(new StateSummary(stateItem.id(), stateItem.title(), stateItem.isInitial(),
                    stateItem.isFinal(), currentStateId != null && currentStateId.equals(stateItem.id())));
        }
        return List.copyOf(summaries);
    }

    /** Запустить процесс над выбранным объектом. */
    public boolean startProcess() {
        Optional<User> user = context.sessions().currentUser();
        if (user.isEmpty()) {
            view.showProcessRejected("вход не выполнен");
            return false;
        }
        if (objectId == null) {
            view.showProcessRejected("объект не выбран");
            return false;
        }
        return handle(context.service().send(
                CommandMessage.start(user.get().id(), objectId)));
    }

    /** Выполнить действие над выбранным объектом. */
    public boolean execute(String actionId) {
        Optional<User> user = context.sessions().currentUser();
        if (user.isEmpty()) {
            view.showProcessRejected("вход не выполнен");
            return false;
        }
        if (objectId == null) {
            view.showProcessRejected("объект не выбран");
            return false;
        }
        if (actionId == null || actionId.isBlank()) {
            view.showProcessRejected("действие не выбрано");
            return false;
        }
        return handle(context.service().send(
                CommandMessage.action(user.get().id(), objectId, actionId)));
    }

    private boolean handle(CommandResult result) {
        if (result.outcome() == CommandOutcome.ACCEPTED) {
            view.showProcessStatus("Выполнено. Состояние: " + result.stateAfter());
        } else if (result.outcome() == CommandOutcome.REJECTED) {
            view.showProcessRejected(result.reason());
        } else {
            view.showProcessError("Ошибка выполнения", result.reason());
        }
        refresh();
        return result.outcome() == CommandOutcome.ACCEPTED;
    }

    public Optional<String> selectedObjectId() {
        return Optional.ofNullable(objectId);
    }

    public Optional<ProcessViewState> currentState() {
        return Optional.ofNullable(state);
    }

    public List<ActionPreview> currentActions() {
        return actions;
    }

    /** Действия, исполнимые прямо сейчас (для схемы). */
    public List<String> executableActionIds() {
        return actions.stream()
                .filter(ActionPreview::executable)
                .map(ActionPreview::actionId)
                .toList();
    }
}
