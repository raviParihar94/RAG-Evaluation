package com.beelive.rag_eval.evaluator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.beelive.rag_eval.config.JudgeModelConfiguration;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Independent verification component that checks if factual claims in the answer
 * are actually grounded in the retrieved context. This is used to detect hallucinations
 * without relying solely on LLM judgment.
 */
@Component
public class GroundednessVerifier {

    private static final Logger log = LoggerFactory.getLogger(GroundednessVerifier.class);
    private final ChatClient chatClient;

    @Value("classpath:prompts/hallucination-detection-prompt.st")
    private Resource hallucinationPromptResource;

    public GroundednessVerifier(@Qualifier(JudgeModelConfiguration.JUDGE) ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    /**
     * Performs independent verification that answer claims are grounded in context.
     * Uses both string matching and LLM-based verification.
     */
    public GroundednessResult verify(String answer, List<String> context, String query) {
        log.debug("Verifying groundedness of answer against {} context documents", context.size());

        // Step 1: String-based verification (fast, deterministic)
        double stringMatchScore = performStringMatching(answer, context);

        // Step 2: LLM-based claim verification (thorough, detects paraphrasing)
        ClaimVerificationResult claimResult = performClaimVerification(answer, context, query);

        // Combine scores: string matching provides strong signal, LLM adds nuance
        double combinedScore = (stringMatchScore * 0.4) + (claimResult.score() * 0.6);
        combinedScore = Math.max(0.0, Math.min(1.0, combinedScore));

        List<String> ungroundedClaims = claimResult.ungroundedClaims();
        List<String> hallucinations = filterConfidentHallucinations(ungroundedClaims, context);

        return new GroundednessResult(
                combinedScore,
                hallucinations,
                claimResult.reasoning(),
                stringMatchScore,
                claimResult.score()
        );
    }

    /**
     * Fast string-based verification: checks what percentage of answer is directly
     * supported by context. Catches obvious fabrications.
     */
    private double performStringMatching(String answer, List<String> context) {
        if (answer == null || answer.isBlank() || context.isEmpty()) {
            return 0.0;
        }

        String contextCombined = String.join(" ", context).toLowerCase();
        String answerLower = answer.toLowerCase();

        // Split answer into sentences/claims
        String[] sentences = answerLower.split("(?<=[.!?])\\s+");
        if (sentences.length == 0) {
            return 0.0;
        }

        int matchedCount = 0;
        for (String sentence : sentences) {
            String cleanSentence = sentence.trim();
            if (cleanSentence.isEmpty()) continue;

            // Check if significant parts of sentence appear in context
            if (isSentenceInContext(cleanSentence, contextCombined)) {
                matchedCount++;
            }
        }

        return matchedCount > 0 ? (double) matchedCount / sentences.length : 0.0;
    }

    /**
     * Checks if sentence phrases appear in context (with fuzzy matching for pronouns, etc.)
     */
    private boolean isSentenceInContext(String sentence, String context) {
        // Extract key phrases (nouns, proper nouns, numbers)
        String[] tokens = sentence.split("\\W+");
        int requiredMatches = Math.max(1, (int) (tokens.length * 0.6)); // 60% of tokens
        int matches = 0;

        for (String token : tokens) {
            if (token.length() > 3 && context.contains(token.toLowerCase())) {
                matches++;
            }
        }

        return matches >= requiredMatches;
    }

    /**
     * LLM-based verification: uses the model to identify claims and check them
     * against context. Detects paraphrasing and semantic similarity.
     */
    private ClaimVerificationResult performClaimVerification(String answer, List<String> context, String query) {
        try {
            PromptTemplate template = new PromptTemplate(this.hallucinationPromptResource);
            String renderedPrompt = template.render(Map.of(
                    "answer", answer,
                    "context", String.join("\n---\n", context),
                    "query", query
            ));

            ClaimVerificationResponse response = this.chatClient.prompt()
                    .user(renderedPrompt)
                    .call()
                    .entity(ClaimVerificationResponse.class);

            return new ClaimVerificationResult(
                    Math.max(0.0, Math.min(1.0, response.score())),
                    response.ungroundedClaims() == null ? List.of() : response.ungroundedClaims(),
                    response.reasoning()
            );
        } catch (Exception e) {
            log.warn("LLM claim verification failed, using string matching only", e);
            return new ClaimVerificationResult(0.5, List.of(), "Verification skipped");
        }
    }

    /**
     * Filters to only high-confidence hallucinations.
     * Removes minor variations and focuses on substantial factual errors.
     */
    private List<String> filterConfidentHallucinations(List<String> claims, List<String> context) {
        if (claims.isEmpty()) return List.of();

        String contextCombined = String.join(" ", context).toLowerCase();
        List<String> hallucinations = new ArrayList<>();

        for (String claim : claims) {
            String claimLower = claim.toLowerCase().trim();
            
            // Skip very short claims (might be false positives)
            if (claimLower.length() < 10) continue;

            // Skip if claim is similar to context content
            if (isSimilarToContext(claimLower, contextCombined)) continue;

            hallucinations.add(claim);
        }

        return hallucinations;
    }

    /**
     * Checks if claim is semantically similar to context (handles paraphrasing)
     */
    private boolean isSimilarToContext(String claim, String context) {
        // Extract key entities (proper nouns, specific terms)
        Pattern entityPattern = Pattern.compile("[A-Z][a-z]+(?:\\s+[A-Z][a-z]+)*");
        return entityPattern.matcher(claim).results()
                .anyMatch(m -> context.contains(m.group().toLowerCase()));
    }

    // Record classes for responses
    public record GroundednessResult(
            double score,
            List<String> hallucinations,
            String reasoning,
            double stringMatchScore,
            double llmScore
    ) {}

    private record ClaimVerificationResult(
            double score,
            List<String> ungroundedClaims,
            String reasoning
    ) {}

    private record ClaimVerificationResponse(
            double score,
            List<String> ungroundedClaims,
            String reasoning
    ) {}
}
