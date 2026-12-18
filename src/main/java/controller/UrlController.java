package controller;

import model.Url;
import service.LinkRules;
import service.UrlService;

import java.io.PrintWriter;
import java.util.List;
import java.util.UUID;

class UrlController {
    private final UrlService service;
    private final LinkRules rules;
    private final PrintWriter out;

    UrlController(UrlService service, LinkRules rules, PrintWriter out) {
        this.service = service;
        this.rules = rules;
        this.out = out;
    }

    Url create(UUID owner, String ownerName, String address, String limitText) {
        int limit = limitText == null ? rules.defaultLimit() : parseLimit(limitText);
        return service.create(owner, ownerName, address, limit);
    }

    void open(String input) {
        service.open(input);
        out.println("Ссылка открыта в браузере.");
    }

    void list(UUID owner) {
        List<Url> links = service.list(owner);
        if (links.isEmpty()) {
            out.println("Действующих по сроку ссылок пока нет.");
        }
        for (Url link : links) {
            out.printf("%s → %s | переходы %d/%d | истекает %s%n", rules.base() + link.getCode(),
                    link.getUrl(), link.getClickCount(), link.getLimit(), link.getExpiresAt());
        }
    }

    void changeLimit(UUID owner, String code, String limitText) {
        service.changeLimit(owner, code, parseLimit(limitText));
        out.println("Лимит обновлён.");
    }

    void changeAddress(UUID owner, String code, String address) {
        service.changeAddress(owner, code, address);
        out.println("Адрес обновлён.");
    }

    void delete(UUID owner, String code) {
        service.delete(owner, code);
        out.println("Ссылка удалена.");
    }

    private static int parseLimit(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Лимит вводится целым числом.");
        }
    }
}
