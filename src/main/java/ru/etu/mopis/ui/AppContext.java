package ru.etu.mopis.ui;

import java.nio.file.Path;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import com.fasterxml.jackson.databind.ObjectMapper;

import ru.etu.mopis.audit.AuditLog;
import ru.etu.mopis.audit.JsonLinesLog;
import ru.etu.mopis.audit.MemoryLog;
import ru.etu.mopis.audit.TeeAuditLog;
import ru.etu.mopis.auth.Authenticator;
import ru.etu.mopis.auth.AuthorizationService;
import ru.etu.mopis.auth.PasswordHasher;
import ru.etu.mopis.auth.SessionService;
import ru.etu.mopis.command.ProcessService;
import ru.etu.mopis.config.ApplicationModel;
import ru.etu.mopis.config.ConfigurationLoader;
import ru.etu.mopis.fsm.ProcessEngine;
import ru.etu.mopis.service.ObjectPersistence;
import ru.etu.mopis.service.ObjectService;

/**
 * Композиция сервисов основного приложения. Создаётся один раз при старте, владеет
 * журналом и закрывает его ровно один раз.
 *
 * <p>Все зависимости передаются через конструктор; статических синглтонов нет.
 * Тесты собирают контекст с журналом в памяти, приложение — с композицией
 * «файл + память» ({@link TeeAuditLog}).</p>
 */
public final class AppContext implements AutoCloseable {

    private static final DateTimeFormatter AUDIT_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

    private final ApplicationModel model;
    private final Path configDir;
    private final Path projectRoot;
    private final Path auditPath;
    private final ProcessEngine engine;
    private final ProcessService service;
    private final SessionService sessions;
    private final ObjectService objects;
    private final ObjectPersistence persistence;
    private final AuthorizationService authz;
    private final AuditLog audit;
    private final MemoryLog memoryLog;
    private final Clock clock;
    private final PasswordHasher hasher;
    private final Authenticator authenticator;
    private final AtomicBoolean closed = new AtomicBoolean();

    /**
     * Открыть приложение по каталогу конфигурации: загрузка модели, открытие файла журнала,
     * сборка сервисов. Загрузка выполняется в вызывающем потоке (вне EDT).
     */
    public static AppContext open(Path configDir, Path projectRoot, Path auditPath, Clock clock) {
        Objects.requireNonNull(configDir, "configDir");
        ApplicationModel model = new ConfigurationLoader().load(configDir);
        MemoryLog memory = new MemoryLog();
        JsonLinesLog file = new JsonLinesLog(auditPath, new ObjectMapper());
        TeeAuditLog tee = new TeeAuditLog(file, memory);
        try {
            return new AppContext(model, configDir, projectRoot, tee, memory,
                    clock, new SessionService(clock, UUID::randomUUID),
                    new PasswordHasher(), auditPath);
        } catch (RuntimeException e) {
            tee.close();
            throw e;
        }
    }

    /**
     * Полный конструктор для приложения и тестов.
     *
     * @param audit     журнал команд (в тестах — {@link MemoryLog})
     * @param memoryLog журнал в памяти для панели «Журнал»
     */
    public AppContext(ApplicationModel model,
                      Path configDir,
                      Path projectRoot,
                      AuditLog audit,
                      MemoryLog memoryLog,
                      Clock clock,
                      SessionService sessions,
                      PasswordHasher hasher) {
        this(model, configDir, projectRoot, audit, memoryLog, clock, sessions, hasher, null);
    }

    private AppContext(ApplicationModel model,
                       Path configDir,
                       Path projectRoot,
                       AuditLog audit,
                       MemoryLog memoryLog,
                       Clock clock,
                       SessionService sessions,
                       PasswordHasher hasher,
                       Path auditPath) {
        this.model = Objects.requireNonNull(model, "model");
        this.configDir = Objects.requireNonNull(configDir, "configDir");
        this.projectRoot = Objects.requireNonNull(projectRoot, "projectRoot");
        this.audit = Objects.requireNonNull(audit, "audit");
        this.memoryLog = Objects.requireNonNull(memoryLog, "memoryLog");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.hasher = Objects.requireNonNull(hasher, "hasher");
        this.auditPath = auditPath;
        this.engine = new ProcessEngine(model.classes(), model.objects(),
                model.users(), model.templates());
        this.service = new ProcessService(engine, audit);
        this.objects = new ObjectService(model.classes(), model.objects(), engine);
        this.persistence = new ObjectPersistence(new ConfigurationLoader(), clock);
        this.authz = new AuthorizationService(engine);
        this.authenticator = new Authenticator(model.users(), hasher);
    }

    /** Новый путь журнала с отметкой времени (для перезагрузки конфигурации). */
    public static Path newAuditPath(Path logDirectory, Clock clock) {
        return logDirectory.resolve("audit-"
                + AUDIT_TIME.withZone(clock.getZone()).format(clock.instant()) + ".jsonl");
    }

    public ApplicationModel model() {
        return model;
    }

    public Path configDir() {
        return configDir;
    }

    public Path projectRoot() {
        return projectRoot;
    }

    /** Путь журнала приложения или {@code null} для тестового контекста. */
    public Path auditPath() {
        return auditPath;
    }

    public ProcessEngine engine() {
        return engine;
    }

    public ProcessService service() {
        return service;
    }

    public SessionService sessions() {
        return sessions;
    }

    public ObjectService objects() {
        return objects;
    }

    public ObjectPersistence persistence() {
        return persistence;
    }

    public AuthorizationService authz() {
        return authz;
    }

    public AuditLog audit() {
        return audit;
    }

    public MemoryLog memoryLog() {
        return memoryLog;
    }

    public Clock clock() {
        return clock;
    }

    public PasswordHasher hasher() {
        return hasher;
    }

    public Authenticator authenticator() {
        return authenticator;
    }

    /** Сохранить объекты в {@code objects.yaml} каталога конфигурации. */
    public void saveObjects() {
        persistence.save(configDir, model.objects(), projectRoot);
    }

    public boolean isClosed() {
        return closed.get();
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            audit.close();
        }
    }
}
