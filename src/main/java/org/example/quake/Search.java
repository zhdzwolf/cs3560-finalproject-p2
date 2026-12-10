package org.example.quake;

import java.util.Comparator;
import java.util.Locale;

record Search(double minMagnitude, String place, Order order) {
    Search {
        if (!Double.isFinite(minMagnitude) || minMagnitude < -10 || minMagnitude > 15) {
            throw new IllegalArgumentException("Minimum magnitude must be between -10 and 15.");
        }
        place = place == null ? "" : place.strip();
        if (place.length() > 100) {
            throw new IllegalArgumentException("Location filter must contain at most 100 characters.");
        }
        if (order == null) {
            throw new IllegalArgumentException("Choose a sort order.");
        }
    }

    boolean matches(Quake quake) {
        return quake.magnitude() >= minMagnitude
                && quake.place().toLowerCase(Locale.ROOT).contains(place.toLowerCase(Locale.ROOT));
    }

    enum Order {
        NEWEST(Comparator.comparingLong(Quake::occurredAt).reversed()),
        STRONGEST(Comparator.comparingDouble(Quake::magnitude).reversed()
                .thenComparing(Comparator.comparingLong(Quake::occurredAt).reversed()));

        private final Comparator<Quake> comparator;

        Order(Comparator<Quake> comparator) {
            this.comparator = comparator.thenComparing(Quake::id);
        }

        Comparator<Quake> comparator() {
            return comparator;
        }
    }
}

