package cloud.picon.backend.domain.contest.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record ContestEntryPageResponse(
        List<Item> content, int page, int size,
        @Schema(description = "조회 조건에 맞는 출품작 수") long totalElements,
        long totalPages, boolean last,
        @Schema(description = "부문과 페이지에 관계없는 회차 전체 득표 수") long totalVoteCount
) {
    @Schema(name = "ContestEntryCard")
    public record Item(
            long entryId, String title, String imageUrl,
            @Schema(description = "출품 전문가의 회원 닉네임", nullable = true, types = {"string", "null"})
            String authorName,
            long voteCount,
            @Schema(description = "로그인 회원의 해당 작품 투표 여부") boolean voted,
            @JsonProperty("isMine")
            @Schema(description = "로그인 회원 본인의 출품작 여부", requiredMode = Schema.RequiredMode.REQUIRED,
                    examples = {"true", "false"})
            boolean isMine
    ) {}
}
