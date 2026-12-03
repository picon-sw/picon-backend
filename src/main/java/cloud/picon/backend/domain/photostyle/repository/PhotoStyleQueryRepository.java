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

    // 대분류 → 중분류 → 소분류 계층의 맨 아래(소분류)인지
    public boolean isLeaf(long photoStyleId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM photo_style leaf
                JOIN photo_style middle ON middle.photo_style_id = leaf.upper_photo_style_id
                JOIN photo_style top ON top.photo_style_id = middle.upper_photo_style_id
                WHERE leaf.photo_style_id = ? AND top.upper_photo_style_id IS NULL
                """, Integer.class, photoStyleId);
        return count != null && count > 0;
    }

    public Optional<Long> findPortfolioMatchingStyleId(long photoStyleId) {
        // A middle style matches itself. A leaf also matches its immediate parent.
        return jdbc.query("""
                SELECT CASE WHEN parent.upper_photo_style_id IS NULL
                            THEN selected.photo_style_id ELSE parent.photo_style_id END
                FROM photo_style selected
                JOIN photo_style parent ON parent.photo_style_id = selected.upper_photo_style_id
                LEFT JOIN photo_style root ON root.photo_style_id = parent.upper_photo_style_id
                WHERE selected.photo_style_id = ?
                  AND (parent.upper_photo_style_id IS NULL
                       OR (root.photo_style_id IS NOT NULL AND root.upper_photo_style_id IS NULL))
                """, (rs, index) -> rs.getLong(1), photoStyleId).stream().findFirst();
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

