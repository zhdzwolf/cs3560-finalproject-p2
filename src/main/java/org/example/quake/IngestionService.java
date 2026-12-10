package org.example.quake;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class IngestionService {
    private IngestionService() {}

    public static void main(String[] args) throws Exception {
        int seconds = args.length > 0 ? Integer.parseInt(args[0]) : 60;
        if (seconds < 60) {
            throw new IllegalArgumentException("Use a polling interval of at least 60 seconds.");
        }
        try {
            start(seconds);
        } catch (Exception failure) {
            throw new IllegalStateException("Could not start ingestion. Check the RabbitMQ connection settings.", failure);
        }
    }

    private static void start(int seconds) throws Exception {
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        var broker = new RabbitBroker(BrokerSettings.environment());
        try {
            broker.enablePublishing();
        } catch (Exception failure) {
            try {
                broker.close();
            } catch (Exception closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
        var scheduler = Executors.newSingleThreadScheduledExecutor();
        var source = new LoggingFeed(new UsgsFeed(client, UsgsFeed.DAILY));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            scheduler.shutdownNow();
            broker.closeWithLog();
            client.shutdownNow();
        }));
        scheduler.scheduleWithFixedDelay(new PollFeed(source, broker::publish), 0, seconds, TimeUnit.SECONDS);
    }
}

