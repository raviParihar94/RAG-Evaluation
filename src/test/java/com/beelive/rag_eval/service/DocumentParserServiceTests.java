package com.beelive.rag_eval.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DocumentParserServiceTests {

    private final DocumentParserService parser = new DocumentParserService();

    @Test
    void parsesAndCleansMarkdown() {
        String markdown = "# Product Guide\n\n**RAG** uses `retrieval` for answers.\n\n---\n";

        String result = parser.parse(markdown.getBytes(StandardCharsets.UTF_8), "guide.md", "text/markdown");

        assertEquals("# Product Guide\nRAG uses retrieval for answers.", result);
    }

    @Test
    void parsesHtmlAndRemovesMarkup() {
        String html = "<html><body><h1>Guide</h1><p>Useful content.</p></body></html>";

        String result = parser.parse(html.getBytes(StandardCharsets.UTF_8), "guide.html", "text/html");

        assertEquals("Guide\nUseful content.", result);
    }

    @Test
    void removesPageMarkersAndRepeatedShortBoilerplate() {
        String text = "Confidential\nPage 1 of 2\nHeader\nUseful content.\nHeader\nPage 2 of 2";

        String result = parser.parse(text.getBytes(StandardCharsets.UTF_8), "guide.txt", "text/plain");

        assertEquals("Header\nUseful content.", result);
    }
}
