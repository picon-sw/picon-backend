package cloud.picon.backend.domain.contest.service;

import cloud.picon.backend.domain.contest.entity.Contest;
import cloud.picon.backend.domain.contest.entity.ContestStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

@Component
@RequiredArgsConstructor
public class ContestPeriodPolicy {
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private final Clock clock;

    public Instant now() {
        return clock.instant();
    }

    public LocalDate dateAt(Instant instant) {
        return LocalDate.ofInstant(instant, KOREA);
    }

    public ContestStatus effectiveStatus(Contest contest, LocalDate today) {
        if (contest.getStatus() == ContestStatus.CLOSED) {
            return ContestStatus.CLOSED;
        }
        if (today.isBefore(contest.getStartDate())) {
            return ContestStatus.UPCOMING;
        }
        return today.isAfter(contest.getEndDate()) ? ContestStatus.CLOSED : ContestStatus.OPEN;
    }
}
