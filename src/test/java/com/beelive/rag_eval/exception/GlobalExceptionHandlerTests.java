package com.beelive.rag_eval.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class GlobalExceptionHandlerTests {

    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new FailingController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void mapsExceptionsToMatchingStatus() throws Exception {
        mockMvc.perform(get("/fail/credentials")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("bad login"));
        mockMvc.perform(get("/fail/argument")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/fail/missing")).andExpect(status().isNotFound());
        mockMvc.perform(get("/fail/size")).andExpect(status().is(413));
        mockMvc.perform(get("/fail/bug")).andExpect(status().isInternalServerError());
    }

    @Test
    void mapsInvalidRequestsToClientErrors() throws Exception {
        mockMvc.perform(get("/id/not-a-uuid")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/body")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(post("/body").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest());
    }

    @RestController
    static class FailingController {
        @GetMapping("/fail/{kind}")
        void fail(@PathVariable String kind) {
            throw switch (kind) {
                case "credentials" -> new BadCredentialsException("bad login");
                case "argument" -> new IllegalArgumentException("bad argument");
                case "missing" -> new NoSuchElementException("missing");
                case "size" -> new MaxUploadSizeExceededException(1);
                default -> new IllegalStateException("bug");
            };
        }

        @GetMapping("/id/{id}")
        void id(@PathVariable UUID id) {
        }

        @PostMapping("/body")
        void body(@RequestBody Map<String, Object> body) {
        }
    }

    @Test
    void hidesInternalDetailsOfServerErrors() throws Exception {
        mockMvc.perform(get("/fail/bug")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(
                        org.hamcrest.Matchers.matchesPattern("Something went wrong\\. Reference: [0-9a-f-]{36}")));
    }
}
