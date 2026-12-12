package cloud.picon.backend.domain.contest.dto;

import cloud.picon.backend.domain.contest.entity.ContestStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

public record CurrentContestResponse(
        Long contestId,
        String title,
        String description,
        LocalDate startDate,
        LocalDate endDate,
        @Schema(description = "배너 미등록 시 null", nullable = true, types = {"string", "null"})
        String thumbnailUrl,
        ContestStatus status
) {
}
