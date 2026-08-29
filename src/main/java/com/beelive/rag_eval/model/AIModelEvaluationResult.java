package com.beelive.rag_eval.model;

public record AIModelEvaluationResult(
        double answerCorrectness,
        double faithfulness,
        double answerRelevance,
        double citationPrecision,
        double refusalAccuracy,
        double overallScore,
        boolean passed,
        String reason
) {
}
