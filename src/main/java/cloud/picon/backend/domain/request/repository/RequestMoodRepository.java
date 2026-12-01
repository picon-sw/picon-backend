package cloud.picon.backend.domain.request.repository;

import cloud.picon.backend.domain.request.entity.RequestMood;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestMoodRepository extends JpaRepository<RequestMood, Long> {
}
