package com.beelive.rag_eval.model;

import java.util.UUID;

/** Status is QUEUED, RUNNING, SUCCEEDED or FAILED. Chunk details are set on success, the error on failure. */
public record IngestionJob(
        UUID id,
        String documentId,
        String status,
        Integer chunkCount,
        Boolean reindexed,
        Integer quarantinedChunks,
        String error
) {
}
