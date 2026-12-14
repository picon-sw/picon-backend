package cloud.picon.backend.domain.expert.summary;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:review-summary-backfill;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=MEMBER",
        "app.claude.review-summary.refresh-enabled=true",
        "app.claude.review-summary.backfill-enabled=true"
})
@ActiveProfiles("test")
class ExpertReviewSummaryBackfillIntegrationTest {

    private static final LocalDateTime PREVIOUS_UPDATE = LocalDateTime.of(2025, 1, 1, 0, 0);

    @Autowired JdbcTemplate jdbc;
    @Autowired ExpertReviewSummaryBackfill backfill;
    @MockitoBean ReviewSummaryService claude;
    @MockitoBean(name = "reviewSummaryRefreshExecutor") ThreadPoolTaskExecutor executor;

    private final ArrayDeque<Runnable> jobs = new ArrayDeque<>();

    @BeforeEach
    void setUp() {
        for (String table : List.of("review", "reservation", "proposal", "`request`", "expert", "member")) {
            jdbc.execute("DELETE FROM " + table);
        }
        jdbc.update("""
                INSERT INTO member(member_id,nickname,created_at,updated_at)
                VALUES (1,'Expert A',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),(2,'Requester',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),
                       (3,'Expert B',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),(4,'Expert C',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                """);
        jdbc.update("""
                INSERT INTO expert(member_id, career_years, avg_rating, review_count, review_summary,
                                   review_summary_count, review_summary_updated_at, created_at, updated_at)
                VALUES (1,0,4,3,NULL,0,NULL,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),
                       (3,0,4,3,'Existing summary',3,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),
                       (4,0,4,2,NULL,0,NULL,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                """, PREVIOUS_UPDATE);
        jobs.clear();
        doAnswer(invocation -> {
            jobs.add(invocation.getArgument(0));
            return null;
        }).when(executor).execute(any(Runnable.class));
    }

    @Test
    void requestsSummaryOnlyForExpertsWithoutSummaryAndEnoughReviews() {
        seedReview(1, 1, "First");
        seedReview(2, 1, "Second");
        seedReview(3, 1, "Third");
        seedReview(4, 3, "Other expert");
        seedReview(5, 4, "Too few");
        var expected = List.of("Third", "Second", "First");
        when(claude.summarize(expected)).thenReturn(new ReviewSummaryResult("ok", "Backfilled summary."));

        backfill.backfill();

        assertThat(jobs).hasSize(1);
        jobs.remove().run();
        verify(claude).summarize(expected);
        verifyNoMoreInteractions(claude);
        assertThat(summary(1)).isEqualTo("Backfilled summary.");
        assertThat(summary(3)).isEqualTo("Existing summary");
        assertThat(summary(4)).isNull();
    }

    @Test
    void requestsNothingWhenEveryEligibleExpertHasSummary() {
        jdbc.update("UPDATE expert SET review_summary = 'Done' WHERE member_id = 1");

        backfill.backfill();

        assertThat(jobs).isEmpty();
        verifyNoInteractions(claude);
    }

    private String summary(long expertId) {
        return jdbc.queryForObject("SELECT review_summary FROM expert WHERE member_id = ?", String.class, expertId);
    }

    private void seedReview(int id, int expertId, String body) {
        jdbc.update("""
                INSERT INTO `request` (request_id, member_id, service_type, title, created_at, updated_at)
                VALUES (?, 2, 'SHOOTING', 'Portrait', ?, ?)
                """, id, PREVIOUS_UPDATE, PREVIOUS_UPDATE);
        jdbc.update("""
                INSERT INTO proposal (proposal_id, request_id, member_id, price, created_at, updated_at)
                VALUES (?, ?, ?, 10000, ?, ?)
                """, id, id, expertId, PREVIOUS_UPDATE, PREVIOUS_UPDATE);
        jdbc.update("""
                INSERT INTO reservation (reservation_id, proposal_id, reservation_date, reservation_time,
                                         status, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'COMPLETED', ?, ?)
                """, id, id, PREVIOUS_UPDATE.toLocalDate(), PREVIOUS_UPDATE.toLocalTime(),
                PREVIOUS_UPDATE, PREVIOUS_UPDATE);
        var time = PREVIOUS_UPDATE.plusSeconds(id);
        jdbc.update("""
                INSERT INTO review(reservation_id,rating,review_content,created_at,updated_at)
                VALUES (?,4,?,?,?)
                """, id, body, time, time);
    }
}