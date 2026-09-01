package com.beelive.rag_eval.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ModelInvariantTests {

    @Test
    void copiesRetrievalContextAndAllowsNullAsEmpty() {
        LLMTestCase testCase = new LLMTestCase("input", "actual", "expected", null);

        assertEquals(List.of(), testCase.retrievalContext());
    }

    @Test
    void rejectsMissingInput() {
        assertThrows(NullPointerException.class,
                () -> new LLMTestCase(null, "actual", "expected", List.of()));
    }

    @Test
    void rejectsMissingMetricNameAndReason() {
        assertThrows(NullPointerException.class,
                () -> new MetricResult(null, 0.5, "reason", true));
        assertThrows(NullPointerException.class,
                () -> new MetricResult("metric", 0.5, null, true));
    }

    @Test
    void defaultsGoldenListsToEmpty() {
        GoldenTestCase testCase = new GoldenTestCase("input", "answer", null, null, false, false);

        assertEquals(List.of(), testCase.expectedSourceDocumentIds());
        assertEquals(List.of(), testCase.acceptableVariations());
    }
}
