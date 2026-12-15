package cloud.picon.backend.domain.contest.dto;

import cloud.picon.backend.domain.contest.entity.ContestCategory;
import cloud.picon.backend.domain.contest.entity.ContestStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public record MyContestVoteResponse(
        long entryId,
        String title,
        @Schema(description = "출품작 이미지 조회 URL") String imageUrl,
        @JsonInclude(JsonInclude.Include.ALWAYS)
        @Schema(description = "출품 전문가 닉네임", nullable = true, types = {"string", "null"}) String authorName,
        ContestCategory category,
        @Schema(description = "모든 회원이 해당 작품에 남긴 전체 득표 수") long voteCount,
        @Schema(description = "내 투표 등록 시각(UTC)", example = "2026-12-15T03:00:00Z") OffsetDateTime votedAt,
        long contestId,
        String contestTitle,
        @Schema(description = "저장된 CLOSED를 우선하고 KST 시작일과 종료일을 포함해 판단한 상태")
        ContestStatus contestStatus,
        LocalDate startDate,
        LocalDate endDate
) {}
