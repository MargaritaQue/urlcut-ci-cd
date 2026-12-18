package service;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public class ExpiryWorker implements AutoCloseable {
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "urlcut-expiry");
        thread.setDaemon(true);
        return thread;
    });

    public ExpiryWorker(UrlService service, Duration interval, Runnable afterCleanup, Consumer<String> reportError) {
        executor.scheduleWithFixedDelay(() -> {
            try {
                service.expireDue();
                afterCleanup.run();
            } catch (RuntimeException e) {
                reportError.accept("Ошибка фоновой очистки: " + e.getMessage());
            }
        }, 0, interval.toMillis(), TimeUnit.MILLISECONDS);
    }

    @Override
    public void close() {
        executor.shutdownNow();
    }
}
