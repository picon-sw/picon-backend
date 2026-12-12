package cloud.picon.backend.domain.contest.service;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class ContestVoteServiceTest {
    @Test
    void rejectsUnrelatedIntegrityViolations() {
        assertThat(duplicate(1062, "contest_vote.PRIMARY")).isFalse();
        assertThat(duplicate(1062, "uk_contest_vote_member_entry_other")).isFalse();
        assertThat(duplicate(1452, "uk_contest_vote_member_entry")).isFalse();
        assertThat(duplicate(23505, "PUBLIC.OTHER INDEX PUBLIC.OTHER_INDEX_1")).isFalse();
        assertThat(duplicate(1062, null)).isFalse();
        assertThat(ContestVoteService.isDuplicateVote(new DataIntegrityViolationException("other"))).isFalse();
    }

    private boolean duplicate(int errorCode, String name) {
        var cause = new ConstraintViolationException("constraint", new SQLException("error", "23000", errorCode), name);
        return ContestVoteService.isDuplicateVote(new DataIntegrityViolationException("insert", cause));
    }
}
