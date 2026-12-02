package ru.etu.mopis.auth;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import ru.etu.mopis.user.User;

/**
 * Текущая сессия пользователя и уведомления слушателей.
 *
 * <p>Часы и генератор идентификаторов внедряются через конструктор — время и UUID
 * контролируемы в тестах. Сервис не создаёт потоков; слушатели вызываются в потоке
 * вызова, в UI — на EDT.</p>
 */
public final class SessionService {

    private final Clock clock;
    private final Supplier<UUID> idGenerator;
    private final List<SessionListener> listeners = new CopyOnWriteArrayList<>();

    private volatile Session current;

    public SessionService() {
        this(Clock.systemDefaultZone(), UUID::randomUUID);
    }

    public SessionService(Clock clock, Supplier<UUID> idGenerator) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.idGenerator = Objects.requireNonNull(idGenerator, "idGenerator");
    }

    /** Открыть сессию; предыдущая (если была) заменяется. */
    public Session open(User user) {
        Objects.requireNonNull(user, "user");
        Session session = new Session(user, clock.instant(), idGenerator.get().toString());
        this.current = session;
        notifyChanged(session);
        return session;
    }

    public Optional<Session> current() {
        return Optional.ofNullable(current);
    }

    /** Текущий пользователь или пусто, если вход не выполнен. */
    public Optional<User> currentUser() {
        return current().map(Session::user);
    }

    /**
     * Текущая сессия.
     *
     * @throws AuthException если вход не выполнен
     */
    public Session requireCurrent() {
        Session session = current;
        if (session == null) {
            throw new AuthException("требуется вход");
        }
        return session;
    }

    /**
     * Текущий пользователь.
     *
     * @throws AuthException если вход не выполнен
     */
    public User requireUser() {
        return requireCurrent().user();
    }

    /** Закрыть сессию; повторный вызов ничего не делает. */
    public void logout() {
        if (current == null) {
            return;
        }
        current = null;
        for (SessionListener listener : listeners) {
            try {
                listener.onLogout();
            } catch (RuntimeException e) {
                reportListenerFailure(e);
            }
        }
    }

    public void addListener(SessionListener listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void removeListener(SessionListener listener) {
        listeners.remove(listener);
    }

    private void notifyChanged(Session session) {
        for (SessionListener listener : listeners) {
            try {
                listener.onSessionChanged(session);
            } catch (RuntimeException e) {
                reportListenerFailure(e);
            }
        }
    }

    private static void reportListenerFailure(RuntimeException e) {
        System.err.println("ошибка слушателя сессии: " + e.getMessage());
    }
}
