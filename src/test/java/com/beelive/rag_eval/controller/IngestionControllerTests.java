package com.beelive.rag_eval.controller;

import java.nio.charset.StandardCharsets;
import com.beelive.rag_eval.model.DatabaseIngestionRequest;
import com.beelive.rag_eval.model.IngestionMetadata;
import com.beelive.rag_eval.model.IngestionResult;
import com.beelive.rag_eval.service.DocumentParserService;
import com.beelive.rag_eval.service.IngestionService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup;

class IngestionControllerTests {

    @Test
    void ingestsMultipartFile() throws Exception {
        DocumentParserService parser = mock(DocumentParserService.class);
        IngestionService service = mock(IngestionService.class);
        when(parser.parse(any(byte[].class), any(), any())).thenReturn("parsed content");
        when(service.ingest(any(String.class), any(IngestionMetadata.class)))
                .thenReturn(new IngestionResult("acme", "guide", "1", 1, true));
        MockMvc mockMvc = standaloneSetup(new IngestionController(parser, service)).build();

        mockMvc.perform(multipart("/api/v1/documents/file")
                        .file(new MockMultipartFile("file", "guide.md", "text/markdown", "# Guide".getBytes(StandardCharsets.UTF_8)))
                        .param("tenant", "acme")
                        .param("documentId", "guide")
                        .param("version", "1")
                        .param("permissions", "support", "developers")
                        .param("sourceUrl", "https://example.test/guide"))
                .andExpect(status().isOk());

        verify(parser).parse(any(byte[].class), org.mockito.ArgumentMatchers.eq("guide.md"),
                org.mockito.ArgumentMatchers.eq("text/markdown"));
    }

    @Test
    void mapsDatabaseIngestionRequest() {
        DocumentParserService parser = mock(DocumentParserService.class);
        IngestionService service = mock(IngestionService.class);
        IngestionController controller = new IngestionController(parser, service);
        DatabaseIngestionRequest request = new DatabaseIngestionRequest(
                "acme", "guide", "1", List.of("support"), null,
                "SELECT content FROM docs", "content");
        when(service.ingestDatabaseQuery(any(), any(), any()))
                .thenReturn(new IngestionResult("acme", "guide", "1", 1, true));

        controller.ingestDatabaseContent(request);

        verify(service).ingestDatabaseQuery(
                org.mockito.ArgumentMatchers.eq("SELECT content FROM docs"),
                org.mockito.ArgumentMatchers.eq("content"),
                any(IngestionMetadata.class));
    }
}
