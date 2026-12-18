package service;

import java.net.URI;
import java.time.Duration;

public record LinkRules(Duration ttl, int defaultLimit, int maxLimit, int codeLength, String base) {
    public LinkRules {
        if (ttl.isZero() || ttl.isNegative() || defaultLimit < 1 || maxLimit < defaultLimit
                || codeLength < 4 || codeLength > 32) {
            throw new IllegalArgumentException("Проверьте TTL, границы лимита и длину кода (4–32).");
        }
        URI prefix = webAddress(base);
        if (!base.endsWith("/") || prefix.getQuery() != null || prefix.getFragment() != null) {
            throw new IllegalArgumentException("short.base должен оканчиваться на / и содержать только адрес и путь.");
        }
    }

    public int checkedLimit(int limit) {
        if (limit < 1 || limit > maxLimit) {
            throw new IllegalArgumentException("Лимит должен быть от 1 до " + maxLimit + ".");
        }
        return limit;
    }

    public static URI webAddress(String input) {
        URI uri;
        try {
            uri = URI.create(input);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Введите корректный HTTP- или HTTPS-адрес.");
        }
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getPort() > 65535
                || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException("Нужен HTTP- или HTTPS-адрес с именем хоста.");
        }
        return uri;
    }

    public String codeOf(String input) {
        String code = input.startsWith(base) ? input.substring(base.length()) : input;
        if (code.isEmpty() || code.length() > 32 || !code.matches("[A-Za-z0-9]+")) {
            throw new IllegalArgumentException("Введите короткую ссылку этого сервиса или её код.");
        }
        return code;
    }
}
