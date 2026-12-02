package ru.etu.mopis.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.support.TestHarness;

@DisplayName("Запрет удаления объекта с запущенным процессом")
class ObjectServiceRunningProcessTest {

    private TestHarness harness;
    private ObjectService service;

    @BeforeEach
    void setUp() {
        harness = TestHarness.standard();
        service = new ObjectService(harness.model().classes(), harness.model().objects(), harness.engine());
    }

    @Test
    @DisplayName("O3: объект с запущенным процессом удалить нельзя, состояние не меняется")
    void deleteRunningProcessObjectIsRejected() {
        harness.start("ivanov", "cmp-1");

        ObjectValidationException error = assertThrows(ObjectValidationException.class,
                () -> service.delete("cmp-1"));

        assertTrue(error.getMessage().contains("запущенным процессом"));
        assertTrue(service.find("cmp-1").isPresent(), "объект остался в репозитории");
        assertEquals("declared", harness.state("cmp-1"), "процесс не изменился");
    }

    @Test
    @DisplayName("O3: объект без процесса удаляется")
    void deleteObjectWithoutProcessSucceeds() {
        service.delete("cmp-custom");

        assertTrue(service.find("cmp-custom").isEmpty());
    }
}
