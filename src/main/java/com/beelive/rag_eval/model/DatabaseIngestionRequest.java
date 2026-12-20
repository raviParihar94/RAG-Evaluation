package com.beelive.rag_eval.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record DatabaseIngestionRequest(
        @NotBlank @Size(max = 255) String tenant,
        @NotBlank @Size(max = 255) String documentId,
        @NotBlank @Size(max = 255) String version,
        List<String> permissions,
        @Size(max = 2048) String sourceUrl,
        @NotBlank String query,
        @NotBlank String contentColumn
) {
}
