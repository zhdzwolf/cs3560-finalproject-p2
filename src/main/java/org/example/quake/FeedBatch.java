package org.example.quake;

import java.util.List;

record FeedBatch(int version, List<Quake> events) {
    FeedBatch {
        if (version != 1) {
            throw new IllegalArgumentException("Unsupported feed message version.");
        }
        events = List.copyOf(events);
    }
}

