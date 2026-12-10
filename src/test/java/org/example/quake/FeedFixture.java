package org.example.quake;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;

final class FeedFixture implements AutoCloseable {
    static final String DOCUMENT = """
            {"type":"FeatureCollection","features":[
              {"id":"ca-1","properties":{"mag":4.1,"place":"Northern California","time":1000,"updated":2000},
               "geometry":{"type":"Point","coordinates":[-121.2,37.5,8.5]}},
              {"id":"nv-1","properties":{"mag":2.8,"place":"Nevada","time":2000,"updated":3000},
               "geometry":{"type":"Point","coordinates":[-116.0,38.0,4.0]}},
              {"id":"bad","properties":{"mag":null},"geometry":null}
            ]}
            """;
    private final HttpServer server;

    FeedFixture() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/feed", request -> {
            try (request) {
                var body = DOCUMENT.getBytes(StandardCharsets.UTF_8);
                request.sendResponseHeaders(200, body.length);
                request.getResponseBody().write(body);
            }
        });
        server.start();
    }

    URI uri() {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/feed");
    }

    @Override
    public void close() {
        server.stop(0);
    }
}

