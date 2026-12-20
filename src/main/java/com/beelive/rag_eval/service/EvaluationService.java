package com.beelive.rag_eval.service;



import com.beelive.rag_eval.evaluator.Evaluator;
import com.beelive.rag_eval.model.EvaluationReport;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.MetricResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;

import java.util.List;



@Service
public class EvaluationService {

    private static final Logger log = LoggerFactory.getLogger(EvaluationService.class);

    private final List<Evaluator> evaluators;

    public EvaluationService(List<Evaluator> evaluators) {
        this.evaluators = List.copyOf(evaluators);
    }

    public EvaluationReport evaluateTestCase(LLMTestCase testCase, double threshold) {
        List<MetricResult> results = this.evaluators.stream()
                .map(evaluator -> evaluate(evaluator, testCase, threshold))
                .toList();

        boolean overallPassed = results.stream().allMatch(MetricResult::passed);

        return new EvaluationReport(testCase, results, overallPassed);
    }

    /** Small judge models sometimes return malformed JSON; that fails one metric, not the whole report. */
    private MetricResult evaluate(Evaluator evaluator, LLMTestCase testCase, double threshold) {
        try {
            return evaluator.evaluate(testCase, threshold);
        } catch (JacksonException exception) {
            log.warn("Judge model returned an unusable response for {}", evaluator.getMetricName(), exception);
            return new MetricResult(evaluator.getMetricName(), 0.0,
                    "Evaluation failed: the judge model returned an unusable response", false);
        }
    }
}
