package org.example.quake;

import java.io.IOException;
import java.util.concurrent.TimeoutException;

record PollFeed(FeedSource source, Publisher publisher) implements Runnable {
    private static final System.Logger LOG = System.getLogger(PollFeed.class.getName());

    int pollOnce() throws IOException, InterruptedException, TimeoutException {
        FeedBatch batch = source.read();
        publisher.publish(batch);
        return batch.events().size();
    }

    @Override
    public void run() {
        try {
            LOG.log(System.Logger.Level.INFO, "Published {0} observations.", pollOnce());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception failure) {
            LOG.log(System.Logger.Level.WARNING, "Polling or publishing failed. Will try on the next poll.", failure);
        }
    }

    @FunctionalInterface
    interface Publisher {
        void publish(FeedBatch batch) throws IOException, InterruptedException, TimeoutException;
    }
}

