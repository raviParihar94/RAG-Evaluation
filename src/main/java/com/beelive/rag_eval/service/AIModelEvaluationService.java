package com.beelive.rag_eval.service;

import com.beelive.rag_eval.model.AIModelEvaluationResult;
import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.config.JudgeModelConfiguration;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Objects;

@Service
public class AIModelEvaluationService {

    private final ChatClient chatClient;
    private final Resource promptResource;

    public AIModelEvaluationService(
            @Qualifier(JudgeModelConfiguration.JUDGE) ChatClient.Builder chatClientBuilder,
            @Value("classpath:prompts/ai-model-evaluation-prompt.st") Resource promptResource) {
        this.chatClient = chatClientBuilder.build();
        this.promptResource = promptResource;
    }

    public AIModelEvaluationResult evaluate(LLMTestCase testCase, double threshold) {
        if (threshold < 0.0 || threshold > 1.0) {
            throw new IllegalArgumentException("Threshold must be between 0 and 1");
        }
        String prompt = new PromptTemplate(promptResource).render(Map.of(
                "input", testCase.input(),
                "expectedOutput", Objects.requireNonNullElse(testCase.expectedOutput(), ""),
                "actualOutput", testCase.actualOutput(),
                "context", String.join("\n---\n", testCase.retrievalContext()),
                "sourceIds", String.join(", ", testCase.retrievalContextDocumentIds())
        ));
        JudgeResponse response = chatClient.prompt()
                .user(prompt)
                .call()
                .entity(JudgeResponse.class);
        if (response == null) {
            throw new IllegalStateException("The judge model returned no usable result");
        }
        double overall = average(response.answerCorrectness(), response.faithfulness(),
                response.answerRelevance(), response.citationPrecision(), response.refusalAccuracy());
        return new AIModelEvaluationResult(
                clamp(response.answerCorrectness()),
                clamp(response.faithfulness()),
                clamp(response.answerRelevance()),
                clamp(response.citationPrecision()),
                clamp(response.refusalAccuracy()),
                overall,
                overall >= threshold,
                response.reason());
    }

    private double average(double... values) {
        double sum = 0.0;
        for (double value : values) {
            sum += clamp(value);
        }
        return sum / values.length;
    }

    private double clamp(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }

    private record JudgeResponse(
            double answerCorrectness,
            double faithfulness,
            double answerRelevance,
            double citationPrecision,
            double refusalAccuracy,
            String reason
    ) {
    }
}
