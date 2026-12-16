package com.snap2insight.storevisit.dto;

import java.time.LocalDate;

public record StoreDailyReportItem(
        String storeId,
        LocalDate date,
        long visitCount,
        long photoCount,
        double q1YesShare
) {}
