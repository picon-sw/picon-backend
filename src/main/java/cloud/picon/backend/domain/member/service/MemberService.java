package cloud.picon.backend.domain.member.service;

import cloud.picon.backend.domain.member.dto.OnboardingRequest;
import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.domain.member.entity.MemberMood;
import cloud.picon.backend.domain.member.repository.MemberMoodRepository;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberRepository memberRepository;
    private final MemberMoodRepository memberMoodRepository;
    private final ProfileImageUploadService profileImages;
    private final TransactionTemplate transactions;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void completeOnboarding(Long memberId, OnboardingRequest request) {
        if (request.profileImageKey() != null) {
            // 회원 오류가 이미지 오류보다 우선한다. 잠금 없이 먼저 확인한 후 S3를 호출한다.
            requirePending(memberRepository.findById(memberId));
            try {
                profileImages.validateUploadedKey(memberId, request.profileImageKey());
            } catch (BusinessException | IllegalStateException error) {
                // 확인 도중 완료 또는 탈퇴한 경우에도 회원 오류를 우선한다.
                requirePending(memberRepository.findById(memberId));
                throw error;
            }
        }

        transactions.executeWithoutResult(status -> saveOnboarding(memberId, request));
    }

    private Member requirePending(Optional<Member> result) {
        // 토큰은 유효하지만 회원이 없으면(탈퇴 등) 다시 로그인하도록 401
        Member member = result.orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if (member.isOnboarded()) {
            throw new BusinessException(ErrorCode.INVALID_STATUS);
        }
        return member;
    }

    private void saveOnboarding(Long memberId, OnboardingRequest request) {
        // S3 확인 중 다른 요청이 완료됐을 수 있으므로 잠금 획득 후 다시 검사한다.
        Member member = requirePending(memberRepository.findByIdForUpdate(memberId));
        if (request.profileImageKey() != null) {
            member.changeProfileImage(request.profileImageKey());
        }
        member.completeOnboarding(request.nickname().strip(), request.birth(), request.gender(),
                request.phoneNumber(), request.serviceType(), request.marketingAgreed(), LocalDateTime.now());
        memberMoodRepository.saveAll(request.moods().stream()
                .map(mood -> new MemberMood(member, mood))
                .toList());
    }
}
