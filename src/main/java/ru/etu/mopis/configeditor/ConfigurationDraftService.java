package ru.etu.mopis.configeditor;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.configeditor.draft.ConfigurationDraft;
import ru.etu.mopis.configeditor.validate.DraftValidator;
import ru.etu.mopis.configeditor.validate.ValidationIssue;
import ru.etu.mopis.configeditor.yaml.DraftYamlException;
import ru.etu.mopis.configeditor.yaml.DraftYamlReader;
import ru.etu.mopis.configeditor.yaml.DraftYamlWriter;

/**
 * Загрузка, проверка и сохранение черновика конфигурации.
 *
 * <p>Сохранение никогда не пишет частично: черновик пишется в staging-каталог, проверяется
 * валидатором и настоящим {@link ConfigurationLoader}, затем создаётся backup всех четырёх
 * файлов и выполняется атомарная замена. Ошибка на любом шаге восстанавливает исходные
 * файлы из backup. Целевой каталог обязан находиться внутри корня проекта.</p>
 */
public final class ConfigurationDraftService {

    private static final DateTimeFormatter BACKUP_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    /** Результат сохранения. */
    public record SaveResult(boolean saved, List<ValidationIssue> issues, Path backupDir, String message) {

        /** Успех без ошибок и предупреждений. */
        public boolean hasWarnings() {
            return issues.stream().anyMatch(issue -> !issue.isError());
        }

        public static SaveResult failure(List<ValidationIssue> issues, String message) {
            return new SaveResult(false, List.copyOf(issues), null, message);
        }
    }

    private final DraftYamlReader reader;
    private final DraftYamlWriter writer;
    private final DraftValidator validator;
    private final ConfigurationLoader loader;
    private final Clock clock;

    public ConfigurationDraftService() {
        this(new DraftYamlReader(), new DraftYamlWriter(), new DraftValidator(),
                new ConfigurationLoader(), Clock.systemDefaultZone());
    }

    public ConfigurationDraftService(DraftYamlReader reader,
                                     DraftYamlWriter writer,
                                     DraftValidator validator,
                                     ConfigurationLoader loader,
                                     Clock clock) {
        this.reader = Objects.requireNonNull(reader, "reader");
        this.writer = Objects.requireNonNull(writer, "writer");
        this.validator = Objects.requireNonNull(validator, "validator");
        this.loader = Objects.requireNonNull(loader, "loader");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Прочитать каталог в черновик. */
    public ConfigurationDraft load(Path configDir) {
        return reader.read(configDir);
    }

    /** Проверить черновик (без записи). */
    public List<ValidationIssue> validate(ConfigurationDraft draft) {
        return validator.validate(draft);
    }

    /**
     * Сохранить черновик в каталог конфигурации.
     *
     * @param projectRoot корень проекта: каталог сохранения обязан быть внутри него
     */
    public SaveResult save(ConfigurationDraft draft, Path configDir, Path projectRoot) {
        Objects.requireNonNull(draft, "draft");
        Path target = normalizeTarget(configDir, projectRoot);

        List<ValidationIssue> issues = validator.validate(draft);
        if (issues.stream().anyMatch(ValidationIssue::isError)) {
            return SaveResult.failure(issues, "конфигурация содержит ошибки — сохранение отменено");
        }

        Path root = projectRoot.toAbsolutePath().normalize();
        Path staging = root.resolve("target").resolve("config-staging-" + UUID.randomUUID());
        try {
            writer.write(draft, staging);
            // Финальная проверка настоящим загрузчиком: runtime-модель собирается целиком.
            loader.load(staging);
        } catch (RuntimeException e) {
            deleteRecursively(staging);
            return SaveResult.failure(issues, "конфигурация не прошла загрузчик: " + e.getMessage());
        }

        Path backup = backup(root, target);
        try {
            replaceAll(staging, target);
        } catch (IOException | RuntimeException e) {
            String rollbackProblem = restore(target, backup);
            deleteRecursively(staging);
            String detail = rollbackProblem == null
                    ? " (исходные файлы восстановлены)"
                    : " (не удалось полностью восстановить: " + rollbackProblem + ")";
            return SaveResult.failure(issues, "не удалось заменить файлы конфигурации: "
                    + e.getMessage() + detail);
        }
        deleteRecursively(staging);
        return new SaveResult(true, List.copyOf(issues), backup, "конфигурация сохранена");
    }

    /**
     * Нормализовать и проверить путь сохранения. {@code ..} и каталоги вне корня проекта
     * отклоняются, чтобы редактор не мог писать за пределы проекта.
     */
    public static Path normalizeTarget(Path configDir, Path projectRoot) {
        if (configDir == null) {
            throw new DraftYamlException("не задан каталог конфигурации");
        }
        if (projectRoot == null) {
            throw new DraftYamlException("не задан корень проекта");
        }
        Path root = projectRoot.toAbsolutePath().normalize();
        Path target = configDir.toAbsolutePath().normalize();
        if (target.equals(root) || !target.startsWith(root)) {
            throw new DraftYamlException("каталог конфигурации должен находиться внутри корня проекта: "
                    + target);
        }
        if (Files.exists(target)) {
            try {
                Path realTarget = target.toRealPath();
                Path realRoot = root.toRealPath();
                if (realTarget.equals(realRoot) || !realTarget.startsWith(realRoot)) {
                    throw new DraftYamlException(
                            "каталог конфигурации выходит за корень проекта: " + target);
                }
            } catch (IOException e) {
                throw new DraftYamlException("не удалось проверить путь " + target + ": "
                        + e.getMessage(), e);
            }
        }
        return target;
    }

    /** Backup всех четырёх файлов; {@code null}, если каталога/файлов ещё нет. */
    private Path backup(Path root, Path target) {
        if (!Files.isDirectory(target)) {
            return null;
        }
        boolean any = DraftYamlReader.FILES.stream()
                .anyMatch(name -> Files.isRegularFile(target.resolve(name)));
        if (!any) {
            return null;
        }
        Path backupDir = root.resolve("target")
                .resolve("config-backup-" + BACKUP_TIME.withZone(clock.getZone()).format(clock.instant()));
        try {
            Files.createDirectories(backupDir);
            for (String name : DraftYamlReader.FILES) {
                Path source = target.resolve(name);
                if (Files.isRegularFile(source)) {
                    Files.copy(source, backupDir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            return backupDir;
        } catch (IOException e) {
            throw new DraftYamlException("не удалось создать backup конфигурации: "
                    + e.getMessage(), e);
        }
    }

    private static void replaceAll(Path staging, Path target) throws IOException {
        Files.createDirectories(target);
        for (String name : DraftYamlReader.FILES) {
            moveIntoPlace(staging.resolve(name), target.resolve(name));
        }
    }

    private static void moveIntoPlace(Path source, Path target) throws IOException {
        try {
            Files.move(source, target,
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Вернуть все четыре файла из backup; отсутствовавшие ранее файлы удаляются.
     *
     * @return {@code null}, если восстановление прошло полностью, иначе описание проблемы
     */
    private static String restore(Path target, Path backup) {
        String problem = null;
        for (String name : DraftYamlReader.FILES) {
            Path backupFile = backup == null ? null : backup.resolve(name);
            Path targetFile = target.resolve(name);
            try {
                if (backupFile != null && Files.isRegularFile(backupFile)) {
                    Files.copy(backupFile, targetFile, StandardCopyOption.REPLACE_EXISTING);
                } else {
                    Files.deleteIfExists(targetFile);
                }
            } catch (IOException e) {
                // Продолжаем: лучше восстановить остальные файлы, чем остановиться на первом.
                if (problem == null) {
                    problem = name + ": " + e.getMessage();
                }
            }
        }
        return problem;
    }

    private static void deleteRecursively(Path directory) {
        if (directory == null || !Files.exists(directory)) {
            return;
        }
        try (var paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Временный каталог: неудача очистки не влияет на сохранение.
                }
            });
        } catch (IOException ignored) {
            // Временный каталог: неудача очистки не влияет на сохранение.
        }
    }
}
