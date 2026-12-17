package com.snap2insight.storevisit.service;

import com.snap2insight.storevisit.dto.AnswerDto;
import com.snap2insight.storevisit.dto.CreateVisitRequest;
import com.snap2insight.storevisit.dto.PhotoDto;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PayloadHashServiceTest {

    private static final String HASH_A = "a".repeat(64);
    private static final String HASH_B = "b".repeat(64);

    private final PayloadHashService hashService = new PayloadHashService();

    @Test
    void identicalPayloadsWithDifferentOrderAndOffsetProduceSameHash() {
        UUID visitId = UUID.randomUUID();

        CreateVisitRequest first = new CreateVisitRequest(
                visitId,
                "ST-1042",
                "REP-77",
                OffsetDateTime.parse("2026-11-10T09:42:00+05:30"),
                List.of(
                        new PhotoDto("p1", 1024L, HASH_A),
                        new PhotoDto("p2", 2048L, HASH_B)
                ),
                List.of(
                        new AnswerDto("Q1", "yes"),
                        new AnswerDto("Q2", "clean")
                )
        );

        CreateVisitRequest reorderedAndUtc = new CreateVisitRequest(
                visitId,
                "ST-1042",
                "REP-77",
                OffsetDateTime.parse("2026-11-10T04:12:00Z"),
                List.of(
                        new PhotoDto("p2", 2048L, HASH_B.toUpperCase()),
                        new PhotoDto("p1", 1024L, HASH_A)
                ),
                List.of(
                        new AnswerDto("Q2", "clean"),
                        new AnswerDto("Q1", "yes")
                )
        );

        assertThat(hashService.computeHash(first))
                .isEqualTo(hashService.computeHash(reorderedAndUtc));
    }

    @Test
    void changingAnySemanticFieldProducesDifferentHash() {
        UUID visitId = UUID.randomUUID();
        CreateVisitRequest base = new CreateVisitRequest(
                visitId,
                "ST-1042",
                "REP-77",
                OffsetDateTime.parse("2026-11-10T09:42:00+05:30"),
                List.of(new PhotoDto("p1", 1024L, HASH_A)),
                List.of(new AnswerDto("Q1", "yes"))
        );

        CreateVisitRequest modifiedAnswer = new CreateVisitRequest(
                visitId,
                "ST-1042",
                "REP-77",
                OffsetDateTime.parse("2026-11-10T09:42:00+05:30"),
                List.of(new PhotoDto("p1", 1024L, HASH_A)),
                List.of(new AnswerDto("Q1", "no"))
        );

        assertThat(hashService.computeHash(base))
                .isNotEqualTo(hashService.computeHash(modifiedAnswer));
    }
}
