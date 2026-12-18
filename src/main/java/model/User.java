package model;

import java.util.UUID;

public class User {
    private final UUID id;
    private final String name;

    public User(String name) {
        this.name = name;
        this.id = UUID.randomUUID();
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }
}
