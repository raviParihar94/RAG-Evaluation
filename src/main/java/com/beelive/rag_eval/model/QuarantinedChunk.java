package com.beelive.rag_eval.model;

/** A stored chunk that search ignores until an administrator approves it. */
public record QuarantinedChunk(String chunkId, String tenant, String documentId, String version, String excerpt) {
}
