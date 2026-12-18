package config;

import service.LinkRules;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;

public record Settings(LinkRules rules, Duration cleanupInterval) {
    public static Settings load(Path file) throws IOException {
        Properties values = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            values.load(reader);
        }
        LinkRules rules = new LinkRules(Duration.ofSeconds(positive(values, "ttl.seconds")),
                positive(values, "clicks.default"), positive(values, "clicks.max"), positive(values, "code.length"),
                required(values, "short.base"));
        return new Settings(rules, Duration.ofSeconds(positive(values, "cleanup.seconds")));
    }

    private static int positive(Properties p, String key) {
        try {
            int number = Integer.parseInt(required(p, key));
            if (number > 0) {
                return number;
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Целое положительное число требуется для " + key + ".");
        }
        throw new IllegalArgumentException("Значение " + key + " должно быть положительным.");
    }

    private static String required(Properties p, String key) {
        String value = p.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Пропущена настройка " + key + ".");
        }
        return value.trim();
    }
}
