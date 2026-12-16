package com.snap2insight.storevisit.controller;


import com.snap2insight.storevisit.dto.CreateVisitRequest;
import com.snap2insight.storevisit.dto.VisitResponse;
import com.snap2insight.storevisit.service.VisitService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/visits")
public class VisitController {

    private final VisitService visitService;

    public VisitController(VisitService visitService) {
        this.visitService = visitService;
    }

    @PostMapping
    public ResponseEntity<VisitResponse> createVisit(@Valid @RequestBody CreateVisitRequest request) {
        VisitService.CreateVisitResult result = visitService.submitVisit(request);
        if (result.created()) {
            return ResponseEntity
                    .created(URI.create("/visits/" + result.visit().visitId()))
                    .body(result.visit());
        }
        return ResponseEntity.ok(result.visit());
    }

    @GetMapping("/{visitId}")
    public ResponseEntity<VisitResponse> getVisit(@PathVariable UUID visitId) {
        return ResponseEntity.ok(visitService.getVisit(visitId));
    }
}