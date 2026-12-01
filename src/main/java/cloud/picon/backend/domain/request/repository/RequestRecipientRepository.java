package cloud.picon.backend.domain.request.repository;

import cloud.picon.backend.domain.request.entity.RequestRecipient;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RequestRecipientRepository extends JpaRepository<RequestRecipient, Long> {
}
