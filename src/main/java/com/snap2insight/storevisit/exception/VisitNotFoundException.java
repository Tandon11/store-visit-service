package com.snap2insight.storevisit.exception;

import java.util.UUID;

public class VisitNotFoundException extends RuntimeException {
    public VisitNotFoundException(UUID visitId) {
        super("Visit not found: " + visitId);
    }
}
