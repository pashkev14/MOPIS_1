package ru.etu.mopis.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.support.TestHarness;
import ru.etu.mopis.type.Obj;
import ru.etu.mopis.type.ObjectRepository;

@DisplayName("Управляемая мутация репозитория объектов")
class ObjectRepositoryMutationTest {

    private static Obj obj(String id) {
        return new Obj(id, "kind", Map.of("name", id));
    }

    private static ObjectRepository repository() {
        List<Obj> initial = new ArrayList<>();
        initial.add(obj("a"));
        initial.add(obj("b"));
        return new ObjectRepository(initial);
    }

    @Test
    @DisplayName("O7: add делает объект видимым, порядок вставки сохраняется")
    void addMakesObjectVisible() {
        ObjectRepository repository = repository();

        repository.add(obj("c"));

        assertTrue(repository.contains("c"));
        assertTrue(repository.find("c").isPresent());
        assertEquals(List.of("a", "b", "c"), repository.all().stream().map(Obj::id).toList());
    }

    @Test
    @DisplayName("O7: повторный add с тем же id отклоняется")
    void addRejectsDuplicate() {
        ObjectRepository repository = repository();
        assertThrows(IllegalArgumentException.class, () -> repository.add(obj("a")));
    }

    @Test
    @DisplayName("O7: replace меняет тот же экземпляр репозитория")
    void replaceChangesObject() {
        ObjectRepository repository = repository();
        Obj updated = new Obj("a", "kind", Map.of("name", "updated"));

        repository.replace(updated);

        assertSame(updated, repository.require("a"));
        assertEquals("updated", repository.require("a").value("name"));
    }

    @Test
    @DisplayName("O7: replace/remove отсутствующего объекта отклоняются")
    void missingMutationsAreRejected() {
        ObjectRepository repository = repository();
        assertThrows(IllegalArgumentException.class, () -> repository.replace(obj("missing")));
        assertThrows(IllegalArgumentException.class, () -> repository.remove("missing"));
    }

    @Test
    @DisplayName("O7: remove удаляет объект")
    void removeDeletesObject() {
        ObjectRepository repository = repository();

        repository.remove("a");

        assertFalse(repository.contains("a"));
        assertEquals(List.of("b"), repository.all().stream().map(Obj::id).toList());
    }

    @Test
    @DisplayName("O7: all — снимок, последующие изменения на него не влияют")
    void allIsSnapshot() {
        ObjectRepository repository = repository();
        List<Obj> snapshot = repository.all();

        repository.add(obj("c"));

        assertEquals(2, snapshot.size());
        assertEquals(3, repository.all().size());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.add(obj("d")));
    }

    @Test
    @DisplayName("O7: конструктор отклоняет дубликаты id")
    void constructorRejectsDuplicates() {
        List<Obj> duplicates = new ArrayList<>();
        duplicates.add(obj("a"));
        duplicates.add(obj("a"));

        assertThrows(IllegalArgumentException.class, () -> new ObjectRepository(duplicates));
    }

    @Test
    @DisplayName("O7: движок видит изменения того же репозитория без пересоздания")
    void engineSeesSameRepository() {
        TestHarness harness = TestHarness.standard();
        ObjectRepository repository = harness.model().objects();

        repository.add(new Obj("new-object", "component", Map.of("designation", "X")));

        assertTrue(harness.engine().previewStart(
                harness.model().users().require("ivanov"), "new-object").allowed());

        repository.remove("new-object");

        assertFalse(harness.engine().previewStart(
                harness.model().users().require("ivanov"), "new-object").allowed());
    }
}
