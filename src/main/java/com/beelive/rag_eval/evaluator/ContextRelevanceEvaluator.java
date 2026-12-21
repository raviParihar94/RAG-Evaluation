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

/**
 * Context Relevance Evaluator - Part of RAG Triad
 *
 * Evaluates whether the retrieved context documents are actually relevant to
 * answering the user's query. This is crucial because even if the LLM
 * produces a good answer from bad context, the retrieval stage has failed.
 *
 * RAG Triad Components:
 * 1. ContextRelevance (this) - Is retrieved context relevant to query?
 * 2. Faithfulness/Groundedness - Is answer faithful to context?
 * 3. AnswerRelevancy - Does answer address the query?
 */
@Component
public class ContextRelevanceEvaluator implements Evaluator {

    private static final Logger log = LoggerFactory.getLogger(ContextRelevanceEvaluator.class);
    private static final String METRIC_NAME = "ContextRelevance";

    private final ChatClient chatClient;

    @Value("classpath:prompts/context-relevance-prompt.st")
    private Resource promptResource;

    public ContextRelevanceEvaluator(@Qualifier(JudgeModelConfiguration.JUDGE) ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    @Override
    public MetricResult evaluate(LLMTestCase testCase, double threshold) {
        log.info("Executing evaluation for metric: {}", METRIC_NAME);

        PromptTemplate template = new PromptTemplate(this.promptResource);
        String renderedPrompt = template.render(Map.of(
                "input", testCase.input(),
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

        String reasoning = String.format("Context Relevance: %.2f. %s", score, response.reason());

        return new MetricResult(METRIC_NAME, score, reasoning, score >= threshold);
    }

    @Override
    public String getMetricName() {
        return METRIC_NAME;
    }

    private record EvaluationResponse(double score, String reason) {}
}
