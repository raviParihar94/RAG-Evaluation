package com.beelive.rag_eval.model;

public record IngestionResult(
        String tenant,
        String documentId,
        String version,
        int chunkCount,
        boolean reindexed,
        int quarantinedChunks
) {

    public IngestionResult(String tenant, String documentId, String version, int chunkCount, boolean reindexed) {
        this(tenant, documentId, version, chunkCount, reindexed, 0);
    }
}
