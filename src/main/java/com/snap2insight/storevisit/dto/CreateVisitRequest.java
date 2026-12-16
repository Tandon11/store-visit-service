package com.snap2insight.storevisit.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record CreateVisitRequest(
        @NotNull(message = "visitId is required")
        UUID visitId,

        @NotBlank(message = "storeId is required")
        @Size(max = 64, message = "storeId must be at most 64 characters")
        String storeId,

        @NotBlank(message = "repId is required")
        @Size(max = 64, message = "repId must be at most 64 characters")
        String repId,

        @NotNull(message = "capturedAt is required")
        OffsetDateTime capturedAt,

        @NotNull(message = "photos list is required (may be empty)")
        @Valid
        List<PhotoDto> photos,

        @NotNull(message = "answers list is required (may be empty)")
        @Valid
        List<AnswerDto> answers
) {}