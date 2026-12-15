package cloud.picon.backend.domain.member.service;

import cloud.picon.backend.domain.member.dto.MemberPreferenceRequest;
import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.domain.member.entity.MemberMood;
import cloud.picon.backend.domain.member.repository.MemberMoodRepository;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;

@Service
@RequiredArgsConstructor
public class MemberPreferenceService {
    private final MemberRepository members;
    private final MemberMoodRepository moods;

    @Transactional
    public void replace(Long memberId, MemberPreferenceRequest request) {
        Member member = members.findByIdForUpdate(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if (!member.isOnboarded()) {
            throw new BusinessException(ErrorCode.INVALID_STATUS);
        }

        // 공통 항목은 그대로 두어 INSERT와 DELETE의 실행 순서에 의존하지 않는다.
        var additions = new LinkedHashSet<>(request.moods());
        for (MemberMood current : moods.findAllByMemberId(memberId)) {
            if (!additions.remove(current.getMood())) {
                moods.delete(current);
            }
        }
        member.changeServiceType(request.serviceType());
        for (var mood : additions) {
            moods.save(new MemberMood(member, mood));
        }
    }
}
