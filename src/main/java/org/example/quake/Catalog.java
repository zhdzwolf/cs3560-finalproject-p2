package org.example.quake;

import java.io.IOException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

final class Catalog {
    private final CatalogRepository repository;
    private CatalogRepository.Snapshot current;

    Catalog(CatalogRepository repository) throws IOException {
        this.repository = repository;
        current = repository.load();
    }

    synchronized void apply(FeedBatch batch) throws IOException {
        var events = new HashMap<>(current.events());
        boolean changed = false;
        for (Quake incoming : batch.events()) {
            Quake existing = events.get(incoming.id());
            if (existing == null || incoming.updatedAt() > existing.updatedAt()) {
                events.put(incoming.id(), incoming);
                changed = true;
            }
        }
        if (changed) {
            commit(new CatalogRepository.Snapshot(events, current.searches()));
        }
    }

    synchronized List<Quake> find(Search search, int limit) {
        if (limit < 1 || limit > 200) {
            throw new IllegalArgumentException("Limit must be between 1 and 200.");
        }
        return current.events().values().stream().filter(search::matches)
                .sorted(search.order().comparator()).limit(limit).toList();
    }

    synchronized SavedSearch saveSearch(String name, Search search) throws IOException {
        if (name == null || name.isBlank() || name.strip().length() > 80) {
            throw new IllegalArgumentException("Search name must contain 1 to 80 characters.");
        }
        var saved = new SavedSearch(UUID.randomUUID(), name.strip(), search);
        var searches = new HashMap<>(current.searches());
        searches.put(saved.id(), saved);
        commit(new CatalogRepository.Snapshot(current.events(), searches));
        return saved;
    }

    synchronized void removeSearch(UUID id) throws IOException {
        var searches = new HashMap<>(current.searches());
        if (searches.remove(id) == null) {
            throw new NoSuchElementException("Saved search was not found.");
        }
        commit(new CatalogRepository.Snapshot(current.events(), searches));
    }

    synchronized List<SavedSearch> searches() {
        return current.searches().values().stream()
                .sorted(Comparator.comparing(SavedSearch::name, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(SavedSearch::id))
                .toList();
    }

    private void commit(CatalogRepository.Snapshot next) throws IOException {
        repository.save(next);
        current = next;
    }

    record SavedSearch(UUID id, String name, Search search) {}
}

