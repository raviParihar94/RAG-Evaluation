package com.beelive.rag_eval.evaluator;

import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.MetricResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Independent hallucination detection evaluator using the GroundednessVerifier.
 * This is NOT a traditional LLM-based evaluator but a fact-checking component
 * that verifies answer claims are actually grounded in retrieved context.
 * 
 * This is critical for detecting hallucinations where the LLM generates
 * plausible-sounding but unsupported facts (e.g., wrong company names).
 */
@Component
public class HallucinationDetectionEvaluator implements Evaluator {

    private static final Logger log = LoggerFactory.getLogger(HallucinationDetectionEvaluator.class);
    private static final String METRIC_NAME = "HallucinationDetection";

    private final GroundednessVerifier groundednessVerifier;

    public HallucinationDetectionEvaluator(GroundednessVerifier groundednessVerifier) {
        this.groundednessVerifier = groundednessVerifier;
    }

    @Override
    public MetricResult evaluate(LLMTestCase testCase, double threshold) {
        log.info("Executing evaluation for metric: {}", METRIC_NAME);

        // Perform independent groundedness verification
        GroundednessVerifier.GroundednessResult result = groundednessVerifier.verify(
                testCase.actualOutput(),
                testCase.retrievalContext(),
                testCase.input()
        );

        // Build detailed reasoning
        String reasoning = buildReasoning(result);

        // Score interpretation:
        // - High score (>0.8) = Well grounded, minimal hallucinations
        // - Medium score (0.5-0.8) = Some unsupported claims
        // - Low score (<0.5) = Significant hallucinations detected
        boolean passed = result.score() >= threshold;

        return new MetricResult(METRIC_NAME, result.score(), reasoning, passed);
    }

    @Override
    public String getMetricName() {
        return METRIC_NAME;
    }

    /**
     * Builds comprehensive reasoning for hallucination detection result
     */
    private String buildReasoning(GroundednessVerifier.GroundednessResult result) {
        StringBuilder sb = new StringBuilder();

        sb.append("Groundedness Score: ").append(String.format("%.2f", result.score())).append("\n");
        sb.append("String Match Score: ").append(String.format("%.2f", result.stringMatchScore())).append("\n");
        sb.append("LLM Verification Score: ").append(String.format("%.2f", result.llmScore())).append("\n");

        if (!result.hallucinations().isEmpty()) {
            sb.append("\nDetected Hallucinations (").append(result.hallucinations().size()).append("):\n");
            result.hallucinations().forEach(h -> sb.append("  - ").append(h).append("\n"));
        } else {
            sb.append("\nNo hallucinations detected.\n");
        }

        sb.append("\nReasoning: ").append(result.reasoning());

        return sb.toString();
    }
}
