package cloud.picon.backend.domain.contest.repository;

import cloud.picon.backend.domain.contest.entity.Contest;
import cloud.picon.backend.domain.contest.entity.ContestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ContestRepository extends JpaRepository<Contest, Long> {

    Optional<Contest> findFirstByStatusOrderByStartDateDescIdDesc(ContestStatus status);

    Optional<Contest> findFirstByOrderByStartDateDescIdDesc();
}
