package cloud.picon.backend.domain.photostyle.repository;

import cloud.picon.backend.domain.photostyle.entity.PhotoStyle;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhotoStyleRepository extends JpaRepository<PhotoStyle, Long> {
}
