package cloud.picon.backend.domain.expert.dto;

import cloud.picon.backend.domain.expert.entity.Specialty;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

public record PortfolioImageResponse(
        Long imageId,
        Long expertId,
        String expertNickname,
        String imageUrl,
        Specialty specialty,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @Schema(nullable = true, types = {"string", "null"}) String expertProfileImageUrl
) {
}
