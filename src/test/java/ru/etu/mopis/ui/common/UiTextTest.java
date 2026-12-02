package ru.etu.mopis.ui.common;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import ru.etu.mopis.user.User;

@DisplayName("Общие подписи UI")
class UiTextTest {

    @Test
    @DisplayName("U12: заголовок берётся из title, иначе из id")
    void titleFallsBackToId() {
        assertEquals("Название", UiText.title("Название", "id"));
        assertEquals("id", UiText.title(" ", "id"));
        assertEquals(UiText.EMPTY, UiText.title(null, " "));
    }

    @Test
    @DisplayName("U12: подпись пользователя содержит имя и id")
    void userLabel() {
        User user = new User("ivanov", "Иванов И. И.", List.of("developer"));

        assertEquals("Иванов И. И. (ivanov)", UiText.userLabel(user));
        assertEquals(UiText.NO_SESSION, UiText.userLabel(null));
    }

    @Test
    @DisplayName("U12: булево значение и прочерк локализованы")
    void boolAndDash() {
        assertEquals(UiText.YES, UiText.bool(true));
        assertEquals(UiText.NO, UiText.bool(false));
        assertEquals(UiText.EMPTY, UiText.orDash(null));
        assertEquals(UiText.EMPTY, UiText.orDash("  "));
        assertEquals("значение", UiText.orDash("значение"));
    }
}
