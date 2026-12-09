package cloud.picon.backend.domain.favorite.service;

import cloud.picon.backend.domain.expert.entity.Specialty;
import cloud.picon.backend.domain.expert.repository.ExpertSearchRepository;
import cloud.picon.backend.domain.expert.service.ExpertImageUrls;
import cloud.picon.backend.domain.expert.service.ExpertProfileImageValidator;
import cloud.picon.backend.domain.expert.service.ExpertSpecialtyValidator;
import cloud.picon.backend.domain.favorite.dto.MyFavoritePageResponse;
import cloud.picon.backend.domain.favorite.dto.MyFavoriteResponse;
import cloud.picon.backend.domain.favorite.repository.MyFavoriteRepository;
import cloud.picon.backend.global.apipayload.PageResponse;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class MyFavoriteService {

    private final MyFavoriteRepository repository;
    private final ExpertSearchRepository expertSearchRepository;
    private final ExpertProfileImageValidator profileImageValidator;
    private final ExpertSpecialtyValidator specialtyValidator;
    private final ExpertImageUrls imageUrls;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MyFavoritePageResponse find(long memberId, int page, int size, Specialty specialty) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        var result = repository.findPage(memberId, page, size, specialty);
        var favorites = result.page();
        if (favorites.content().isEmpty()) {
            return MyFavoritePageResponse.from(PageResponse.of(List.of(), page, size, favorites.totalElements()),
                    result.tabCounts());
        }
        for (var favorite : favorites.content()) {
            profileImageValidator.validate(favorite.expertId(), favorite.profileImageKey());
        }
        var ids = favorites.content().stream().map(MyFavoriteRepository.FavoriteRow::expertId).toList();
        var specialties = expertSearchRepository.findSpecialties(ids);
        specialties.forEach(specialtyValidator::validate);
        var photoStyles = expertSearchRepository.findMiddlePhotoStyles(ids);
        var representativeImages = expertSearchRepository.findRepresentativeImages(ids, specialty);
        Map<String, String> urls = new HashMap<>();
        var content = favorites.content().stream().map(favorite -> new MyFavoriteResponse(
                favorite.expertId(), favorite.nickname(), imageUrls.resolve(favorite.profileImageKey(), urls),
                imageUrls.resolve(representativeImages.get(favorite.expertId()), urls),
                favorite.introduction(), favorite.startingPrice(), favorite.rating(), favorite.reviewCount(), true,
                List.copyOf(photoStyles.getOrDefault(favorite.expertId(), List.of())),
                List.copyOf(specialties.getOrDefault(favorite.expertId(), List.of()))))
                .toList();
        return MyFavoritePageResponse.from(PageResponse.of(content, page, size, favorites.totalElements()),
                result.tabCounts());
    }
}
