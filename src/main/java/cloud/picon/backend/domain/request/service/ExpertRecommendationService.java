package cloud.picon.backend.domain.request.service;

import cloud.picon.backend.domain.edititem.EditItem;
import cloud.picon.backend.domain.expert.service.ExpertImageUrls;
import cloud.picon.backend.domain.expert.service.ExpertProfileImageValidator;
import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import cloud.picon.backend.domain.request.dto.ExpertRecommendationResponse;
import cloud.picon.backend.domain.request.entity.enums.RequestServiceType;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// 작성 중인 요청서 조건으로 요청을 보낼 작가를 추천. 저장하지 않음
@Service
@RequiredArgsConstructor
public class ExpertRecommendationService {

    private static final int MAX_EDIT_ITEMS = 6;

    private final MemberRepository memberRepository;
    private final ExpertRecommendationReader reader;
    private final ExpertProfileImageValidator profileImageValidator;
    private final ExpertImageUrls imageUrls;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<ExpertRecommendationResponse> recommend(long memberId, RequestServiceType serviceType,
                                                        Long photoStyleId, Long regionCode, List<EditItem> editItems) {
        requireOnboarded(memberId);

        if (serviceType == null) {
            throw invalid();
        }
        ExpertRecommendationReader.Result result;
        if (serviceType == RequestServiceType.SHOOTING) {
            // 보정 전용 값은 받지 않음
            if (editItems != null || photoStyleId == null || regionCode == null) {
                throw invalid();
            }
            result = reader.shooting(memberId, photoStyleId, regionCode);
        } else {
            // 촬영 전용 값은 받지 않음
            if (photoStyleId != null || regionCode != null || editItems == null || editItems.isEmpty()
                    || editItems.size() > MAX_EDIT_ITEMS || editItems.stream().anyMatch(Objects::isNull)
                    || new HashSet<>(editItems).size() != editItems.size()) {
                throw invalid();
            }
            result = reader.editing(memberId, editItems);
        }

        // 잘못된 프로필 저장값이 하나라도 있으면 서명 전에 요청 전체를 실패시킴 (전문가 목록과 같은 기준)
        for (var expert : result.experts()) {
            profileImageValidator.validate(expert.expertId(), expert.profileImageKey());
        }
        Map<String, String> urls = new HashMap<>();
        return result.experts().stream().map(expert -> new ExpertRecommendationResponse(
                expert.expertId(), expert.nickname(), imageUrls.resolve(expert.profileImageKey(), urls),
                expert.rating(), expert.reviewCount(), expert.basePrice(),
                result.portfolioImageKeys().getOrDefault(expert.expertId(), List.of()).stream()
                        .map(key -> imageUrls.resolve(key, urls)).filter(Objects::nonNull).toList())).toList();
    }

    // 요청서 작성 흐름(AI 초안, 등록)과 같이 온보딩을 마친 회원만 사용
    private void requireOnboarded(long memberId) {
        // 토큰은 유효하지만 회원이 없으면(탈퇴 등) 다시 로그인하도록 401
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if (!member.isOnboarded() || member.getPrivacyAgreedAt() == null) {
            throw new BusinessException(ErrorCode.ONBOARDING_REQUIRED);
        }
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.INVALID_REQUEST);
    }
}
