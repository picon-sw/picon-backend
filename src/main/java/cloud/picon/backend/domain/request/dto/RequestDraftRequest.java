package cloud.picon.backend.domain.request.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RequestDraftRequest(
        @Schema(description = "SHOOTING(촬영) 또는 EDITING(보정)")
        @NotNull ServiceType serviceType,
        @Schema(description = "업로드 URL 발급 API로 받아 업로드한 참고 사진 키")
        @NotBlank @Size(max = 200) String imageKey) {

    public enum ServiceType {
        SHOOTING, EDITING
    }
}
