package com.beelive.rag_eval.evaluator;

import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.MetricResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.beelive.rag_eval.config.JudgeModelConfiguration;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Objects;

@Component
public class ContextualPrecisionEvaluator implements Evaluator {

    private static final Logger log = LoggerFactory.getLogger(ContextualPrecisionEvaluator.class);
    private static final String METRIC_NAME = "ContextualPrecision";

    private final ChatClient chatClient;

    @Value("classpath:prompts/contextual-precision-prompt.st")
    private Resource promptResource;

    public ContextualPrecisionEvaluator(@Qualifier(JudgeModelConfiguration.JUDGE) ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    @Override
    public MetricResult evaluate(LLMTestCase testCase, double threshold) {
        log.info("Executing evaluation for metric: {}", METRIC_NAME);

        PromptTemplate template = new PromptTemplate(this.promptResource);
        String renderedPrompt = template.render(Map.of(
                "input", testCase.input(),
                "expectedOutput", Objects.requireNonNullElse(testCase.expectedOutput(), ""),
                "context", String.join("\n---\n", testCase.retrievalContext())
        ));

        EvaluationResponse response = this.chatClient.prompt()
                .user(renderedPrompt)
                .call()
                .entity(EvaluationResponse.class);
        if (response == null) {
            return new MetricResult(METRIC_NAME, 0.0, "The judge model returned no usable result", false);
        }

        double score = Math.max(0.0, Math.min(1.0, response.score()));
        return new MetricResult(METRIC_NAME, score, Objects.requireNonNullElse(response.reason(), ""), score >= threshold);
    }

    @Override
    public String getMetricName() {
        return METRIC_NAME;
    }

    private record EvaluationResponse(double score, String reason) {}
}
