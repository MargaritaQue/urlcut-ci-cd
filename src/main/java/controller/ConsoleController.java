package controller;

import model.Url;
import service.LinkRules;
import service.UrlService;
import service.UserService;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Locale;
import java.util.Set;

public class ConsoleController {
    private static final Set<String> COMMANDS_WITHOUT_ARGUMENTS = Set.of("help", "exit", "whoami", "list", "notifications");

    private final UrlController links;
    private final UserController users;
    private final LinkRules rules;
    private final PrintWriter out;

    public ConsoleController(UrlService urlService, UserService userService, LinkRules rules, PrintWriter out) {
        this.links = new UrlController(urlService, rules, out);
        this.users = new UserController(userService, out);
        this.rules = rules;
        this.out = out;
    }

    public void run(BufferedReader reader) throws IOException {
        out.println("urlcut · Введите help для списка команд. Пример: create https://example.org 2");
        out.flush();
        String line;
        while ((line = reader.readLine()) != null) {
            if (!execute(line)) {
                return;
            }
        }
    }

    public synchronized boolean execute(String line) {
        if (line.isBlank()) {
            return true;
        }
        try {
            String[] args = line.trim().split("\\s+");
            if (args.length == 1 && args[0].startsWith(rules.base())) {
                links.open(args[0]);
            } else {
                String command = args[0].toLowerCase(Locale.ROOT);
                if (COMMANDS_WITHOUT_ARGUMENTS.contains(command)) {
                    usage(args.length == 1, command);
                }
                switch (command) {
                    case "help" -> out.println("""
                            Ссылки: create <URL> [лимит], open <код или ссылка>, list.
                            Изменение: edit <код> <URL>, limit <код> <лимит>, delete <код>.
                            Сеанс: new [имя], use <UUID>, whoami, notifications. Выход: exit.
                            Пример: create https://example.org 2""");
                    case "exit" -> {
                        return false;
                    }
                    case "new" -> users.start(line.trim().substring(args[0].length()).trim());
                    case "use" -> {
                        usage(args.length == 2, "use <UUID>");
                        users.resume(args[1]);
                    }
                    case "whoami" -> users.whoami();
                    case "create" -> {
                        usage(args.length == 2 || args.length == 3, "create <URL> [лимит]");
                        String limit = args.length == 3 ? args[2] : null;
                        Url link = links.create(users.getId(), users.getName(), args[1], limit);
                        users.rememberOwner(link.getUserId());
                        out.println("Короткая ссылка: " + rules.base() + link.getCode());
                    }
                    case "open" -> {
                        usage(args.length == 2, "open <короткая ссылка или код>");
                        links.open(args[1]);
                    }
                    case "list" -> links.list(users.getId());
                    case "limit" -> {
                        usage(args.length == 3, "limit <код> <число>");
                        links.changeLimit(users.getId(), args[1], args[2]);
                    }
                    case "edit" -> {
                        usage(args.length == 3, "edit <код> <URL>");
                        links.changeAddress(users.getId(), args[1], args[2]);
                    }
                    case "delete" -> {
                        usage(args.length == 2, "delete <код>");
                        links.delete(users.getId(), args[1]);
                    }
                    case "notifications" -> {
                        if (!deliverNotifications()) {
                            out.println("Новых уведомлений нет.");
                        }
                        return true;
                    }
                    default -> out.println("Неизвестная команда. Введите help.");
                }
            }
            deliverNotifications();
        } catch (IllegalArgumentException | IllegalStateException e) {
            out.println("Ошибка: " + e.getMessage());
        } finally {
            out.flush();
        }
        return true;
    }

    public synchronized boolean deliverNotifications() {
        return users.deliverNotifications();
    }

    private static void usage(boolean valid, String command) {
        if (!valid) {
            throw new IllegalArgumentException("Использование: " + command);
        }
    }
}
