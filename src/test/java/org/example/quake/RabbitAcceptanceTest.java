package org.example.quake;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.rabbitmq.client.ConnectionFactory;
import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

@EnabledIfEnvironmentVariable(named = "QUAKE_TEST_RABBITMQ_URI", matches = ".+")
class RabbitAcceptanceTest {
    private Path directory;

    @Test
    @Timeout(25)
    void publishesWithTheConsumerDownAndIndexesThroughRabbitMqOnStartup() throws Exception {
        String uri = System.getenv("QUAKE_TEST_RABBITMQ_URI");
        var settings = new BrokerSettings(uri, "quake-explorer.test." + UUID.randomUUID());
        var catalog = new Catalog(new CatalogRepository(directory.resolve("catalog.json")));
        var factory = new ConnectionFactory();
        factory.setUri(uri);
        try (var admin = factory.newConnection(); var channel = admin.createChannel()) {
            try (var fixture = new FeedFixture(); var client = HttpClient.newHttpClient()) {
                try (var producer = new RabbitBroker(settings)) {
                    producer.enablePublishing();
                    var poll = new PollFeed(new UsgsFeed(client, fixture.uri()), producer::publish);
                    assertEquals(2, poll.pollOnce());
                    assertEquals(2, poll.pollOnce());
                }
                assertEquals(2, channel.messageCount(settings.queue()));

                try (var consumer = new RabbitBroker(settings); var web = new CatalogWeb(0, catalog)) {
                    consumer.consume(catalog);
                    web.start();
                    String url = "http://127.0.0.1:" + web.port() + "/api/events";
                    long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
                    JsonNode results;
                    do {
                        var response = ExplorerAcceptanceTest.get(client, url);
                        assertEquals(200, response.statusCode());
                        results = Json.MAPPER.readTree(response.body());
                        if (results.size() == 2 && channel.messageCount(settings.queue()) == 0) {
                            break;
                        }
                        Thread.sleep(100);
                    } while (System.nanoTime() < deadline);
                    assertEquals(2, results.size());
                    assertEquals(0, channel.messageCount(settings.queue()));
                    assertEquals("nv-1", results.get(0).path("id").asText());
                }
            } finally {
                channel.queueDelete(settings.queue());
            }
        }
    }

    @BeforeEach
    void createCatalogDirectory() throws IOException {
        directory = Files.createTempDirectory("quake-rabbit-test-");
    }

    @AfterEach
    void deleteCatalogDirectory() throws IOException {
        if (directory != null) {
            Files.deleteIfExists(directory.resolve("catalog.json"));
            Files.deleteIfExists(directory);
        }
    }
}

