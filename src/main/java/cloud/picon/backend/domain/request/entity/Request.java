package cloud.picon.backend.domain.request.entity;

import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.domain.photostyle.entity.PhotoStyle;
import cloud.picon.backend.domain.region.entity.Region;
import cloud.picon.backend.domain.request.entity.enums.BudgetRange;
import cloud.picon.backend.domain.request.entity.enums.EditIntensity;
import cloud.picon.backend.domain.request.entity.enums.RequestServiceType;
import cloud.picon.backend.domain.request.entity.enums.RequestStatus;
import cloud.picon.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDate;
import java.time.LocalTime;

// 촬영 요청서는 촬영 값만, 보정 요청서는 보정 값만 채우고 나머지는 null
@Entity
@Table(name = "`request`")
@AttributeOverride(name = "createdAt", column = @Column(name = "created_at", nullable = false,
        updatable = false, columnDefinition = "DATETIME"))
@AttributeOverride(name = "updatedAt", column = @Column(name = "updated_at", nullable = false,
        columnDefinition = "DATETIME"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Request extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "request_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false, foreignKey = @ForeignKey(name = "fk_request_member"))
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "region_code", foreignKey = @ForeignKey(name = "fk_request_region"))
    private Region region;

    // 촬영 요청서의 사진 스타일 소분류
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "photo_style_id", foreignKey = @ForeignKey(name = "fk_request_photo_style"))
    private PhotoStyle photoStyle;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "service_type", nullable = false, length = 20)
    private RequestServiceType serviceType;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(name = "preferred_date")
    private LocalDate preferredDate;

    @Column(name = "preferred_time")
    private LocalTime preferredTime;

    @Column(name = "location_detail", length = 100)
    private String locationDetail;

    @Column(name = "people_count")
    private Short peopleCount;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "budget_range", length = 20)
    private BudgetRange budgetRange;

    @Column(columnDefinition = "TEXT")
    private String requirement;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "edit_intensity", length = 10)
    private EditIntensity editIntensity;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    @ColumnDefault("'REQUESTED'")
    private RequestStatus status = RequestStatus.REQUESTED;

    public static Request shooting(Member member, String title, String requirement, PhotoStyle photoStyle,
                                   Region region, String locationDetail, LocalDate preferredDate,
                                   LocalTime preferredTime, short peopleCount, BudgetRange budgetRange) {
        Request request = new Request(member, RequestServiceType.SHOOTING, title, requirement);
        request.photoStyle = photoStyle;
        request.region = region;
        request.locationDetail = locationDetail;
        request.preferredDate = preferredDate;
        request.preferredTime = preferredTime;
        request.peopleCount = peopleCount;
        request.budgetRange = budgetRange;
        return request;
    }

    public static Request editing(Member member, String title, String requirement, EditIntensity editIntensity) {
        Request request = new Request(member, RequestServiceType.EDITING, title, requirement);
        request.editIntensity = editIntensity;
        return request;
    }

    private Request(Member member, RequestServiceType serviceType, String title, String requirement) {
        this.member = member;
        this.serviceType = serviceType;
        this.title = title;
        this.requirement = requirement;
    }
}
