package cloud.picon.backend.domain.contest.controller;

import cloud.picon.backend.domain.contest.dto.MyContestVoteResponse;
import cloud.picon.backend.global.apipayload.ApiResponse;
import cloud.picon.backend.global.apipayload.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Contests", description = "콘테스트")
public interface MyContestVoteControllerDocs {
    @Operation(summary = "나의 콘테스트 투표 내역 조회", security = @SecurityRequirement(name = "bearerAuth"),
            description = """
                    로그인 회원 본인의 투표만 조회합니다. 취소된 투표는 제외하고 종료된 회차의 투표도 포함합니다.
                    투표 등록 시각 내림차순으로 정렬하며 같은 시각이면 voteId가 큰 순서입니다.
                    voteCount는 작품별 전체 회원의 득표 수이고 totalElements는 본인이 남긴 전체 투표 수입니다.
                    투표가 없거나 페이지 범위를 초과하면 200과 빈 content를 반환합니다.
                    """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
                    useReturnTypeSchema = true),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "요청 값이 올바르지 않습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "INVALID_REQUEST", "message": "요청 값이 올바르지 않습니다."}
                            """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인이 필요합니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "UNAUTHORIZED", "message": "로그인이 필요합니다."}
                            """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류가 발생했습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "INTERNAL_ERROR", "message": "서버 오류가 발생했습니다."}
                            """)))
    })
    ResponseEntity<ApiResponse<PageResponse<MyContestVoteResponse>>> find(
            @Parameter(schema = @Schema(type = "integer", defaultValue = "0", minimum = "0")) int page,
            @Parameter(schema = @Schema(type = "integer", defaultValue = "10", minimum = "1", maximum = "100")) int size,
            @Parameter(hidden = true) Long memberId);
}
