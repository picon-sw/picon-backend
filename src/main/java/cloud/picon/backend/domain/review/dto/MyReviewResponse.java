package cloud.picon.backend.domain.review.dto;

import cloud.picon.backend.domain.request.entity.enums.RequestServiceType;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import tools.jackson.databind.node.ArrayNode;

import java.time.OffsetDateTime;

@JsonInclude(JsonInclude.Include.ALWAYS)
@Schema(requiredProperties = {"reviewId", "expertId", "expertNickname", "profileImage", "reservationId",
        "requestId", "serviceType", "rating", "reviewContent", "reviewTags", "createdAt"})
public record MyReviewResponse(
        long reviewId,
        @Schema(description = "리뷰 대상 전문가 ID") long expertId,
        @Schema(description = "전문가 닉네임", types = {"string", "null"}) String expertNickname,
        @Schema(description = "전문가 프로필 이미지 조회 URL", types = {"string", "null"}) String profileImage,
        long reservationId,
        long requestId,
        RequestServiceType serviceType,
        @Schema(minimum = "1", maximum = "5") int rating,
        @Schema(description = "리뷰 본문", types = {"string", "null"}) String reviewContent,
        @Schema(description = "저장된 순서의 리뷰 태그. null과 빈 배열을 구분합니다.",
                implementation = String[].class, types = {"array", "null"}) ArrayNode reviewTags,
        @Schema(description = "작성 일시(UTC)", example = "2026-12-15T03:00:00Z") OffsetDateTime createdAt
) {}
