package org.example.quake;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.UUID;

final class CatalogRepository {
    private final Path file;

    CatalogRepository(Path file) {
        this.file = file.toAbsolutePath();
    }

    Snapshot load() throws IOException {
        if (Files.notExists(file)) {
            return new Snapshot(Map.of(), Map.of());
        }
        try (var input = Files.newInputStream(file)) {
            return Json.MAPPER.readValue(input, Snapshot.class);
        }
    }

    void save(Snapshot snapshot) throws IOException {
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "catalog-", ".tmp");
        try {
            try (var output = Files.newOutputStream(temporary)) {
                Json.MAPPER.writeValue(output, snapshot);
            }
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    record Snapshot(Map<String, Quake> events, Map<UUID, Catalog.SavedSearch> searches) {
        Snapshot {
            events = Map.copyOf(events);
            searches = Map.copyOf(searches);
        }
    }
}

