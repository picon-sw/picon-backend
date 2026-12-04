package cloud.picon.backend.domain.review.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.node.ArrayNode;

import java.time.OffsetDateTime;

public record ExpertReviewResponse(
        long reviewId, int rating, ArrayNode reviewTags, String reviewContent,
        @Schema(example = "2026-11-26T09:00:00Z") OffsetDateTime createdAt,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @Schema(description = "의뢰자 닉네임. 등록된 닉네임이 없으면 null", types = {"string", "null"})
        String reviewerNickname,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @Schema(description = "촬영은 소분류 기반 표시명, 보정은 사진 보정. 촬영 소분류가 없으면 null",
                example = "졸업사진 촬영", types = {"string", "null"})
        String serviceName
) {
}
