package com.beelive.rag_eval.service;


import com.beelive.rag_eval.model.LLMTestCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class RagService {

    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    private final ChatClient chatClient;
    private final VectorStore vectorStore;
    private final HybridRetrievalService hybridRetrievalService;
    private final ModelRerankerService modelRerankerService;
    private final int retrievalTopK;
    private final int rerankTopK;
    private final double minSimilarity;

    public RagService(
            ChatClient.Builder chatClientBuilder,
            VectorStore vectorStore,
            HybridRetrievalService hybridRetrievalService,
            ModelRerankerService modelRerankerService,
            @Value("${rag.retrieval.top-k:8}") int retrievalTopK,
            @Value("${rag.retrieval.rerank-top-k:3}") int rerankTopK,
            @Value("${rag.retrieval.min-similarity:0.0}") double minSimilarity) {
        this.chatClient = chatClientBuilder.build();
        this.vectorStore = vectorStore;
        this.hybridRetrievalService = hybridRetrievalService;
        this.modelRerankerService = modelRerankerService;
        this.minSimilarity = minSimilarity;
        if (retrievalTopK < 1 || rerankTopK < 1 || rerankTopK > retrievalTopK) {
            throw new IllegalArgumentException("Rerank top-k must be between 1 and retrieval top-k");
        }
        this.retrievalTopK = retrievalTopK;
        this.rerankTopK = rerankTopK;
    }

    public LLMTestCase executePipeline(String userQuery, String expectedOutput) {
        return executePipeline(userQuery, expectedOutput, List.of());
        }

        public LLMTestCase executePipeline(
            String userQuery,
            String expectedOutput,
            List<String> expectedSourceDocumentIds) {
        log.info("Executing RAG retrieval and response generation for query: {}", userQuery);

        List<Document> documents = this.hybridRetrievalService.retrieve(userQuery, this.retrievalTopK, minSimilarity);
        documents = this.modelRerankerService.rerank(userQuery, documents, this.rerankTopK);
        List<String> contexts = documents.stream().map(Document::getText).toList();
        List<String> documentIds = documents.stream().map(Document::getId).toList();

        if (documents.isEmpty()) {
            String refusal = "I do not have enough relevant source information to answer this question.";
            return new LLMTestCase(userQuery, refusal, expectedOutput, contexts, documentIds);
        }

        String systemPrompt = "Answer using context strictly:\n" + String.join("\n---\n", contexts);

        String actualOutput = this.chatClient.prompt()
                .system(systemPrompt)
                .user(userQuery)
                .call()
                .content();

        return new LLMTestCase(userQuery, actualOutput, expectedOutput, contexts, documentIds);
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
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(context.getBytes(StandardCharsets.UTF_8));
            StringBuilder id = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                id.append(String.format("%02x", value));
            }
            return id.toString();
        }
        catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}