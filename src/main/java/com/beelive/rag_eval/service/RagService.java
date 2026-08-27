package com.beelive.rag_eval.service;


import com.beelive.rag_eval.model.LLMTestCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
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

    public RagService(ChatClient.Builder chatClientBuilder, VectorStore vectorStore) {
        this.chatClient = chatClientBuilder.build();
        this.vectorStore = vectorStore;
    }

    public LLMTestCase executePipeline(String userQuery, String expectedOutput) {
        log.info("Executing RAG retrieval and response generation for query: {}", userQuery);

        List<Document> documents = this.vectorStore.similaritySearch(userQuery);
        List<String> contexts = documents.stream().map(Document::getText).toList();

        String systemPrompt = "Answer using context strictly:\n" + String.join("\n---\n", contexts);

        String actualOutput = this.chatClient.prompt()
                .system(systemPrompt)
                .user(userQuery)
                .call()
                .content();

        return new LLMTestCase(userQuery, actualOutput, expectedOutput, contexts);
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