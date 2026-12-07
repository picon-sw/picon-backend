package cloud.picon.backend.domain.contest.repository;

import cloud.picon.backend.domain.contest.entity.Contest;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContestRepository extends JpaRepository<Contest, Long> {
}
