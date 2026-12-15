package cloud.picon.backend.domain.contest.entity;

import cloud.picon.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;

/**
 * Schedule dates are calendar dates in Asia/Seoul. CLOSED is final. Other states follow the inclusive date range.
 */
@Entity
@Table(name = "contest", indexes = {
        @Index(name = "idx_contest_start_id", columnList = "start_date, contest_id"),
        @Index(name = "idx_contest_status_start_id", columnList = "status, start_date, contest_id")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Contest extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "contest_id")
    private Long id;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    @Column(length = 500)
    private String thumbnailKey;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    @ColumnDefault("'UPCOMING'")
    private ContestStatus status = ContestStatus.UPCOMING;

    public Contest(String title, String description, LocalDate startDate, LocalDate endDate,
                   String thumbnailKey, ContestStatus status) {
        this.title = title;
        this.description = description;
        this.startDate = startDate;
        this.endDate = endDate;
        this.thumbnailKey = thumbnailKey;
        this.status = status;
    }
}
