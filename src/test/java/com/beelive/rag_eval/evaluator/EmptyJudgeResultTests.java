package com.beelive.rag_eval.evaluator;

import com.beelive.rag_eval.model.LLMTestCase;
import com.beelive.rag_eval.model.MetricResult;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A judge model can answer with nothing usable; the metric must then fail instead of crashing. */
class EmptyJudgeResultTests {

    private static final LLMTestCase CASE = new LLMTestCase(
            "How many leave days?", "24 days.", "24 days.", List.of("Employees get 24 days."), List.of("leave-1"));

    @Test
    void faithfulnessFailsWhenTheJudgeReturnsNothing() {
        FaithfulnessEvaluator evaluator = new FaithfulnessEvaluator(judgeReturningNothing());
        withPrompt(evaluator, "faithfulness-prompt.st");

        MetricResult result = evaluator.evaluate(CASE, 0.5);

        assertEquals(0.0, result.score());
        assertFalse(result.passed());
    }

    @Test
    void answerRelevancyFailsWhenTheJudgeReturnsNothing() {
        AnswerRelevancyEvaluator evaluator = new AnswerRelevancyEvaluator(judgeReturningNothing());
        withPrompt(evaluator, "answer-relevancy-prompt.st");

        MetricResult result = evaluator.evaluate(CASE, 0.5);

        assertEquals(0.0, result.score());
        assertFalse(result.passed());
    }

    private static void withPrompt(Object evaluator, String file) {
        ReflectionTestUtils.setField(evaluator, "promptResource", new ClassPathResource("prompts/" + file));
    }

    private static ChatClient.Builder judgeReturningNothing() {
        ChatClient client = mock(ChatClient.class, Answers.RETURNS_DEEP_STUBS);
        when(client.prompt().user(anyString()).call().entity(any(Class.class))).thenReturn(null);
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.build()).thenReturn(client);
        return builder;
    }
}
