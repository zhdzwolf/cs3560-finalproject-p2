package org.example.quake;

import java.time.Instant;

record Quake(String id, String place, double magnitude, double depthKm,
             double latitude, double longitude, long occurredAt, long updatedAt) {
    Quake {
        if (id == null || id.isBlank() || place == null || place.isBlank()
                || !Double.isFinite(magnitude) || !Double.isFinite(depthKm)
                || !Double.isFinite(latitude) || latitude < -90 || latitude > 90
                || !Double.isFinite(longitude) || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException("Invalid earthquake data.");
        }
        Instant.ofEpochMilli(occurredAt);
        Instant.ofEpochMilli(updatedAt);
    }
}

