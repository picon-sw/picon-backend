package cloud.picon.backend.domain.region.repository;

import cloud.picon.backend.domain.region.entity.Region;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegionRepository extends JpaRepository<Region, Long> {
}