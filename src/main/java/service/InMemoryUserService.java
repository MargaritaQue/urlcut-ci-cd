package service;

import model.User;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class InMemoryUserService implements UserService {
    private final Map<UUID, User> users = new HashMap<>();
    private final Map<UUID, List<String>> notifications = new HashMap<>();

    @Override
    public synchronized User create(String name) {
        User user = new User(name);
        while (users.containsKey(user.getId())) {
            user = new User(name);
        }
        users.put(user.getId(), user);
        return user;
    }

    @Override
    public synchronized User findById(UUID id) {
        User user = users.get(id);
        if (user == null) {
            throw new IllegalArgumentException("Пользователь с таким UUID не найден.");
        }
        return user;
    }

    @Override
    public synchronized void addNotification(UUID userId, String message) {
        findById(userId);
        notifications.computeIfAbsent(userId, id -> new ArrayList<>()).add(message);
    }

    @Override
    public synchronized List<String> readNotifications(UUID userId) {
        if (userId == null) {
            throw new IllegalArgumentException("Сначала создайте ссылку или введите use <UUID>.");
        }
        List<String> messages = notifications.remove(userId);
        return messages == null ? List.of() : messages;
    }
}
