package ru.etu.mopis.configeditor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.validate.DraftValidator;
import ru.etu.mopis.configeditor.validate.ValidationIssue;
import ru.etu.mopis.configeditor.yaml.DraftYamlReader;
import ru.etu.mopis.configeditor.yaml.DraftYamlWriter;

@DisplayName("E4: настоящий config/ открывается и сохраняется без ошибок")
class StandardConfigEditorTest {

    @TempDir
    Path tempDir;

    private final ConfigurationDraftService service = new ConfigurationDraftService(
            new DraftYamlReader(), new DraftYamlWriter(), new DraftValidator(),
            new ConfigurationLoader(),
            Clock.fixed(Instant.parse("2026-12-02T16:00:00Z"), ZoneOffset.UTC));

    @Test
    @DisplayName("E4: проверка config/ не даёт ошибок; есть только ожидаемое предупреждение")
    void standardConfigValidatesCleanly() {
        ConfigurationDraft draft = service.load(Path.of("config"));

        List<ValidationIssue> issues = service.validate(draft);

        assertTrue(issues.stream().noneMatch(ValidationIssue::isError),
                () -> "ошибки: " + issues);
        // Демонстрационный объект намеренно выходит за max подкласса: это предупреждение,
        // а не ошибка (docs/spec.md §15.3), сохранение оно не блокирует.
        assertTrue(issues.stream().allMatch(issue -> !issue.isError()
                        && issue.message().contains("больше максимума")),
                () -> "неожиданные замечания: " + issues);
        assertTrue(issues.size() <= 1, () -> "лишние предупреждения: " + issues);
    }

    @Test
    @DisplayName("E4: сохранение копии config/ не меняет исходные файлы репозитория")
    void savingCopyDoesNotTouchRepository() throws IOException {
        Path originals = Path.of("config");
        List<String> before = readAll(originals);

        Path project = tempDir.resolve("project");
        Path copy = project.resolve("config");
        Files.createDirectories(copy);
        for (String name : DraftYamlReader.FILES) {
            Files.copy(originals.resolve(name), copy.resolve(name));
        }

        ConfigurationDraft draft = service.load(copy);
        assertTrue(service.save(draft, copy, project).saved());

        assertEquals(before, readAll(originals), "файлы репозитория не изменены");
        var model = new ConfigurationLoader().load(copy);
        assertEquals(38, model.objects().all().size() + 32);
        assertFalse(model.templates().all().isEmpty());
    }

    private static List<String> readAll(Path directory) throws IOException {
        return DraftYamlReader.FILES.stream()
                .map(name -> {
                    try {
                        return Files.readString(directory.resolve(name));
                    } catch (IOException e) {
                        throw new IllegalStateException(e);
                    }
                })
                .toList();
    }
}
