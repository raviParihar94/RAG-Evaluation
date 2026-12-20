package com.beelive.rag_eval.model;

import jakarta.validation.constraints.Size;

/** Fields left out stay unchanged. */
public record UpdateUserRequest(UserRole role, Boolean enabled, @Size(min = 12, max = 72) String password) {
}
