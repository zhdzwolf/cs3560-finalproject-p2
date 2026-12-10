package org.example.quake;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CatalogTest {
    @TempDir Path directory;

    @Test
    void selectsAndSortsWithTheRequestedStrategy() throws IOException {
        var catalog = new Catalog(new CatalogRepository(directory.resolve("catalog.json")));
        var older = quake("older", "California", 5.0, 1000, 1500);
        var newer = quake("newer", "California", 4.0, 2000, 2500);
        var elsewhere = quake("elsewhere", "Nevada", 6.0, 3000, 3500);
        catalog.apply(new FeedBatch(1, List.of(older, newer, elsewhere)));
        assertEquals(List.of(newer, older), catalog.find(new Search(4, "california", Search.Order.NEWEST), 10));
        assertEquals(List.of(older), catalog.find(new Search(4, "CALIFORNIA", Search.Order.STRONGEST), 1));
        assertThrows(IllegalArgumentException.class,
                () -> catalog.find(new Search(0, "", Search.Order.NEWEST), 0));
        assertThrows(IllegalArgumentException.class, () -> new Search(Double.NaN, "", Search.Order.NEWEST));
    }

    @Test
    void redeliveryAndOlderRevisionsLeaveTheLatestVersionIntactAfterRestart() throws IOException {
        var storage = new CatalogRepository(directory.resolve("catalog.json"));
        var catalog = new Catalog(storage);
        var initial = quake("ca", "California", 4.0, 1000, 1500);
        var revised = quake("ca", "California", 4.3, 1000, 1700);
        var search = new Search(0, null, Search.Order.NEWEST);
        catalog.apply(new FeedBatch(1, List.of(initial, revised)));
        catalog.apply(new FeedBatch(1, List.of(initial, revised)));
        var saved = catalog.saveSearch("My search", search);
        var restarted = new Catalog(storage);
        assertEquals(List.of(revised), restarted.find(search, 10));
        assertEquals(List.of(saved), restarted.searches());
        restarted.removeSearch(saved.id());
        assertTrue(new Catalog(storage).searches().isEmpty());
    }

    private static Quake quake(String id, String place, double magnitude, long occurredAt, long updatedAt) {
        return new Quake(id, place, magnitude, 8.0, 42.0, -122.0, occurredAt, updatedAt);
    }
}

