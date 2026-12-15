package cloud.picon.backend.domain.contest.service;

import cloud.picon.backend.domain.contest.entity.Contest;
import cloud.picon.backend.domain.contest.entity.ContestEntry;
import cloud.picon.backend.domain.contest.entity.ContestStatus;
import cloud.picon.backend.domain.contest.entity.ContestVote;
import cloud.picon.backend.domain.contest.repository.ContestVoteRepository;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static cloud.picon.backend.domain.contest.code.ContestVoteErrorCode.*;

@Service
@RequiredArgsConstructor
@Transactional
public class ContestVoteService {
    private final EntityManager em;
    private final ContestVoteRepository votes;
    private final MemberRepository members;
    private final ContestPeriodPolicy period;

    public void add(long entryId, long memberId) {
        var entry = lockEntry(entryId);
        if (entry.getExpert().getId() == memberId || !isOpen(entry)) {
            throw new BusinessException(VOTE_NOT_ALLOWED);
        }
        var member = members.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if (votes.findByEntryIdAndMemberId(entryId, memberId).isPresent()) {
            throw new BusinessException(ALREADY_VOTED);
        }
        votes.saveAndFlush(new ContestVote(entry, member));
    }

    public void remove(long entryId, long memberId) {
        var entry = lockEntry(entryId);
        var vote = votes.findByEntryIdAndMemberId(entryId, memberId);
        if (vote.isEmpty()) {
            return;
        }
        if (!isOpen(entry)) {
            throw new BusinessException(VOTE_NOT_ALLOWED, "투표를 취소할 수 없습니다.");
        }
        votes.delete(vote.get());
    }

    // 투표 행이 아직 없어도 같은 작품의 등록과 취소가 같은 순서로 잠금을 얻는다.
    private ContestEntry lockEntry(long entryId) {
        var entry = em.find(ContestEntry.class, entryId, LockModeType.PESSIMISTIC_WRITE);
        if (entry == null) {
            throw new BusinessException(ENTRY_NOT_FOUND);
        }
        return entry;
    }

    private boolean isOpen(ContestEntry entry) {
        var contest = em.find(Contest.class, entry.getContest().getId(), LockModeType.PESSIMISTIC_READ);
        var today = period.dateAt(period.now());
        return period.effectiveStatus(contest, today) == ContestStatus.OPEN;
    }
}
