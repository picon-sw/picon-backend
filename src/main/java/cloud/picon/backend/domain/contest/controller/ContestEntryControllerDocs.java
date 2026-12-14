package cloud.picon.backend.domain.contest.controller;

import cloud.picon.backend.domain.contest.dto.ContestEntryPageResponse;
import cloud.picon.backend.domain.contest.dto.ContestEntrySort;
import cloud.picon.backend.domain.contest.entity.ContestCategory;
import cloud.picon.backend.global.apipayload.ApiResponse;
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
public interface ContestEntryControllerDocs {
    @Operation(summary = "콘테스트 출품작 목록 조회", security = @SecurityRequirement(name = "bearerAuth"),
            description = "인기순은 득표 수 내림차순, 이름순은 작품 제목 오름차순, 등록순은 최신순입니다. "
                    + "동률이면 출품작 ID가 큰 순서로 반환합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "요청 값이 올바르지 않습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "INVALID_REQUEST", "message": "요청 값이 올바르지 않습니다."}
                            """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "로그인이 필요합니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "UNAUTHORIZED", "message": "로그인이 필요합니다."}
                            """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "404", description = "콘테스트를 찾을 수 없습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "CONTEST_NOT_FOUND", "message": "콘테스트를 찾을 수 없습니다."}
                            """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류가 발생했습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "INTERNAL_ERROR", "message": "서버 오류가 발생했습니다."}
                            """)))
    })
    ResponseEntity<ApiResponse<ContestEntryPageResponse>> find(
            @Parameter(description = "회차 ID") long contestId,
            @Parameter(description = "생략 시 전체 부문") ContestCategory category,
            @Parameter(schema = @Schema(implementation = ContestEntrySort.class, defaultValue = "POPULAR")) ContestEntrySort sort,
            @Parameter(schema = @Schema(type = "integer", defaultValue = "0", minimum = "0")) int page,
            @Parameter(schema = @Schema(type = "integer", defaultValue = "10", minimum = "1", maximum = "100")) int size,
            @Parameter(hidden = true) Long memberId);
}
