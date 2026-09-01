package com.beelive.rag_eval.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record IngestionMetadata(
        String tenant,
        String documentId,
        String version,
        List<String> permissions,
        String sourceUrl,
        Instant timestamp
) {
    public IngestionMetadata {
        Objects.requireNonNull(tenant, "Tenant must not be null");
        Objects.requireNonNull(documentId, "Document ID must not be null");
        Objects.requireNonNull(version, "Version must not be null");
        permissions = permissions == null ? List.of() : List.copyOf(permissions);
        timestamp = timestamp == null ? Instant.now() : timestamp;
    }
}
