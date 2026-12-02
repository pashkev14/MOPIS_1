package ru.etu.mopis.ui.support;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import ru.etu.mopis.auth.PasswordHash;
import ru.etu.mopis.auth.PasswordHasher;
import ru.etu.mopis.auth.SessionService;
import ru.etu.mopis.audit.MemoryLog;
import ru.etu.mopis.config.ApplicationModel;
import ru.etu.mopis.support.TestHarness;
import ru.etu.mopis.ui.AppContext;
import ru.etu.mopis.ui.common.Scheduler;
import ru.etu.mopis.user.User;
import ru.etu.mopis.user.UserDirectory;

/**
 * Обвязка UI-тестов: стандартная конфигурация, журнал в памяти, фиксированные часы.
 */
public final class UiTestHarness {

    /** Фиксированный момент для времени журнала. */
    public static final Instant NOW = Instant.parse("2026-12-02T09:00:00Z");

    private UiTestHarness() {
    }

    /** Контекст на стандартной конфигурации с журналом в памяти. */
    public static AppContext context() {
        return context(TestHarness.standard().model(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    /** Контекст на заданной модели и часах. */
    public static AppContext context(ApplicationModel model, Clock clock) {
        MemoryLog memory = new MemoryLog();
        return new AppContext(model, Path.of("config"), Path.of("."),
                memory, memory, clock,
                new SessionService(clock, UiTestHarness::sessionId),
                new PasswordHasher(1_000));
    }

    /** Справочник, где у всех пользователей задан один и тот же пароль. */
    public static UserDirectory hashedUsers(ApplicationModel model, String password) {
        PasswordHasher hasher = new PasswordHasher(1_000);
        char[] chars = password.toCharArray();
        PasswordHash hash;
        try {
            hash = hasher.hash(chars);
        } finally {
            PasswordHasher.clear(chars);
        }
        Map<String, User> users = new LinkedHashMap<>();
        for (User user : model.users().users().values()) {
            users.put(user.id(), new User(user.id(), user.name(), user.roles(), hash));
        }
        return new UserDirectory(model.users().roles(), users);
    }

    private static UUID sessionId() {
        return UUID.fromString("00000000-0000-0000-0000-000000000001");
    }

    /** Планировщик с ручным запуском задач. */
    public static final class FakeScheduler implements Scheduler {

        private Runnable task;
        private long delay = -1;
        private int scheduled;

        @Override
        public void schedule(long delayMillis, Runnable task) {
            this.task = task;
            this.delay = delayMillis;
            this.scheduled++;
        }

        public void runNext() {
            if (task != null) {
                Runnable next = task;
                task = null;
                next.run();
            }
        }

        public int scheduled() {
            return scheduled;
        }

        public long delay() {
            return delay;
        }
    }
}
