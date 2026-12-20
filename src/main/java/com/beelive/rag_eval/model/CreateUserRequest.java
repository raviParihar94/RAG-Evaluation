package com.beelive.rag_eval.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** BCrypt reads at most 72 bytes, so longer passwords are rejected. */
public record CreateUserRequest(
        @NotNull @Pattern(regexp = "[A-Za-z0-9._@+-]{1,255}",
                message = "may contain only letters, digits and . _ @ + -") String username,
        @NotNull @Size(min = 12, max = 72) String password,
        @NotNull UserRole role,
        @NotBlank @Size(max = 255) String tenant,
        @Size(max = 100) List<@NotBlank @Size(max = 255) String> groups
) {
}
