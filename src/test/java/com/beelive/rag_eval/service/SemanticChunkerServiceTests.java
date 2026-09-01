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
}
