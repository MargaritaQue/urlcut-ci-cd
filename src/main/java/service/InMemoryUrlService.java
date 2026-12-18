package service;

import exception.ExpiredLinkException;
import model.Url;
import model.User;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class InMemoryUrlService implements UrlService {
    private final Map<String, Url> links = new HashMap<>();
    private final Set<String> issuedCodes = new HashSet<>();
    private final Set<String> expiredCodes = new HashSet<>();
    private final UserService users;
    private final LinkRules rules;
    private final Clock clock;
    private final Supplier<String> codes;
    private final Consumer<URI> browser;

    public InMemoryUrlService(UserService users, LinkRules rules, Clock clock,
                              Supplier<String> codes, Consumer<URI> browser) {
        this.users = users;
        this.rules = rules;
        this.clock = clock;
        this.codes = codes;
        this.browser = browser;
    }

    @Override
    public synchronized Url create(UUID owner, String name, String address, int limit) {
        URI target = LinkRules.webAddress(address);
        rules.checkedLimit(limit);
        Instant expiresAt = clock.instant().plus(rules.ttl());
        String code = nextCode();
        User user = owner == null ? users.create(name) : users.findById(owner);
        Url link = new Url(user, target, code, limit, 0, expiresAt);
        links.put(code, link);
        issuedCodes.add(code);
        return new Url(link);
    }

    private String nextCode() {
        for (int attempt = 0; attempt < 100; attempt++) {
            String code = codes.get();
            if (!issuedCodes.contains(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Не удалось получить свободный код. Повторите создание ссылки.");
    }

    @Override
    public synchronized void open(String input) {
        Url updated = new Url(findActive(input));
        updated.registerClick();
        browser.accept(updated.getUrl());
        links.put(updated.getCode(), updated);
        if (updated.getClickCount() == updated.getLimit()) {
            notifyLimit(updated);
        }
    }

    @Override
    public synchronized void changeLimit(UUID owner, String input, int limit) {
        rules.checkedLimit(limit);
        Url link = findOwned(owner, input);
        if (link.getLimit() == limit) {
            return;
        }
        link.setLimit(limit);
        if (link.getClickCount() == limit) {
            notifyLimit(link);
        }
    }

    @Override
    public synchronized void changeAddress(UUID owner, String input, String address) {
        URI target = LinkRules.webAddress(address);
        findOwned(owner, input).setUrl(target);
    }

    @Override
    public synchronized void delete(UUID owner, String input) {
        Url link = findOwned(owner, input);
        links.remove(link.getCode());
    }

    @Override
    public synchronized List<Url> list(UUID owner) {
        requireOwner(owner);
        List<Url> result = new ArrayList<>();
        Instant now = clock.instant();
        for (Url link : links.values()) {
            if (owner.equals(link.getUserId()) && now.isBefore(link.getExpiresAt())) {
                result.add(new Url(link));
            }
        }
        result.sort(Comparator.comparing(Url::getCode));
        return result;
    }

    @Override
    public synchronized int expireDue() {
        int count = 0;
        Instant now = clock.instant();
        Iterator<Url> iterator = links.values().iterator();
        while (iterator.hasNext()) {
            Url link = iterator.next();
            if (!now.isBefore(link.getExpiresAt())) {
                iterator.remove();
                markExpired(link);
                count++;
            }
        }
        return count;
    }

    private Url findOwned(UUID owner, String input) {
        requireOwner(owner);
        Url link = findActive(input);
        if (!owner.equals(link.getUserId())) {
            throw new IllegalArgumentException("Изменить или удалить ссылку может только её владелец.");
        }
        return link;
    }

    private Url findActive(String input) {
        String code = rules.codeOf(input);
        Url link = links.get(code);
        if (link == null) {
            if (expiredCodes.contains(code)) {
                throw new ExpiredLinkException();
            }
            throw new IllegalArgumentException("Ссылка не найдена.");
        }
        if (!clock.instant().isBefore(link.getExpiresAt())) {
            links.remove(code);
            markExpired(link);
            throw new ExpiredLinkException();
        }
        return link;
    }

    private void markExpired(Url link) {
        expiredCodes.add(link.getCode());
        users.addNotification(link.getUserId(),
                rules.base() + link.getCode() + " — срок действия истёк, ссылка удалена.");
    }

    private void notifyLimit(Url link) {
        users.addNotification(link.getUserId(),
                rules.base() + link.getCode() + " — лимит переходов исчерпан.");
    }

    private void requireOwner(UUID owner) {
        if (owner == null) {
            throw new IllegalArgumentException("Сначала создайте ссылку или введите use <UUID>.");
        }
    }
}
