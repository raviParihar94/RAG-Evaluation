package com.beelive.rag_eval.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Service
public class ModelRerankerService {

    private static final Logger log = LoggerFactory.getLogger(ModelRerankerService.class);
    private final ChatClient chatClient;

    /** Off by default. llama3.2:1b dropped the right chunk for 6 of 24 test questions; retrieval order kept them all. */
    @Value("${rag.retrieval.model-reranking-enabled:false}")
    private boolean enabled = false;

    public ModelRerankerService(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    public List<Document> rerank(String query, List<Document> candidates, int topK) {
        if (candidates.isEmpty()) {
            return List.of();
        }
        if (!enabled) {
            return candidates.stream().limit(topK).toList();
        }
        try {
            String prompt = buildPrompt(query, candidates);
            RerankResponse response = chatClient.prompt()
                    .user(prompt)
                    .call()
                    .entity(RerankResponse.class);
            if (response == null || response.items() == null || response.items().isEmpty()) {
                return fallback(candidates, topK);
            }

            Map<Integer, Double> scores = response.items().stream()
                    .filter(item -> item.index() >= 0 && item.index() < candidates.size())
                    .collect(java.util.stream.Collectors.toMap(
                            RerankItem::index,
                            item -> clamp(item.score()),
                            Math::max));
            if (scores.isEmpty()) {
                return fallback(candidates, topK);
            }
            // Scores only set the order. Small models often give the right passage a zero or leave it out,
            // so dropping those passages made the app refuse questions it could answer.
            return java.util.stream.IntStream.range(0, candidates.size())
                    .boxed()
                    .sorted(Comparator.comparing((Integer index) -> scores.getOrDefault(index, 0.0)).reversed())
                    .limit(topK)
                    .map(index -> candidates.get(index).mutate().score(scores.getOrDefault(index, 0.0)).build())
                    .toList();
        }
        catch (RuntimeException exception) {
            log.warn("Model reranking failed; using fused retrieval scores", exception);
            return fallback(candidates, topK);
        }
    }

    private String buildPrompt(String query, List<Document> candidates) {
        StringBuilder prompt = new StringBuilder();
        prompt.append("Rank the candidate passages by relevance to the query. ")
                .append("Return only JSON in the form {\\\"items\\\":[{\\\"index\\\":0,\\\"score\\\":0.0}]}.")
                .append(" Scores must be between 0 and 1.\n\nQuery: ")
                .append(query)
                .append("\n\nCandidates:\n");
        for (int index = 0; index < candidates.size(); index++) {
            prompt.append("[").append(index).append("] ")
                    .append(candidates.get(index).getText())
                    .append("\n");
        }
        return prompt.toString();
    }

    private List<Document> fallback(List<Document> candidates, int topK) {
        return candidates.stream()
                .sorted(Comparator.comparing(
                        Document::getScore,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(topK)
                .toList();
    }

    private double clamp(double score) {
        return Math.max(0.0, Math.min(1.0, score));
    }

    private record RerankResponse(List<RerankItem> items) {
    }

    private record RerankItem(
            @JsonProperty("index") int index,
            @JsonProperty("score") double score
    ) {
    }
}
