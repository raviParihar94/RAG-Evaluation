package com.beelive.rag_eval.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ChatMessage(
        UUID id,
        String sender,
        String text,
        List<String> sourceDocumentIds,
        Instant createdAt
) {
}
