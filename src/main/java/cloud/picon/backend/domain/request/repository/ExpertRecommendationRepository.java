package cloud.picon.backend.domain.request.repository;

import cloud.picon.backend.domain.edititem.EditItem;
import cloud.picon.backend.domain.expert.entity.Specialty;
import cloud.picon.backend.domain.expert.repository.ExpertVisibility;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ExpertRecommendationRepository {

    public static final int LIMIT = 20;
    private static final int PORTFOLIO_IMAGES = 3;

    // 전문가 검색과 같은 노출 기준에, 요청 유형의 분야를 제공하고 본인이 아닌 전문가
    private static final String CANDIDATES = """
            FROM expert e
            JOIN member m ON m.member_id = e.member_id
            JOIN expert_specialty es ON es.member_id = e.member_id AND es.name = :specialty
            WHERE e.member_id <> :memberId
            """ + "  AND " + ExpertVisibility.NICKNAME_CONDITION + "\n";

    private static final String COLUMNS = "e.member_id, m.nickname, m.profile_image, e.avg_rating, e.review_count, "
            + "es.base_price";

    // 사진 스타일: 같은 중분류 30점, 같은 대분류의 다른 중분류 15점 (전문가는 중분류만 연결)
    // 지역: 같은 시군구 20점, 같은 시도 10점. 시군구가 없는 시도(세종 등)는 시도가 같으면 20점
    private static final String SHOOTING = """
            SELECT c.member_id, c.nickname, c.profile_image, c.avg_rating, c.review_count, c.base_price
            FROM (
                SELECT %s,
                       COALESCE((SELECT MAX(CASE WHEN ps.photo_style_id = :middleId THEN 30
                                                 WHEN ps.upper_photo_style_id = :rootId THEN 15 ELSE 0 END)
                                 FROM expert_photo_style eps
                                 JOIN photo_style ps ON ps.photo_style_id = eps.photo_style_id
                                 JOIN photo_style parent ON parent.photo_style_id = ps.upper_photo_style_id
                                 WHERE eps.member_id = e.member_id AND parent.upper_photo_style_id IS NULL), 0)
                     + COALESCE((SELECT MAX(CASE WHEN r.first_depth = :firstDepth
                                                      AND (:wholeSido = 1 OR r.second_depth = :secondDepth) THEN 20
                                                 WHEN r.first_depth = :firstDepth THEN 10 ELSE 0 END)
                                 FROM expert_region er
                                 JOIN region r ON r.region_code = er.region_code
                                 WHERE er.member_id = e.member_id), 0) AS score
                %s) c
            WHERE c.score > 0
            ORDER BY c.score DESC, c.avg_rating DESC, c.review_count DESC, c.member_id DESC
            LIMIT %d
            """.formatted(COLUMNS, CANDIDATES, LIMIT);

    // 겹치는 보정 항목 개수 → 보정 포트폴리오 있음 → 별점 → 리뷰 수 → 작가 ID 큰 순
    private static final String EDITING = """
            SELECT c.member_id, c.nickname, c.profile_image, c.avg_rating, c.review_count, c.base_price
            FROM (
                SELECT %s,
                       (SELECT COUNT(*) FROM expert_edit_item ei
                        WHERE ei.member_id = e.member_id AND ei.edit_item IN (:editItems)) AS overlap,
                       CASE WHEN EXISTS (SELECT 1 FROM expert_image i
                                         WHERE i.member_id = e.member_id AND i.specialty = :specialty)
                            THEN 1 ELSE 0 END AS has_portfolio
                %s) c
            ORDER BY c.overlap DESC, c.has_portfolio DESC, c.avg_rating DESC, c.review_count DESC, c.member_id DESC
            LIMIT %d
            """.formatted(COLUMNS, CANDIDATES, LIMIT);

    private static final RowMapper<CandidateRow> CANDIDATE = (rs, rowNum) -> new CandidateRow(
            rs.getLong("member_id"), rs.getString("nickname"), rs.getString("profile_image"),
            rs.getBigDecimal("avg_rating"), rs.getInt("review_count"), rs.getInt("base_price"));

    private final NamedParameterJdbcTemplate jdbc;

    public record CandidateRow(long expertId, String nickname, String profileImageKey, BigDecimal rating,
                               int reviewCount, int basePrice) {
    }

    // 소분류의 중분류와 대분류 ID
    public record StyleLineage(long middleId, long rootId) {
    }

    public record RegionDepths(String firstDepth, String secondDepth) {
    }

    // 소분류가 아니면 빈 값
    public Optional<StyleLineage> findStyleLineage(long photoStyleId) {
        return jdbc.query("""
                SELECT middle.photo_style_id AS middle_id, root.photo_style_id AS root_id
                FROM photo_style leaf
                JOIN photo_style middle ON middle.photo_style_id = leaf.upper_photo_style_id
                JOIN photo_style root ON root.photo_style_id = middle.upper_photo_style_id
                WHERE leaf.photo_style_id = :id AND root.upper_photo_style_id IS NULL
                """, new MapSqlParameterSource("id", photoStyleId),
                        (rs, rowNum) -> new StyleLineage(rs.getLong("middle_id"), rs.getLong("root_id")))
                .stream().findFirst();
    }

    public Optional<RegionDepths> findRegionDepths(long regionCode) {
        return jdbc.query("SELECT first_depth, second_depth FROM region WHERE region_code = :code",
                        new MapSqlParameterSource("code", regionCode),
                        (rs, rowNum) -> new RegionDepths(rs.getString("first_depth"), rs.getString("second_depth")))
                .stream().findFirst();
    }

    public List<CandidateRow> findShooting(long memberId, StyleLineage style, RegionDepths region) {
        boolean wholeSido = region.secondDepth() == null;
        return jdbc.query(SHOOTING, visible(memberId, Specialty.SHOOTING)
                .addValue("middleId", style.middleId())
                .addValue("rootId", style.rootId())
                .addValue("firstDepth", region.firstDepth())
                .addValue("wholeSido", wholeSido ? 1 : 0)
                // 시군구가 없는 시도면 쓰이지 않으므로 어떤 지역과도 같지 않은 빈 문자열
                .addValue("secondDepth", wholeSido ? "" : region.secondDepth()), CANDIDATE);
    }

    public List<CandidateRow> findEditing(long memberId, Collection<EditItem> editItems) {
        return jdbc.query(EDITING, visible(memberId, Specialty.EDITING)
                .addValue("editItems", editItems.stream().map(EditItem::name).toList()), CANDIDATE);
    }

    // 전문가별 요청 유형 포트폴리오 최신 최대 3장 키
    public Map<Long, List<String>> findPortfolioImageKeys(Collection<Long> expertIds, Specialty specialty) {
        Map<Long, List<String>> result = new HashMap<>();
        if (expertIds.isEmpty()) {
            return result;
        }
        jdbc.query("""
                SELECT x.member_id, x.image_key
                FROM (SELECT i.member_id, i.image_key,
                             ROW_NUMBER() OVER (PARTITION BY i.member_id
                                                ORDER BY i.created_at DESC, i.expert_image_id DESC) AS rn
                      FROM expert_image i
                      WHERE i.member_id IN (:ids) AND i.specialty = :specialty) x
                WHERE x.rn <= :limit
                ORDER BY x.member_id, x.rn
                """, new MapSqlParameterSource("ids", expertIds)
                        .addValue("specialty", specialty.name())
                        .addValue("limit", PORTFOLIO_IMAGES),
                rs -> {
                    result.computeIfAbsent(rs.getLong("member_id"), ignored -> new ArrayList<>())
                            .add(rs.getString("image_key"));
                });
        return result;
    }

    private static MapSqlParameterSource visible(long memberId, Specialty specialty) {
        return new MapSqlParameterSource("memberId", memberId)
                .addValue("specialty", specialty.name())
                .addValue("nonWhitespacePattern", ExpertVisibility.NON_WHITESPACE_PATTERN);
    }
}
