package com.beelive.rag_eval.model;

public record GoldenCaseResult(
        String input,
        double recallAtK,
        double precisionAtK,
        double meanReciprocalRank,
        double ndcgAtK,
        double faithfulness,
        double answerCorrectness,
        double citationPrecision,
        double refusalAccuracy,
        long latencyMilliseconds,
        double costPerRequest
) {
}
