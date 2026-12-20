package com.beelive.rag_eval.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Fields left out stay unchanged. */
public record UpdateUserRequest(
        UserRole role,
        Boolean enabled,
        @Size(min = 12, max = 72) String password,
        @Size(max = 255) @Pattern(regexp = ".*\\S.*", message = "must not be blank") String tenant,
        @Size(max = 100) List<@NotBlank @Size(max = 255) String> groups
) {
}
