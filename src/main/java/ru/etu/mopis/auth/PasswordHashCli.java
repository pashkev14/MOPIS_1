package ru.etu.mopis.auth;

import java.io.Console;
import java.util.Arrays;

/**
 * Dev-утилита: читает пароль без эха и печатает PHC-хеш для {@code users.yaml}.
 *
 * <p>Открытый пароль не сохраняется и не печатается. Утилита исключена из покрытия
 * ({@code docs/testing.md} §6); используется при подготовке демонстрации.</p>
 */
public final class PasswordHashCli {

    private PasswordHashCli() {
    }

    public static void main(String[] args) {
        Console console = System.console();
        if (console == null) {
            System.err.println("нет интерактивного терминала: запустите утилиту из консоли");
            return;
        }
        char[] password = console.readPassword("Пароль: ");
        char[] repeat = console.readPassword("Повторите пароль: ");
        try {
            if (password == null || repeat == null) {
                System.err.println("пароль не прочитан");
                return;
            }
            if (!Arrays.equals(password, repeat)) {
                System.err.println("пароли не совпадают");
                return;
            }
            if (password.length == 0) {
                System.err.println("пустой пароль не допускается");
                return;
            }
            PasswordHash hash = new PasswordHasher().hash(password);
            System.out.println(hash.toPhc());
            System.out.println("Вставьте строку в поле password_hash пользователя в users.yaml.");
        } finally {
            PasswordHasher.clear(password);
            PasswordHasher.clear(repeat);
        }
    }
}
