package com.beelive.rag_eval.model;

import java.util.List;

public record SeedAndRunRequest(
        List<String> contexts,
        String query,
        String expectedOutput,
        Double threshold
) {
    public double resolvedThreshold() {
        return threshold == null ? 0.7 : threshold;
    }
}
