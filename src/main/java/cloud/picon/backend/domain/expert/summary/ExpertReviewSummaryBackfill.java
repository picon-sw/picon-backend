package cloud.picon.backend.domain.expert.summary;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.TaskExecutor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

// 리뷰 등록 이벤트 없이 들어간 기존 리뷰의 요약을 서버 시작 시 한 번 생성한다.
@Component
@Slf4j
@ConditionalOnProperty(prefix = "app.claude.review-summary",
        name = {"refresh-enabled", "backfill-enabled"}, havingValue = "true")
class ExpertReviewSummaryBackfill {

    private static final int PAGE_SIZE = 100;

    private final NamedParameterJdbcTemplate jdbc;
    private final ExpertReviewSummaryRefresh refresh;
    private final TaskExecutor executor;

    ExpertReviewSummaryBackfill(NamedParameterJdbcTemplate jdbc, ExpertReviewSummaryRefresh refresh,
                                @Qualifier("reviewSummaryBackfillExecutor") TaskExecutor executor) {
        this.jdbc = jdbc;
        this.refresh = refresh;
        this.executor = executor;
    }

    // 서버 시작과 헬스체크를 막지 않도록 별도 스레드에서 실행한다.
    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        executor.execute(() -> {
            try {
                backfill();
            } catch (RuntimeException e) {
                log.warn("Review summary backfill failed, type={}", e.getClass().getSimpleName());
            }
        });
    }

    // 한 명씩 차례로 처리해 요약 작업 큐를 쓰지 않고, 실패한 작가가 있어도 다음 작가로 넘어간다.
    void backfill() {
        long lastId = 0;
        int processed = 0;
        while (true) {
            List<Long> expertIds = jdbc.queryForList("""
                    SELECT member_id FROM expert
                    WHERE review_summary IS NULL AND review_count >= :minReviews AND member_id > :lastId
                    ORDER BY member_id
                    LIMIT :size
                    """, Map.of("minReviews", ExpertReviewSummaryRefresh.MIN_REVIEWS,
                    "lastId", lastId, "size", PAGE_SIZE), Long.class);
            for (long expertId : expertIds) {
                refresh.refreshNow(expertId);
                processed++;
            }
            if (expertIds.size() < PAGE_SIZE) {
                break;
            }
            lastId = expertIds.getLast();
        }
        log.info("Review summary backfill processed {} experts", processed);
    }
}