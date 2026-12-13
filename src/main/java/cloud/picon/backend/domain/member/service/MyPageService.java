package cloud.picon.backend.domain.member.service;

import cloud.picon.backend.domain.expert.service.ExpertProfileImageValidator;
import cloud.picon.backend.domain.member.dto.MyPageResponse;
import cloud.picon.backend.global.s3.S3ImageUrlProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MyPageService {
    private final MyPageQueryService query;
    private final ExpertProfileImageValidator profileImageValidator;
    private final S3ImageUrlProvider imageUrlProvider;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MyPageResponse find(long memberId) {
        var data = query.find(memberId);
        String key = data.profileImageKey();
        profileImageValidator.validate(memberId, key);
        String url = key == null || key.isBlank() ? null : imageUrlProvider.getImageUrl(key);
        return new MyPageResponse(data.nickname(), url, data.introduction(), data.serviceType(), data.moods(),
                data.requestCount(), data.reviewCount(), data.favoriteCount());
    }
}
