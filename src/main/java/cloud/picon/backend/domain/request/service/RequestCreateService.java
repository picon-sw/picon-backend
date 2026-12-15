package cloud.picon.backend.domain.request.service;

import cloud.picon.backend.domain.expert.code.ExpertErrorCode;
import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import cloud.picon.backend.domain.photostyle.repository.PhotoStyleQueryRepository;
import cloud.picon.backend.domain.region.repository.RegionQueryRepository;
import cloud.picon.backend.domain.request.code.RequestErrorCode;
import cloud.picon.backend.domain.request.dto.RequestCreateRequest;
import cloud.picon.backend.domain.request.dto.RequestCreateResponse;
import cloud.picon.backend.domain.request.entity.enums.RequestServiceType;
import cloud.picon.backend.domain.request.repository.RequestExpertQueryRepository;
import cloud.picon.backend.domain.request.repository.RequestImageRepository;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import cloud.picon.backend.global.s3.S3ObjectReader;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;

// 값 검증과 S3 확인은 트랜잭션 밖에서 하고, 모두 통과하면 RequestWriter가 한 번에 저장
@Service
@RequiredArgsConstructor
public class RequestCreateService {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");

    private final MemberRepository memberRepository;
    private final PhotoStyleQueryRepository photoStyles;
    private final RegionQueryRepository regions;
    private final RequestExpertQueryRepository experts;
    private final RequestImageRepository imageRepository;
    private final S3ObjectReader objectReader;
    private final RequestWriter writer;

    public RequestCreateResponse create(long memberId, RequestCreateRequest request) {
        requireOnboarded(memberId);
        if (request.serviceType() == RequestServiceType.SHOOTING) {
            validateShooting(request);
        } else {
            validateEditing(request);
        }
        List<String> imageKeys = validateImageKeys(request, memberId);
        List<Long> expertIds = request.expertIds();
        if (hasDuplicates(expertIds) || expertIds.contains(memberId)) {
            throw invalid();
        }
        if (!imageKeys.isEmpty() && imageRepository.existsByImageKeyIn(imageKeys)) {
            throw invalid();
        }
        if (experts.findAvailableExpertIds(expertIds, request.serviceType().specialty()).size() != expertIds.size()) {
            throw new BusinessException(ExpertErrorCode.EXPERT_NOT_FOUND);
        }

        requireUploaded(imageKeys);

        try {
            return new RequestCreateResponse(writer.save(memberId, request));
        } catch (DataIntegrityViolationException e) {
            // 같은 사진 키로 동시에 등록한 경우처럼 확인 뒤에 생긴 제약 위반
            throw invalid();
        }
    }

    // 사진마다 S3 확인을 동시에 보내 가장 늦은 응답만큼만 기다린다. 결과는 요청 순서대로 판단한다.
    private void requireUploaded(List<String> keys) {
        if (keys.isEmpty()) {
            return;
        }
        List<Future<Boolean>> checks;
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            checks = keys.stream().map(key -> executor.submit(() -> objectReader.exists(key))).toList();
        } // close()가 모든 확인이 끝날 때까지 기다림
        for (Future<Boolean> check : checks) {
            if (!uploaded(check)) {
                throw new BusinessException(RequestErrorCode.IMAGE_NOT_FOUND);
            }
        }
    }

    private static boolean uploaded(Future<Boolean> check) {
        try {
            return check.get();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException("Unable to check object");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Unable to check object");
        }
    }

    // 온보딩에서 개인정보 수집·이용에 동의한 회원만 요청서를 보낼 수 있음
    private void requireOnboarded(long memberId) {
        // 토큰은 유효하지만 회원이 없으면(탈퇴 등) 다시 로그인하도록 401
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if (!member.isOnboarded() || member.getPrivacyAgreedAt() == null) {
            throw new BusinessException(ErrorCode.ONBOARDING_REQUIRED);
        }
    }

    private void validateShooting(RequestCreateRequest request) {
        // 보정 전용 값은 받지 않음
        if (request.editIntensity() != null || !isEmpty(request.editItems()) || !isEmpty(request.toEditImageKeys())) {
            throw invalid();
        }
        if (request.photoStyleId() == null || request.regionCode() == null
                || !StringUtils.hasText(request.locationDetail()) || request.preferredDate() == null
                || request.preferredTime() == null || request.peopleCount() == null || request.budgetRange() == null
                || hasDuplicates(request.moods())) {
            throw invalid();
        }
        if (request.preferredDate().isBefore(LocalDate.now(KOREA))
                || !photoStyles.isLeaf(request.photoStyleId()) || !regions.isSelectable(request.regionCode())) {
            throw invalid();
        }
    }

    private void validateEditing(RequestCreateRequest request) {
        // 촬영 전용 값은 받지 않음
        if (request.photoStyleId() != null || request.regionCode() != null || request.locationDetail() != null
                || request.preferredDate() != null || request.preferredTime() != null
                || request.peopleCount() != null || request.budgetRange() != null || !isEmpty(request.moods())) {
            throw invalid();
        }
        if (request.editIntensity() == null || isEmpty(request.editItems()) || hasDuplicates(request.editItems())
                || isEmpty(request.toEditImageKeys())) {
            throw invalid();
        }
    }

    // 참고 사진과 보정할 사진 키를 합쳐, 중복 없이 모두 본인이 발급받은 키인지 확인
    private static List<String> validateImageKeys(RequestCreateRequest request, long memberId) {
        List<String> keys = new ArrayList<>();
        if (request.referenceImageKey() != null) {
            keys.add(request.referenceImageKey());
        }
        if (request.toEditImageKeys() != null) {
            keys.addAll(request.toEditImageKeys());
        }
        if (hasDuplicates(keys)
                || !keys.stream().allMatch(key -> RequestImageUploadService.RequestImageKey.isOwnedBy(key, memberId))) {
            throw invalid();
        }
        return keys;
    }

    private static boolean isEmpty(Collection<?> values) {
        return values == null || values.isEmpty();
    }

    private static boolean hasDuplicates(Collection<?> values) {
        return values != null && new HashSet<>(values).size() != values.size();
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.INVALID_REQUEST);
    }
}
