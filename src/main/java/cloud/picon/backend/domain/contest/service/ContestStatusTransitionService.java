package cloud.picon.backend.domain.contest.service;

import cloud.picon.backend.domain.contest.repository.ContestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

@Service
@RequiredArgsConstructor
public class ContestStatusTransitionService {
    private final ContestRepository contests;
    private final ContestPeriodPolicy period;

    @Transactional
    public int synchronize() {
        var now = period.now();
        var today = period.dateAt(now);
        // Bulk updates bypass JPA auditing. Keep the existing UTC timestamp convention.
        var updatedAt = LocalDateTime.ofInstant(now, ZoneOffset.UTC);
        int closed = contests.closeExpired(today, updatedAt);
        return closed + contests.openDue(today, updatedAt);
    }
}
