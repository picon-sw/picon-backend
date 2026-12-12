package cloud.picon.backend.domain.member.dto;

import cloud.picon.backend.domain.member.entity.ServiceType;
import cloud.picon.backend.domain.mood.Mood;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@JsonInclude(JsonInclude.Include.ALWAYS)
public record MyPageResponse(
        @Schema(types = {"string", "null"}) String nickname,
        @Schema(description = "프로필 이미지 조회 URL", types = {"string", "null"}) String profileImage,
        @Schema(types = {"string", "null"}) String introduction,
        @Schema(nullable = true, types = {"string", "null"}) ServiceType serviceType,
        List<Mood> moods,
        @Schema(description = "취소와 UNKNOWN을 포함한 내 전체 의뢰 수") long requestCount,
        @Schema(description = "내가 작성한 리뷰 수") long reviewCount,
        @Schema(description = "내 찜 목록에 노출되는 전체 전문가 수") long favoriteCount
) {
}
