package com.beelive.rag_eval.model;

import java.util.List;

import java.util.UUID;

public record ChatRequest(String message, List<ChatMessageDto> history, UUID sessionId, String userId)
{
public record ChatMessageDto(String sender, String text, List<String> sourceDocumentIds) {}
}
