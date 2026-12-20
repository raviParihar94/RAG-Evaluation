package com.beelive.rag_eval.controller;

import com.beelive.rag_eval.model.GoldenEvaluationReport;
import com.beelive.rag_eval.model.GoldenTestCase;
import com.beelive.rag_eval.service.GoldenEvaluationService;
import com.beelive.rag_eval.service.UserAccountService;
import org.springframework.security.core.Authentication;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/evaluations/golden")
public class GoldenEvaluationController {

    private final GoldenEvaluationService goldenEvaluationService;
    private final UserAccountService users;

    public GoldenEvaluationController(GoldenEvaluationService goldenEvaluationService, UserAccountService users) {
        this.users = users;
        this.goldenEvaluationService = goldenEvaluationService;
    }

    @PostMapping
    public ResponseEntity<GoldenEvaluationReport> evaluate(
            @RequestBody List<GoldenTestCase> goldenCases,
            @RequestParam(defaultValue = "0.7") double threshold,
            Authentication authentication) {
        return ResponseEntity.ok(goldenEvaluationService.evaluate(
                goldenCases, threshold, users.accessScope(authentication.getName())));
    }
}
