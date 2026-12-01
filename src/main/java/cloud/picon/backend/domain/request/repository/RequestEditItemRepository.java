package cloud.picon.backend.domain.request.repository;

import cloud.picon.backend.domain.request.entity.RequestEditItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestEditItemRepository extends JpaRepository<RequestEditItem, Long> {
}
