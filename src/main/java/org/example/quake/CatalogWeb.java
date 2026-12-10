package org.example.quake;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.concurrent.Executors;

final class CatalogWeb implements AutoCloseable {
    private static final System.Logger LOG = System.getLogger(CatalogWeb.class.getName());
    private static final String JSON = "application/json; charset=UTF-8";
    private final HttpServer server;
    private final java.util.concurrent.ExecutorService workers = Executors.newVirtualThreadPerTaskExecutor();
    private final Catalog catalog;

    CatalogWeb(int port, Catalog catalog) throws IOException {
        this.catalog = catalog;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.setExecutor(workers);
        server.createContext("/", this::handle);
    }

    void start() {
        server.start();
    }

    int port() {
        return server.getAddress().getPort();
    }

    @Override
    public void close() {
        server.stop(0);
        workers.close();
    }

    private void handle(HttpExchange request) throws IOException {
        try (request) {
            String method = request.getRequestMethod();
            String path = request.getRequestURI().getPath();
            try {
                if (path.equals("/") && method.equals("GET")) {
                    send(request, 200, "text/html; charset=UTF-8",
                            ExplorerPage.HTML.getBytes(StandardCharsets.UTF_8));
                } else if (path.equals("/api/events")) {
                    if (!method.equals("GET")) {
                        methodNotAllowed(request, "GET");
                        return;
                    }
                    Map<String, String> query = query(request.getRequestURI().getRawQuery());
                    Search search = new Search(Double.parseDouble(query.getOrDefault("minMagnitude", "-10")),
                            query.get("place"), order(query.getOrDefault("order", "NEWEST")));
                    sendJson(request, 200, catalog.find(search, Integer.parseInt(query.getOrDefault("limit", "100"))));
                } else if (path.equals("/api/searches")) {
                    handleSearches(request, method);
                } else if (path.startsWith("/api/searches/")) {
                    if (!method.equals("DELETE")) {
                        methodNotAllowed(request, "DELETE");
                        return;
                    }
                    catalog.removeSearch(UUID.fromString(path.substring("/api/searches/".length())));
                    request.sendResponseHeaders(204, -1);
                } else {
                    sendJson(request, 404, Map.of("error", "Route was not found."));
                }
            } catch (JsonProcessingException invalid) {
                sendJson(request, 400, Map.of("error", "Provide a valid saved-search JSON document."));
            } catch (IllegalArgumentException invalid) {
                sendJson(request, 400, Map.of("error", invalid.getMessage()));
            } catch (NoSuchElementException missing) {
                sendJson(request, 404, Map.of("error", missing.getMessage()));
            } catch (IOException failure) {
                LOG.log(System.Logger.Level.ERROR, "REST request failed.", failure);
                if (request.getResponseCode() == -1) {
                    sendJson(request, 500, Map.of("error", "The catalog could not complete the request."));
                }
            }
        }
    }

    private void handleSearches(HttpExchange request, String method) throws IOException {
        if (method.equals("GET")) {
            sendJson(request, 200, catalog.searches());
        } else if (method.equals("POST")) {
            String type = request.getRequestHeaders().getFirst("Content-Type");
            if (type == null || !type.split(";", 2)[0].strip().equalsIgnoreCase("application/json")) {
                sendJson(request, 415, Map.of("error", "Set Content-Type to application/json."));
                return;
            }
            byte[] bytes = request.getRequestBody().readNBytes(8193);
            if (bytes.length > 8192) {
                sendJson(request, 413, Map.of("error", "The request is too large."));
                return;
            }
            SaveRequest body = Json.MAPPER.readValue(bytes, SaveRequest.class);
            if (body == null || body.minMagnitude() == null) {
                throw new IllegalArgumentException("A minimum magnitude is required.");
            }
            var saved = catalog.saveSearch(body.name(),
                    new Search(body.minMagnitude(), body.place(), order(body.order())));
            request.getResponseHeaders().set("Location", "/api/searches/" + saved.id());
            sendJson(request, 201, saved);
        } else {
            methodNotAllowed(request, "GET, POST");
        }
    }

    private static Search.Order order(String value) {
        if ("NEWEST".equals(value)) {
            return Search.Order.NEWEST;
        }
        if ("STRONGEST".equals(value)) {
            return Search.Order.STRONGEST;
        }
        throw new IllegalArgumentException("Order must be NEWEST or STRONGEST.");
    }

    private static Map<String, String> query(String input) {
        Map<String, String> query = new HashMap<>();
        if (input != null) {
            for (String pair : input.split("&")) {
                String[] field = pair.split("=", 2);
                if (field.length == 2) {
                    query.put(URLDecoder.decode(field[0], StandardCharsets.UTF_8),
                            URLDecoder.decode(field[1], StandardCharsets.UTF_8));
                }
            }
        }
        return query;
    }

    private static void methodNotAllowed(HttpExchange request, String allow) throws IOException {
        request.getResponseHeaders().set("Allow", allow);
        sendJson(request, 405, Map.of("error", "Method is not allowed on this route."));
    }

    private static void sendJson(HttpExchange request, int status, Object value) throws IOException {
        send(request, status, JSON, Json.MAPPER.writeValueAsBytes(value));
    }

    private static void send(HttpExchange request, int status, String type, byte[] bytes) throws IOException {
        request.getResponseHeaders().set("Content-Type", type);
        request.getResponseHeaders().set("Cache-Control", "no-store");
        request.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        request.sendResponseHeaders(status, bytes.length);
        request.getResponseBody().write(bytes);
    }

    private record SaveRequest(String name, Double minMagnitude, String place, String order) {}
}

