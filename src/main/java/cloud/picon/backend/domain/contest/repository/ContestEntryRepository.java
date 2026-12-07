package cloud.picon.backend.domain.contest.repository;

import cloud.picon.backend.domain.contest.entity.ContestEntry;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContestEntryRepository extends JpaRepository<ContestEntry, Long> {
}
