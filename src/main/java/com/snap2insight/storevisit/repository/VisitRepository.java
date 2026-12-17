package com.snap2insight.storevisit.repository;

import com.snap2insight.storevisit.dto.AnswerDto;
import com.snap2insight.storevisit.dto.PhotoDto;
import com.snap2insight.storevisit.dto.VisitResponse;
import com.snap2insight.storevisit.model.VisitStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class VisitRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public VisitRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Atomically inserts a visit row if visit_id does not already exist.
     * Under concurrent identical requests, PostgreSQL blocks the second transaction on
     * the primary key index until the first commits or rolls back, eliminating race conditions.
     *
     * @return true if this call inserted the row; false if a row with the same visit_id already existed
     */
    public boolean insertVisitIfAbsent(
            UUID visitId,
            String storeId,
            String repId,
            OffsetDateTime capturedAt,
            LocalDate visitDate,
            String payloadSha256,
            int photoCount,
            boolean q1Answered,
            boolean q1IsYes
    ) {
        String sql = """
                INSERT INTO visits (
                    visit_id, store_id, rep_id, captured_at, visit_date,
                    payload_sha256, photo_count, q1_answered, q1_is_yes, status
                ) VALUES (
                    :visitId, :storeId, :repId, :capturedAt, :visitDate,
                    :payloadSha256, :photoCount, :q1Answered, :q1IsYes, 'RECEIVED'
                )
                ON CONFLICT (visit_id) DO NOTHING
                """;
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("visitId", visitId)
                .addValue("storeId", storeId)
                .addValue("repId", repId)
                .addValue("capturedAt", capturedAt)
                .addValue("visitDate", visitDate)
                .addValue("payloadSha256", payloadSha256)
                .addValue("photoCount", photoCount)
                .addValue("q1Answered", q1Answered)
                .addValue("q1IsYes", q1IsYes);

        return jdbc.update(sql, params) == 1;
    }

    /**
     * Batch-inserts photo metadata rows for a newly accepted visit (lowercasing sha256).
     * No-op if the photos list is empty.
     */
    public void insertPhotos(UUID visitId, List<PhotoDto> photos) {
        if (photos.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO visit_photos (visit_id, photo_id, size_bytes, sha256)
                VALUES (:visitId, :photoId, :sizeBytes, :sha256)
                """;
        MapSqlParameterSource[] batch = photos.stream()
                .map(p -> new MapSqlParameterSource()
                        .addValue("visitId", visitId)
                        .addValue("photoId", p.photoId())
                        .addValue("sizeBytes", p.sizeBytes())
                        .addValue("sha256", p.sha256().toLowerCase(Locale.ROOT)))
                .toArray(MapSqlParameterSource[]::new);
        jdbc.batchUpdate(sql, batch);
    }

    /**
     * Batch-inserts answer rows for a newly accepted visit.
     * No-op if the answers list is empty.
     */
    public void insertAnswers(UUID visitId, List<AnswerDto> answers) {
        if (answers.isEmpty()) {
            return;
        }
        String sql = """
                INSERT INTO visit_answers (visit_id, question_id, answer_value)
                VALUES (:visitId, :questionId, :answerValue)
                """;
        MapSqlParameterSource[] batch = answers.stream()
                .map(a -> new MapSqlParameterSource()
                        .addValue("visitId", visitId)
                        .addValue("questionId", a.questionId())
                        .addValue("answerValue", a.value()))
                .toArray(MapSqlParameterSource[]::new);
        jdbc.batchUpdate(sql, batch);
    }

    /**
     * Inserts a PENDING job into visit_analysis_jobs in the same transaction as the visit
     * (Transactional Outbox pattern), ignoring duplicates via ON CONFLICT DO NOTHING.
     */
    public void enqueueAnalysisJob(UUID visitId) {
        String sql = """
                INSERT INTO visit_analysis_jobs (visit_id, status)
                VALUES (:visitId, 'PENDING')
                ON CONFLICT (visit_id) DO NOTHING
                """;
        jdbc.update(sql, Map.of("visitId", visitId));
    }

    /**
     * Returns the stored canonical payload SHA-256 hash for an existing visit,
     * used on insert conflict to distinguish idempotent replays (200) from mismatches (409).
     */
    public Optional<String> findPayloadHashById(UUID visitId) {
        String sql = "SELECT payload_sha256 FROM visits WHERE visit_id = :visitId";
        List<String> results = jdbc.query(
                sql,
                Map.of("visitId", visitId),
                (rs, rowNum) -> rs.getString("payload_sha256")
        );
        return results.stream().findFirst();
    }

    /**
     * Loads a visit header along with its photos and answers using three separate queries
     * (ordered by photo_id and question_id) to avoid join row multiplication.
     */
    public Optional<VisitResponse> findVisitById(UUID visitId) {
        String visitSql = """
                SELECT visit_id, store_id, rep_id, captured_at, status, analysis_score, analysed_at
                FROM visits
                WHERE visit_id = :visitId
                """;
        List<VisitHeader> headers = jdbc.query(visitSql, Map.of("visitId", visitId), (rs, rowNum) -> {
            Object rawScore = rs.getObject("analysis_score");
            Double score = rawScore != null ? ((Number) rawScore).doubleValue() : null;
            return new VisitHeader(
                    rs.getObject("visit_id", UUID.class),
                    rs.getString("store_id"),
                    rs.getString("rep_id"),
                    rs.getObject("captured_at", OffsetDateTime.class),
                    VisitStatus.valueOf(rs.getString("status")),
                    score,
                    rs.getObject("analysed_at", OffsetDateTime.class)
            );
        });

        if (headers.isEmpty()) {
            return Optional.empty();
        }
        VisitHeader header = headers.getFirst();

        List<PhotoDto> photos = jdbc.query(
                "SELECT photo_id, size_bytes, sha256 FROM visit_photos WHERE visit_id = :visitId ORDER BY photo_id",
                Map.of("visitId", visitId),
                (rs, rowNum) -> new PhotoDto(
                        rs.getString("photo_id"),
                        rs.getLong("size_bytes"),
                        rs.getString("sha256")
                )
        );

        List<AnswerDto> answers = jdbc.query(
                "SELECT question_id, answer_value FROM visit_answers WHERE visit_id = :visitId ORDER BY question_id",
                Map.of("visitId", visitId),
                (rs, rowNum) -> new AnswerDto(
                        rs.getString("question_id"),
                        rs.getString("answer_value")
                )
        );

        return Optional.of(new VisitResponse(
                header.visitId(),
                header.storeId(),
                header.repId(),
                header.capturedAt(),
                photos,
                answers,
                header.status(),
                header.analysisScore(),
                header.analysedAt()
        ));
    }

    /**
     * Claims up to batchSize oldest PENDING analysis jobs using FOR UPDATE OF j SKIP LOCKED
     * so concurrent workers never double-process and crashed transactions revert to PENDING.
     */
    public List<PendingAnalysisJob> lockPendingJobs(int batchSize) {
        String sql = """
                SELECT v.visit_id, v.photo_count, v.q1_answered, v.q1_is_yes
                FROM visit_analysis_jobs j
                JOIN visits v ON v.visit_id = j.visit_id
                WHERE j.status = 'PENDING'
                ORDER BY j.created_at ASC
                FOR UPDATE OF j SKIP LOCKED
                LIMIT :batchSize
                """;
        return jdbc.query(sql, Map.of("batchSize", batchSize), (rs, rowNum) -> new PendingAnalysisJob(
                rs.getObject("visit_id", UUID.class),
                rs.getInt("photo_count"),
                rs.getBoolean("q1_answered"),
                rs.getBoolean("q1_is_yes")
        ));
    }

    /**
     * Records the analysis score/timestamp on visits (status -> ANALYSED) and marks the
     * corresponding outbox job DONE while incrementing its attempt counter.
     */
    public void markVisitAnalysed(UUID visitId, double score) {
        String updateVisitSql = """
                UPDATE visits
                SET status = 'ANALYSED',
                    analysis_score = :score,
                    analysed_at = NOW()
                WHERE visit_id = :visitId
                """;
        jdbc.update(updateVisitSql, Map.of("visitId", visitId, "score", score));

        String updateJobSql = """
                UPDATE visit_analysis_jobs
                SET status = 'DONE',
                    attempts = attempts + 1,
                    updated_at = NOW()
                WHERE visit_id = :visitId
                """;
        jdbc.update(updateJobSql, Map.of("visitId", visitId));
    }

    private record VisitHeader(
            UUID visitId,
            String storeId,
            String repId,
            OffsetDateTime capturedAt,
            VisitStatus status,
            Double analysisScore,
            OffsetDateTime analysedAt
    ) {}

    public record PendingAnalysisJob(
            UUID visitId,
            int photoCount,
            boolean q1Answered,
            boolean q1IsYes
    ) {}
}

