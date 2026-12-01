package cloud.picon.backend.domain.request.service;

import cloud.picon.backend.domain.expert.repository.ExpertRepository;
import cloud.picon.backend.domain.member.entity.Member;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import cloud.picon.backend.domain.photostyle.repository.PhotoStyleRepository;
import cloud.picon.backend.domain.region.repository.RegionRepository;
import cloud.picon.backend.domain.request.dto.RequestCreateRequest;
import cloud.picon.backend.domain.request.entity.Request;
import cloud.picon.backend.domain.request.entity.RequestEditItem;
import cloud.picon.backend.domain.request.entity.RequestImage;
import cloud.picon.backend.domain.request.entity.enums.RequestImageType;
import cloud.picon.backend.domain.request.entity.RequestMood;
import cloud.picon.backend.domain.request.entity.RequestRecipient;
import cloud.picon.backend.domain.request.entity.enums.RequestServiceType;
import cloud.picon.backend.domain.request.repository.RequestEditItemRepository;
import cloud.picon.backend.domain.request.repository.RequestImageRepository;
import cloud.picon.backend.domain.request.repository.RequestMoodRepository;
import cloud.picon.backend.domain.request.repository.RequestRecipientRepository;
import cloud.picon.backend.domain.request.repository.RequestRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

// 검증을 마친 요청서와 사진·분위기·보정 항목·받는 전문가를 한 트랜잭션으로 저장
@Component
@RequiredArgsConstructor
public class RequestWriter {

    private final MemberRepository memberRepository;
    private final ExpertRepository expertRepository;
    private final PhotoStyleRepository photoStyleRepository;
    private final RegionRepository regionRepository;
    private final RequestRepository requestRepository;
    private final RequestImageRepository imageRepository;
    private final RequestMoodRepository moodRepository;
    private final RequestEditItemRepository editItemRepository;
    private final RequestRecipientRepository recipientRepository;

    @Transactional
    public long save(long memberId, RequestCreateRequest body) {
        Member member = memberRepository.getReferenceById(memberId);
        String title = body.title().strip();
        String requirement = blankToNull(body.requirement());
        Request request = body.serviceType() == RequestServiceType.SHOOTING
                ? Request.shooting(member, title, requirement,
                photoStyleRepository.getReferenceById(body.photoStyleId()),
                regionRepository.getReferenceById(body.regionCode()), body.locationDetail().strip(),
                body.preferredDate(), body.preferredTime(), body.peopleCount().shortValue(),
                body.budgetRange())
                : Request.editing(member, title, requirement, body.editIntensity());
        requestRepository.save(request);

        List<RequestImage> images = new ArrayList<>();
        if (body.referenceImageKey() != null) {
            images.add(new RequestImage(request, body.referenceImageKey(), RequestImageType.REFERENCE));
        }
        if (body.toEditImageKeys() != null) {
            body.toEditImageKeys().forEach(key -> images.add(new RequestImage(request, key, RequestImageType.TO_EDIT)));
        }
        imageRepository.saveAll(images);
        if (body.moods() != null) {
            moodRepository.saveAll(body.moods().stream().map(mood -> new RequestMood(request, mood)).toList());
        }
        if (body.editItems() != null) {
            editItemRepository.saveAll(body.editItems().stream().map(item -> new RequestEditItem(request, item)).toList());
        }
        recipientRepository.saveAll(body.expertIds().stream()
                .map(id -> new RequestRecipient(request, expertRepository.getReferenceById(id))).toList());
        return request.getId();
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
