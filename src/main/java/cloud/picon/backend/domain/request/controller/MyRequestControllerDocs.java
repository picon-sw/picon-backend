package cloud.picon.backend.domain.request.controller;

import cloud.picon.backend.domain.request.dto.MyRequestPageResponse;
import cloud.picon.backend.global.apipayload.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Requests", description = "의뢰")
public interface MyRequestControllerDocs {
    @Operation(summary = "나의 의뢰 목록 조회", security = @SecurityRequirement(name = "bearerAuth"),
            description = "로그인 회원의 의뢰를 최신순으로 조회합니다. 탭별 건수는 필터 및 페이지와 독립적입니다. "
                    + "예약 상태로 분류할 수 없는 일부 의뢰는 진행 중 탭에 UNKNOWN으로 표시합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "조회 성공"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "400", description = "잘못된 상태 또는 페이지 입력"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 실패"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류")
    })
    ResponseEntity<ApiResponse<MyRequestPageResponse>> find(
            @Parameter(description = "목록 구분용 상태. 생략하면 전체 조회. 응답 항목의 status는 저장된 RequestStatus",
                    schema = @Schema(allowableValues = {"IN_PROGRESS", "COMPLETED"})) String status,
            @Parameter(description = "0부터 시작하는 페이지 번호",
                    schema = @Schema(defaultValue = "0", minimum = "0")) int page,
            @Parameter(description = "페이지 크기 (1~100)",
                    schema = @Schema(defaultValue = "10", minimum = "1", maximum = "100")) int size,
            @Parameter(hidden = true) Long memberId);
}
