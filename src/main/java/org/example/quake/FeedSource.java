package org.example.quake;

import java.io.IOException;

interface FeedSource {
    FeedBatch read() throws IOException, InterruptedException;
}

