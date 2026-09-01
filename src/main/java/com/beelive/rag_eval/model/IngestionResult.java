package com.beelive.rag_eval.model;

public record IngestionResult(
        String tenant,
        String documentId,
        String version,
        int chunkCount,
        boolean reindexed
) {
}
