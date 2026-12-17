package com.snap2insight.storevisit.service;

import com.snap2insight.storevisit.dto.AnswerDto;
import com.snap2insight.storevisit.dto.CreateVisitRequest;
import com.snap2insight.storevisit.dto.PhotoDto;
import com.snap2insight.storevisit.dto.VisitResponse;
import com.snap2insight.storevisit.exception.InvalidRequestException;
import com.snap2insight.storevisit.exception.VisitConflictException;
import com.snap2insight.storevisit.exception.VisitNotFoundException;
import com.snap2insight.storevisit.repository.VisitRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class VisitService {

    private final VisitRepository visitRepository;
    private final PayloadHashService payloadHashService;

    public VisitService(VisitRepository visitRepository, PayloadHashService payloadHashService) {
        this.visitRepository = visitRepository;
        this.payloadHashService = payloadHashService;
    }

    /**
     * Accepts a store visit idempotently within a single transaction.
     * Rejects duplicate photo/question IDs, inserts atomically with ON CONFLICT DO NOTHING,
     * and on conflict either returns the stored visit (200 OK) if the payload hash matches
     * or throws VisitConflictException (409 Conflict) if content differs.
     */
    @Transactional
    public CreateVisitResult submitVisit(CreateVisitRequest request) {
        validateUniqueChildren(request);

        String payloadHash = payloadHashService.computeHash(request);
        LocalDate visitDateUtc = request.capturedAt().withOffsetSameInstant(ZoneOffset.UTC).toLocalDate();

        Optional<AnswerDto> q1 = request.answers().stream()
                .filter(a -> "Q1".equals(a.questionId()))
                .findFirst();

        boolean q1Answered = q1.isPresent();
        boolean q1IsYes = q1.map(
                a -> "yes"
                        .equalsIgnoreCase(a
                                .value()
                                .trim())
                        )
                        .orElse(false);

        boolean inserted = visitRepository.insertVisitIfAbsent(
                request.visitId(),
                request.storeId(),
                request.repId(),
                request.capturedAt(),
                visitDateUtc,
                payloadHash,
                request.photos().size(),
                q1Answered,
                q1IsYes
        );

        if (inserted) {
            visitRepository.insertPhotos(request.visitId(), request.photos());
            visitRepository.insertAnswers(request.visitId(), request.answers());
            visitRepository.enqueueAnalysisJob(request.visitId());
            VisitResponse created = visitRepository.findVisitById(request.visitId())
                    .orElseThrow(() -> new IllegalStateException("Inserted visit not found: " + request.visitId()));
            return new CreateVisitResult(true, created);
        }

        String existingHash = visitRepository.findPayloadHashById(request.visitId())
                .orElseThrow(() -> new IllegalStateException("Conflicting visit disappeared: " + request.visitId()));

        if (!existingHash.equals(payloadHash)) {
            throw new VisitConflictException(request.visitId());
        }

        VisitResponse existing = visitRepository.findVisitById(request.visitId())
                .orElseThrow(() -> new VisitNotFoundException(request.visitId()));
        return new CreateVisitResult(false, existing);
    }

    /**
     * Fetches a stored visit by ID along with its photos, answers, and analysis status.
     * Throws VisitNotFoundException (404) if no matching visit exists.
     */
    @Transactional(readOnly = true)
    public VisitResponse getVisit(UUID visitId) {
        return visitRepository.findVisitById(visitId)
                .orElseThrow(() -> new VisitNotFoundException(visitId));
    }

    /**
     * Ensures photoId values are unique within photos and questionId values are unique
     * within answers, failing fast with InvalidRequestException (400) before DB writes.
     */
    private void validateUniqueChildren(CreateVisitRequest request) {
        Set<String> photoIds = new HashSet<>();
        for (PhotoDto photo : request.photos()) {
            if (!photoIds.add(photo.photoId())) {
                throw new InvalidRequestException("Duplicate photoId in visit payload: " + photo.photoId());
            }
        }
        Set<String> questionIds = new HashSet<>();
        for (AnswerDto answer : request.answers()) {
            if (!questionIds.add(answer.questionId())) {
                throw new InvalidRequestException("Duplicate questionId in visit payload: " + answer.questionId());
            }
        }
    }

    public record CreateVisitResult(boolean created, VisitResponse visit) {}
}