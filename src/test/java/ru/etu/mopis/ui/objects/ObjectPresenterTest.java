package ru.etu.mopis.ui.objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.command.CommandMessage;
import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.support.UiTestHarness;

@DisplayName("Presenter объектов")
class ObjectPresenterTest {

    private AppContext context;
    private FakeView view;
    private ObjectPresenter presenter;

    @BeforeEach
    void setUp() {
        context = UiTestHarness.context();
        context.sessions().open(context.model().users().require("ivanov"));
        view = new FakeView();
        presenter = new ObjectPresenter(context, view);
    }

    @Test
    @DisplayName("U4: список объектов передаётся во вьюху")
    void refreshShowsObjects() {
        List<ObjectRow> rows = presenter.refresh();

        assertEquals(rows.size(), view.rows.size());
        assertEquals(context.model().objects().all().size(), rows.size());
    }

    @Test
    @DisplayName("U4: создание, изменение и выбор объекта")
    void createUpdateSelect() {
        assertTrue(presenter.createObject("component", "tmp-1", Map.of("designation", "X")));
        assertNotNull(context.objects().find("tmp-1").orElse(null));
        assertEquals("tmp-1", view.card.objectId());
        assertEquals("tmp-1", presenter.selectedObjectId().orElseThrow());

        assertTrue(presenter.updateObject("tmp-1",
                Map.of("designation", "Y", "suppliers_count", 5)));
        assertEquals("Y", context.objects().find("tmp-1").orElseThrow().value("designation"));
        assertEquals(5L, ((Number) context.objects().find("tmp-1").orElseThrow()
                .value("suppliers_count")).longValue());
        assertTrue(view.status.contains("изменён"));
    }

    @Test
    @DisplayName("U4: дубликат и удаление объекта")
    void duplicateAndDelete() {
        presenter.createObject("component", "tmp-1", Map.of("designation", "X"));

        assertTrue(presenter.duplicateObject("tmp-1", "tmp-2"));
        assertNotNull(context.objects().find("tmp-2").orElse(null));

        assertTrue(presenter.deleteObject("tmp-2"));
        assertTrue(context.objects().find("tmp-2").isEmpty());
    }

    @Test
    @DisplayName("U4: дубликат с занятым id отклоняется с сообщением")
    void duplicateRejectsExistingId() {
        assertFalse(presenter.duplicateObject("cmp-1", "cmp-custom"));
        assertTrue(view.error.contains("уже существует"));
    }

    @Test
    @DisplayName("U4: объект с запущенным процессом удалить нельзя")
    void deleteRunningObjectRejected() {
        context.service().send(CommandMessage.start("ivanov", "cmp-1"));

        assertFalse(presenter.deleteObject("cmp-1"));

        assertTrue(view.error.contains("запущенным процессом"));
        assertTrue(context.objects().find("cmp-1").isPresent());
    }

    @Test
    @DisplayName("U4: неизвестный класс отклоняется сервисом")
    void createUnknownClassRejected() {
        assertFalse(presenter.createObject("missing", "tmp-3", Map.of()));
        assertTrue(view.error.contains("неизвестный класс"));
    }

    private static final class FakeView implements ObjectView {

        private List<ObjectRow> rows = new ArrayList<>();
        private ObjectCardModel.Card card;
        private String status = "";
        private String error = "";

        @Override
        public void showObjects(List<ObjectRow> rows) {
            this.rows = new ArrayList<>(rows);
        }

        @Override
        public void showCard(ObjectCardModel.Card card) {
            this.card = card;
        }

        @Override
        public void showStatus(String message) {
            this.status = message;
        }

        @Override
        public void showObjectError(String message) {
            this.error = message;
        }
    }
}
