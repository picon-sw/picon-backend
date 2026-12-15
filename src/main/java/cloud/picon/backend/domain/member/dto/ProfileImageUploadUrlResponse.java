package cloud.picon.backend.domain.member.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record ProfileImageUploadUrlResponse(
        @Schema(description = "온보딩에 전달할 객체 키", requiredMode = Schema.RequiredMode.REQUIRED)
        String imageKey,
        @Schema(description = "S3 PUT URL", requiredMode = Schema.RequiredMode.REQUIRED)
        String uploadUrl,
        @Schema(description = "URL 유효시간(초)", requiredMode = Schema.RequiredMode.REQUIRED)
        long expiresIn) {
}
