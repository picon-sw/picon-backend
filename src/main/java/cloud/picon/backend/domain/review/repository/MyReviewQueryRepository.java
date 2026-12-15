package cloud.picon.backend.domain.review.repository;

import cloud.picon.backend.domain.request.entity.enums.RequestServiceType;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class MyReviewQueryRepository {
    private final NamedParameterJdbcTemplate jdbc;

    // 마이페이지 countByRequesterMemberId와 동일하게 의뢰자를 작성자로 판단한다.
    private static final String REVIEW_JOINS = """
            FROM review v
            JOIN reservation r ON r.reservation_id = v.reservation_id
            JOIN proposal p ON p.proposal_id = r.proposal_id
            JOIN `request` q ON q.request_id = p.request_id
            """;

    public record ReviewRow(long reviewId, long expertId, String expertNickname, String imageKey,
                            long reservationId, long requestId, RequestServiceType serviceType, int rating,
                            String reviewTags, String reviewContent, LocalDateTime createdAt) {}

    public Optional<Long> countForMember(long memberId) {
        // 회원이 없으면 결과 행이 없고 작성한 리뷰만 없으면 0이다.
        String sql = "SELECT (SELECT COUNT(*) " + REVIEW_JOINS + """
                WHERE q.member_id = author.member_id)
                FROM member author WHERE author.member_id = :memberId
                """;
        return jdbc.query(sql, Map.of("memberId", memberId), (rs, i) -> rs.getLong(1)).stream().findFirst();
    }

    public List<ReviewRow> find(long memberId, int page, int size) {
        String sql = """
                SELECT v.review_id, p.member_id AS expert_id, m.nickname, m.profile_image,
                       r.reservation_id, q.request_id, q.service_type, v.rating,
                       v.review_tags, v.review_content, v.created_at
                """ + REVIEW_JOINS + """
                LEFT JOIN expert e ON e.member_id = p.member_id
                LEFT JOIN member m ON m.member_id = e.member_id
                WHERE q.member_id = :memberId
                ORDER BY v.created_at DESC, v.review_id DESC
                LIMIT :size OFFSET :offset
                """;
        return jdbc.query(sql, Map.of("memberId", memberId, "size", size, "offset", (long) page * size),
                (rs, i) -> new ReviewRow(rs.getLong("review_id"), rs.getLong("expert_id"),
                        rs.getString("nickname"), rs.getString("profile_image"),
                        rs.getLong("reservation_id"), rs.getLong("request_id"),
                        RequestServiceType.valueOf(rs.getString("service_type")), rs.getInt("rating"),
                        rs.getString("review_tags"), rs.getString("review_content"),
                        rs.getObject("created_at", LocalDateTime.class)));
    }
}
