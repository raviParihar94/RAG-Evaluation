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

        assertEquals("# Product Guide\n\nRAG uses retrieval for answers.", result);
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

    @Test
    void keepsIdentifiersComparisonsAndSentencesInMarkdown() {
        String markdown = "Set max_retry_count to **5** and _restart_.\nAllowed if x < 10 and y > 3 only.\n"
                + "Confidential data must be encrypted.\nCopyright law applies.\nArea is 2 * 3 * 4.\n<br>Done";

        String result = parser.parse(markdown.getBytes(StandardCharsets.UTF_8), "a.md", "text/markdown");

        assertEquals("Set max_retry_count to 5 and restart.\nAllowed if x < 10 and y > 3 only.\n"
                + "Confidential data must be encrypted.\nCopyright law applies.\nArea is 2 * 3 * 4.\nDone", result);
    }

    @Test
    void keepsRepeatedValuesAndParagraphs() {
        String text = "Monday\n9 AM\nTuesday\n9 AM\n\n\nUse <name> here.";

        String result = parser.parse(text.getBytes(StandardCharsets.UTF_8), "a.txt", "text/plain");

        assertEquals("Monday\n9 AM\nTuesday\n9 AM\n\nUse <name> here.", result);
    }

    @Test
    void removesCopyrightFooter() {
        String text = "Useful content.\nCopyright © 2026 Example Ltd\nAll rights reserved.";

        assertEquals("Useful content.",
                parser.parse(text.getBytes(StandardCharsets.UTF_8), "a.txt", "text/plain"));
    }
}
