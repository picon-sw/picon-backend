package cloud.picon.backend.domain.member.service;

import cloud.picon.backend.domain.favorite.repository.MyFavoriteRepository;
import cloud.picon.backend.domain.member.entity.ServiceType;
import cloud.picon.backend.domain.member.repository.MemberMoodRepository;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import cloud.picon.backend.domain.mood.Mood;
import cloud.picon.backend.domain.request.repository.RequestRepository;
import cloud.picon.backend.domain.review.repository.ReviewRepository;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MyPageQueryService {
    private final MemberRepository members;
    private final MemberMoodRepository moods;
    private final RequestRepository requests;
    private final ReviewRepository reviews;
    private final MyFavoriteRepository favorites;

    @Transactional(readOnly = true)
    public Data find(long memberId) {
        var member = members.findById(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        return new Data(member.getNickname(), member.getProfileImage(), member.getIntroduction(),
                member.getServiceType(), moods.findMoodsByMemberId(memberId),
                requests.countByMember_Id(memberId), reviews.countByRequesterMemberId(memberId),
                favorites.countVisibleByMemberId(memberId));
    }

    public record Data(String nickname, String profileImageKey, String introduction, ServiceType serviceType,
                       List<Mood> moods, long requestCount, long reviewCount, long favoriteCount) {
    }
}
