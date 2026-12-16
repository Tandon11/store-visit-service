package com.snap2insight.storevisit.exception;

import java.util.UUID;

public class VisitConflictException extends RuntimeException {
    public VisitConflictException(UUID visitId) {
        super("Visit " + visitId + " already exists with different content.");
    }
}