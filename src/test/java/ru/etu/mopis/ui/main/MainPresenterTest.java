package ru.etu.mopis.ui.main;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.auth.Session;
import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.common.UiText;
import ru.etu.mopis.ui.objects.ObjectCardModel;
import ru.etu.mopis.ui.objects.ObjectRow;
import ru.etu.mopis.ui.support.UiTestHarness;

@DisplayName("Presenter главного окна")
class MainPresenterTest {

    private AppContext context;
    private FakeView view;
    private MainPresenter presenter;

    @BeforeEach
    void setUp() {
        context = UiTestHarness.context();
        view = new FakeView();
        presenter = new MainPresenter(context, view);
    }

    @Test
    @DisplayName("U2: список объектов и подпись пользователя обновляются")
    void refreshShowsObjectsAndUser() {
        context.sessions().open(context.model().users().require("ivanov"));

        presenter.refresh();

        assertEquals(context.model().objects().all().size(), view.rows.size());
        assertTrue(view.user.contains("ivanov"));
        assertFalse(view.user.isBlank());
    }

    @Test
    @DisplayName("U2: выбор объекта показывает карточку действующих параметров")
    void selectObjectShowsCard() {
        context.sessions().open(context.model().users().require("ivanov"));
        presenter.refresh();

        ObjectCardModel.Card card = presenter.selectObject("cmp-1").orElseThrow();

        assertEquals("cmp-1", card.objectId());
        assertFalse(card.rows().isEmpty());
        assertEquals("cmp-1", view.card.objectId());
        assertEquals("cmp-1", presenter.selectedObjectId().orElseThrow());
    }

    @Test
    @DisplayName("U2: выбор несуществующего объекта очищает карточку")
    void selectMissingObjectClearsCard() {
        presenter.selectObject("missing");

        assertNull(view.card);
        assertTrue(presenter.selectedObjectId().isEmpty());
        assertTrue(view.status.contains("не найден"));
    }

    @Test
    @DisplayName("U2: выход очищает выбор и показывает отсутствие сессии")
    void logoutClearsSelection() {
        context.sessions().open(context.model().users().require("ivanov"));
        presenter.refresh();
        presenter.selectObject("cmp-1");

        presenter.onLogout();

        assertNull(view.card);
        assertEquals(UiText.NO_SESSION, view.user);
        assertTrue(presenter.selectedObjectId().isEmpty());
    }

    @Test
    @DisplayName("U2: смена пользователя обновляет подпись и сохраняет выбор")
    void sessionChangedKeepsSelection() {
        context.sessions().open(context.model().users().require("ivanov"));
        presenter.refresh();
        presenter.selectObject("cmp-1");

        Session session = context.sessions().open(context.model().users().require("petrov"));
        presenter.onSessionChanged(session);

        assertTrue(view.user.contains("petrov"));
        assertEquals("cmp-1", presenter.selectedObjectId().orElseThrow());
        assertTrue(view.status.contains("Вход выполнен"));
    }

    private static final class FakeView implements MainView {

        private List<ObjectRow> rows = List.of();
        private ObjectCardModel.Card card;
        private String status = "";
        private String user = "";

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
        public void showUser(String label) {
            this.user = label;
        }
    }
}
