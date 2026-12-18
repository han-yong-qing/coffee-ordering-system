package com.coffee.ordering.dto;

import jakarta.validation.constraints.*;
import java.util.List;

public final class FeedbackDto {
    private FeedbackDto() { }
    public record CommentInput(@Min(1) @Max(5) int score, @NotBlank @Size(max=1000) String content) { }
    public record MessageInput(@NotBlank @Size(max=1000) String content) { }
    public record ReplyInput(@NotBlank @Size(max=1000) String content) { }
    public record VisibilityInput(@NotNull Boolean visible) { }
    public record ChatInput(@NotBlank @Size(max=500) String question) { }
    public record Page<T>(List<T> records, long total, int page, int size) { }
    public record ChatAnswer(String answer, String requestId) { }
}
