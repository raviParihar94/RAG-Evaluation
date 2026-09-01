package com.beelive.rag_eval.model;

import java.util.List;

public record GoldenTestCase(
        String input,
        String expectedAnswer,
        List<String> expectedSourceDocumentIds,
        List<String> acceptableVariations,
        boolean adversarial,
        boolean unanswerable
) {
    public GoldenTestCase {
        expectedSourceDocumentIds = expectedSourceDocumentIds == null ? List.of() : List.copyOf(expectedSourceDocumentIds);
        acceptableVariations = acceptableVariations == null ? List.of() : List.copyOf(acceptableVariations);
    }
}
