package cloud.picon.backend.domain.photostyle.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 사진 스타일 3단계: 대분류(상위 없음) → 중분류 → 소분류
@Entity
@Table(name = "photo_style")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PhotoStyle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "photo_style_id")
    private Long id;

    @Column(nullable = false, length = 20)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "upper_photo_style_id", foreignKey = @ForeignKey(name = "fk_photo_style_upper"))
    private PhotoStyle upperPhotoStyle;

    public PhotoStyle(String name) {
        this(name, null);
    }

    public PhotoStyle(String name, PhotoStyle upperPhotoStyle) {
        this.name = name;
        this.upperPhotoStyle = upperPhotoStyle;
    }
}