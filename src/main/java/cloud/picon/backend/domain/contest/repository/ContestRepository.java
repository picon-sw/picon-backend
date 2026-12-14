package cloud.picon.backend.domain.contest.repository;

import cloud.picon.backend.domain.contest.entity.Contest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

public interface ContestRepository extends JpaRepository<Contest, Long> {

    @Query("""
            select c from Contest c
            where c.status <> CLOSED and c.startDate <= :today and c.endDate >= :today
            order by c.startDate desc, c.id desc
            limit 1
            """)
    Optional<Contest> findCurrentOpen(LocalDate today);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Contest c set c.status = CLOSED, c.updatedAt = :updatedAt
            where c.status in (UPCOMING, OPEN) and c.endDate < :today
            """)
    int closeExpired(LocalDate today, LocalDateTime updatedAt);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Contest c set c.status = OPEN, c.updatedAt = :updatedAt
            where c.status = UPCOMING and c.startDate <= :today and c.endDate >= :today
            """)
    int openDue(LocalDate today, LocalDateTime updatedAt);

    Optional<Contest> findFirstByOrderByStartDateDescIdDesc();
}
