package com.snap2insight.storevisit.service;

import org.springframework.stereotype.Component;

/**
 * Deterministic stub analyser (Stretch B) that computes a 0-100 compliance/completeness score.
 */
@Component
public class VisitAnalysisScorer {

    /**
     * Computes a deterministic stub compliance score (0–100) for Stretch B async analysis:
     * base 40 + up to 30 for photos (6 each, capped at 5) + 30 for Q1="yes" (or 10 if Q1 answered otherwise).
     */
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