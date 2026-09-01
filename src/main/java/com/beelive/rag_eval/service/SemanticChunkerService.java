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

    private void addSectionChunks(String section, List<String> chunks) {
        if (section.length() <= maxChunkCharacters) {
            chunks.add(section);
            return;
        }
        StringBuilder current = new StringBuilder();
        for (String paragraph : section.split("\\n{2,}")) {
            if (current.length() > 0 && current.length() + paragraph.length() + 2 > maxChunkCharacters) {
                chunks.add(current.toString().trim());
                current.setLength(0);
            }
            if (current.length() > 0) {
                current.append("\n\n");
            }
            current.append(paragraph);
        }
        if (current.length() > 0) {
            chunks.add(current.toString().trim());
        }
    }
}
