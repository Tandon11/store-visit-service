package com.snap2insight.storevisit.service;

import com.snap2insight.storevisit.dto.StoreDailyReportItem;
import com.snap2insight.storevisit.dto.StoreDailyReportPage;
import com.snap2insight.storevisit.exception.InvalidRequestException;
import com.snap2insight.storevisit.repository.ReportRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
public class ReportService {

    public static final String REPORT_TIMEZONE = "UTC";
    private static final int MAX_PAGE_SIZE = 500;

    private final ReportRepository reportRepository;

    public ReportService(ReportRepository reportRepository) {
        this.reportRepository = reportRepository;
    }

    /**
     * Validates date range and pagination bounds, then returns per-store, per-UTC-day
     * aggregates (visit count, photo count, and Q1 "yes" share). Skips the data query
     * when the requested offset is beyond totalElements.
     */
    @Transactional(readOnly = true)
    public StoreDailyReportPage getStoreDailyReport(
            LocalDate from,
            LocalDate to,
            String storeId,
            int page,
            int size
    ) {
        if (from.isAfter(to)) {
            throw new InvalidRequestException("'from' date must be on or before 'to' date.");
        }
        if (page < 0) {
            throw new InvalidRequestException("'page' must be >= 0.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidRequestException("'size' must be between 1 and " + MAX_PAGE_SIZE + ".");
        }

        long totalElements = reportRepository.countStoreDailyGroups(from, to, storeId);
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        long offset = (long) page * size;

        List<StoreDailyReportItem> items = offset < totalElements
                ? reportRepository.findStoreDailyReport(from, to, storeId, size, offset)
                : List.of();

        return new StoreDailyReportPage(
                from,
                to,
                REPORT_TIMEZONE,
                page,
                size,
                totalElements,
                totalPages,
                items
        );
    }
}

