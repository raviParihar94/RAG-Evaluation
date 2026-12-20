package com.beelive.rag_eval.service;


import com.beelive.rag_eval.evaluator.GroundednessVerifier;
import com.beelive.rag_eval.model.ChatRequest.ChatMessageDto;
import com.beelive.rag_eval.model.LLMTestCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class RagService {

    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    private final ChatClient chatClient;
    private final VectorStore vectorStore;
    private final HybridRetrievalService hybridRetrievalService;
    private final ModelRerankerService modelRerankerService;
    private final GroundednessVerifier groundednessVerifier;
    private final int retrievalTopK;
    private final int rerankTopK;
    private final double minSimilarity;
    private final boolean halluccinationDetectionEnabled;

    public RagService(
            ChatClient.Builder chatClientBuilder,
            VectorStore vectorStore,
            HybridRetrievalService hybridRetrievalService,
            ModelRerankerService modelRerankerService,
            GroundednessVerifier groundednessVerifier,
            @Value("${rag.retrieval.top-k:8}") int retrievalTopK,
            @Value("${rag.retrieval.rerank-top-k:3}") int rerankTopK,
            @Value("${rag.retrieval.min-similarity:0.0}") double minSimilarity,
            @Value("${rag.hallucination-detection.enabled:false}") boolean halluccinationDetectionEnabled) {
        this.chatClient = chatClientBuilder.build();
        this.vectorStore = vectorStore;
        this.hybridRetrievalService = hybridRetrievalService;
        this.modelRerankerService = modelRerankerService;
        this.groundednessVerifier = groundednessVerifier;
        this.minSimilarity = minSimilarity;
        this.halluccinationDetectionEnabled = halluccinationDetectionEnabled;
        if (retrievalTopK < 1 || rerankTopK < 1 || rerankTopK > retrievalTopK) {
            throw new IllegalArgumentException("Rerank top-k must be between 1 and retrieval top-k");
        }
        this.retrievalTopK = retrievalTopK;
        this.rerankTopK = rerankTopK;
    }

    public LLMTestCase executePipeline(String userQuery, String expectedOutput) {
        return executePipeline(userQuery, expectedOutput, List.of());
    }

    public LLMTestCase answer(String userQuery) {
        return executePipeline(userQuery, null, List.of());
    }

    public LLMTestCase answer(String userQuery, List<ChatMessageDto> history) {
        String retrievalQuery = buildRetrievalQuery(userQuery, history);
        return executePipeline(userQuery, retrievalQuery, null, lastCitedSourceIds(history));
    }

    public LLMTestCase executePipeline(
            String userQuery,
            String expectedOutput,
            List<String> expectedSourceDocumentIds) {
        return executePipeline(userQuery, userQuery, expectedOutput, Set.of());
    }

    private Set<String> lastCitedSourceIds(List<ChatMessageDto> history) {
        if (history == null) {
            return Set.of();
        }
        for (int index = history.size() - 1; index >= 0; index--) {
            ChatMessageDto message = history.get(index);
            if (message != null && message.sourceDocumentIds() != null && !message.sourceDocumentIds().isEmpty()) {
                return new HashSet<>(message.sourceDocumentIds());
            }
        }
        return Set.of();
    }

    private LLMTestCase executePipeline(
            String searchQuery,
            String userQuery,
            String expectedOutput,
            Set<String> previouslyCitedIds) {
        // Questions can contain personal data, so only their size is logged.
        log.info("Executing RAG retrieval and response generation (question length: {})", userQuery.length());

        // Search for every question so the user can change topic. The last cited chunks stay candidates
        // because a follow-up such as "is that per year?" cannot be found by searching its own words.
        Map<String, Document> candidates = new LinkedHashMap<>();
        this.hybridRetrievalService.retrieve(searchQuery, this.retrievalTopK, minSimilarity)
                .forEach(document -> candidates.put(document.getId(), document));
        if (!previouslyCitedIds.isEmpty()) {
            this.hybridRetrievalService.retrieveByIds(previouslyCitedIds)
                    .forEach(document -> candidates.putIfAbsent(document.getId(), document));
        }
        List<Document> documents = List.copyOf(candidates.values());
        documents = this.modelRerankerService.rerank(userQuery, documents, this.rerankTopK);
        List<String> contexts = documents.stream().map(Document::getText).toList();
        List<String> documentIds = documents.stream().map(Document::getId).toList();
        List<String> sourceIds = documents.stream()
                .map(document -> String.valueOf(document.getMetadata().getOrDefault("documentId", document.getId())))
                .toList();

        if (documents.isEmpty()) {
            String refusal = "I do not have enough relevant source information to answer this question.";
            return new LLMTestCase(userQuery, refusal, expectedOutput, contexts, documentIds, sourceIds);
        }

        String systemPrompt = buildStrictSystemPrompt(contexts);

        String actualOutput = this.chatClient.prompt()
                .system(systemPrompt)
                .user(userQuery)
                .call()
                .content();

        // Optional: Detect hallucinations and refusal if detected
        if (halluccinationDetectionEnabled) {
            GroundednessVerifier.GroundednessResult verification = 
                groundednessVerifier.verify(actualOutput, contexts, userQuery);
            
            // If hallucination score is too low, return refusal
            if (verification.score() < 0.5 && !verification.hallucinations().isEmpty()) {
                log.warn("Hallucinations detected in response. Score: {}", verification.score());
                String hallucinationRefusal = "I do not have enough reliable information in my sources to answer this question. " +
                        "The following claims could not be verified: " + String.join(", ", 
                        verification.hallucinations().stream().limit(3).toList());
                return new LLMTestCase(userQuery, hallucinationRefusal, expectedOutput, contexts, documentIds, sourceIds);
            }
        }

        return new LLMTestCase(userQuery, actualOutput, expectedOutput, contexts, documentIds, sourceIds);
    }

    /**
     * Builds a strict system prompt that emphasizes using only the provided context
     * and refusing to answer with unsupported information.
     */
    private String buildStrictSystemPrompt(List<String> contexts) {
        return """
You are a helpful assistant that answers questions based ONLY on the provided context documents.

CRITICAL INSTRUCTIONS:
1. Answer ONLY using information from the context below. Do not use any external knowledge.
2. If the context does not contain sufficient information to answer the question, refuse to answer.
3. Always cite which part of the context supports your answer.
4. If asked about specific facts (names, numbers, dates, company names, etc.), verify they appear in the context.
5. Do not make inferences or assumptions beyond what is explicitly stated in the context.
6. If you are uncertain whether information is in the context, err on the side of refusing to answer.

CONTEXT DOCUMENTS:
""" + String.join("\n---\n", contexts) + "\n\nNow answer the user's question using ONLY the context above.";
    }

    private String buildRetrievalQuery(String userQuery, List<ChatMessageDto> history) {
        if (history == null || history.isEmpty()) {
            return userQuery;
        }

        String conversationContext = history.stream()
                .filter(message -> message != null && message.text() != null && !message.text().isBlank())
                .skip(Math.max(0, history.size() - 6L))
                .map(message -> message.sender() + ": " + message.text())
                .collect(java.util.stream.Collectors.joining("\n"));
        if (conversationContext.isBlank()) {
            return userQuery;
        }
        return "Conversation context:\n" + conversationContext + "\n\nFollow-up question: " + userQuery;
    }

    public void addContexts(List<String> contexts) {
        Map<String, Document> documentsById = contexts.stream()
                .distinct()
                .collect(java.util.stream.Collectors.toMap(
                        this::contextId,
                        context -> Document.builder()
                                .id(contextId(context))
                                .text(context)
                                .build(),
                        (first, ignored) -> first,
                        LinkedHashMap::new));

        this.vectorStore.delete(documentsById.keySet().stream().toList());
        this.vectorStore.add(documentsById.values().stream()
            .toList());
    }

    private String contextId(String context) {
        return UUID.nameUUIDFromBytes(context.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
