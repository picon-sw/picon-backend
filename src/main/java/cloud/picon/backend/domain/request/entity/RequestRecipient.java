package cloud.picon.backend.domain.request.entity;

import cloud.picon.backend.domain.expert.entity.Expert;
import cloud.picon.backend.domain.request.entity.enums.RecipientStatus;
import cloud.picon.backend.global.entity.BaseTimeEntity;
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
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// 요청서를 받은 전문가. 같은 전문가에게 같은 요청서를 두 번 보내지 않음
@Entity
@Table(name = "request_recipient", uniqueConstraints = @UniqueConstraint(
        name = "uk_request_recipient_request_member", columnNames = {"request_id", "member_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RequestRecipient extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "request_recipient_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false, foreignKey = @ForeignKey(name = "fk_request_recipient_request"))
    private Request request;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false, foreignKey = @ForeignKey(name = "fk_request_recipient_expert"))
    private Expert expert;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    @ColumnDefault("'PENDING'")
    private RecipientStatus status = RecipientStatus.PENDING;

    public RequestRecipient(Request request, Expert expert) {
        this.request = request;
        this.expert = expert;
    }
}
