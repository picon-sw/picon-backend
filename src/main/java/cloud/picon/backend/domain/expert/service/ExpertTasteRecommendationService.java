package cloud.picon.backend.domain.expert.service;

import cloud.picon.backend.domain.expert.dto.ExpertResponse;
import cloud.picon.backend.domain.expert.dto.ExpertSearchCondition;
import cloud.picon.backend.domain.expert.dto.ExpertSort;
import cloud.picon.backend.domain.expert.entity.Specialty;
import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.domain.member.entity.ServiceType;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// 홈 화면 취향 맞춤 전문가: 온보딩에서 고른 필요한 도움(촬영·보정)에 맞는 전문가를 평점순으로 추천
@Service
@RequiredArgsConstructor
public class ExpertTasteRecommendationService {

    static final int MAX_SIZE = 20;

    private final MemberRepository memberRepository;
    private final ExpertService expertService;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<ExpertResponse> recommend(long memberId, int size) {
        if (size < 1 || size > MAX_SIZE) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        Member member = requireOnboarded(memberId);
        // 전문가 목록 검색과 같은 조회·응답을 쓰고, 분야만 회원 취향으로 정함
        ExpertSearchCondition condition = new ExpertSearchCondition(null, specialtyOf(member.getServiceType()),
                null, null, List.of(), null, null, null, null, ExpertSort.RATING, 0, size);
        return expertService.search(condition, memberId).content();
    }

    // 촬영과 보정을 모두 고른 회원은 분야를 제한하지 않음
    private static Specialty specialtyOf(ServiceType serviceType) {
        if (serviceType == null) {
            return null;
        }
        return switch (serviceType) {
            case SHOOTING -> Specialty.SHOOTING;
            case EDITING -> Specialty.EDITING;
            case SHOOTING_EDITING -> null;
        };
    }

    // 요청서 기반 작가 추천과 같은 기준: 온보딩과 개인정보 동의를 마친 회원만 사용
    private Member requireOnboarded(long memberId) {
        // 토큰은 유효하지만 회원이 없으면(탈퇴 등) 다시 로그인하도록 401
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if (!member.isOnboarded() || member.getPrivacyAgreedAt() == null) {
            throw new BusinessException(ErrorCode.ONBOARDING_REQUIRED);
        }
        return member;
    }
}
