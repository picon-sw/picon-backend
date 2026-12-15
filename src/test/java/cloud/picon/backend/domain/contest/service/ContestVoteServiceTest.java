package cloud.picon.backend.domain.contest.service;

import cloud.picon.backend.domain.contest.entity.Contest;
import cloud.picon.backend.domain.contest.entity.ContestEntry;
import cloud.picon.backend.domain.contest.entity.ContestStatus;
import cloud.picon.backend.domain.contest.entity.ContestVote;
import cloud.picon.backend.domain.contest.repository.ContestVoteRepository;
import cloud.picon.backend.domain.expert.entity.Expert;
import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ContestVoteServiceTest {
    @Test
    void propagatesUnexpectedIntegrityViolation() {
        var em = mock(EntityManager.class);
        var votes = mock(ContestVoteRepository.class);
        var members = mock(MemberRepository.class);
        var period = mock(ContestPeriodPolicy.class);
        var service = new ContestVoteService(em, votes, members, period);
        var entry = mock(ContestEntry.class);
        var contest = mock(Contest.class);
        var expert = mock(Expert.class);
        when(em.find(ContestEntry.class, 1L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(entry);
        when(entry.getExpert()).thenReturn(expert);
        when(expert.getId()).thenReturn(2L);
        when(entry.getContest()).thenReturn(contest);
        when(contest.getId()).thenReturn(3L);
        when(em.find(Contest.class, 3L, LockModeType.PESSIMISTIC_READ)).thenReturn(contest);
        when(period.effectiveStatus(contest, null)).thenReturn(ContestStatus.OPEN);
        when(members.findById(4L)).thenReturn(Optional.of(mock(Member.class)));
        when(votes.findByEntryIdAndMemberId(1L, 4L)).thenReturn(Optional.empty());
        var failure = new DataIntegrityViolationException("unexpected constraint");
        when(votes.saveAndFlush(any(ContestVote.class))).thenThrow(failure);

        assertThatThrownBy(() -> service.add(1L, 4L)).isSameAs(failure);
    }
}
