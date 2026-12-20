package com.beelive.rag_eval.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SemanticChunkerServiceTests {

    @Test
    void startsNewSemanticSectionAtMarkdownHeading() {
        SemanticChunkerService chunker = new SemanticChunkerService(200);

        List<String> chunks = chunker.chunk("# First\nFirst section.\n# Second\nSecond section.");

        assertEquals(2, chunks.size());
        assertEquals("# First\nFirst section.", chunks.get(0));
        assertEquals("# Second\nSecond section.", chunks.get(1));
    }

    @Test
    void splitsLargeSectionAtParagraphBoundaries() {
        SemanticChunkerService chunker = new SemanticChunkerService(200);
        String text = "# Guide\n\n" + "A".repeat(120) + "\n\n" + "B".repeat(120);

        List<String> chunks = chunker.chunk(text);

        assertEquals(2, chunks.size());
    }

    @Test
    void splitsOversizedParagraphsWithoutLosingWords() {
        SemanticChunkerService chunker = new SemanticChunkerService(200);
        String lines = "one line of extracted text\n".repeat(50).trim();
        String words = "word ".repeat(200).trim();

        for (String text : List.of(lines, words)) {
            List<String> chunks = chunker.chunk(text);

            org.junit.jupiter.api.Assertions.assertTrue(
                    chunks.stream().allMatch(chunk -> !chunk.isBlank() && chunk.length() <= 200));
            assertEquals(text.replaceAll("\\s+", " "), String.join(" ", chunks).replaceAll("\\s+", " "));
        }
    }

    @Test
    void splitsUnbrokenTextAtTheLimit() {
        List<String> chunks = new SemanticChunkerService(200).chunk("x".repeat(450));

        assertEquals(List.of(200, 200, 50), chunks.stream().map(String::length).toList());
    }
}
