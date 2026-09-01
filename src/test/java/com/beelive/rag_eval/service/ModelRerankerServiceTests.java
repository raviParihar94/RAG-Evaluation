package com.beelive.rag_eval.service;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModelRerankerServiceTests {

    @Test
    void returnsEmptyListForNoCandidates() {
        ChatClient.Builder chatClientBuilder = mock(ChatClient.Builder.class);
        when(chatClientBuilder.build()).thenReturn(mock(ChatClient.class));
        ModelRerankerService service = new ModelRerankerService(chatClientBuilder);

        assertEquals(List.of(), service.rerank("query", List.of(), 2));
    }
}