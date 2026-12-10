package org.example.quake;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;

record UsgsFeed(HttpClient client, URI endpoint) implements FeedSource {
    static final URI DAILY = URI.create(
            "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/all_day.geojson");

    @Override
    public FeedBatch read() throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(20))
                .header("Accept", "application/geo+json, application/json").GET().build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) {
            throw new IOException("Feed returned HTTP " + response.statusCode());
        }
        return parse(response.body());
    }

    static FeedBatch parse(byte[] document) throws IOException {
        JsonNode features = Json.MAPPER.readTree(document).path("features");
        if (!features.isArray()) {
            throw new IOException("Expected a GeoJSON feature collection.");
        }
        var events = new ArrayList<Quake>();
        for (JsonNode feature : features) {
            try {
                JsonNode properties = feature.path("properties");
                JsonNode coordinates = feature.path("geometry").path("coordinates");
                if (!coordinates.isArray() || coordinates.size() < 3
                        || !properties.path("mag").isNumber()
                        || !properties.path("time").isIntegralNumber()
                        || !properties.path("updated").isIntegralNumber()
                        || !coordinates.path(0).isNumber() || !coordinates.path(1).isNumber()
                        || !coordinates.path(2).isNumber()) {
                    throw new IllegalArgumentException("Incomplete earthquake feature.");
                }
                String place = properties.path("place").asText("");
                events.add(new Quake(feature.path("id").asText(""), place.isBlank() ? "Unknown location" : place,
                        properties.path("mag").doubleValue(), coordinates.path(2).doubleValue(),
                        coordinates.path(1).doubleValue(), coordinates.path(0).doubleValue(),
                        properties.path("time").longValue(), properties.path("updated").longValue()));
            } catch (IllegalArgumentException invalid) {
                System.getLogger(UsgsFeed.class.getName()).log(System.Logger.Level.DEBUG,
                        "Skipping invalid USGS feature {0}", feature.path("id").asText("(unnamed)"));
            }
        }
        return new FeedBatch(1, events);
    }
}

