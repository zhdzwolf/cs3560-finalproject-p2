package org.example.quake;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.Connection;
import com.rabbitmq.client.ConnectionFactory;
import java.io.IOException;
import java.util.concurrent.TimeoutException;

final class RabbitBroker implements AutoCloseable {
    private static final System.Logger LOG = System.getLogger(RabbitBroker.class.getName());
    private final Connection connection;
    private final Channel channel;
    private final String queue;

    RabbitBroker(BrokerSettings settings) throws Exception {
        var factory = new ConnectionFactory();
        factory.setUri(settings.uri());
        factory.setAutomaticRecoveryEnabled(true);
        factory.setConnectionTimeout(5000);
        queue = settings.queue();
        connection = factory.newConnection("earthquake-feed-explorer");
        try {
            channel = connection.createChannel();
            if (channel == null) {
                throw new IOException("RabbitMQ has no available channels.");
            }
            channel.queueDeclare(queue, true, false, false, null);
        } catch (IOException | RuntimeException failure) {
            try {
                connection.close();
            } catch (IOException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    void enablePublishing() throws IOException {
        channel.confirmSelect();
    }

    void publish(FeedBatch batch) throws IOException, InterruptedException, TimeoutException {
        var properties = new AMQP.BasicProperties.Builder().deliveryMode(2)
                .contentType("application/json").type("earthquake-feed.v1").build();
        channel.basicPublish("", queue, properties, Json.MAPPER.writeValueAsBytes(batch));
        if (!channel.waitForConfirms(5000)) {
            throw new IOException("RabbitMQ did not acknowledge the feed batch.");
        }
    }

    void consume(Catalog catalog) throws IOException {
        channel.basicQos(1);
        channel.basicConsume(queue, false, (consumerTag, delivery) -> {
            long tag = delivery.getEnvelope().getDeliveryTag();
            FeedBatch batch;
            try {
                batch = Json.MAPPER.readValue(delivery.getBody(), FeedBatch.class);
                if (batch == null) {
                    throw new IllegalArgumentException("Empty message.");
                }
            } catch (JsonProcessingException | IllegalArgumentException invalid) {
                LOG.log(System.Logger.Level.WARNING, "Discarded an invalid feed message.", invalid);
                channel.basicReject(tag, false);
                return;
            }
            try {
                catalog.apply(batch);
            } catch (IOException storageFailure) {
                LOG.log(System.Logger.Level.ERROR, "Catalog write failed. Returning the message to the queue.",
                        storageFailure);
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
                channel.basicNack(tag, false, true);
                return;
            }
            channel.basicAck(tag, false);
        }, consumerTag -> LOG.log(System.Logger.Level.WARNING, "Broker canceled consumer {0}", consumerTag));
    }

    void closeWithLog() {
        try {
            close();
        } catch (IOException failure) {
            LOG.log(System.Logger.Level.WARNING, "Broker close failed.", failure);
        }
    }

    @Override
    public void close() throws IOException {
        connection.close();
    }
}

