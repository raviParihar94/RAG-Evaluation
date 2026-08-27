package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.evaluator.AnswerRelevancyEvaluator;
import com.beelive.rag_eval.evaluator.FaithfulnessEvaluator;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.MetricResult;
import com.beelive.rag_eval.service.RagService;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/eval")
public class RagEvalController {

    private final RagService ragService;
    private final AnswerRelevancyEvaluator relevancyEvaluator;
    private final FaithfulnessEvaluator faithfulnessEvaluator;

    public RagEvalController(RagService ragService,
                             AnswerRelevancyEvaluator relevancyEvaluator,
                             FaithfulnessEvaluator faithfulnessEvaluator) {
        this.ragService = ragService;
        this.relevancyEvaluator = relevancyEvaluator;
        this.faithfulnessEvaluator = faithfulnessEvaluator;
    }

    @PostMapping("/run")
    public Map<String, Object> runAndEvaluate(@RequestParam String query, @RequestParam String expectedOutput) {
        // 1. Run RAG
        LLMTestCase testCase = ragService.executePipeline(query, expectedOutput);

        // 2. Evaluate
        MetricResult relevancyResult = relevancyEvaluator.evaluate(testCase, 0.7);
        MetricResult faithfulnessResult = faithfulnessEvaluator.evaluate(testCase, 0.7);

        // 3. Output results
        return Map.of(
                "testCase", testCase,
                "relevancyPassed", relevancyResult.passed(),
                "relevancyScore", relevancyResult.score(),
                "faithfulnessResult", faithfulnessResult
        );
    }
}
