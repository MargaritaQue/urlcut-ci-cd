package integration;

import config.Settings;
import controller.ConsoleController;
import model.Url;
import model.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import service.ExpiryWorker;
import service.InMemoryUrlService;
import service.InMemoryUserService;
import service.LinkRules;
import service.UrlService;
import service.UserService;

import java.io.BufferedReader;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceTest {
    private static final String ADDRESS = "https://example.org/course?q=java";
    private final LinkRules rules = new LinkRules(Duration.ofSeconds(30), 3, 50, 7, "https://urlcut.test/");
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
    private final Clock clock = new Clock() {
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now.get(), zone);
        }
        public Instant instant() {
            return now.get();
        }
    };
    private final List<URI> opened = new CopyOnWriteArrayList<>();
    private final AtomicInteger nextCode = new AtomicInteger();
    private Supplier<String> codes = () -> "Code" + nextCode.incrementAndGet();
    private Consumer<URI> browser = opened::add;
    private final UserService users = new InMemoryUserService();
    private final UrlService service = new InMemoryUrlService(users, rules, clock,
            () -> codes.get(), uri -> browser.accept(uri));

    private Url create(int limit) {
        return service.create(null, "Рита", ADDRESS, limit);
    }

    @Test
    void usersReceiveDifferentCodesAndOwnLists() {
        Url first = create(2);
        Url second = create(2);
        Url third = service.create(first.getUserId(), null, "https://example.net", 3);
        assertFalse(first.getCode().equals(second.getCode()));
        assertEquals(List.of(first, third), service.list(first.getUserId()));
        assertEquals(List.of(second), service.list(second.getUserId()));
        assertEquals(first.getUserId(), users.findById(first.getUserId()).getId());
        assertThrows(IllegalArgumentException.class, () -> users.findById(UUID.randomUUID()));
    }

    @Test
    void collisionsAreRetriedEvenAfterDeletion() {
        ArrayDeque<String> candidates = new ArrayDeque<>(List.of("AAAA", "AAAA", "BBBB", "AAAA", "CCCC"));
        codes = candidates::remove;
        Url a = service.create(null, null, ADDRESS, 2);
        Url b = service.create(null, null, ADDRESS, 2);
        assertEquals("BBBB", b.getCode());
        service.delete(a.getUserId(), a.getCode());
        assertEquals("CCCC", service.create(null, null, ADDRESS, 2).getCode());
    }

    @Test
    void lastAllowedVisitOpensAndNextIsBlocked() {
        Url a = create(2);
        service.open(rules.base() + a.getCode());
        service.open(a.getCode());
        assertThrows(IllegalArgumentException.class, () -> service.open(a.getCode()));
        assertEquals(List.of(URI.create(ADDRESS), URI.create(ADDRESS)), opened);
        assertEquals(2, service.list(a.getUserId()).getFirst().getClickCount());
        assertEquals(1, users.readNotifications(a.getUserId()).size());
        assertTrue(users.readNotifications(a.getUserId()).isEmpty());
    }

    @Test
    void simultaneousLastVisitsCannotBypassLimit() throws Exception {
        Url a = create(1);
        CountDownLatch go = new CountDownLatch(1);
        try (var threads = Executors.newFixedThreadPool(6)) {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                results.add(threads.submit(() -> {
                    go.await();
                    try {
                        service.open(a.getCode());
                        return true;
                    } catch (IllegalArgumentException e) {
                        return false;
                    }
                }));
            }
            go.countDown();
            int successes = 0;
            for (var result : results) {
                if (result.get(10, TimeUnit.SECONDS)) {
                    successes++;
                }
            }
            assertEquals(1, successes);
            assertEquals(1, opened.size());
        }
    }

    @Test
    void browserFailureRollsBackVisitAndNotification() {
        Url a = create(1);
        browser = uri -> { throw new IllegalStateException("Браузер недоступен"); };
        assertThrows(IllegalStateException.class, () -> service.open(a.getCode()));
        browser = opened::add;
        assertEquals(0, service.list(a.getUserId()).getFirst().getClickCount());
        assertTrue(users.readNotifications(a.getUserId()).isEmpty());
        service.open(a.getCode());
    }

    @Test
    void onlyOwnerMayEditLimitDestinationOrDelete() {
        Url a = create(1);
        Url other = create(1);
        assertThrows(IllegalArgumentException.class, () -> service.changeLimit(other.getUserId(), a.getCode(), 5));
        assertThrows(IllegalArgumentException.class, () -> service.changeAddress(other.getUserId(), a.getCode(), ADDRESS));
        assertThrows(IllegalArgumentException.class, () -> service.delete(other.getUserId(), a.getCode()));
        assertThrows(IllegalArgumentException.class, () -> service.delete(null, a.getCode()));
        assertEquals(List.of(a), service.list(a.getUserId()));
    }

    @Test
    void ownerCanRaiseLimitAndChangeAddress() {
        Url a = create(1);
        service.open(a.getCode());
        service.changeLimit(a.getUserId(), a.getCode(), 2);
        service.changeAddress(a.getUserId(), a.getCode(), "https://example.net/new");
        service.open(a.getCode());
        assertEquals(URI.create("https://example.net/new"), opened.getLast());
        assertThrows(IllegalArgumentException.class, () -> service.changeLimit(a.getUserId(), a.getCode(), 1));
        service.delete(a.getUserId(), a.getCode());
        assertTrue(service.list(a.getUserId()).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.open(a.getCode()));
    }

    @Test
    void invalidEditPreservesPreviousValues() {
        Url a = create(2);
        assertThrows(IllegalArgumentException.class, () -> service.changeAddress(a.getUserId(), a.getCode(), "file:///tmp/x"));
        assertThrows(IllegalArgumentException.class, () -> service.changeLimit(a.getUserId(), a.getCode(), 51));
        assertEquals(List.of(a), service.list(a.getUserId()));
    }

    @Test
    void atDeadlineVisitRemovesLinkAndNotifiesOwner() {
        Url a = create(2);
        now.set(a.getExpiresAt().minusMillis(1));
        service.open(a.getCode());
        now.set(a.getExpiresAt());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.open(a.getCode())).getMessage()
                .contains("истёк"));
        assertTrue(service.list(a.getUserId()).isEmpty());
        assertEquals(List.of(URI.create(ADDRESS)), opened);
        assertEquals(1, users.readNotifications(a.getUserId()).size());
        assertEquals(0, service.expireDue());
    }

    @Test
    void scheduledExpiryDeletesWithoutUserCommands() throws Exception {
        Url a = create(2);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch notified = new CountDownLatch(1);
        try (ExpiryWorker worker = new ExpiryWorker(service, Duration.ofMillis(30), () -> {
            started.countDown();
            if (users.readNotifications(a.getUserId()).stream().anyMatch(message -> message.contains("истёк"))) {
                notified.countDown();
            }
        }, msg -> { throw new AssertionError(msg); })) {
            assertTrue(started.await(5, TimeUnit.SECONDS));
            now.set(a.getExpiresAt());
            assertTrue(notified.await(5, TimeUnit.SECONDS));
        }
        assertTrue(service.list(a.getUserId()).isEmpty());
        assertEquals(0, service.expireDue());
        assertTrue(users.readNotifications(a.getUserId()).isEmpty());
    }

    @Test
    void anotherUsersNotificationsStayPrivate() {
        Url a = create(1);
        Url b = create(1);
        service.open(a.getCode());
        assertTrue(users.readNotifications(b.getUserId()).isEmpty());
        assertTrue(users.readNotifications(a.getUserId()).getFirst().contains(a.getCode()));
    }

    @Test
    void failedCreationDoesNotCreateAnotherUserOrLink() {
        AtomicInteger registrations = new AtomicInteger();
        UserService countedUsers = new InMemoryUserService() {
            @Override
            public User create(String name) {
                registrations.incrementAndGet();
                return super.create(name);
            }
        };
        UrlService links = new InMemoryUrlService(countedUsers, rules, clock, () -> "SAME", opened::add);

        assertThrows(IllegalArgumentException.class, () -> links.create(null, null, "broken", 1));
        Url first = links.create(null, null, ADDRESS, 1);
        assertThrows(IllegalStateException.class, () -> links.create(first.getUserId(), null, ADDRESS, 1));
        assertThrows(IllegalStateException.class, () -> links.create(null, null, ADDRESS, 1));
        assertEquals(1, registrations.get());
        assertEquals(List.of(first), links.list(first.getUserId()));
    }

    @Test
    void changingReturnedObjectsDoesNotChangeStoredLink() {
        Url created = create(1);
        created.setUrl(URI.create("https://example.net/changed"));
        created.registerClick();
        Url listed = service.list(created.getUserId()).getFirst();
        assertEquals(URI.create(ADDRESS), listed.getUrl());
        assertEquals(0, listed.getClickCount());
        listed.setLimit(10);

        service.open(created.getCode());
        assertThrows(IllegalArgumentException.class, () -> service.open(created.getCode()));
        assertEquals(List.of(URI.create(ADDRESS)), opened);
    }

    @Test
    void cliCreatesOpensRepeatsAndResumes() throws Exception {
        StringWriter text = new StringWriter();
        ConsoleController controller = new ConsoleController(service, users, rules, new PrintWriter(text, true));
        controller.run(new BufferedReader(new StringReader("new Маргарита\ncreate " + ADDRESS
                + " 2\nhttps://urlcut.test/Code1\nopen Code1\nopen Code1\nlist\nexit\n")));
        String output = text.toString();
        assertTrue(output.contains("переходы 2/2"));
        assertTrue(output.contains("Уведомление: https://urlcut.test/Code1"));
        assertTrue(output.contains("Ошибка: Лимит переходов исчерпан"));
        String id = output.split("Сохраните свой UUID: ")[1].split("\\R")[0];
        assertTrue(controller.execute("new"));
        assertTrue(controller.execute("use " + id));
        assertTrue(controller.execute("delete Code1"));
        assertTrue(service.list(UUID.fromString(id)).isEmpty());
    }

    @Test
    void failedUserSwitchKeepsOwnerAndSuccessfulSwitchChangesPermissions() {
        UUID first = create(3).getUserId();
        ConsoleController console = new ConsoleController(service, users, rules, new PrintWriter(new StringWriter()));
        console.execute("use " + first);
        console.execute("use " + UUID.randomUUID());
        console.execute("edit Code1 https://example.net/owner");
        assertEquals(URI.create("https://example.net/owner"), service.list(first).getFirst().getUrl());

        console.execute("new Другой пользователь");
        console.execute("create " + ADDRESS);
        console.execute("delete Code1");
        assertEquals(1, service.list(first).size());
        console.execute("use " + first);
        console.execute("delete Code1");
        assertTrue(service.list(first).isEmpty());
    }

    @Test
    void loweringLimitToUsedClicksNotifiesOwnerOnce() {
        Url link = create(3);
        service.open(link.getCode());
        service.changeLimit(link.getUserId(), link.getCode(), 1);
        service.changeLimit(link.getUserId(), link.getCode(), 1);
        assertEquals(1, users.readNotifications(link.getUserId()).size());
        assertThrows(IllegalArgumentException.class, () -> service.open(link.getCode()));
        assertEquals(1, service.list(link.getUserId()).getFirst().getClickCount());
    }

    @Test
    void cliReportsInputErrorsAndKeepsReading() throws Exception {
        StringWriter text = new StringWriter();
        ConsoleController controller = new ConsoleController(service, users, rules, new PrintWriter(text, true));
        controller.run(new BufferedReader(new StringReader(
                "exit лишнее\nlist лишнее\nbadcommand\nuse not-a-uuid\ncreate https://example.org many\ncreate broken\ncreate "
                        + ADDRESS + "\nlimit Code1 5\nedit Code1 https://example.net\nlist\nhelp\nexit\n")));
        String output = text.toString();
        assertTrue(output.contains("Использование: exit"));
        assertTrue(output.contains("Использование: list"));
        assertTrue(output.contains("Неизвестная команда"));
        assertTrue(output.contains("Лимит вводится целым"));
        assertTrue(output.contains("Введите UUID"));
        assertTrue(output.contains("переходы 0/5"));
        assertTrue(output.contains("https://example.net"));
        assertTrue(output.contains("Сохраните свой UUID:"));
    }

    @Test
    void newApplicationStartsWithoutPreviousUsersOrLinks() {
        Url previous = create(1);
        UserService freshUsers = new InMemoryUserService();
        UrlService freshLinks = new InMemoryUrlService(freshUsers, rules, clock, () -> "NEXT", opened::add);

        assertThrows(IllegalArgumentException.class, () -> freshUsers.findById(previous.getUserId()));
        assertThrows(IllegalArgumentException.class, () -> freshLinks.open(previous.getCode()));
        Url next = freshLinks.create(null, null, ADDRESS, 2);
        assertEquals(List.of(next), freshLinks.list(next.getUserId()));
    }

    @Test
    void readsLimitsAndTtlFromConfiguration(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("urlcut.properties");
        Files.writeString(file, "ttl.seconds=2\ncleanup.seconds=1\nclicks.default=2\nclicks.max=3\n"
                + "code.length=6\nshort.base=https://go.test/\n");
        Settings set = Settings.load(file);
        assertEquals(Duration.ofSeconds(2), set.rules().ttl());
        assertEquals(3, set.rules().maxLimit());
        assertEquals(Duration.ofSeconds(1), set.cleanupInterval());
    }
}
