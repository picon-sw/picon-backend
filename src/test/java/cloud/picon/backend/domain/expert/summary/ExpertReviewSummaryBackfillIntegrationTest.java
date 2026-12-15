package cloud.picon.backend.domain.expert.summary;

import cloud.picon.backend.domain.review.service.ReviewRegistered;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:review-summary-backfill;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;NON_KEYWORDS=MEMBER",
        "app.claude.review-summary.refresh-enabled=true",
        "app.claude.review-summary.backfill-enabled=true"
})
@ActiveProfiles("test")
class ExpertReviewSummaryBackfillIntegrationTest {

    private static final long REQUESTER = 1000;
    private static final LocalDateTime BASE = LocalDateTime.of(2025, 1, 1, 0, 0);

    @Autowired JdbcTemplate jdbc;
    @Autowired ExpertReviewSummaryBackfill backfill;
    @Autowired ExpertReviewSummaryRefresh refresh;
    @MockitoBean ReviewSummaryService claude;
    @MockitoBean(name = "reviewSummaryRefreshExecutor") ThreadPoolTaskExecutor refreshExecutor;
    @MockitoBean(name = "reviewSummaryBackfillExecutor") TaskExecutor backfillExecutor;

    private int nextReviewId;

    @BeforeEach
    void setUp() {
        for (String table : List.of("review", "reservation", "proposal", "`request`", "expert", "member")) {
            jdbc.execute("DELETE FROM " + table);
        }
        nextReviewId = 1;
        jdbc.update("""
                INSERT INTO member(member_id,nickname,created_at,updated_at)
                VALUES (?,'Requester',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                """, REQUESTER);
        clearInvocations(backfillExecutor);
    }

    @Test
    void reachesLaterExpertsAcrossPagesWhenEarlierExpertsFail() {
        for (long id = 1; id <= 105; id++) {
            seedExpert(id, null, 3);
        }
        when(claude.summarize(anyList())).thenAnswer(invocation -> {
            List<String> bodies = invocation.getArgument(0);
            long expertId = Long.parseLong(bodies.getFirst().split("-")[0].substring(1));
            if (expertId <= 5) {
                throw new ReviewSummaryException(ReviewSummaryException.Kind.TIMEOUT, "Test timeout");
            }
            return expertId <= 10
                    ? new ReviewSummaryResult("fail", "")
                    : new ReviewSummaryResult("ok", "Summary " + expertId);
        });

        backfill.backfill();

        verify(claude, times(105)).summarize(anyList());
        assertThat(summary(1)).isNull();
        assertThat(summary(10)).isNull();
        assertThat(summary(11)).isEqualTo("Summary 11");
        assertThat(summary(100)).isEqualTo("Summary 100");
        assertThat(summary(101)).isEqualTo("Summary 101");
        assertThat(summary(105)).isEqualTo("Summary 105");
    }

    @Test
    void skipsExpertsWithSummaryOrTooFewReviews() {
        seedExpert(1, null, 3);
        seedExpert(2, "Existing summary", 3);
        seedExpert(3, null, 2);
        when(claude.summarize(anyList())).thenReturn(new ReviewSummaryResult("ok", "Backfilled."));

        backfill.backfill();

        verify(claude).summarize(List.of("E1-3", "E1-2", "E1-1"));
        verifyNoMoreInteractions(claude);
        assertThat(summary(1)).isEqualTo("Backfilled.");
        assertThat(summary(2)).isEqualTo("Existing summary");
        assertThat(summary(3)).isNull();
    }

    @Test
    void runsBackfillInlineWhenPendingRegistrationIsRejected() throws Exception {
        seedExpert(1, null, 3);
        when(claude.summarize(anyList())).thenReturn(new ReviewSummaryResult("ok", "Inline summary."));
        var submitting = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(invocation -> {
            submitting.countDown();
            release.await(5, TimeUnit.SECONDS);
            throw new RejectedExecutionException("Test full queue");
        }).when(refreshExecutor).execute(any(Runnable.class));

        var registration = CompletableFuture.runAsync(() -> refresh.afterRegistration(new ReviewRegistered(1)));
        assertThat(submitting.await(5, TimeUnit.SECONDS)).isTrue();
        var backfillRun = CompletableFuture.runAsync(() -> refresh.refreshNow(1));
        Thread.sleep(100);
        assertThat(backfillRun).isNotDone();
        release.countDown();

        registration.get(5, TimeUnit.SECONDS);
        backfillRun.get(5, TimeUnit.SECONDS);
        verify(claude).summarize(List.of("E1-3", "E1-2", "E1-1"));
        assertThat(summary(1)).isEqualTo("Inline summary.");
    }

    @Test
    void coalescesBackfillIntoAcceptedRegistrationJob() {
        seedExpert(1, null, 3);
        var jobs = new ArrayDeque<Runnable>();
        doAnswer(invocation -> {
            jobs.add(invocation.getArgument(0));
            return null;
        }).when(refreshExecutor).execute(any(Runnable.class));
        when(claude.summarize(anyList())).thenReturn(new ReviewSummaryResult("ok", "Queued summary."));

        refresh.afterRegistration(new ReviewRegistered(1));
        refresh.refreshNow(1);

        verifyNoInteractions(claude);
        assertThat(jobs).hasSize(1);
        jobs.remove().run();
        verify(claude).summarize(List.of("E1-3", "E1-2", "E1-1"));
        assertThat(jobs).isEmpty();
        assertThat(summary(1)).isEqualTo("Queued summary.");
    }

    @Test
    void startRunsBackfillOnTheBackfillExecutor() {
        backfill.start();

        verify(backfillExecutor).execute(any(Runnable.class));
        verifyNoInteractions(refreshExecutor);
    }

    private String summary(long expertId) {
        return jdbc.queryForObject("SELECT review_summary FROM expert WHERE member_id = ?", String.class, expertId);
    }

    private void seedExpert(long id, String summary, int reviews) {
        jdbc.update("""
                INSERT INTO member(member_id,nickname,created_at,updated_at)
                VALUES (?,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                """, id, "Expert " + id);
        jdbc.update("""
                INSERT INTO expert(member_id, career_years, avg_rating, review_count, review_summary,
                                   review_summary_count, review_summary_updated_at, created_at, updated_at)
                VALUES (?,0,4,?,?,0,NULL,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)
                """, id, reviews, summary);
        for (int i = 1; i <= reviews; i++) {
            seedReview(id, "E" + id + "-" + i);
        }
    }

    private void seedReview(long expertId, String body) {
        int id = nextReviewId++;
        jdbc.update("""
                INSERT INTO `request` (request_id, member_id, service_type, title, created_at, updated_at)
                VALUES (?, ?, 'SHOOTING', 'Portrait', ?, ?)
                """, id, REQUESTER, BASE, BASE);
        jdbc.update("""
                INSERT INTO proposal (proposal_id, request_id, member_id, price, created_at, updated_at)
                VALUES (?, ?, ?, 10000, ?, ?)
                """, id, id, expertId, BASE, BASE);
        jdbc.update("""
                INSERT INTO reservation (reservation_id, proposal_id, reservation_date, reservation_time,
                                         status, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'COMPLETED', ?, ?)
                """, id, id, BASE.toLocalDate(), BASE.toLocalTime(), BASE, BASE);
        var time = BASE.plusSeconds(id);
        jdbc.update("""
                INSERT INTO review(reservation_id,rating,review_content,created_at,updated_at)
                VALUES (?,4,?,?,?)
                """, id, body, time, time);
    }
}
