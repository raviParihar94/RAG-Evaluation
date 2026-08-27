package com.beelive.rag_eval.service;



import com.beelive.rag_eval.evaluator.Evaluator;
import com.beelive.rag_eval.model.EvaluationReport;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.MetricResult;
import org.springframework.stereotype.Service;

import java.util.List;



@Service
public class EvaluationService {

    private final List<Evaluator> evaluators;

    public EvaluationService(List<Evaluator> evaluators) {
        this.evaluators = List.copyOf(evaluators);
    }

    public EvaluationReport evaluateTestCase(LLMTestCase testCase, double threshold) {
        List<MetricResult> results = this.evaluators.stream()
                .map(evaluator -> evaluator.evaluate(testCase, threshold))
                .toList();

        boolean overallPassed = results.stream().allMatch(MetricResult::passed);

        return new EvaluationReport(testCase, results, overallPassed);
    }
}
