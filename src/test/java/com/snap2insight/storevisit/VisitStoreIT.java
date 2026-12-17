package com.snap2insight.storevisit;

import com.snap2insight.storevisit.dto.AnswerDto;
import com.snap2insight.storevisit.dto.CreateVisitRequest;
import com.snap2insight.storevisit.dto.PhotoDto;
import com.snap2insight.storevisit.dto.StoreDailyReportPage;
import com.snap2insight.storevisit.dto.VisitResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers
@TestPropertySource(properties = {
        "app.auth.api-key=integration-test-key",
        "app.worker.enabled=false"
})
class VisitStoreIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final String API_KEY = "integration-test-key";
    private static final String SHA_1 = "1".repeat(64);
    private static final String SHA_2 = "2".repeat(64);

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.execute("TRUNCATE TABLE visit_analysis_jobs, visit_photos, visit_answers, visits");
    }

    @Test
    void concurrentIdenticalSubmissionsCreateExactlyOneVisit() throws Exception {
        UUID visitId = UUID.randomUUID();
        CreateVisitRequest payload = new CreateVisitRequest(
                visitId,
                "ST-1042",
                "REP-77",
                OffsetDateTime.parse("2026-11-10T09:42:00+05:30"),
                List.of(
                        new PhotoDto("photo-1", 2483011L, SHA_1),
                        new PhotoDto("photo-2", 1200000L, SHA_2)
                ),
                List.of(
                        new AnswerDto("Q1", "yes"),
                        new AnswerDto("Q2", "shelf-full")
                )
        );

        int concurrency = 8;
        CyclicBarrier startBarrier = new CyclicBarrier(concurrency);
        ExecutorService executor = Executors.newFixedThreadPool(concurrency);

        try {
            List<Callable<ResponseEntity<VisitResponse>>> tasks = new ArrayList<>();
            for (int i = 0; i < concurrency; i++) {
                tasks.add(() -> {
                    startBarrier.await();
                    return restTemplate.exchange(
                            "/visits",
                            HttpMethod.POST,
                            new HttpEntity<>(payload, authHeaders()),
                            VisitResponse.class
                    );
                });
            }

            List<Future<ResponseEntity<VisitResponse>>> futures = executor.invokeAll(tasks);
            int createdCount = 0;
            int okCount = 0;
            for (Future<ResponseEntity<VisitResponse>> future : futures) {
                ResponseEntity<VisitResponse> response = future.get();
                if (response.getStatusCode() == HttpStatus.CREATED) {
                    createdCount++;
                } else if (response.getStatusCode() == HttpStatus.OK) {
                    okCount++;
                } else {
                    throw new AssertionError("Unexpected status: " + response.getStatusCode());
                }
                assertThat(response.getBody()).isNotNull();
                assertThat(response.getBody().visitId()).isEqualTo(visitId);
            }

            assertThat(createdCount).isEqualTo(1);
            assertThat(okCount).isEqualTo(concurrency - 1);
        } finally {
            executor.shutdownNow();
        }

        Integer visitRows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM visits WHERE visit_id = ?", Integer.class, visitId);
        Integer photoRows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM visit_photos WHERE visit_id = ?", Integer.class, visitId);
        Integer answerRows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM visit_answers WHERE visit_id = ?", Integer.class, visitId);

        assertThat(visitRows).isEqualTo(1);
        assertThat(photoRows).isEqualTo(2);
        assertThat(answerRows).isEqualTo(2);
    }

    @Test
    void sameVisitIdWithDifferentContentReturns409Conflict() {
        UUID visitId = UUID.randomUUID();
        CreateVisitRequest first = new CreateVisitRequest(
                visitId,
                "ST-1042",
                "REP-77",
                OffsetDateTime.parse("2026-11-10T09:42:00+05:30"),
                List.of(new PhotoDto("p1", 1000L, SHA_1)),
                List.of(new AnswerDto("Q1", "yes"))
        );

        ResponseEntity<VisitResponse> created = restTemplate.exchange(
                "/visits", HttpMethod.POST, new HttpEntity<>(first, authHeaders()), VisitResponse.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        CreateVisitRequest mutated = new CreateVisitRequest(
                visitId,
                "ST-1042",
                "REP-77",
                OffsetDateTime.parse("2026-11-10T09:42:00+05:30"),
                List.of(new PhotoDto("p1", 1000L, SHA_1)),
                List.of(new AnswerDto("Q1", "no"))
        );

        ResponseEntity<ProblemDetail> conflict = restTemplate.exchange(
                "/visits", HttpMethod.POST, new HttpEntity<>(mutated, authHeaders()), ProblemDetail.class);
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody()).isNotNull();
        assertThat(conflict.getBody().getTitle()).isEqualTo("Idempotency Conflict");
    }

    @Test
    void storeDailyReportAggregatesByUtcDayAndSupportsFilteringAndPagination() {
        // 2026-11-10T01:30:00+05:30 is 2026-11-09T20:00:00Z -> UTC date 2026-11-09
        submitVisit("ST-100", "2026-11-10T01:30:00+05:30", 2, "yes");
        submitVisit("ST-100", "2026-11-09T14:00:00Z", 1, "no");
        submitVisit("ST-200", "2026-11-10T10:00:00Z", 3, "yes");

        ResponseEntity<StoreDailyReportPage> fullPage = restTemplate.exchange(
                "/reports/store-daily?from=2026-11-09&to=2026-11-10&page=0&size=1",
                HttpMethod.GET,
                new HttpEntity<>(authHeaders()),
                StoreDailyReportPage.class
        );

        assertThat(fullPage.getStatusCode()).isEqualTo(HttpStatus.OK);
        StoreDailyReportPage body = fullPage.getBody();
        assertThat(body).isNotNull();
        assertThat(body.timezone()).isEqualTo("UTC");
        assertThat(body.totalElements()).isEqualTo(2);
        assertThat(body.totalPages()).isEqualTo(2);
        assertThat(body.items()).hasSize(1);
        assertThat(body.items().getFirst().storeId()).isEqualTo("ST-100");
        assertThat(body.items().getFirst().date().toString()).isEqualTo("2026-11-09");
        assertThat(body.items().getFirst().visitCount()).isEqualTo(2);
        assertThat(body.items().getFirst().photoCount()).isEqualTo(3);
        assertThat(body.items().getFirst().q1YesShare()).isEqualTo(0.5);

        ResponseEntity<StoreDailyReportPage> filtered = restTemplate.exchange(
                "/reports/store-daily?from=2026-11-09&to=2026-11-10&storeId=ST-200",
                HttpMethod.GET,
                new HttpEntity<>(authHeaders()),
                StoreDailyReportPage.class
        );
        assertThat(filtered.getBody()).isNotNull();
        assertThat(filtered.getBody().items()).hasSize(1);
        assertThat(filtered.getBody().items().getFirst().q1YesShare()).isEqualTo(1.0);
    }

    private void submitVisit(String storeId, String capturedAtIso, int numPhotos, String q1Value) {
        UUID visitId = UUID.randomUUID();
        List<PhotoDto> photos = new ArrayList<>();
        for (int i = 0; i < numPhotos; i++) {
            photos.add(new PhotoDto("p-" + i, 500_000L + i, SHA_1));
        }
        CreateVisitRequest req = new CreateVisitRequest(
                visitId,
                storeId,
                "REP-1",
                OffsetDateTime.parse(capturedAtIso),
                photos,
                List.of(new AnswerDto("Q1", q1Value))
        );
        ResponseEntity<VisitResponse> resp = restTemplate.exchange(
                "/visits", HttpMethod.POST, new HttpEntity<>(req, authHeaders()), VisitResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private HttpHeaders authHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-API-Key", API_KEY);
        return headers;
    }
}
