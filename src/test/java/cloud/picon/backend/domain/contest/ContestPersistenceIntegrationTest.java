package cloud.picon.backend.domain.contest;

import cloud.picon.backend.domain.contest.entity.*;
import cloud.picon.backend.domain.contest.repository.ContestEntryRepository;
import cloud.picon.backend.domain.contest.repository.ContestRepository;
import cloud.picon.backend.domain.contest.repository.ContestVoteRepository;
import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:picon-contest-test;MODE=MySQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=MEMBER",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@ActiveProfiles("test")
@Transactional
class ContestPersistenceIntegrationTest {

    private static final String INSERT_VOTE = """
            INSERT INTO contest_vote (member_id, entry_id, created_at)
            VALUES (?, ?, CURRENT_TIMESTAMP)
            """;

    @Autowired private ContestRepository contests;
    @Autowired private ContestEntryRepository entries;
    @Autowired private ContestVoteRepository votes;
    @Autowired private MemberRepository members;
    @Autowired private EntityManager entityManager;
    @Autowired private JdbcTemplate jdbc;

    private Member author;
    private Member voter;
    private Contest contest;
    private ContestEntry entry;

    @BeforeEach
    void persistContestAndEntry() {
        author = members.save(Member.createKakaoMember(97001L));
        voter = members.save(Member.createKakaoMember(97002L));
        contest = contests.save(new Contest("Autumn", "Share your photos",
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), null, ContestStatus.OPEN));
        entry = entries.saveAndFlush(new ContestEntry(contest, author, ContestCategory.SHOOTING,
                "Forest", "contest/forest.jpg", null));
    }

    @Test
    void roundTripsEntitiesAndAuditing() {
        var vote = votes.saveAndFlush(new ContestVote(entry, voter));
        entityManager.clear();

        var savedContest = contests.findById(contest.getId()).orElseThrow();
        assertThat(savedContest.getTitle()).isEqualTo("Autumn");
        assertThat(savedContest.getDescription()).isEqualTo("Share your photos");
        assertThat(savedContest.getStatus()).isEqualTo(ContestStatus.OPEN);
        assertThat(savedContest.getStartDate()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(savedContest.getEndDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(savedContest.getThumbnailKey()).isNull();
        assertThat(savedContest.getCreatedAt()).isNotNull();
        assertThat(savedContest.getUpdatedAt()).isNotNull();

        var savedEntry = entries.findById(entry.getId()).orElseThrow();
        assertThat(savedEntry.getContest().getId()).isEqualTo(contest.getId());
        assertThat(savedEntry.getMember().getId()).isEqualTo(author.getId());
        assertThat(savedEntry.getCategory()).isEqualTo(ContestCategory.SHOOTING);
        assertThat(savedEntry.getTitle()).isEqualTo("Forest");
        assertThat(savedEntry.getImageKey()).isEqualTo("contest/forest.jpg");
        assertThat(savedEntry.getCaption()).isNull();
        assertThat(savedEntry.getFinalRank()).isNull();
        assertThat(savedEntry.getCreatedAt()).isNotNull();
        assertThat(savedEntry.getUpdatedAt()).isNotNull();

        var savedVote = votes.findById(vote.getId()).orElseThrow();
        assertThat(savedVote.getEntry().getId()).isEqualTo(entry.getId());
        assertThat(savedVote.getMember().getId()).isEqualTo(voter.getId());
        assertThat(savedVote.getCreatedAt()).isNotNull();
    }

    @Test
    void enforcesVoteUniquenessPerMemberAndEntry() {
        votes.saveAndFlush(new ContestVote(entry, voter));
        var otherEntry = entries.saveAndFlush(new ContestEntry(contest, author, ContestCategory.EDITING,
                "Lake", "contest/lake.jpg", "Evening light"));
        votes.saveAndFlush(new ContestVote(otherEntry, voter));
        var otherVoter = members.saveAndFlush(Member.createKakaoMember(97003L));
        votes.saveAndFlush(new ContestVote(entry, otherVoter));

        assertThatThrownBy(() -> jdbc.update(INSERT_VOTE, voter.getId(), entry.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM contest_vote", Long.class)).isEqualTo(3L);
    }

    @Test
    void enforcesForeignKeys() {
        assertThatThrownBy(() -> jdbc.update(INSERT_VOTE, -1L, entry.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(INSERT_VOTE, voter.getId(), -1L))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE contest_entry SET member_id = -1 WHERE entry_id = ?", entry.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE contest_entry SET contest_id = -1 WHERE entry_id = ?", entry.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void enforcesRequiredColumns() {
        assertThatThrownBy(() -> jdbc.update("UPDATE contest SET status = NULL WHERE contest_id = ?", contest.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE contest_entry SET image_key = NULL WHERE entry_id = ?", entry.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(INSERT_VOTE, null, entry.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
