package org.example.quake;

record BrokerSettings(String uri, String queue) {
    static BrokerSettings environment() {
        return new BrokerSettings(
                System.getenv().getOrDefault("RABBITMQ_URI", "amqp://guest:guest@127.0.0.1:5672"),
                System.getenv().getOrDefault("QUAKE_QUEUE", "quake-explorer.feed.v1"));
    }
}

