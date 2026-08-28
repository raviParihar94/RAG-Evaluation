package com.beelive.rag_eval.model;

import java.util.List;
import java.util.Objects;

public record LLMTestCase(
        String input,
        String actualOutput,
        String expectedOutput,
        List<String> retrievalContext,
        List<String> retrievalContextDocumentIds
) {
    public LLMTestCase(String input, String actualOutput, String expectedOutput, List<String> retrievalContext) {
        this(input, actualOutput, expectedOutput, retrievalContext, List.of());
    }

    public LLMTestCase {
        Objects.requireNonNull(input, "Input must not be null");
        retrievalContext = (retrievalContext == null) ? List.of() : List.copyOf(retrievalContext);
        retrievalContextDocumentIds = retrievalContextDocumentIds == null
                ? List.of()
                : List.copyOf(retrievalContextDocumentIds);
    }
}
