package com.beelive.rag_eval.model;

import java.time.Instant;

public record UserAccount(String username, UserRole role, boolean enabled, Instant createdAt, Instant updatedAt) {
}
