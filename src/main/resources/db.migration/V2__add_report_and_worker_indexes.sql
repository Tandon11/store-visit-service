-- Covering index for date-range daily reports across all stores (enables index-only scans)
CREATE INDEX idx_visits_date_store_cover
    ON visits (visit_date, store_id)
    INCLUDE (photo_count, q1_answered, q1_is_yes);

-- Covering index for single-store daily reports
CREATE INDEX idx_visits_store_date_cover
    ON visits (store_id, visit_date)
    INCLUDE (photo_count, q1_answered, q1_is_yes);