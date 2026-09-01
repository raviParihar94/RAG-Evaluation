package com.beelive.rag_eval.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class RecursiveCharacterChunkerService {

    private final int maxChunkCharacters;
    private final int overlapSize;
    private final List<String> separators;

    public RecursiveCharacterChunkerService(
            @Value("${rag.ingestion.max-chunk-characters:500}") int maxChunkCharacters,
            @Value("${rag.ingestion.overlap-characters:50}") int overlapSize) {
        if (maxChunkCharacters < 50) {
            throw new IllegalArgumentException("Chunk size must be at least 50 characters");
        }
        if (overlapSize >= maxChunkCharacters) {
            throw new IllegalArgumentException("Overlap size must be smaller than chunk size");
        }
        this.maxChunkCharacters = maxChunkCharacters;
        this.overlapSize = overlapSize;
        // Default hierarchical separators matching standard LangChain / RAG Playground behavior
        this.separators = Arrays.asList("\n\n", "\n", " ", "");
    }

    public List<String> chunk(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        List<String> rawChunks = recursiveSplit(text, separators);
        return applyOverlap(rawChunks);
    }

    private List<String> recursiveSplit(String text, List<String> remainingSeparators) {
        List<String> finalChunks = new ArrayList<>();

        if (text.length() <= maxChunkCharacters || remainingSeparators.isEmpty()) {
            finalChunks.add(text);
            return finalChunks;
        }

        String separator = remainingSeparators.get(0);
        List<String> nextSeparators = remainingSeparators.subList(1, remainingSeparators.size());

        String[] splits = separator.isEmpty() ? text.split("") : text.split(Pattern.quote(separator));

        StringBuilder currentChunk = new StringBuilder();

        for (String part : splits) {
            String candidate = currentChunk.length() == 0 ? part : currentChunk + separator + part;

            if (candidate.length() <= maxChunkCharacters) {
                currentChunk.append(currentChunk.length() == 0 ? "" : separator).append(part);
            } else {
                if (currentChunk.length() > 0) {
                    finalChunks.add(currentChunk.toString());
                    currentChunk.setLength(0);
                }

                if (part.length() > maxChunkCharacters) {
                    // Recurse into the oversized segment using finer-grained separators
                    finalChunks.addAll(recursiveSplit(part, nextSeparators));
                } else {
                    currentChunk.append(part);
                }
            }
        }

        if (currentChunk.length() > 0) {
            finalChunks.add(currentChunk.toString());
        }

        return finalChunks;
    }

    private List<String> applyOverlap(List<String> chunks) {
        if (overlapSize <= 0 || chunks.size() <= 1) {
            return chunks;
        }

        List<String> overlappedChunks = new ArrayList<>();
        overlappedChunks.add(chunks.get(0));

        for (int i = 1; i < chunks.size(); i++) {
            String previous = chunks.get(i - 1);
            String current = chunks.get(i);

            int takeOverlap = Math.min(overlapSize, previous.length());
            String overlapPrefix = previous.substring(previous.length() - takeOverlap);

            overlappedChunks.add(overlapPrefix + current);
        }

        return overlappedChunks;
    }
}