package com.snap2insight.storevisit.service;

import com.snap2insight.storevisit.dto.AnswerDto;
import com.snap2insight.storevisit.dto.CreateVisitRequest;
import com.snap2insight.storevisit.dto.PhotoDto;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Computes a deterministic SHA-256 digest of a visit submission so that retries
 * with reordered photo/answer arrays or equivalent timezone offsets hash identically,
 * while any semantic payload difference produces a different digest.
 */
@Component
public class PayloadHashService {

    public String computeHash(CreateVisitRequest request) {
        StringBuilder canonical = new StringBuilder(256);
        appendField(canonical, request.visitId().toString().toLowerCase(Locale.ROOT));
        appendField(canonical, request.storeId());
        appendField(canonical, request.repId());
        appendField(canonical, request.capturedAt().toInstant().toString());

        canonical.append("|photos:");
        request.photos().stream()
                .sorted(Comparator.comparing(PhotoDto::photoId))
                .forEach(p -> {
                    appendField(canonical, p.photoId());
                    appendField(canonical, String.valueOf(p.sizeBytes()));
                    appendField(canonical, p.sha256().toLowerCase(Locale.ROOT));
                });

        canonical.append("|answers:");
        request.answers().stream()
                .sorted(Comparator.comparing(AnswerDto::questionId))
                .forEach(a -> {
                    appendField(canonical, a.questionId());
                    appendField(canonical, a.value());
                });

        return sha256Hex(canonical.toString());
    }

    /**
     * Appends a length-prefixed field ("<len>:<value>;") to the canonical string
     * to prevent boundary collisions between adjacent field values.
     */
    private void appendField(StringBuilder sb, String value) {
        sb.append(value.length()).append(':').append(value).append(';');
    }

    /**
     * Returns the lowercase hex-encoded SHA-256 digest of the given UTF-8 string.
     */
    private String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }
}