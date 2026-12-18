package service;

import model.Url;

import java.util.List;
import java.util.UUID;

public interface UrlService {
    Url create(UUID owner, String name, String address, int limit);
    void open(String input);
    void changeLimit(UUID owner, String input, int limit);
    void changeAddress(UUID owner, String input, String address);
    void delete(UUID owner, String input);
    List<Url> list(UUID owner);
    int expireDue();
}
