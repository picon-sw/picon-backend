package cloud.picon.backend.domain.request.entity;

import cloud.picon.backend.domain.request.entity.enums.RequestImageType;
import cloud.picon.backend.global.entity.BaseCreatedEntity;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// 업로드한 사진 하나는 요청서 하나에만 쓸 수 있음
@Entity
@Table(name = "request_image", uniqueConstraints = @UniqueConstraint(
        name = "uk_request_image_image_key", columnNames = "image_key"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RequestImage extends BaseCreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "request_image_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false, foreignKey = @ForeignKey(name = "fk_request_image_request"))
    private Request request;

    @Column(name = "image_key", nullable = false, length = 500)
    private String imageKey;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "image_type", nullable = false, length = 20)
    private RequestImageType imageType;

    public RequestImage(Request request, String imageKey, RequestImageType imageType) {
        this.request = request;
        this.imageKey = imageKey;
        this.imageType = imageType;
    }
}
