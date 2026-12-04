package cloud.picon.backend.domain.photostyle.service;

import cloud.picon.backend.domain.photostyle.dto.PhotoStyleResponse;
import cloud.picon.backend.domain.photostyle.repository.PhotoStyleQueryRepository;
import cloud.picon.backend.domain.photostyle.repository.PhotoStyleQueryRepository.PhotoStyleRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PhotoStyleService {

    private final PhotoStyleQueryRepository repository;

    @Transactional(readOnly = true)
    public List<PhotoStyleResponse> findPhotoStyles() {
        return repository.findAll().stream()
                .sorted(Comparator.comparingLong(PhotoStyleRow::id))
                .map(row -> new PhotoStyleResponse(row.id(), row.name(), row.upperId()))
                .toList();
    }
}
