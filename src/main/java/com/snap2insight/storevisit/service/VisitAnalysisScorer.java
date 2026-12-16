package com.snap2insight.storevisit.service;

import org.springframework.stereotype.Component;

/**
 * Deterministic stub analyser (Stretch B) that computes a 0-100 compliance/completeness score.
 */
@Component
public class VisitAnalysisScorer {

    public double computeScore(int photoCount, boolean q1Answered, boolean q1IsYes) {
        double score = 40.0;
        score += Math.min(30.0, photoCount * 6.0);
        if (q1IsYes) {
            score += 30.0;
        } else if (q1Answered) {
            score += 10.0;
        }
        return score;
    }
}