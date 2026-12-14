package cloud.picon.backend.domain.contest.service;

import cloud.picon.backend.domain.contest.entity.Contest;
import cloud.picon.backend.domain.contest.entity.ContestStatus;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class ContestPeriodPolicyTest {
    @ParameterizedTest
    @CsvSource({
            "2026-12-14T14:59:59.999999999Z, OPEN, UPCOMING",
            "2026-12-14T15:00:00Z, UPCOMING, OPEN",
            "2026-12-15T03:00:00Z, CLOSED, CLOSED",
            "2026-12-15T14:59:59.999Z, OPEN, OPEN",
            "2026-12-15T14:59:59.999999999Z, OPEN, OPEN",
            "2026-12-15T15:00:00Z, OPEN, CLOSED",
            "2026-12-16T15:00:00Z, UPCOMING, CLOSED"
    })
    void oneDayRoundUsesSeoulMidnight(Instant instant, ContestStatus stored, ContestStatus expected) {
        var period = new ContestPeriodPolicy(Clock.fixed(instant, ZoneOffset.UTC));
        var day = LocalDate.of(2026, 12, 15);
        var round = new Contest("Winter", "Snow", day, day, null, stored);
        assertThat(period.effectiveStatus(round, period.dateAt(period.now()))).isEqualTo(expected);
    }
}
