package ru.etu.mopis.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.support.TestHarness;
import ru.etu.mopis.type.Obj;

@DisplayName("Уведомления об изменении объектов")
class ObjectServiceListenerTest {

    private TestHarness harness;
    private ObjectService service;
    private RecordingListener listener;

    @BeforeEach
    void setUp() {
        harness = TestHarness.standard();
        service = new ObjectService(harness.model().classes(), harness.model().objects(), harness.engine());
        listener = new RecordingListener();
        service.addListener(listener);
    }

    @Test
    @DisplayName("O6: create/update/delete уведомляют слушателя")
    void mutationsNotifyListener() {
        Obj created = service.create("component", "new-1", Map.of("designation", "X"));
        Obj updated = service.update("new-1", Map.of("designation", "Y", "mass", 2.0));
        service.delete("new-1");

        assertEquals(List.of("created:new-1"), listener.created);
        assertEquals(1, listener.updated.size());
        assertEquals("X", listener.updated.get(0).previous().value("designation"));
        assertEquals("Y", listener.updated.get(0).updated().value("designation"));
        assertEquals(List.of("new-1"), listener.deleted);
        assertEquals("new-1", created.id());
        assertEquals("new-1", updated.id());
    }

    @Test
    @DisplayName("O6: duplicate уведомляет как создание")
    void duplicateNotifiesCreated() {
        service.duplicate("cmp-1", "cmp-copy");

        assertEquals(List.of("created:cmp-copy"), listener.created);
    }

    @Test
    @DisplayName("O6: удалённый слушатель больше не вызывается")
    void removedListenerIsNotNotified() {
        service.removeListener(listener);

        service.create("component", "new-2", Map.of());

        assertTrue(listener.created.isEmpty());
    }

    @Test
    @DisplayName("O6: исключение слушателя не откатывает мутацию и не мешает другим")
    void listenerFailureDoesNotRollback() {
        RecordingListener second = new RecordingListener();
        service.addListener(new ObjectChangeListener() {
            @Override
            public void onCreated(Obj object) {
                throw new IllegalStateException("listener failure");
            }

            @Override
            public void onUpdated(Obj previous, Obj updated) {
                throw new IllegalStateException("listener failure");
            }

            @Override
            public void onDeleted(String objectId) {
                throw new IllegalStateException("listener failure");
            }
        });
        service.addListener(second);

        service.create("component", "new-3", Map.of("designation", "X"));

        assertTrue(service.find("new-3").isPresent(), "мутация уже выполнена");
        assertEquals(List.of("created:new-3"), second.created);
    }

    private static final class RecordingListener implements ObjectChangeListener {

        private final List<String> created = new ArrayList<>();
        private final List<Update> updated = new ArrayList<>();
        private final List<String> deleted = new ArrayList<>();

        @Override
        public void onCreated(Obj object) {
            created.add("created:" + object.id());
        }

        @Override
        public void onUpdated(Obj previous, Obj updatedObject) {
            updated.add(new Update(previous, updatedObject));
        }

        @Override
        public void onDeleted(String objectId) {
            deleted.add(objectId);
        }
    }

    private record Update(Obj previous, Obj updated) {
    }
}
