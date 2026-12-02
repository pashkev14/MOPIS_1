package ru.etu.mopis.ui.graph;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.fsm.StateMachine;
import ru.etu.mopis.fsm.Transition;
import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.support.UiTestHarness;

@DisplayName("Модель схемы состояний")
class StateGraphModelTest {

    private AppContext context;
    private StateMachine machine;
    private StateGraphModel model;

    @BeforeEach
    void setUp() {
        context = UiTestHarness.context();
        machine = context.model().templates().requireForClass("component");
        model = StateGraphModel.build(machine, context.model().classes(),
                machine.initialState().id(), Set.of("declare"));
    }

    @Test
    @DisplayName("U9: все состояния и переходы попадают в схему")
    void buildsNodesAndEdges() {
        assertEquals(machine.states().size(), model.nodes().size());
        assertEquals(machine.transitions().size(), model.edges().size());
        for (GraphNode node : model.nodes()) {
            assertNotNull(model.node(node.id()).orElse(null));
            assertTrue(node.x() + node.width() <= model.width());
            assertTrue(node.y() + node.height() <= model.height());
        }
    }

    @Test
    @DisplayName("U9: текущее состояние выделено")
    void marksCurrentState() {
        GraphNode current = model.currentNode().orElseThrow();

        assertEquals(machine.initialState().id(), current.id());
        long currentCount = model.nodes().stream().filter(GraphNode::current).count();
        assertEquals(1, currentCount);
        assertTrue(model.node(machine.initialState().id()).orElseThrow().current());
    }

    @Test
    @DisplayName("U9: доступные переходы отличаются от недоступных")
    void marksAvailableEdges() {
        GraphEdge declared = edge("declare");
        GraphEdge submit = edge("submit");

        assertTrue(declared.available());
        assertFalse(submit.available());
        assertEquals("declare", declared.actionId());
    }

    @Test
    @DisplayName("U9: условие перехода форматируется текстом")
    void formatsConditions() {
        GraphEdge withCondition = edge("declare");
        assertTrue(withCondition.condition().contains("И"));

        Transition unconditional = machine.transitions().stream()
                .filter(transition -> transition.condition() instanceof ru.etu.mopis.expr.Always)
                .findFirst().orElseThrow();
        GraphEdge edge = model.edges().stream()
                .filter(item -> item.actionId().equals(unconditional.actionId())
                        && item.fromId().equals(unconditional.sourceId()))
                .findFirst().orElseThrow();
        assertEquals("всегда", edge.condition());
    }

    @Test
    @DisplayName("U9: без текущего состояния выделения нет")
    void withoutCurrentState() {
        StateGraphModel empty = StateGraphModel.build(machine, context.model().classes(), null, List.of());

        assertTrue(empty.currentNode().isEmpty());
        assertEquals(machine.states().size(), empty.nodes().size());
    }

    private GraphEdge edge(String actionId) {
        return model.edges().stream()
                .filter(edge -> edge.actionId().equals(actionId))
                .findFirst().orElseThrow();
    }
}
