package controller;

import service.UserService;

import java.io.PrintWriter;
import java.util.List;
import java.util.UUID;

class UserController {
    private final UserService service;
    private final PrintWriter out;
    private UUID id;
    private String name;

    UserController(UserService service, PrintWriter out) {
        this.service = service;
        this.out = out;
    }

    UUID getId() {
        return id;
    }

    String getName() {
        return name;
    }

    void start(String nextName) {
        if (nextName.length() > 120) {
            throw new IllegalArgumentException("Длина имени — до 120 символов.");
        }
        name = nextName;
        id = null;
        out.println("Новый сеанс. Создайте ссылку, чтобы получить UUID.");
    }

    void rememberOwner(UUID owner) {
        if (id == null) {
            id = owner;
            out.println("Сохраните свой UUID: " + id);
        }
    }

    void resume(String value) {
        UUID parsed;
        try {
            parsed = UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Введите UUID в формате 8-4-4-4-12.");
        }
        if (!parsed.toString().equalsIgnoreCase(value)) {
            throw new IllegalArgumentException("Введите UUID в формате 8-4-4-4-12.");
        }
        id = service.findById(parsed).getId();
        name = null;
        out.println("Текущий пользователь: " + id);
    }

    void whoami() {
        out.println(id == null ? "UUID появится при создании первой ссылки." : id);
    }

    boolean deliverNotifications() {
        if (id == null) {
            return false;
        }
        List<String> messages = service.readNotifications(id);
        for (String message : messages) {
            out.println("Уведомление: " + message);
        }
        out.flush();
        return !messages.isEmpty();
    }
}
