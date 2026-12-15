package cloud.picon.backend.domain.contest.repository;

import cloud.picon.backend.domain.contest.dto.ContestEntrySort;
import cloud.picon.backend.domain.contest.entity.ContestCategory;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class ContestEntryQueryRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public record Totals(long totalElements, long totalVoteCount) {}

    public record EntryRow(long entryId, String title, String imageKey, String authorName,
                           long voteCount, boolean voted, boolean isMine) {}

    public Optional<Totals> totals(long contestId, ContestCategory category) {
        // 회차가 없으면 행이 없고, 출품작만 없으면 두 집계가 모두 0이다.
        String sql = """
                SELECT (SELECT COUNT(*) FROM contest_entry e
                         WHERE e.contest_id = c.contest_id %s) AS entry_count,
                       (SELECT COUNT(*) FROM contest_entry e
                          JOIN contest_vote v ON v.entry_id = e.entry_id
                         WHERE e.contest_id = c.contest_id) AS total_votes
                  FROM contest c WHERE c.contest_id = :contestId
                """.formatted(categoryFilter(category));
        return jdbc.query(sql, params(contestId, category), (rs, i) ->
                new Totals(rs.getLong("entry_count"), rs.getLong("total_votes"))).stream().findFirst();
    }

    public List<EntryRow> find(long contestId, ContestCategory category, ContestEntrySort sort,
                               int page, int size, long memberId) {
        String order = switch (sort) {
            case POPULAR -> "vote_count DESC";
            case NAME -> "e.title ASC";
            case RECENT -> "e.created_at DESC";
        };
        String sql = """
                SELECT e.entry_id, e.title, e.image_key, m.nickname,
                       COUNT(v.vote_id) AS vote_count,
                       MAX(CASE WHEN v.member_id = :memberId THEN 1 ELSE 0 END) AS voted,
                       MAX(CASE WHEN e.expert_id = :memberId THEN 1 ELSE 0 END) AS is_mine
                  FROM contest_entry e
                  JOIN expert x ON x.member_id = e.expert_id
                  JOIN member m ON m.member_id = x.member_id
                  LEFT JOIN contest_vote v ON v.entry_id = e.entry_id
                 WHERE e.contest_id = :contestId %s
                 GROUP BY e.entry_id, e.title, e.image_key, e.created_at, m.nickname
                 ORDER BY %s, e.entry_id DESC
                 LIMIT :size OFFSET :offset
                """.formatted(categoryFilter(category), order);
        var values = params(contestId, category).addValue("memberId", memberId)
                .addValue("size", size).addValue("offset", (long) page * size);
        return jdbc.query(sql, values, (rs, i) -> new EntryRow(rs.getLong("entry_id"),
                rs.getString("title"), rs.getString("image_key"), rs.getString("nickname"),
                rs.getLong("vote_count"), rs.getBoolean("voted"), rs.getBoolean("is_mine")));
    }

    private String categoryFilter(ContestCategory category) {
        return category == null ? "" : "AND e.category = :category";
    }

    private MapSqlParameterSource params(long contestId, ContestCategory category) {
        var values = new MapSqlParameterSource("contestId", contestId);
        if (category != null) {
            values.addValue("category", category.name());
        }
        return values;
    }
}
