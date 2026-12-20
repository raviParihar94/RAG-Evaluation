package com.beelive.rag_eval.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class SemanticChunkerService {

    private static final Pattern MARKDOWN_HEADING = Pattern.compile("^#{1,6}\\s+.+$");
    private static final Pattern UNDERLINED_HEADING = Pattern.compile("^[-=]{3,}$");

    private final int maxChunkCharacters;

    @Value("${rag.ingestion.overlap-characters:150}")
    private int overlapCharacters = 0;

    public SemanticChunkerService(
            @Value("${rag.ingestion.max-chunk-characters:1800}") int maxChunkCharacters) {
        if (maxChunkCharacters < 200) {
            throw new IllegalArgumentException("Chunk size must be at least 200 characters");
        }
        this.maxChunkCharacters = maxChunkCharacters;
    }

    public List<String> chunk(String text) {
        List<String> sections = splitSections(text);
        List<String> chunks = new ArrayList<>();
        for (String section : sections) {
            addSectionChunks(section, chunks);
        }
        return chunks;
    }

    private List<String> splitSections(String text) {
        List<String> sections = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        String[] lines = text.split("\\R");
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index].trim();
            boolean heading = MARKDOWN_HEADING.matcher(line).matches()
                    || index + 1 < lines.length && UNDERLINED_HEADING.matcher(lines[index + 1].trim()).matches();
            if (heading && current.length() > 0) {
                sections.add(current.toString().trim());
                current.setLength(0);
            }
            if (line.isBlank()) {
                if (current.length() > 0 && !current.toString().endsWith("\n\n")) {
                    current.append('\n');
                }
            }
            else {
                current.append(line).append('\n');
            }
        }
        if (current.length() > 0) {
            sections.add(current.toString().trim());
        }
        return sections;
    }

    /**
     * Breaks paragraphs longer than the limit at the last line break, else the last space, else at the limit.
     * Parsed PDFs and text files often contain no blank lines, so a whole document can be one paragraph.
     */
    private List<String> splitOversized(String[] paragraphs, int limit) {
        List<String> parts = new ArrayList<>();
        for (String paragraph : paragraphs) {
            String remaining = paragraph.strip();
            while (remaining.length() > limit) {
                int end = remaining.lastIndexOf('\n', limit);
                // An early line break, such as one after a heading, would leave a tiny chunk.
                if (end < limit / 2) {
                    end = remaining.lastIndexOf(' ', limit);
                }
                if (end <= 0) {
                    end = limit;
                }
                parts.add(remaining.substring(0, end).strip());
                remaining = remaining.substring(end).strip();
            }
            if (!remaining.isEmpty()) {
                parts.add(remaining);
            }
        }
        return parts;
    }

    private void addSectionChunks(String section, List<String> chunks) {
        if (section.length() <= maxChunkCharacters) {
            chunks.add(section);
            return;
        }
        // Leave room for the overlap so a finished chunk never exceeds the maximum.
        int overlap = Math.min(overlapCharacters, maxChunkCharacters / 2);
        int limit = maxChunkCharacters - overlap;
        List<String> parts = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String paragraph : splitOversized(section.split("\\n{2,}"), limit)) {
            if (current.length() > 0 && current.length() + paragraph.length() + 2 > limit) {
                parts.add(current.toString().trim());
                current.setLength(0);
            }
            if (current.length() > 0) {
                current.append("\n\n");
            }
            current.append(paragraph);
        }
        if (current.length() > 0) {
            parts.add(current.toString().trim());
        }
        for (int index = 0; index < parts.size(); index++) {
            String tail = index == 0 ? "" : tail(parts.get(index - 1), overlap);
            chunks.add(tail.isEmpty() ? parts.get(index) : tail + "\n" + parts.get(index));
        }
    }

    /** The last whole words of a chunk, shorter than the given length. */
    private static String tail(String text, int length) {
        if (length <= 0 || text.length() < length) {
            return "";
        }
        String tail = text.substring(text.length() - length + 1);
        int firstSpace = tail.indexOf(' ');
        return firstSpace < 0 ? "" : tail.substring(firstSpace + 1).strip();
    }
}
