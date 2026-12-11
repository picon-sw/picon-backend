package cloud.picon.backend.domain.contest.repository;

import cloud.picon.backend.domain.contest.entity.ContestVote;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContestVoteRepository extends JpaRepository<ContestVote, Long> {
}
