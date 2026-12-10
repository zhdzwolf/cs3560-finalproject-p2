package org.example.quake;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ExplorerAcceptanceTest {
    @TempDir Path directory;

    @Test
    void readsTheFeedAndUsesTheRestApiToFindEventsAndManageSavedSearches() throws Exception {
        var catalog = new Catalog(new CatalogRepository(directory.resolve("catalog.json")));
        try (var fixture = new FeedFixture(); var client = HttpClient.newHttpClient();
             var web = new CatalogWeb(0, catalog)) {
            web.start();
            String root = "http://127.0.0.1:" + web.port();
            assertTrue(get(client, root + "/").body().contains("Earthquake Feed Explorer"));
            assertEquals("[]", get(client, root + "/api/events").body());
            catalog.apply(new UsgsFeed(client, fixture.uri()).read());

            var result = get(client, root + "/api/events?minMagnitude=4&place=california");
            assertEquals(200, result.statusCode());
            var events = Json.MAPPER.readTree(result.body());
            assertEquals(1, events.size());
            assertEquals("ca-1", events.get(0).path("id").asText());
            assertEquals(400, get(client, root + "/api/events?minMagnitude=NaN").statusCode());
            assertEquals(405, send(client, root + "/api/events", "DELETE", "").statusCode());

            var created = send(client, root + "/api/searches", "POST", """
                    {"name":"California","minMagnitude":4,"place":"California","order":"STRONGEST"}
                    """);
            assertEquals(201, created.statusCode());
            assertEquals("California", Json.MAPPER.readTree(get(client, root + "/api/searches").body())
                    .get(0).path("name").asText());
            String location = created.headers().firstValue("Location").orElseThrow();
            assertEquals(204, send(client, root + location, "DELETE", "").statusCode());
            assertEquals(404, send(client, root + location, "DELETE", "").statusCode());
            assertEquals("[]", get(client, root + "/api/searches").body());
            assertEquals(400, send(client, root + "/api/searches", "POST", "{").statusCode());
        }
    }

    static HttpResponse<String> get(HttpClient client, String url) throws Exception {
        return send(client, url, "GET", "");
    }

    static HttpResponse<String> send(HttpClient client, String url, String method, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
}

