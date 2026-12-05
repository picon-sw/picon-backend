package cloud.picon.backend.domain.request.repository;

import cloud.picon.backend.domain.request.dto.MyRequestPageResponse.Item;
import cloud.picon.backend.domain.request.dto.MyRequestPageResponse.ReservationSummary;
import cloud.picon.backend.domain.request.entity.enums.RequestServiceType;
import cloud.picon.backend.domain.request.entity.enums.RequestStatus;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

@Slf4j
@Repository
@RequiredArgsConstructor
public class MyRequestRepository {
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");

    // Rank known statuses before unknown ones. Compare bytes so MySQL collation cannot accept case variants.
    private static final String FIND_SQL = """
            WITH owned AS (
                SELECT request_id, title, service_type, status, preferred_date, preferred_time,
                       region_code, location_detail, people_count, created_at
                FROM `request`
                WHERE member_id = :memberId
            ), proposal_rows AS (
                SELECT p.request_id, p.member_id AS expert_id,
                       rs.reservation_id, rs.status AS reservation_status,
                       rs.reservation_date, rs.reservation_time,
                       CASE CAST(rs.status AS BINARY(20))
                           WHEN CAST('CONFIRMED' AS BINARY(20)) THEN 1
                           WHEN CAST('IN_PROGRESS' AS BINARY(20)) THEN 1
                           WHEN CAST('COMPLETED' AS BINARY(20)) THEN 2
                           WHEN CAST('CANCELLED' AS BINARY(20)) THEN 4
                           ELSE CASE WHEN rs.reservation_id IS NULL THEN 5 ELSE 3 END
                       END AS priority
                FROM owned o
                JOIN proposal p ON p.request_id = o.request_id
                LEFT JOIN reservation rs ON rs.proposal_id = p.proposal_id
            ), ranked AS (
                SELECT proposal_rows.*,
                       COUNT(*) OVER (PARTITION BY request_id) AS proposal_count,
                       SUM(CASE WHEN priority = 1 THEN 1 ELSE 0 END)
                           OVER (PARTITION BY request_id) AS active_count,
                       SUM(CASE WHEN priority = 3 THEN 1 ELSE 0 END)
                           OVER (PARTITION BY request_id) AS unknown_count,
                       ROW_NUMBER() OVER (PARTITION BY request_id ORDER BY priority, reservation_id DESC) AS rn
                FROM proposal_rows
            ), classified AS (
                SELECT o.*, COALESCE(a.proposal_count, 0) AS proposal_count,
                       a.reservation_id, a.reservation_status, a.reservation_date, a.reservation_time,
                       a.expert_id, a.priority, a.active_count, a.unknown_count,
                       CASE
                           WHEN o.status = 'CANCELLED' THEN 'CANCELLED'
                           WHEN a.priority = 1 AND a.reservation_status = 'CONFIRMED' THEN 'RESERVATION_CONFIRMED'
                           WHEN a.priority = 1 THEN 'RESERVATION_IN_PROGRESS'
                           WHEN a.priority = 2 THEN 'COMPLETED'
                           WHEN a.priority = 3 OR o.status = 'RESERVED' THEN 'UNKNOWN'
                           WHEN a.proposal_count > 0 THEN 'PROPOSAL_RECEIVED'
                           ELSE 'WAITING_FOR_PROPOSAL'
                       END AS display_status
                FROM owned o
                LEFT JOIN ranked a ON a.request_id = o.request_id AND a.rn = 1
            ), categorized AS (
                SELECT classified.*,
                       CASE WHEN display_status IN ('CANCELLED', 'COMPLETED')
                            THEN 'COMPLETED' ELSE 'IN_PROGRESS' END AS tab_status
                FROM classified
            ), totals AS (
                SELECT COUNT(CASE WHEN tab_status = 'IN_PROGRESS' THEN 1 END) AS in_progress_count,
                       COUNT(CASE WHEN tab_status = 'COMPLETED' THEN 1 END) AS completed_count
                FROM categorized
            ), page_rows AS (
                SELECT * FROM categorized
                WHERE :tab IS NULL OR tab_status = :tab
                ORDER BY created_at DESC, request_id DESC
                LIMIT :size OFFSET :offset
            )
            SELECT totals.*, p.*, r.first_depth, r.second_depth, r.third_depth, m.nickname
            FROM totals
            LEFT JOIN page_rows p ON 1 = 1
            LEFT JOIN region r ON r.region_code = p.region_code
            LEFT JOIN member m ON m.member_id = p.expert_id AND p.priority IN (1, 2)
            ORDER BY p.created_at DESC, p.request_id DESC
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public Result find(long memberId, String tab, int page, int size) {
        var parameters = new MapSqlParameterSource("memberId", memberId)
                .addValue("tab", tab, Types.VARCHAR)
                .addValue("size", size)
                .addValue("offset", (long) page * size);
        return jdbc.query(FIND_SQL, parameters, rows -> {
            rows.next(); // The aggregate returns one row even when the page is empty.
            long inProgressCount = rows.getLong("in_progress_count");
            long completedCount = rows.getLong("completed_count");
            var content = new ArrayList<Item>();
            do {
                if (rows.getObject("request_id") != null) {
                    content.add(mapItem(rows));
                }
            } while (rows.next());
            return new Result(content, inProgressCount, completedCount);
        });
    }

    private Item mapItem(ResultSet row) throws SQLException {
        long requestId = row.getLong("request_id");
        var displayStatus = row.getString("display_status");
        int activeCount = row.getInt("active_count");
        int unknownCount = row.getInt("unknown_count");
        if (activeCount > 1 || unknownCount > 0 || "UNKNOWN".equals(displayStatus)) {
            log.warn("Unexpected reservation data for request {} (active={}, unknown={}, displayStatus={})",
                    requestId, activeCount, unknownCount, displayStatus);
        }
        int priority = row.getInt("priority");
        ReservationSummary reservation = priority == 1 || priority == 2
                ? new ReservationSummary(row.getLong("reservation_id"), row.getString("reservation_status"),
                        row.getLong("expert_id"), row.getString("nickname"),
                        date(row, "reservation_date"), time(row, "reservation_time"))
                : null;
        var region = Stream.of(row.getString("first_depth"), row.getString("second_depth"), row.getString("third_depth"))
                .filter(Objects::nonNull).filter(value -> !value.isBlank()).toList();
        // JPA auditing records the UTC JVM wall time in the request DATETIME column.
        var createdAt = row.getObject("created_at", LocalDateTime.class).atOffset(ZoneOffset.UTC);
        return new Item(requestId, row.getString("title"), RequestServiceType.valueOf(row.getString("service_type")),
                RequestStatus.valueOf(row.getString("status")), displayStatus, row.getLong("proposal_count"),
                date(row, "preferred_date"), time(row, "preferred_time"),
                region.isEmpty() ? null : String.join(" ", region), row.getString("location_detail"),
                row.getObject("people_count", Integer.class), null, reservation, createdAt);
    }

    private String date(ResultSet row, String column) throws SQLException {
        LocalDate value = row.getObject(column, LocalDate.class);
        return value == null ? null : value.toString();
    }

    private String time(ResultSet row, String column) throws SQLException {
        LocalTime value = row.getObject(column, LocalTime.class);
        return value == null ? null : value.format(TIME_FORMAT);
    }

    public record Result(List<Item> content, long inProgressCount, long completedCount) {}
}
