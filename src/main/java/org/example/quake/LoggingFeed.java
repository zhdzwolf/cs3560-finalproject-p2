package org.example.quake;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

record LoggingFeed(FeedSource delegate) implements FeedSource {
    private static final System.Logger LOG = System.getLogger(LoggingFeed.class.getName());

    @Override
    public FeedBatch read() throws IOException, InterruptedException {
        long started = System.nanoTime();
        FeedBatch batch = delegate.read();
        long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
        LOG.log(System.Logger.Level.INFO, "Read {0} USGS observations in {1} ms.", batch.events().size(), elapsed);
        return batch;
    }
}

