package cloud.picon.backend.domain.review.service;

import cloud.picon.backend.domain.expert.code.ExpertErrorCode;
import cloud.picon.backend.domain.expert.repository.ExpertDetailRepository;
import cloud.picon.backend.domain.review.dto.ExpertReviewResponse;
import cloud.picon.backend.domain.review.dto.ReviewSort;
import cloud.picon.backend.domain.review.repository.ReviewRepository;
import cloud.picon.backend.global.apipayload.PageResponse;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

import java.time.ZoneOffset;

@Service
@RequiredArgsConstructor
public class ExpertReviewQueryService {

    private final ExpertDetailRepository experts;
    private final ReviewRepository reviews;
    private final JsonMapper jsonMapper;

    @Transactional(readOnly = true)
    public PageResponse<ExpertReviewResponse> findReviews(long expertId, int page, int size, ReviewSort sort) {
        if (!experts.existsVisibleExpert(expertId)) {
            throw new BusinessException(ExpertErrorCode.EXPERT_NOT_FOUND);
        }
        long total = reviews.countByExpertId(expertId);
        var content = reviews.findPage(expertId, size, (long) page * size, sort).stream()
                .map(row -> new ExpertReviewResponse(row.reviewId(), row.rating(), readTags(row.tagsJson()),
                        row.content(), row.createdAt().atOffset(ZoneOffset.UTC), row.reviewerNickname(),
                        serviceName(row.serviceType(), row.photoStyleName())))
                .toList();
        return PageResponse.of(content, page, size, total);
    }

    private String serviceName(String serviceType, String photoStyleName) {
        return switch (serviceType) {
            case "EDITING" -> "사진 보정";
            case "SHOOTING" -> {
                if (photoStyleName == null || photoStyleName.isBlank()) {
                    yield null;
                }
                if (photoStyleName.endsWith("촬영")) {
                    yield photoStyleName;
                }
                yield photoStyleName + (photoStyleName.endsWith("사진") ? " 촬영" : "사진 촬영");
            }
            case null, default -> null;
        };
    }

    private ArrayNode readTags(String json) {
        if (json == null) {
            return null;
        }
        if (jsonMapper.readTree(json) instanceof ArrayNode tags) {
            return tags;
        }
        throw new IllegalStateException("Stored review tags must be a JSON array");
    }
}
