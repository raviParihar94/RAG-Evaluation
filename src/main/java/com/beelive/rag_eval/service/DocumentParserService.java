package com.beelive.rag_eval.service;

import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Service;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class DocumentParserService {

    private static final Pattern MARKDOWN_EMPHASIS = Pattern.compile("[*_`~]");
    private static final Pattern HTML_TAG = Pattern.compile("<[^>]+>");
    private static final Pattern WHITESPACE = Pattern.compile("[ \\t]+\\n");
    private static final Pattern PAGE_MARKER = Pattern.compile("(?i)^(page\\s+\\d+(\\s+of\\s+\\d+)?|\\d+\\s*/\\s*\\d+)$");
    private static final Pattern BOILERPLATE = Pattern.compile("(?i)^(copyright|confidential|all rights reserved|www\\.|https?://).*");

    private final Tika tika = new Tika();

    public String parse(byte[] content, String filename, String contentType) {
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("Document content must not be empty");
        }

        String detectedType = contentType == null || contentType.isBlank()
                ? tika.detect(content, filename)
                : contentType.toLowerCase(Locale.ROOT);
        if (isMarkdown(filename, detectedType)) {
            return cleanMarkdown(new String(content, StandardCharsets.UTF_8));
        }

        Metadata metadata = new Metadata();
        if (filename != null) {
            metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, filename);
        }
        try (ByteArrayInputStream input = new ByteArrayInputStream(content)) {
            BodyContentHandler handler = new BodyContentHandler(-1);
            new AutoDetectParser().parse(input, handler, metadata, new ParseContext());
            return cleanText(handler.toString());
        }
        catch (IOException | SAXException | TikaException exception) {
            throw new IllegalArgumentException("Unable to parse document " + filename, exception);
        }
    }

    private boolean isMarkdown(String filename, String contentType) {
        return contentType.contains("markdown")
                || contentType.contains("text/plain") && filename != null
                && filename.toLowerCase(Locale.ROOT).endsWith(".md");
    }

    private String cleanMarkdown(String markdown) {
        StringBuilder plainText = new StringBuilder();
        for (String line : markdown.replace("\r\n", "\n").split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.matches("[-=]{3,}")) {
                continue;
            }
                plainText.append(trimmed)
                    .append('\n');
        }
        return cleanText(MARKDOWN_EMPHASIS.matcher(plainText).replaceAll(""));
    }

    private String cleanText(String text) {
        String withoutHtml = HTML_TAG.matcher(text).replaceAll(" ");
        String normalized = WHITESPACE.matcher(withoutHtml.replace('\u00a0', ' ')).replaceAll("\n")
                .replaceAll("\\n{3,}", "\n\n")
            .trim();
        List<String> lines = normalized.lines().map(String::trim).filter(line -> !line.isBlank()).toList();
        HashMap<String, Integer> lineCounts = new HashMap<>();
        for (String line : lines) {
            lineCounts.merge(line, 1, Integer::sum);
        }
        Set<String> seen = new HashSet<>();
        return lines.stream()
            .filter(line -> !PAGE_MARKER.matcher(line).matches())
            .filter(line -> !BOILERPLATE.matcher(line).matches())
            .filter(line -> line.length() > 120 || lineCounts.get(line) == 1 || seen.add(line))
            .reduce((left, right) -> left + "\n" + right)
            .orElse("")
            .trim();
    }
}
