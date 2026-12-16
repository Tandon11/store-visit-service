package com.snap2insight.storevisit.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PhotoDto(
        @NotBlank(message = "photoId is required")
        @Size(max = 128, message = "photoId must be at most 128 characters")
        String photoId,

        @NotNull(message = "sizeBytes is required")
        @Positive(message = "sizeBytes must be greater than 0")
        Long sizeBytes,

        @NotBlank(message = "sha256 is required")
        @Pattern(regexp = "^[0-9a-fA-F]{64}$", message = "sha256 must be a 64-character hex string")
        String sha256
) {}