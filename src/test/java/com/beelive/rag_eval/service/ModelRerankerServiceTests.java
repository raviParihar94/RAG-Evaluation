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

    @Test
    void usesScoresOnlyToOrderPassages() {
        List<Document> candidates = List.of(new Document("office"), new Document("leave"), new Document("food"));

        // Scored passages come first. Zero and missing scores keep the retrieval order.
        assertEquals(List.of("leave", "office", "food"), rerank(
                "{\"items\":[{\"index\":0,\"score\":0.0},{\"index\":1,\"score\":0.9}]}", candidates));
        assertEquals(List.of("office", "leave", "food"), rerank(
                "{\"items\":[{\"index\":1,\"score\":0.0}]}", candidates));
    }

    private static List<String> rerank(String modelResponse, List<Document> candidates) {
        var model = org.mockito.Mockito.mock(org.springframework.ai.chat.model.ChatModel.class);
        org.mockito.Mockito.when(model.getOptions())
                .thenReturn(org.springframework.ai.chat.prompt.ChatOptions.builder().build());
        org.mockito.Mockito.when(model.call(org.mockito.ArgumentMatchers.any(
                org.springframework.ai.chat.prompt.Prompt.class)))
                .thenReturn(new org.springframework.ai.chat.model.ChatResponse(List.of(
                        new org.springframework.ai.chat.model.Generation(
                                new org.springframework.ai.chat.messages.AssistantMessage(modelResponse)))));
        return new ModelRerankerService(org.springframework.ai.chat.client.ChatClient.builder(model))
                .rerank("question", candidates, 3).stream().map(Document::getText).toList();
    }
}
