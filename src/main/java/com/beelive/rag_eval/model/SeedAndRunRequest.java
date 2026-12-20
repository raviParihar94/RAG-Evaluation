package com.beelive.rag_eval.model;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record SeedAndRunRequest(
        @NotEmpty List<String> contexts,
        @NotBlank String query,
        String expectedOutput,
        @DecimalMin("0.0") @DecimalMax("1.0") Double threshold
) {
    public double resolvedThreshold() {
        return threshold == null ? 0.7 : threshold;
    }
}
