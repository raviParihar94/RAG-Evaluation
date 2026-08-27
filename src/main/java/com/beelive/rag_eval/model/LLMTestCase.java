package com.beelive.rag_eval.model;

import java.util.List;
import java.util.Objects;

public record LLMTestCase(
        String input,
        String actualOutput,
        String expectedOutput,
        List<String> retrievalContext
) {
    public LLMTestCase {
        Objects.requireNonNull(input, "Input must not be null");
        retrievalContext = (retrievalContext == null) ? List.of() : List.copyOf(retrievalContext);
    }
}
