package cloud.picon.backend.domain.request.repository;

import cloud.picon.backend.domain.expert.entity.Specialty;
import cloud.picon.backend.domain.expert.repository.ExpertVisibility;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

@Repository
@RequiredArgsConstructor
public class RequestExpertQueryRepository {

    // 전문가 검색과 같은 노출 기준에, 요청서 유형의 분야를 제공하는 전문가만
    private static final String AVAILABLE_EXPERTS = """
            SELECT e.member_id
            FROM expert e JOIN member m ON m.member_id = e.member_id
            WHERE e.member_id IN (:ids)
              AND EXISTS (SELECT 1 FROM expert_specialty es
                          WHERE es.member_id = e.member_id AND es.name = :specialty)
            """ + "  AND " + ExpertVisibility.NICKNAME_CONDITION;

    private final NamedParameterJdbcTemplate jdbc;

    // 주어진 ID 중 요청을 보낼 수 있는 전문가 ID
    public Set<Long> findAvailableExpertIds(Collection<Long> ids, Specialty specialty) {
        Set<Long> result = new HashSet<>();
        jdbc.query(AVAILABLE_EXPERTS, new MapSqlParameterSource("ids", ids)
                        .addValue("specialty", specialty.name())
                        .addValue("nonWhitespacePattern", ExpertVisibility.NON_WHITESPACE_PATTERN),
                rs -> {
                    result.add(rs.getLong("member_id"));
                });
        return result;
    }
}
