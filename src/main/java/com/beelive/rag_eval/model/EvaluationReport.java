package com.beelive.rag_eval.model;

import java.util.List;

public record EvaluationReport(
        LLMTestCase testCase,
        List<MetricResult> results,
        boolean overallPassed
) {}
