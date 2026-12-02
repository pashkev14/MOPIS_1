package ru.etu.mopis.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.support.TestHarness;
import ru.etu.mopis.type.Obj;

@DisplayName("Сервис объектов: создание, изменение, удаление, копирование")
class ObjectServiceTest {

    private TestHarness harness;
    private ObjectService service;

    @BeforeEach
    void setUp() {
        harness = TestHarness.standard();
        service = new ObjectService(harness.model().classes(), harness.model().objects(), harness.engine());
    }

    @Test
    @DisplayName("O1: create приводит значения к типу и подставляет default только пропущенным")
    void createCoercesAndAppliesDefaults() {
        Obj created = service.create("component", "new-1", Map.of(
                "designation", "АБВГ.000001",
                "mass", "2.5",
                "suppliers_count", "4"));

        assertEquals("new-1", created.id());
        assertEquals("component", created.classId());
        assertEquals("АБВГ.000001", created.value("designation"));
        assertEquals(new BigDecimal("2.5"), created.value("mass"));
        assertEquals(Long.valueOf(4), created.value("suppliers_count"));
        assertEquals("no", created.value("is_produced"));
        assertEquals("no", created.value("supplier_approved"));
        assertEquals("no", created.value("tech_process_approved"));
        assertTrue(service.find("new-1").isPresent());
    }

    @Test
    @DisplayName("O1: пропущенное поле без default становится null, с default — значением default")
    void missingFieldsUseDefaultOrNull() {
        Obj created = service.create("component", "new-2", Map.of());

        assertNull(created.value("designation"), "у параметра нет default");
        assertEquals(new BigDecimal("0.5"), created.value("mass"), "default переопределён подклассом");
        assertEquals(Long.valueOf(0), created.value("suppliers_count"));
        assertTrue(created.values().containsKey("designation"), "все действующие параметры присутствуют");
    }

    @Test
    @DisplayName("O1: явный null сохраняется и не заменяется default")
    void explicitNullIsPreserved() {
        Map<String, Object> values = new HashMap<>();
        values.put("mass", null);
        values.put("suppliers_count", null);

        Obj created = service.create("component", "explicit-null", values);

        assertNull(created.value("mass"));
        assertNull(created.value("suppliers_count"));
        assertTrue(created.values().containsKey("mass"));
        assertTrue(created.values().containsKey("suppliers_count"));
    }

    @Test
    @DisplayName("O1: лишний ключ отклоняется с именем поля")
    void extraKeyIsRejected() {
        ObjectValidationException error = assertThrows(ObjectValidationException.class,
                () -> service.create("component", "new-3", Map.of("unknown", "x")));

        assertEquals("unknown", error.field().orElseThrow());
        assertTrue(error.getMessage().contains("лишние поля"));
    }

    @Test
    @DisplayName("O1: неверный тип значения отклоняется с именем параметра")
    void wrongTypeIsRejected() {
        ObjectValidationException error = assertThrows(ObjectValidationException.class,
                () -> service.create("component", "new-4", Map.of("mass", "not-a-number")));

        assertEquals("mass", error.field().orElseThrow());
    }

    @Test
    @DisplayName("O1: неизвестный класс отклоняется")
    void unknownClassIsRejected() {
        assertThrows(ObjectValidationException.class,
                () -> service.create("missing", "new-5", Map.of()));
    }

    @Test
    @DisplayName("O1: id проверяется на формат и уникальность")
    void objectIdIsValidated() {
        assertThrows(ObjectValidationException.class,
                () -> service.create("component", "bad id", Map.of()));
        assertThrows(ObjectValidationException.class,
                () -> service.create("component", "", Map.of()));
        assertThrows(ObjectValidationException.class,
                () -> service.create("component", null, Map.of()));
        assertThrows(ObjectValidationException.class,
                () -> service.create("component", "cmp-1", Map.of()));
    }

    @Test
    @DisplayName("O2: update заменяет набор значений целиком, classId не меняется")
    void updateReplacesValues() {
        Obj updated = service.update("cmp-1", Map.of("mass", 7.0));

        assertEquals("component", updated.classId());
        assertNull(updated.value("designation"), "пропущенное поле сброшено");
        assertEquals(0, new BigDecimal("7.0").compareTo((BigDecimal) updated.value("mass")));
        assertEquals(Long.valueOf(0), updated.value("suppliers_count"), "default применён к пропущенному полю");
        assertEquals("no", updated.value("is_produced"));
        assertEquals(updated, harness.engine().objects().require("cmp-1"), "движок видит изменение");
    }

    @Test
    @DisplayName("O2: изменение значений запущенного объекта разрешено")
    void updateRunningObjectIsAllowed() {
        harness.start("ivanov", "cmp-1");
        assertEquals("declared", harness.state("cmp-1"));

        service.update("cmp-1", Map.of("designation", "NEW", "mass", 1.0));

        assertEquals("NEW", harness.engine().objects().require("cmp-1").value("designation"));
        assertEquals("declared", harness.state("cmp-1"), "состояние процесса не меняется");
    }

    @Test
    @DisplayName("O2: update неизвестного объекта отклоняется")
    void updateUnknownObjectIsRejected() {
        assertThrows(ObjectValidationException.class,
                () -> service.update("missing", Map.of()));
    }

    @Test
    @DisplayName("O4: duplicate копирует класс и значения, исходный объект не меняется")
    void duplicateCopiesValues() {
        Obj source = harness.engine().objects().require("cmp-1");
        Map<String, Object> before = Map.copyOf(source.values());

        Obj copy = service.duplicate("cmp-1", "cmp-copy");

        assertEquals("component", copy.classId());
        assertEquals(source.values(), copy.values());
        assertEquals(before, harness.engine().objects().require("cmp-1").values());
        assertNotNull(service.find("cmp-copy").orElse(null));
    }

    @Test
    @DisplayName("O4: duplicate требует новый уникальный id")
    void duplicateRejectsExistingId() {
        assertThrows(ObjectValidationException.class, () -> service.duplicate("cmp-1", "cmp-1"));
        assertThrows(ObjectValidationException.class, () -> service.duplicate("cmp-1", "cmp-custom"));
        assertThrows(ObjectValidationException.class, () -> service.duplicate("missing", "cmp-copy"));
    }

    @Test
    @DisplayName("O3: delete удаляет объект; отсутствующий отклоняется")
    void deleteRemovesObject() {
        service.delete("cmp-explicit-null");

        assertTrue(service.find("cmp-explicit-null").isEmpty());
        assertFalse(service.all().stream().anyMatch(obj -> obj.id().equals("cmp-explicit-null")));
        assertThrows(ObjectValidationException.class, () -> service.delete("missing"));
    }

    @Test
    @DisplayName("O7: all возвращает неизменяемый снимок репозитория")
    void allReturnsSnapshot() {
        var snapshot = service.all();
        int size = snapshot.size();

        service.create("component", "fresh", Map.of("designation", "X"));

        assertEquals(size, snapshot.size());
        assertEquals(size + 1, service.all().size());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.add(snapshot.getFirst()));
    }
}
