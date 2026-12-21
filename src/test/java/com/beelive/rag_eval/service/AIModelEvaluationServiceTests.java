package com.beelive.rag_eval.service;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.core.io.ByteArrayResource;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AIModelEvaluationServiceTests {

    @Test
    void rejectsThresholdBelowZero() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.build()).thenReturn(mock(ChatClient.class));
        AIModelEvaluationService service = new AIModelEvaluationService(
                builder, new ByteArrayResource("prompt".getBytes(StandardCharsets.UTF_8)));

        assertThrows(IllegalArgumentException.class, () -> service.evaluate(null, -0.1));
    }

    @Test
    void rejectsThresholdAboveOne() {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.build()).thenReturn(mock(ChatClient.class));
        AIModelEvaluationService service = new AIModelEvaluationService(
                builder, new ByteArrayResource("prompt".getBytes(StandardCharsets.UTF_8)));

        assertThrows(IllegalArgumentException.class, () -> service.evaluate(null, 1.1));
    }
}
