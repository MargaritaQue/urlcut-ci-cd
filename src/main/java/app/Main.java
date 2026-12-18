package app;

import browser.DesktopBrowser;
import config.Settings;
import controller.ConsoleController;
import service.CodeGenerator;
import service.ExpiryWorker;
import service.InMemoryUrlService;
import service.InMemoryUserService;
import service.LinkRules;
import service.UrlService;
import service.UserService;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;

public class Main {
    public static void main(String[] args) {
        Path file = Path.of(args.length == 0 ? "urlcut.properties" : args[0]);
        try {
            Settings settings = Settings.load(file);
            LinkRules rules = settings.rules();
            UserService users = new InMemoryUserService();
            UrlService links = new InMemoryUrlService(users, rules, Clock.systemUTC(),
                    new CodeGenerator(rules.codeLength()), new DesktopBrowser());
            ConsoleController console = new ConsoleController(links, users, rules,
                    new PrintWriter(System.out, true, StandardCharsets.UTF_8));
            try (var worker = new ExpiryWorker(links, settings.cleanupInterval(),
                    console::deliverNotifications, System.err::println);
                 var reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
                console.run(reader);
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("Не удалось запустить или продолжить urlcut: " + e.getMessage());
            System.exit(1);
        }
    }
}
