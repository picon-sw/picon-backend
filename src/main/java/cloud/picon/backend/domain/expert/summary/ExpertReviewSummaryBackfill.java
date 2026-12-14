package cloud.picon.backend.domain.expert.summary;

import cloud.picon.backend.domain.review.service.ReviewRegistered;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

// 리뷰 등록 이벤트 없이 들어간 기존 리뷰의 요약을 서버 시작 시 한 번 요청한다.
@Component
@Slf4j
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "app.claude.review-summary",
        name = {"refresh-enabled", "backfill-enabled"}, havingValue = "true")
class ExpertReviewSummaryBackfill {

    // 요약 작업 큐(32개) 안에서 처리되도록 한 번에 요청하는 작가 수를 제한한다.
    private static final int MAX_EXPERTS = 30;

    private final NamedParameterJdbcTemplate jdbc;
    private final ExpertReviewSummaryRefresh refresh;

    @EventListener(ApplicationReadyEvent.class)
    public void backfill() {
        List<Long> expertIds = jdbc.queryForList("""
                SELECT member_id FROM expert
                WHERE review_summary IS NULL AND review_count >= :minReviews
                ORDER BY member_id
                LIMIT :limit
                """, Map.of("minReviews", ExpertReviewSummaryRefresh.MIN_REVIEWS, "limit", MAX_EXPERTS), Long.class);
        expertIds.forEach(id -> refresh.afterRegistration(new ReviewRegistered(id)));
        log.info("Review summary backfill requested for {} experts", expertIds.size());
    }
}
