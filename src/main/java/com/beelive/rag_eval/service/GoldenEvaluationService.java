package com.beelive.rag_eval.service;

import com.beelive.rag_eval.model.GoldenCaseResult;
import com.beelive.rag_eval.model.GoldenEvaluationReport;
import com.beelive.rag_eval.model.GoldenTestCase;
import com.beelive.rag_eval.model.EvaluationReport;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.MetricResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class GoldenEvaluationService {

    private final RagService ragService;
    private final EvaluationService evaluationService;
    private final double costPerRequest;

    public GoldenEvaluationService(
            RagService ragService,
            EvaluationService evaluationService,
            @Value("${rag.evaluation.cost-per-request:0.0}") double costPerRequest) {
        this.ragService = ragService;
        this.evaluationService = evaluationService;
        this.costPerRequest = costPerRequest;
    }

    public GoldenEvaluationReport evaluate(List<GoldenTestCase> goldenCases, double threshold) {
        List<GoldenCaseResult> results = new ArrayList<>();
        for (GoldenTestCase goldenCase : goldenCases) {
            long startedAt = System.nanoTime();
            LLMTestCase testCase = ragService.executePipeline(
                    goldenCase.input(), goldenCase.expectedAnswer(), goldenCase.expectedSourceDocumentIds());
            EvaluationReport evaluation = evaluationService.evaluateTestCase(testCase, threshold);
            long latency = (System.nanoTime() - startedAt) / 1_000_000;
            results.add(toResult(goldenCase, testCase, evaluation, latency));
        }
        return aggregate(results);
    }

    private GoldenCaseResult toResult(
            GoldenTestCase goldenCase,
            LLMTestCase testCase,
            EvaluationReport evaluation,
            long latency) {
        List<String> retrieved = testCase.retrievalContextDocumentIds();
        Set<String> expected = new HashSet<>(goldenCase.expectedSourceDocumentIds());
        Set<String> retrievedSet = new HashSet<>(retrieved);
        int k = retrieved.size();
        int relevantCount = (int) retrieved.stream().filter(expected::contains).count();
        double recall = expected.isEmpty() ? 0.0 : (double) relevantCount / expected.size();
        double precision = k == 0 ? 0.0 : (double) relevantCount / k;
        double reciprocalRank = reciprocalRank(expected, retrieved);
        double ndcg = ndcg(expected, retrieved);
        double faithfulness = metricScore(evaluation, "Faithfulness");
        double answerCorrectness = answerCorrect(goldenCase, testCase.actualOutput());
        double citationPrecision = retrievedSet.isEmpty()
                ? 0.0
                : (double) retrievedSet.stream().filter(expected::contains).count() / retrievedSet.size();
        double refusalAccuracy = refusalAccuracy(goldenCase, testCase.actualOutput(), retrieved.isEmpty());
        return new GoldenCaseResult(
                goldenCase.input(), recall, precision, reciprocalRank, ndcg, faithfulness,
                answerCorrectness, citationPrecision, refusalAccuracy, latency, costPerRequest);
    }

    private GoldenEvaluationReport aggregate(List<GoldenCaseResult> results) {
        if (results.isEmpty()) {
            return new GoldenEvaluationReport(List.of(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        }
        return new GoldenEvaluationReport(
                results,
                average(results, GoldenCaseResult::recallAtK),
                average(results, GoldenCaseResult::precisionAtK),
                average(results, GoldenCaseResult::meanReciprocalRank),
                average(results, GoldenCaseResult::ndcgAtK),
                average(results, GoldenCaseResult::faithfulness),
                average(results, GoldenCaseResult::answerCorrectness),
                average(results, GoldenCaseResult::citationPrecision),
                average(results, GoldenCaseResult::refusalAccuracy),
                percentile(results, 0.50),
                percentile(results, 0.95),
                average(results, GoldenCaseResult::costPerRequest));
    }

    private double metricScore(EvaluationReport report, String metricName) {
        return report.results().stream()
                .filter(result -> result.metricName().equals(metricName))
                .mapToDouble(MetricResult::score)
                .findFirst()
                .orElse(0.0);
    }

    private double answerCorrect(GoldenTestCase goldenCase, String actual) {
        String normalized = normalize(actual);
        if (normalized.equals(normalize(goldenCase.expectedAnswer()))) {
            return 1.0;
        }
        return goldenCase.acceptableVariations().stream()
                .map(this::normalize)
                .anyMatch(normalized::equals) ? 1.0 : 0.0;
    }

    private double refusalAccuracy(GoldenTestCase goldenCase, String actual, boolean noContext) {
        boolean refused = noContext || normalize(actual).contains("do not have enough relevant source information");
        return goldenCase.unanswerable() == refused ? 1.0 : 0.0;
    }

    private double reciprocalRank(Set<String> expected, List<String> retrieved) {
        for (int index = 0; index < retrieved.size(); index++) {
            if (expected.contains(retrieved.get(index))) {
                return 1.0 / (index + 1);
            }
        }
        return 0.0;
    }

    private double ndcg(Set<String> expected, List<String> retrieved) {
        double dcg = 0.0;
        for (int index = 0; index < retrieved.size(); index++) {
            if (expected.contains(retrieved.get(index))) {
                dcg += 1.0 / (Math.log(index + 2) / Math.log(2));
            }
        }
        double ideal = 0.0;
        for (int index = 0; index < Math.min(expected.size(), retrieved.size()); index++) {
            ideal += 1.0 / (Math.log(index + 2) / Math.log(2));
        }
        return ideal == 0.0 ? 0.0 : dcg / ideal;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private long percentile(List<GoldenCaseResult> results, double percentile) {
        List<Long> latencies = results.stream().map(GoldenCaseResult::latencyMilliseconds).sorted().toList();
        int index = Math.min(latencies.size() - 1, (int) Math.ceil(percentile * latencies.size()) - 1);
        return latencies.get(Math.max(0, index));
    }

    private double average(List<GoldenCaseResult> results, Score score) {
        return results.stream().mapToDouble(score::value).average().orElse(0.0);
    }

    private interface Score {
        double value(GoldenCaseResult result);
    }
}
