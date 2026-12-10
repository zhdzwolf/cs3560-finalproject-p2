package org.example.quake;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PollFeedTest {
    @Test
    void publishesOnlyAfterSuccessfullyReadingTheFeed() throws Exception {
        var batch = new FeedBatch(1, List.of(new Quake("event", "California", 4.0, 8.0, 42.0, -122.0, 1, 2)));
        List<FeedBatch> sent = new ArrayList<>();
        var command = new PollFeed(() -> batch, sent::add);
        assertEquals(1, command.pollOnce());
        assertEquals(List.of(batch), sent);

        var failed = new PollFeed(() -> { throw new IOException("Feed unavailable"); }, sent::add);
        assertThrows(IOException.class, failed::pollOnce);
        assertEquals(List.of(batch), sent);
    }
}

