package cloud.picon.backend.domain.contest.repository;

import cloud.picon.backend.domain.contest.entity.ContestVote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ContestVoteRepository extends JpaRepository<ContestVote, Long> {

    Optional<ContestVote> findByEntryIdAndMemberId(long entryId, long memberId);
}
