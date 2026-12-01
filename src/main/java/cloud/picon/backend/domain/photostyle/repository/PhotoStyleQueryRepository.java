package cloud.picon.backend.domain.photostyle.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class PhotoStyleQueryRepository {

    private final JdbcTemplate jdbc;

    public record PhotoStyleRow(long id, String name, Long upperId) {
    }

    // 사진 스타일은 수십 행이라 한 번에 읽어 계층을 따라감
    public List<PhotoStyleRow> findAll() {
        return jdbc.query("SELECT photo_style_id, name, upper_photo_style_id FROM photo_style",
                (rs, index) -> new PhotoStyleRow(rs.getLong("photo_style_id"), rs.getString("name"),
                        rs.getObject("upper_photo_style_id", Long.class)));
    }

    // upperId가 null이면 대분류에서, 아니면 그 하위 스타일에서 이름으로 찾음
    public static Optional<Long> findChild(List<PhotoStyleRow> rows, Long upperId, String name) {
        if (name == null) {
            return Optional.empty();
        }
        return rows.stream()
                .filter(row -> Objects.equals(row.upperId(), upperId) && row.name().equals(name))
                .map(PhotoStyleRow::id)
                .findFirst();
    }
}
