package ru.etu.mopis.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.config.YamlScalars;
import ru.etu.mopis.error.ConfigurationException;
import ru.etu.mopis.type.Obj;
import ru.etu.mopis.type.ObjectRepository;

/**
 * Сохранение объектов в {@code objects.yaml} с проверкой загрузчиком и атомарной заменой.
 *
 * <p>Порядок: staging-каталог внутри проекта → копии остальных трёх YAML → запись всех
 * объектов → {@link ConfigurationLoader} как финальная проверка → backup → атомарная
 * замена. На любой ошибке исходный {@code objects.yaml} остаётся прежним.</p>
 *
 * <p>Пути нормализуются: каталог конфигурации обязан находиться внутри корня проекта,
 * иначе {@link ObjectValidationException} (защита от path traversal и symlink-выхода).</p>
 */
public final class ObjectPersistence {

    private static final String OBJECTS = "objects.yaml";
    private static final List<String> COMPANION_FILES = List.of("classes.yaml", "users.yaml", "process.yaml");
    private static final DateTimeFormatter BACKUP_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    private final ConfigurationLoader loader;
    private final Clock clock;

    public ObjectPersistence() {
        this(new ConfigurationLoader(), Clock.systemDefaultZone());
    }

    public ObjectPersistence(ConfigurationLoader loader, Clock clock) {
        this.loader = Objects.requireNonNull(loader, "loader");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Записать все объекты репозитория в {@code configDir/objects.yaml}.
     *
     * @throws ObjectValidationException если путь недопустим, конфигурация не проходит
     *                                   загрузчик или замена файла не удалась
     */
    public void save(Path configDir, ObjectRepository repository, Path projectRoot) {
        Objects.requireNonNull(repository, "repository");
        Path root = requireDirectory(projectRoot, "корень проекта");
        Path config = Objects.requireNonNull(configDir, "configDir").toAbsolutePath().normalize();
        requireInside(config, root);
        if (!Files.isDirectory(config)) {
            throw new ObjectValidationException("каталог конфигурации не найден: " + config);
        }
        for (String name : COMPANION_FILES) {
            if (!Files.isRegularFile(config.resolve(name))) {
                throw new ObjectValidationException("конфигурация неполна: нет файла " + name + " в " + config);
            }
        }

        Path staging = root.resolve("target").resolve("object-staging-" + UUID.randomUUID());
        try {
            Files.createDirectories(staging);
            for (String name : COMPANION_FILES) {
                Files.copy(config.resolve(name), staging.resolve(name),
                        StandardCopyOption.REPLACE_EXISTING);
            }
            writeObjects(staging.resolve(OBJECTS), repository);
            // Финальная проверка: тот же загрузчик, что и у приложения.
            loader.load(staging);
        } catch (ConfigurationException | IOException e) {
            deleteRecursively(staging);
            throw new ObjectValidationException(null,
                    "не удалось сохранить объекты: " + e.getMessage(), e);
        }

        Path target = config.resolve(OBJECTS);
        Path backup = backup(root, target);
        try {
            moveIntoPlace(staging.resolve(OBJECTS), target);
        } catch (IOException | RuntimeException e) {
            restore(target, backup);
            deleteRecursively(staging);
            throw new ObjectValidationException(null,
                    "не удалось заменить " + OBJECTS + ": " + e.getMessage(), e);
        }
        deleteRecursively(staging);
    }

    private Path backup(Path root, Path target) {
        if (!Files.isRegularFile(target)) {
            return null;
        }
        Path backupDir = root.resolve("target")
                .resolve("config-backup-" + BACKUP_TIME.withZone(clock.getZone()).format(clock.instant()));
        try {
            Files.createDirectories(backupDir);
            Path backup = backupDir.resolve(OBJECTS);
            Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
            return backup;
        } catch (IOException e) {
            throw new ObjectValidationException(null,
                    "не удалось создать backup " + OBJECTS + ": " + e.getMessage(), e);
        }
    }

    private static void restore(Path target, Path backup) {
        try {
            if (backup != null && Files.isRegularFile(backup)) {
                Files.copy(backup, target, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.deleteIfExists(target);
            }
        } catch (IOException e) {
            throw new IllegalStateException("не удалось восстановить " + OBJECTS
                    + " после ошибки записи: " + e.getMessage(), e);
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

    private static void writeObjects(Path file, ObjectRepository repository) throws IOException {
        StringBuilder text = new StringBuilder("objects:\n");
        for (Obj object : repository.all()) {
            text.append("  - id: ").append(YamlScalars.scalar(object.id())).append('\n');
            text.append("    class: ").append(YamlScalars.scalar(object.classId())).append('\n');
            Map<String, Object> values = object.values();
            if (values.isEmpty()) {
                text.append("    values: {}\n");
                continue;
            }
            text.append("    values:\n");
            values.forEach((param, value) -> text.append("      ")
                    .append(YamlScalars.key(param)).append(": ")
                    .append(YamlScalars.scalar(value)).append('\n'));
        }
        Files.writeString(file, text.toString(), StandardCharsets.UTF_8);
    }

    private static Path requireDirectory(Path path, String what) {
        Objects.requireNonNull(path, what);
        Path normalized = path.toAbsolutePath().normalize();
        if (!Files.isDirectory(normalized)) {
            throw new ObjectValidationException(what + " не найден: " + normalized);
        }
        return normalized;
    }

    private static void requireInside(Path config, Path root) {
        if (config.equals(root) || !config.startsWith(root)) {
            throw new ObjectValidationException(
                    "каталог конфигурации должен находиться внутри корня проекта: " + config);
        }
        try {
            if (Files.exists(config) && Files.exists(root)) {
                Path realConfig = config.toRealPath();
                Path realRoot = root.toRealPath();
                if (realConfig.equals(realRoot) || !realConfig.startsWith(realRoot)) {
                    throw new ObjectValidationException(
                            "каталог конфигурации выходит за корень проекта: " + config);
                }
            }
        } catch (IOException e) {
            throw new ObjectValidationException(null,
                    "не удалось проверить путь конфигурации: " + e.getMessage(), e);
        }
    }

    private static void deleteRecursively(Path directory) {
        if (!Files.exists(directory)) {
            return;
        }
        try (var paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Временный каталог: неудача очистки не влияет на результат сохранения.
                }
            });
        } catch (IOException ignored) {
            // Временный каталог: неудача очистки не влияет на результат сохранения.
        }
    }
}
