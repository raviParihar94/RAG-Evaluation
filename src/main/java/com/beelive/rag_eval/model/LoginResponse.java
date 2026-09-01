package com.beelive.rag_eval.model;

import java.util.List;

public record LoginResponse(String accessToken, String username, List<String> roles, long expiresInSeconds) {
}
