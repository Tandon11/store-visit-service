package com.snap2insight.storevisit.dto;

import java.time.LocalDate;
import java.util.List;

public record StoreDailyReportPage(
        LocalDate from,
        LocalDate to,
        String timezone,
        int page,
        int size,
        long totalElements,
        int totalPages,
        List<StoreDailyReportItem> items
) {}