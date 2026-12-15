package cloud.picon.backend.domain.review.controller;

import cloud.picon.backend.domain.review.dto.MyReviewResponse;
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

@Tag(name = "Reviews", description = "리뷰")
public interface MyReviewControllerDocs {
    @Operation(summary = "내가 작성한 리뷰 목록 조회", security = @SecurityRequirement(name = "bearerAuth"),
            description = """
                    로그인 회원이 의뢰자로 작성한 리뷰를 최신 작성순으로 반환합니다.
                    작성 시각이 같으면 reviewId 내림차순입니다. totalElements는 마이페이지 reviewCount와
                    같은 기준의 작성 리뷰 수입니다. 리뷰가 없거나 페이지 범위를 넘으면 200과 빈 content를 반환합니다.
                    """)
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공",
                    useReturnTypeSchema = true),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "페이지 형식 또는 범위 오류",
                    content = @Content(mediaType = "application/json",
                            examples = @ExampleObject(value = ReviewControllerDocs.INVALID))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 실패 또는 회원 없음",
                    content = @Content(mediaType = "application/json",
                            examples = @ExampleObject(value = ReviewControllerDocs.UNAUTHORIZED))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류",
                    content = @Content(mediaType = "application/json",
                            examples = @ExampleObject(value = ReviewControllerDocs.INTERNAL)))
    })
    ResponseEntity<ApiResponse<PageResponse<MyReviewResponse>>> find(
            @Parameter(schema = @Schema(type = "integer", defaultValue = "0", minimum = "0")) int page,
            @Parameter(schema = @Schema(type = "integer", defaultValue = "10", minimum = "1", maximum = "100")) int size,
            @Parameter(hidden = true) Long memberId);
}
