package com.beelive.rag_eval.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SeedAndRunRequestTests {

    @Test
    void usesDefaultThresholdWhenThresholdIsMissing() {
        SeedAndRunRequest request = new SeedAndRunRequest(
                List.of("context"),
                "query",
                "expected",
                null);

        assertEquals(0.7, request.resolvedThreshold());
    }

    @Test
    void preservesConfiguredThreshold() {
        SeedAndRunRequest request = new SeedAndRunRequest(
                List.of("context"),
                "query",
                "expected",
                0.9);

        assertEquals(0.9, request.resolvedThreshold());
    }
}
