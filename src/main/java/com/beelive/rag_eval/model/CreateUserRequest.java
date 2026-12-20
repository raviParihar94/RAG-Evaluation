package com.beelive.rag_eval.model;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** BCrypt reads at most 72 bytes, so longer passwords are rejected. */
public record CreateUserRequest(
        @NotNull @Pattern(regexp = "[A-Za-z0-9._@+-]{1,255}",
                message = "may contain only letters, digits and . _ @ + -") String username,
        @NotNull @Size(min = 12, max = 72) String password,
        @NotNull UserRole role
) {
}
