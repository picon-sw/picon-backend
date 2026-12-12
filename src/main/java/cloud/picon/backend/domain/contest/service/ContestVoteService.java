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
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Pattern;

import static cloud.picon.backend.domain.contest.code.ContestVoteErrorCode.*;

@Service
@RequiredArgsConstructor
@Transactional
public class ContestVoteService {
    private static final String UNIQUE_KEY = "uk_contest_vote_member_entry";
    private static final Pattern H2_INDEX = Pattern.compile(
            "(?i)PUBLIC\\.UK_CONTEST_VOTE_MEMBER_ENTRY INDEX PUBLIC\\.UK_CONTEST_VOTE_MEMBER_ENTRY_INDEX_[0-9A-F]+");

    private final EntityManager em;
    private final ContestVoteRepository votes;
    private final MemberRepository members;

    public void add(long entryId, long memberId) {
        var entry = lockEntry(entryId);
        if (entry.getExpert().getId() == memberId || !isOpen(entry)) {
            throw new BusinessException(VOTE_NOT_ALLOWED);
        }
        var member = members.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        try {
            votes.saveAndFlush(new ContestVote(entry, member));
        } catch (DataIntegrityViolationException exception) {
            if (isDuplicateVote(exception)) {
                throw new BusinessException(ALREADY_VOTED);
            }
            throw exception;
        }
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
        return contest.getStatus() == ContestStatus.OPEN;
    }

    static boolean isDuplicateVote(DataIntegrityViolationException exception) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
                String name = violation.getConstraintName();
                return switch (violation.getErrorCode()) {
                    case 1062 -> UNIQUE_KEY.equalsIgnoreCase(name)
                            || ("contest_vote." + UNIQUE_KEY).equalsIgnoreCase(name);
                    case 23505 -> H2_INDEX.matcher(name).matches();
                    default -> false;
                };
            }
        }
        return false;
    }
}
