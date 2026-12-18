package service;

import model.User;

import java.util.List;
import java.util.UUID;

public interface UserService {
    User create(String name);
    User findById(UUID id);
    void addNotification(UUID userId, String message);
    List<String> readNotifications(UUID userId);
}
