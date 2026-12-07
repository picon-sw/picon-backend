package cloud.picon.backend.domain.contest.entity;

import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.global.entity.BaseCreatedEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "contest_vote",
        uniqueConstraints = @UniqueConstraint(name = "uk_contest_vote_member_entry",
                columnNames = {"member_id", "entry_id"}),
        indexes = @Index(name = "idx_contest_vote_entry", columnList = "entry_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContestVote extends BaseCreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "vote_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "entry_id", nullable = false, foreignKey = @ForeignKey(name = "fk_contest_vote_entry"))
    private ContestEntry entry;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false, foreignKey = @ForeignKey(name = "fk_contest_vote_member"))
    private Member member;

    public ContestVote(ContestEntry entry, Member member) {
        this.entry = entry;
        this.member = member;
    }
}
