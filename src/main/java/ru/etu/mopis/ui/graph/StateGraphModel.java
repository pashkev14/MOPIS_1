package ru.etu.mopis.ui.graph;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import ru.etu.mopis.fsm.State;
import ru.etu.mopis.fsm.StateMachine;
import ru.etu.mopis.fsm.Transition;
import ru.etu.mopis.type.ClassRegistry;
import ru.etu.mopis.type.ObjectClass;
import ru.etu.mopis.ui.common.ConditionFormatter;
import ru.etu.mopis.ui.common.UiText;

/**
 * Модель схемы состояний: узлы, рёбра, текущее состояние и доступность переходов.
 * Layout послойный (слева направо), без сторонних библиотек; тестируется без отрисовки.
 */
public final class StateGraphModel {

    /** Ширина узла. */
    public static final int NODE_WIDTH = 180;

    /** Высота узла. */
    public static final int NODE_HEIGHT = 56;

    /** Горизонтальный интервал между слоями. */
    public static final int GAP_X = 100;

    /** Вертикальный интервал между узлами слоя. */
    public static final int GAP_Y = 36;

    /** Отступ от края. */
    public static final int MARGIN = 24;

    private final List<GraphNode> nodes;
    private final List<GraphEdge> edges;
    private final String currentStateId;
    private final int width;
    private final int height;

    private StateGraphModel(List<GraphNode> nodes, List<GraphEdge> edges,
                            String currentStateId, int width, int height) {
        this.nodes = List.copyOf(nodes);
        this.edges = List.copyOf(edges);
        this.currentStateId = currentStateId;
        this.width = width;
        this.height = height;
    }

    /**
     * Построить схему по шаблону.
     *
     * @param machine          шаблон процесса
     * @param classes          реестр классов для названий в условиях
     * @param currentStateId   текущее состояние или {@code null}
     * @param availableActions действия, исполнимые прямо сейчас
     */
    public static StateGraphModel build(StateMachine machine,
                                        ClassRegistry classes,
                                        String currentStateId,
                                        Collection<String> availableActions) {
        Set<String> available = availableActions == null
                ? Set.of() : new LinkedHashSet<>(availableActions);
        Map<String, Integer> ranks = ranks(machine);
        Map<Integer, List<State>> layers = new LinkedHashMap<>();
        for (State state : machine.states().values()) {
            layers.computeIfAbsent(ranks.get(state.id()), ignored -> new ArrayList<>()).add(state);
        }
        List<GraphNode> nodes = new ArrayList<>();
        for (Map.Entry<Integer, List<State>> layer : layers.entrySet()) {
            List<State> states = layer.getValue();
            int x = MARGIN + layer.getKey() * (NODE_WIDTH + GAP_X);
            for (int i = 0; i < states.size(); i++) {
                State state = states.get(i);
                int y = MARGIN + i * (NODE_HEIGHT + GAP_Y);
                nodes.add(new GraphNode(state.id(), state.title(), x, y, NODE_WIDTH, NODE_HEIGHT,
                        state.id().equals(currentStateId)));
            }
        }

        List<GraphEdge> edges = new ArrayList<>();
        for (Transition transition : machine.transitions()) {
            String actionTitle = machine.action(transition.actionId())
                    .map(action -> action.title())
                    .orElse(transition.actionId());
            edges.add(new GraphEdge(transition.sourceId(), transition.targetId(),
                    transition.actionId(), actionTitle,
                    ConditionFormatter.format(transition.condition(), id -> classTitle(classes, id)),
                    available.contains(transition.actionId())));
        }
        int maxX = nodes.stream().mapToInt(node -> node.x() + node.width()).max().orElse(NODE_WIDTH);
        int maxY = nodes.stream().mapToInt(node -> node.y() + node.height()).max().orElse(NODE_HEIGHT);
        return new StateGraphModel(nodes, edges, currentStateId,
                maxX + MARGIN, maxY + MARGIN);
    }

    private static String classTitle(ClassRegistry classes, String classId) {
        Optional<ObjectClass> objectClass = classes.find(classId);
        return objectClass.map(value -> UiText.title(value.title(), value.id())).orElse(classId);
    }

    private static Map<String, Integer> ranks(StateMachine machine) {
        Map<String, Integer> ranks = new LinkedHashMap<>();
        String initial = machine.initialState().id();
        Deque<String> queue = new ArrayDeque<>();
        ranks.put(initial, 0);
        queue.add(initial);
        while (!queue.isEmpty()) {
            String stateId = queue.removeFirst();
            int next = ranks.get(stateId) + 1;
            for (Transition transition : machine.transitions()) {
                if (!transition.sourceId().equals(stateId)) {
                    continue;
                }
                String target = transition.targetId();
                if (!ranks.containsKey(target)) {
                    ranks.put(target, next);
                    queue.addLast(target);
                }
            }
        }
        int fallback = ranks.values().stream().mapToInt(Integer::intValue).max().orElse(0) + 1;
        for (State state : machine.states().values()) {
            ranks.putIfAbsent(state.id(), fallback);
        }
        return ranks;
    }

    public List<GraphNode> nodes() {
        return nodes;
    }

    public List<GraphEdge> edges() {
        return edges;
    }

    public String currentStateId() {
        return currentStateId;
    }

    public Optional<GraphNode> node(String id) {
        return nodes.stream().filter(node -> node.id().equals(id)).findFirst();
    }

    public Optional<GraphNode> currentNode() {
        return currentStateId == null ? Optional.empty() : node(currentStateId);
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }
}
