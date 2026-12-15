package cloud.picon.backend.domain.review.service;

import cloud.picon.backend.domain.expert.service.ExpertImageUrls;
import cloud.picon.backend.domain.expert.service.ExpertProfileImageValidator;
import cloud.picon.backend.domain.review.dto.MyReviewResponse;
import cloud.picon.backend.domain.review.repository.MyReviewQueryRepository;
import cloud.picon.backend.global.apipayload.PageResponse;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MyReviewService {
    private final MyReviewQueryRepository repository;
    private final ExpertProfileImageValidator imageValidator;
    private final ExpertImageUrls images;
    private final JsonMapper mapper;

    @Transactional(readOnly = true)
    public PageResponse<MyReviewResponse> find(long memberId, int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        long total = repository.countForMember(memberId)
                .orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));
        if ((long) page * size >= total) {
            return PageResponse.of(List.of(), page, size, total);
        }

        var urls = new HashMap<String, String>();
        var content = repository.find(memberId, page, size).stream().map(row -> {
            imageValidator.validate(row.expertId(), row.imageKey());
            return new MyReviewResponse(row.reviewId(), row.expertId(), row.expertNickname(),
                    images.resolve(row.imageKey(), urls), row.reservationId(), row.requestId(),
                    row.serviceType(), row.rating(), row.reviewContent(), readTags(row.reviewTags()),
                    row.createdAt().atOffset(ZoneOffset.UTC));
        }).toList();
        return PageResponse.of(content, page, size, total);
    }

    private ArrayNode readTags(String json) {
        if (json == null) {
            return null;
        }
        if (mapper.readTree(json) instanceof ArrayNode tags) {
            return tags;
        }
        throw new BusinessException(ErrorCode.INTERNAL_ERROR);
    }
}
