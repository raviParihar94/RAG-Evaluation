package com.beelive.rag_eval.service;

import com.beelive.rag_eval.evaluator.GroundednessVerifier;
import com.beelive.rag_eval.model.LLMTestCase;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
class RagServiceTests {

    @Test
    void addsEachContextToVectorStore() {
        ChatClient.Builder chatClientBuilder = mock(ChatClient.Builder.class);
        ChatClient chatClient = mock(ChatClient.class);
        VectorStore vectorStore = mock(VectorStore.class);
        HybridRetrievalService hybridRetrievalService = mock(HybridRetrievalService.class);
        ModelRerankerService modelRerankerService = mock(ModelRerankerService.class);
        GroundednessVerifier groundednessVerifier = mock(GroundednessVerifier.class);
        when(chatClientBuilder.build()).thenReturn(chatClient);

        RagService service = new RagService(chatClientBuilder, vectorStore, hybridRetrievalService, 
                modelRerankerService, groundednessVerifier, 8, 3, 0.0, false);
        service.addContexts(List.of("first context", "second context", "first context"));

        var documentsCaptor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(vectorStore).add(documentsCaptor.capture());
        var idsCaptor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(vectorStore).delete(idsCaptor.capture());

        @SuppressWarnings("unchecked")
        List<Document> documents = (List<Document>) documentsCaptor.getValue();
        assertEquals(2, documents.size());
        assertEquals("first context", documents.get(0).getText());
        assertEquals("second context", documents.get(1).getText());
        assertEquals(2, ((List<?>) idsCaptor.getValue()).size());
    }

    @Test
    void refusesWhenNoRelevantDocumentsAreRetrieved() {
        ChatClient.Builder chatClientBuilder = mock(ChatClient.Builder.class);
        ChatClient chatClient = mock(ChatClient.class);
        VectorStore vectorStore = mock(VectorStore.class);
        HybridRetrievalService hybridRetrievalService = mock(HybridRetrievalService.class);
        ModelRerankerService modelRerankerService = mock(ModelRerankerService.class);
        GroundednessVerifier groundednessVerifier = mock(GroundednessVerifier.class);
        when(chatClientBuilder.build()).thenReturn(chatClient);
        when(hybridRetrievalService.retrieve("unknown", 8, 0.0)).thenReturn(List.of());
        when(modelRerankerService.rerank("unknown", List.of(), 3)).thenReturn(List.of());

        RagService service = new RagService(
                chatClientBuilder, vectorStore, hybridRetrievalService, modelRerankerService,
                groundednessVerifier, 8, 3, 0.0, false);

        LLMTestCase result = service.executePipeline("unknown", "expected");

        assertEquals("I do not have enough relevant source information to answer this question.",
                result.actualOutput());
        assertEquals(List.of(), result.retrievalContext());
        org.mockito.Mockito.verifyNoInteractions(chatClient);
    }

    @Test
    void searchesAgainWhenPreviouslyCitedChunksNoLongerExist() {
        ChatClient.Builder chatClientBuilder = mock(ChatClient.Builder.class);
        HybridRetrievalService retrieval = mock(HybridRetrievalService.class);
        ModelRerankerService reranker = mock(ModelRerankerService.class);
        when(retrieval.retrieveByIds(java.util.Set.of("stale"))).thenReturn(List.of());
        when(retrieval.retrieve(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(8), org.mockito.ArgumentMatchers.eq(0.0))).thenReturn(List.of());
        RagService service = new RagService(chatClientBuilder, mock(VectorStore.class), retrieval, reranker,
                mock(GroundednessVerifier.class), 8, 3, 0.0, false);

        service.answer("follow-up", List.of(new com.beelive.rag_eval.model.ChatRequest.ChatMessageDto(
                "assistant", "earlier answer", List.of("stale"))));

        verify(retrieval).retrieve(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.eq(8), org.mockito.ArgumentMatchers.eq(0.0));
    }

    @Test
    void doesNotLogTheQuestion(org.springframework.boot.test.system.CapturedOutput output) {
        RagService service = new RagService(mock(ChatClient.Builder.class), mock(VectorStore.class),
                mock(HybridRetrievalService.class), mock(ModelRerankerService.class),
                mock(GroundednessVerifier.class), 8, 3, 0.0, false);

        service.answer("my private salary question");

        org.junit.jupiter.api.Assertions.assertTrue(output.getAll().contains("Executing RAG"));
        org.junit.jupiter.api.Assertions.assertFalse(output.getAll().contains("private salary"));
    }

    @Test
    void searchesWithTheNewQuestionAndKeepsOnlyTheLatestCitations() {
        HybridRetrievalService retrieval = mock(HybridRetrievalService.class);
        ModelRerankerService reranker = mock(ModelRerankerService.class);
        Document office = new Document("office-id", "The office is in Pune.", java.util.Map.of());
        Document leave = new Document("leave-id", "20 days of leave.", java.util.Map.of());
        when(retrieval.retrieve("Where is the office?", 8, 0.0)).thenReturn(List.of(office, leave));
        when(retrieval.retrieveByIds(java.util.Set.of("leave-id"))).thenReturn(List.of(leave));
        RagService service = new RagService(mock(ChatClient.Builder.class), mock(VectorStore.class), retrieval,
                reranker, mock(GroundednessVerifier.class), 8, 3, 0.0, false);

        service.answer("Where is the office?", List.of(
                new com.beelive.rag_eval.model.ChatRequest.ChatMessageDto("assistant", "old", List.of("old-id")),
                new com.beelive.rag_eval.model.ChatRequest.ChatMessageDto("assistant", "20 days", List.of("leave-id"))));

        verify(reranker).rerank(org.mockito.ArgumentMatchers.contains("Where is the office?"),
                org.mockito.ArgumentMatchers.eq(List.of(office, leave)), org.mockito.ArgumentMatchers.eq(3));
    }
}
