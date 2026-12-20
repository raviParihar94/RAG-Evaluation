package com.beelive.rag_eval.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

import java.util.UUID;

public record ChatRequest(@NotBlank @Size(max = 4000) String message, List<ChatMessageDto> history, UUID sessionId, String userId)
{
public record ChatMessageDto(String sender, String text, List<String> sourceDocumentIds) {}
}
