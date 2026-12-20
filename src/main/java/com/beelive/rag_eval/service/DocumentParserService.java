package com.beelive.rag_eval.service;

import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.pdf.PDFParserConfig;
import org.apache.tika.sax.ToTextContentHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.xml.sax.SAXException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class DocumentParserService {

    private static final Logger log = LoggerFactory.getLogger(DocumentParserService.class);

    private static final String MARKDOWN_MIME = "markdown";
    private static final String TEXT_PLAIN_MIME = "text/plain";
    private static final String PDF_MIME = "pdf";
    private static final String OCTET_STREAM_MIME = "application/octet-stream";
    private static final String MD_EXTENSION = ".md";
    private static final String PDF_EXTENSION = ".pdf";

    // Only paired markers are formatting. Underscores inside words and spaced asterisks are content.
    private static final Pattern MARKDOWN_STARS = Pattern.compile("(\\*{1,3}|~~)(?=\\S)(.+?)(?<=\\S)\\1");
    private static final Pattern MARKDOWN_UNDERSCORES =
            Pattern.compile("(?<!\\w)(_{1,3})(?=\\S)(.+?)(?<=\\S)\\1(?!\\w)");
    // Known tags only, so comparisons such as "x < 10 and y > 3" and placeholders are kept.
    private static final Pattern HTML_TAG = Pattern.compile(
            "(?i)<!--.*?-->|</?(?:a|b|blockquote|br|code|details|div|em|h[1-6]|hr|i|img|li|ol|p|pre|span|strong"
                    + "|sub|summary|sup|table|tbody|td|th|thead|tr|u|ul)(?:\\s[^<>]*)?/?>");
    private static final Pattern WHITESPACE = Pattern.compile("[ \\t]+");
    private static final Pattern PAGE_MARKER = Pattern.compile("(?i)^(page\\s+\\d+(\\s+of\\s+\\d+)?|\\d+\\s*/\\s*\\d+)$");
    private static final Pattern BOILERPLATE = Pattern.compile(
            "(?i)^(?:(?:copyright|©|\\(c\\))\\s*(?:©|\\(c\\))?\\s*\\d{4}\\b.*|confidential|all rights reserved\\.?)$");

    private final Tika tika = new Tika();

    public String parse(byte[] content, String filename, String contentType) {
        if (content == null || content.length == 0) {
            throw new IllegalArgumentException("Document content must not be empty");
        }

        String detectedType = normalizeContentType(content, filename, contentType);
        log.debug("Parsing document '{}' with detected type '{}'", filename, detectedType);

        if (isMarkdown(filename, detectedType)) {
            return cleanMarkdown(new String(content, StandardCharsets.UTF_8));
        }

        Metadata metadata = new Metadata();
        if (filename != null) {
            metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, filename);
        }

        ParseContext context = new ParseContext();
        if (isPdf(filename, detectedType)) {
            context.set(PDFParserConfig.class, columnAwarePdfConfig());
        }

        try (ByteArrayInputStream input = new ByteArrayInputStream(content)) {
            // Using ToTextContentHandler prevents Tika from scattering arbitrary linebreaks
            ToTextContentHandler handler = new ToTextContentHandler();
            new AutoDetectParser().parse(input, handler, metadata, context);
            String extracted = cleanText(handler.toString());

            if (extracted.isBlank()) {
                log.warn("Extracted empty text from '{}' (type '{}') - likely a scanned/image-only document", filename, detectedType);
            }
            return extracted;
        }
        catch (IOException | SAXException | TikaException exception) {
            log.error("Failed to parse document '{}' (type '{}')", filename, detectedType, exception);
            throw new IllegalArgumentException("Unable to parse document " + filename, exception);
        }
    }

    private String normalizeContentType(byte[] content, String filename, String contentType) {
        return contentType == null || contentType.isBlank()
                ? tika.detect(content, filename)
                : contentType.toLowerCase(Locale.ROOT);
    }

    private PDFParserConfig columnAwarePdfConfig() {
        PDFParserConfig config = new PDFParserConfig();
        config.setSortByPosition(true);
        return config;
    }

    private boolean isMarkdown(String filename, String contentType) {
        return contentType.contains(MARKDOWN_MIME)
                || contentType.contains(TEXT_PLAIN_MIME) && hasExtension(filename, MD_EXTENSION);
    }

    private boolean isPdf(String filename, String contentType) {
        return contentType.contains(PDF_MIME)
                || contentType.contains(OCTET_STREAM_MIME) && hasExtension(filename, PDF_EXTENSION);
    }

    private boolean hasExtension(String filename, String extension) {
        return filename != null && filename.toLowerCase(Locale.ROOT).endsWith(extension);
    }

    private String cleanMarkdown(String markdown) {
        StringBuilder plainText = new StringBuilder();
        for (String line : markdown.replace("\r\n", "\n").split("\n")) {
            String trimmed = line.trim();
            if (trimmed.matches("[-=]{3,}")) {
                continue;
            }
            plainText.append(trimmed).append('\n');
        }
        String text = HTML_TAG.matcher(plainText).replaceAll(" ").replace("`", "");
        text = MARKDOWN_STARS.matcher(text).replaceAll("$2");
        return cleanText(MARKDOWN_UNDERSCORES.matcher(text).replaceAll("$2"));
    }

    private String cleanText(String text) {
        List<String> lines = text.replace('\u00a0', ' ').lines()
                .map(line -> WHITESPACE.matcher(line).replaceAll(" ").trim())
                .toList();

        Set<String> seenPageHeaders = new HashSet<>();
        StringBuilder result = new StringBuilder();
        boolean paragraphBreak = false;
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (line.isEmpty()) {
                paragraphBreak = true;
                continue;
            }
            if (PAGE_MARKER.matcher(line).matches() || BOILERPLATE.matcher(line).matches()) {
                continue;
            }
            // Running headers and footers repeat next to page markers. Repeats elsewhere are real content.
            if (isBesidePageMarker(lines, index) && !seenPageHeaders.add(line)) {
                continue;
            }
            if (!result.isEmpty()) {
                result.append(paragraphBreak ? "\n\n" : "\n");
            }
            result.append(line);
            paragraphBreak = false;
        }
        return result.toString();
    }

    private boolean isBesidePageMarker(List<String> lines, int index) {
        return isPageMarkerInDirection(lines, index, -1) || isPageMarkerInDirection(lines, index, 1);
    }

    private boolean isPageMarkerInDirection(List<String> lines, int index, int step) {
        int current = index + step;
        while (current >= 0 && current < lines.size() && lines.get(current).isEmpty()) {
            current += step;
        }
        return current >= 0 && current < lines.size() && PAGE_MARKER.matcher(lines.get(current)).matches();
    }
}
