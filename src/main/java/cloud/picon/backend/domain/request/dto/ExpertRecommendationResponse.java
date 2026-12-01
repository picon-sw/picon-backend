package cloud.picon.backend.domain.request.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

public record ExpertRecommendationResponse(
        long expertId,
        String nickname,
        @Schema(description = "프로필 사진 URL, 없으면 null", nullable = true, types = {"string", "null"})
        String profileImage,
        @Schema(description = "평균 별점", example = "4.5")
        BigDecimal rating,
        int reviewCount,
        @Schema(description = "요청 유형(촬영/보정)의 최소 가격")
        int basePrice,
        @Schema(description = "요청 유형과 같은 포트폴리오 사진 중 최신 최대 3장 URL")
        List<String> portfolioImages) {
}
