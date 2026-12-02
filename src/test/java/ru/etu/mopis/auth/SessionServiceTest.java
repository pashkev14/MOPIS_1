package ru.etu.mopis.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.user.User;

@DisplayName("Сессия пользователя")
class SessionServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-02T03:04:05Z");

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final User alice = new User("alice", "Alice", Set.of("reader"));
    private final User bob = new User("bob", "Bob", Set.of("reader"));

    private SessionService service() {
        AtomicInteger counter = new AtomicInteger();
        return new SessionService(clock, () -> new UUID(0, counter.incrementAndGet()));
    }

    @Test
    @DisplayName("A3: вход открывает сессию с временем из часов и UUID")
    void openCreatesSession() {
        SessionService service = service();
        assertTrue(service.current().isEmpty());

        Session session = service.open(alice);

        assertEquals(alice, session.user());
        assertEquals(NOW, session.startedAt());
        assertEquals(new UUID(0, 1).toString(), session.sessionId());
        assertSame(session, service.requireCurrent());
        assertEquals(alice, service.requireUser());
        assertEquals(alice, service.currentUser().orElseThrow());
    }

    @Test
    @DisplayName("A3: requireCurrent без входа бросает AuthException")
    void requireCurrentWithoutLogin() {
        SessionService service = service();

        AuthException error = assertThrows(AuthException.class, service::requireCurrent);
        assertTrue(error.getMessage().contains("требуется вход"));
        assertThrows(AuthException.class, service::requireUser);
    }

    @Test
    @DisplayName("A3: повторный вход заменяет сессию и уведомляет слушателей")
    void openReplacesSessionAndNotifies() {
        SessionService service = service();
        List<Session> opened = new ArrayList<>();
        service.addListener(new SessionListener() {
            @Override
            public void onSessionChanged(Session session) {
                opened.add(session);
            }
        });

        Session first = service.open(alice);
        Session second = service.open(bob);

        assertEquals(2, opened.size());
        assertSame(first, opened.get(0));
        assertSame(second, opened.get(1));
        assertEquals(bob, service.currentUser().orElseThrow());
        assertFalse(first.sessionId().equals(second.sessionId()));
    }

    @Test
    @DisplayName("A3: выход очищает сессию и уведомляет один раз")
    void logoutClearsAndNotifies() {
        SessionService service = service();
        List<String> events = new ArrayList<>();
        service.addListener(new SessionListener() {
            @Override
            public void onLogout() {
                events.add("logout");
            }
        });

        service.open(alice);
        service.logout();
        service.logout();

        assertEquals(List.of("logout"), events);
        assertTrue(service.current().isEmpty());
        assertTrue(service.currentUser().isEmpty());
    }

    @Test
    @DisplayName("A3: удалённый слушатель не вызывается")
    void removeListenerStopsNotifications() {
        SessionService service = service();
        List<String> events = new ArrayList<>();
        SessionListener listener = new SessionListener() {
            @Override
            public void onSessionChanged(Session session) {
                events.add("changed");
            }

            @Override
            public void onLogout() {
                events.add("logout");
            }
        };
        service.addListener(listener);
        service.open(alice);
        service.removeListener(listener);
        service.logout();

        assertEquals(List.of("changed"), events);
    }

    @Test
    @DisplayName("A3: исключение слушателя не мешает остальным и не откатывает сессию")
    void listenerFailureIsIsolated() {
        SessionService service = service();
        List<Session> received = new ArrayList<>();
        service.addListener(new SessionListener() {
            @Override
            public void onSessionChanged(Session session) {
                throw new IllegalStateException("boom");
            }
        });
        service.addListener(new SessionListener() {
            @Override
            public void onSessionChanged(Session session) {
                received.add(session);
            }
        });

        Session session = service.open(alice);

        assertEquals(1, received.size());
        assertSame(session, service.requireCurrent());
    }

    @Test
    @DisplayName("A3: null-пользователь при входе отклоняется")
    void openRejectsNullUser() {
        SessionService service = service();
        assertThrows(NullPointerException.class, () -> service.open(null));
        assertNull(service.current().orElse(null));
    }
}
