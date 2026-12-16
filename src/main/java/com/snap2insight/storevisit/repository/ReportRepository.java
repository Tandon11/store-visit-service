package com.snap2insight.storevisit.repository;

import com.snap2insight.storevisit.dto.StoreDailyReportItem;
import jakarta.annotation.Nonnull;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

/*
The repository layer handles all database reads and writes using Spring's
NamedParameterJdbcTemplate (plain SQL) instead of JPA/Hibernate.
That gives direct control over PostgreSQL-specific features
(ON CONFLICT, FOR UPDATE SKIP LOCKED, covering-index scans) without ORM overhead or N+1 queries
*/
@Repository
public class ReportRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public ReportRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<StoreDailyReportItem> findStoreDailyReport(
            LocalDate from,
            LocalDate to,
            String storeId,
            int limit,
            long offset
    ) {
        // Split query paths so PostgreSQL selects the exact covering index
        // (idx_visits_store_date_cover vs idx_visits_date_store_cover) without OR-predicate overhead.
        boolean filterByStore = storeId != null && !storeId.isBlank();
        String sql = getString(filterByStore);

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("from", from)
                .addValue("to", to)
                .addValue("limit", limit)
                .addValue("offset", offset);
        if (filterByStore) {
            params.addValue("storeId", storeId);
        }

        return jdbc.query(sql, params, (rs, rowNum) -> new StoreDailyReportItem(
                rs.getString("store_id"),
                rs.getObject("visit_date", LocalDate.class),
                rs.getLong("visit_count"),
                rs.getLong("photo_count"),
                rs.getDouble("q1_yes_share")
        ));
    }

    public long countStoreDailyGroups(LocalDate from, LocalDate to, String storeId) {
        boolean filterByStore = storeId != null && !storeId.isBlank();
        String whereClause = filterByStore
                ? "WHERE store_id = :storeId AND visit_date >= :from AND visit_date <= :to"
                : "WHERE visit_date >= :from AND visit_date <= :to";

        String sql = """
                SELECT COUNT(*) FROM (
                    SELECT 1
                    FROM visits
                    """ + whereClause + """
                
                    GROUP BY store_id, visit_date
                ) grouped
                """;

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("from", from)
                .addValue("to", to);
        if (filterByStore) {
            params.addValue("storeId", storeId);
        }

        Long count = jdbc.queryForObject(sql, params, Long.class);
        return count != null ? count : 0L;
    }

    // =========================================================================================================
    //                                          HELPER METHODS
    // =========================================================================================================

    @Nonnull
    private static String getString(boolean filterByStore) {
        String whereClause = filterByStore
                ? "WHERE store_id = :storeId AND visit_date >= :from AND visit_date <= :to"
                : "WHERE visit_date >= :from AND visit_date <= :to";

        return """
                SELECT
                    store_id,
                    visit_date,
                    COUNT(*) AS visit_count,
                    COALESCE(SUM(photo_count), 0) AS photo_count,
                    ROUND(
                        COALESCE(
                            SUM(CASE WHEN q1_is_yes THEN 1 ELSE 0 END)::numeric
                            / NULLIF(SUM(CASE WHEN q1_answered THEN 1 ELSE 0 END), 0),
                            0
                        ),
                        4
                    ) AS q1_yes_share
                FROM visits
                """ + whereClause + """
              
                GROUP BY store_id, visit_date
                ORDER BY visit_date ASC, store_id ASC
                LIMIT :limit OFFSET :offset
              """;
    }
}
