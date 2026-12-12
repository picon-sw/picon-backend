package cloud.picon.backend.domain.request.repository;

import cloud.picon.backend.domain.request.entity.Request;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestRepository extends JpaRepository<Request, Long> {
    long countByMember_Id(long memberId);
}
