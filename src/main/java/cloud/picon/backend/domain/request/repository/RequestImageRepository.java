package cloud.picon.backend.domain.request.repository;

import cloud.picon.backend.domain.request.entity.RequestImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;

public interface RequestImageRepository extends JpaRepository<RequestImage, Long> {

    // 이미 다른 요청서에 쓴 사진 키가 있는지
    boolean existsByImageKeyIn(Collection<String> imageKeys);
}
