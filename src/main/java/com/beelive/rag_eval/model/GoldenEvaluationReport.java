package com.beelive.rag_eval.model;

import java.util.List;

public record GoldenEvaluationReport(
        List<GoldenCaseResult> cases,
        double recallAtK,
        double precisionAtK,
        double meanReciprocalRank,
        double ndcgAtK,
        double faithfulness,
        double answerCorrectness,
        double citationPrecision,
        double refusalAccuracy,
        long p50LatencyMilliseconds,
        long p95LatencyMilliseconds,
        double costPerRequest
) {
}
