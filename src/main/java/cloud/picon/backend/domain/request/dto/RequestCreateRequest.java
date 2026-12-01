package cloud.picon.backend.domain.request.dto;

import cloud.picon.backend.domain.edititem.EditItem;
import cloud.picon.backend.domain.mood.Mood;
import cloud.picon.backend.domain.request.entity.enums.BudgetRange;
import cloud.picon.backend.domain.request.entity.enums.EditIntensity;
import cloud.picon.backend.domain.request.entity.enums.RequestServiceType;
import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

// 형식만 여기서 검사하고, 서비스 유형별 필수·금지 값은 서비스에서 검사
public record RequestCreateRequest(
        @Schema(description = "SHOOTING(촬영) 또는 EDITING(보정)")
        @NotNull RequestServiceType serviceType,
        @Schema(description = "프론트에서 만든 제목, 최대 100자")
        @NotBlank @Size(max = 100) String title,
        @Schema(description = "요청 사항 (선택), 최대 500자")
        @Size(max = 500) String requirement,
        @Schema(description = "참고 사진 키 (선택)")
        @Size(max = 200) String referenceImageKey,
        @Schema(description = "요청을 보낼 전문가 ID 1~5개")
        @NotNull @Size(min = 1, max = 5) List<@NotNull Long> expertIds,

        @Schema(description = "촬영: 사진 스타일 소분류 ID")
        Long photoStyleId,
        @Schema(description = "촬영: 지역 목록 API의 regionCode")
        Long regionCode,
        @Schema(description = "촬영: 상세 장소, 최대 100자")
        @Size(max = 100) String locationDetail,
        @Schema(description = "촬영: 희망 날짜 (YYYY-MM-DD), 오늘(한국 시간) 이후")
        LocalDate preferredDate,
        @Schema(description = "촬영: 희망 시간 (HH:mm)", type = "string", example = "14:00")
        @JsonFormat(pattern = "HH:mm") LocalTime preferredTime,
        @Schema(description = "촬영: 인원 1~20")
        @Min(1) @Max(20) Integer peopleCount,
        @Schema(description = "촬영: 예산 구간")
        BudgetRange budgetRange,
        @Schema(description = "촬영: 분위기 0~3개 (선택)")
        @Size(max = 3) List<@NotNull Mood> moods,

        @Schema(description = "보정: 보정 강도")
        EditIntensity editIntensity,
        @Schema(description = "보정: 보정 항목 1~6개")
        @Size(max = 6) List<@NotNull EditItem> editItems,
        @Schema(description = "보정: 보정할 사진 키 1~30개")
        @Size(max = 30) List<@NotBlank @Size(max = 200) String> toEditImageKeys) {
}
