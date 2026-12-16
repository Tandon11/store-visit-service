package com.snap2insight.storevisit.dto;

import com.snap2insight.storevisit.model.VisitStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record VisitResponse(
        UUID visitId,
        String storeId,
        String repId,
        OffsetDateTime capturedAt,
        List<PhotoDto> photos,
        List<AnswerDto> answers,
        VisitStatus status,
        Double analysisScore,
        OffsetDateTime analysedAt
) {}