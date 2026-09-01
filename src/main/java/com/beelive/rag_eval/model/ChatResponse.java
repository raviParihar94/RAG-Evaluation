package com.beelive.rag_eval.model;

import java.util.List;
import java.util.UUID;

public record ChatResponse(
        String answer,
        List<String> sourceDocumentIds,
        boolean insufficientEvidence,
        UUID sessionId
) {
}
