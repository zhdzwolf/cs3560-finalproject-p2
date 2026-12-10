package org.example.quake;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class UsgsFeedTest {
    @Test
    void mapsGeoJsonCoordinatesAndSkipsInvalidFeatures() throws IOException {
        FeedBatch batch = UsgsFeed.parse(FeedFixture.DOCUMENT.getBytes(StandardCharsets.UTF_8));
        assertEquals(1, batch.version());
        assertEquals(2, batch.events().size());
        assertEquals(new Quake("ca-1", "Northern California", 4.1, 8.5, 37.5, -121.2, 1000, 2000),
                batch.events().getFirst());
    }

    @Test
    void rejectsAnUnrecognizedFeedDocument() {
        assertThrows(IOException.class, () -> UsgsFeed.parse("{}".getBytes(StandardCharsets.UTF_8)));
    }
}

