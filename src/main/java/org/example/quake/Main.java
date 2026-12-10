package org.example.quake;

import java.nio.file.Path;

public final class Main {
    private Main() {}

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 8081;
        Path path = args.length > 1 ? Path.of(args[1]) : Path.of("data", "catalog.json");
        var catalog = new Catalog(new CatalogRepository(path));
        var broker = new RabbitBroker(BrokerSettings.environment());
        try {
            broker.consume(catalog);
            var web = new CatalogWeb(port, catalog);
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                web.close();
                broker.closeWithLog();
            }));
            web.start();
            System.out.println("Earthquake Feed Explorer: http://127.0.0.1:" + web.port());
        } catch (Exception failure) {
            broker.closeWithLog();
            throw failure;
        }
    }
}

