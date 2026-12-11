package cloud.picon.backend.domain.contest.entity;

import cloud.picon.backend.domain.expert.entity.Expert;
import cloud.picon.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "contest_entry",
        uniqueConstraints = @UniqueConstraint(name = "uk_contest_entry_contest_expert_category",
                columnNames = {"contest_id", "expert_id", "category"}),
        indexes = {
                @Index(name = "idx_contest_entry_contest_category", columnList = "contest_id, category"),
                @Index(name = "idx_contest_entry_expert", columnList = "expert_id")
        })
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContestEntry extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "entry_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contest_id", nullable = false, foreignKey = @ForeignKey(name = "fk_contest_entry_contest"))
    private Contest contest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "expert_id", nullable = false, foreignKey = @ForeignKey(name = "fk_contest_entry_expert"))
    private Expert expert;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private ContestCategory category;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, length = 500)
    private String imageKey;

    @Column(length = 500)
    private String caption;

    private Byte finalRank;

    public ContestEntry(Contest contest, Expert expert, ContestCategory category,
                        String title, String imageKey, String caption) {
        this.contest = contest;
        this.expert = expert;
        this.category = category;
        this.title = title;
        this.imageKey = imageKey;
        this.caption = caption;
    }
}
