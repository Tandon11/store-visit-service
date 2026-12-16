package com.snap2insight.storevisit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AnswerDto(
        @NotBlank(message = "questionId is required")
        @Size(max = 64, message = "questionId must be at most 64 characters")
        String questionId,

        @NotBlank(message = "value is required")
        @Size(max = 1024, message = "value must be at most 1024 characters")
        String value
) {}