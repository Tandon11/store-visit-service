package com.snap2insight.storevisit.controller;


import com.snap2insight.storevisit.dto.CreateVisitRequest;
import com.snap2insight.storevisit.dto.VisitResponse;
import com.snap2insight.storevisit.service.VisitService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/visits")
public class VisitController {

    @Value("${app.auth.api-key}")
    private String apiKey;

    private final VisitService visitService;

    public VisitController(VisitService visitService) {
        this.visitService = visitService;
    }

    @PostMapping
    public ResponseEntity<VisitResponse> createVisit(
            @RequestHeader("X-API-Key") String key,
            @Valid @RequestBody CreateVisitRequest request) {

        System.out.println(">>> AUTH CHECK: expected=[" + apiKey + "] got=[" + key + "]");
        if (!apiKey.equals(key)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        VisitService.CreateVisitResult result = visitService.submitVisit(request);
        if (result.created()) {
            return ResponseEntity
                    .created(URI.create("/visits/" + result.visit().visitId()))
                    .body(result.visit());
        }
        return ResponseEntity.ok(result.visit());
    }

    @GetMapping("/{visitId}")
    public ResponseEntity<VisitResponse> getVisit(
            @RequestHeader("X-API-Key") String key,
            @PathVariable UUID visitId) {

        if (!apiKey.equals(key)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok(visitService.getVisit(visitId));
    }
}