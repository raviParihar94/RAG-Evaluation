package com.beelive.rag_eval.model;

import java.util.List;

public record DatabaseIngestionRequest(
        String tenant,
        String documentId,
        String version,
        List<String> permissions,
        String sourceUrl,
        String query,
        String contentColumn
) {
}
