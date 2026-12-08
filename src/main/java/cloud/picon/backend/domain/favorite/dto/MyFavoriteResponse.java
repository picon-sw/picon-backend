package cloud.picon.backend.domain.favorite.dto;

import cloud.picon.backend.domain.expert.dto.ExpertPhotoStyleResponse;
import cloud.picon.backend.domain.expert.dto.ExpertSpecialtyResponse;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.util.List;

public record MyFavoriteResponse(
        Long expertId, String nickname,
        @Schema(nullable = true, types = {"string", "null"}) String profileImage,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @Schema(nullable = true, types = {"string", "null"}) String representativeImage,
        @Schema(nullable = true, types = {"string", "null"}) String introduction,
        @Schema(nullable = true, types = {"integer", "null"}) Integer startingPrice,
        BigDecimal rating, int reviewCount, @JsonProperty("isFavorite") boolean isFavorite,
        List<ExpertPhotoStyleResponse> photoStyles, List<ExpertSpecialtyResponse> specialties
) {
}
