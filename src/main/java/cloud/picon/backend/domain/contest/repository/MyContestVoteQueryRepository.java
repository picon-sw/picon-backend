package cloud.picon.backend.domain.contest.repository;

import cloud.picon.backend.domain.contest.entity.ContestCategory;
import cloud.picon.backend.domain.contest.entity.ContestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class MyContestVoteQueryRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public record VoteRow(long entryId, String title, String imageKey, String authorName, ContestCategory category,
                          long voteCount, LocalDateTime votedAt, long contestId, String contestTitle,
                          ContestStatus status, LocalDate startDate, LocalDate endDate) {}

    public Optional<Long> countForMember(long memberId) {
        // 회원이 없으면 결과 행이 없고, 투표만 없으면 0이다.
        return jdbc.query("""
                SELECT (SELECT COUNT(*) FROM contest_vote v WHERE v.member_id = m.member_id)
                  FROM member m WHERE m.member_id = :memberId
                """, Map.of("memberId", memberId), (rs, i) -> rs.getLong(1)).stream().findFirst();
    }

    public List<VoteRow> find(long memberId, int page, int size) {
        // 내 투표로 페이지를 먼저 정한 뒤 해당 작품의 득표 수는 회원 조건 없이 센다.
        String sql = """
                SELECT e.entry_id, e.title, e.image_key, m.nickname, e.category, mine.created_at,
                       (SELECT COUNT(*) FROM contest_vote v WHERE v.entry_id = e.entry_id) AS vote_count,
                       c.contest_id, c.title AS contest_title, c.status, c.start_date, c.end_date
                  FROM (SELECT vote_id, entry_id, created_at FROM contest_vote
                         WHERE member_id = :memberId
                         ORDER BY created_at DESC, vote_id DESC
                         LIMIT :size OFFSET :offset) mine
                  JOIN contest_entry e ON e.entry_id = mine.entry_id
                  JOIN contest c ON c.contest_id = e.contest_id
                  JOIN expert x ON x.member_id = e.expert_id
                  JOIN member m ON m.member_id = x.member_id
                 ORDER BY mine.created_at DESC, mine.vote_id DESC
                """;
        return jdbc.query(sql, Map.of("memberId", memberId, "size", size, "offset", (long) page * size),
                (rs, i) -> new VoteRow(rs.getLong("entry_id"), rs.getString("title"), rs.getString("image_key"),
                        rs.getString("nickname"), ContestCategory.valueOf(rs.getString("category")),
                        rs.getLong("vote_count"), rs.getObject("created_at", LocalDateTime.class),
                        rs.getLong("contest_id"), rs.getString("contest_title"),
                        ContestStatus.valueOf(rs.getString("status")), rs.getObject("start_date", LocalDate.class),
                        rs.getObject("end_date", LocalDate.class)));
    }
}
