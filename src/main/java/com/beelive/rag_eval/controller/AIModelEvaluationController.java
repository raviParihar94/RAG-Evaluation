package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.model.AIModelEvaluationResult;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.service.AIModelEvaluationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ai-evaluations")
public class AIModelEvaluationController {

    private final AIModelEvaluationService evaluationService;

    public AIModelEvaluationController(AIModelEvaluationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    @PostMapping
    public ResponseEntity<AIModelEvaluationResult> evaluate(
            @RequestBody LLMTestCase testCase,
            @RequestParam(defaultValue = "0.7") double threshold) {
        return ResponseEntity.ok(evaluationService.evaluate(testCase, threshold));
    }
}
