package cloud.picon.backend.domain.contest.controller;

import cloud.picon.backend.domain.contest.dto.CurrentContestResponse;
import cloud.picon.backend.global.apipayload.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Contests", description = "콘테스트")
public interface ContestControllerDocs {

    @Operation(summary = "현재 콘테스트 회차 조회", security = @SecurityRequirement(name = "bearerAuth"),
            description = "한국 시간(KST) 시작일 00:00부터 종료일 다음 날 00:00 전까지 OPEN입니다. "
                    + "시작 전은 UPCOMING, 종료 후는 CLOSED이며 저장된 CLOSED는 재개하지 않습니다. "
                    + "유효한 OPEN 회차를 우선하며, 없으면 전체 회차에서 선택합니다. "
                    + "시작일이 가장 늦고 동률이면 ID가 가장 큰 회차를 반환합니다.")
    @ApiResponses({
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200",
                    description = "조회 성공. 회차가 하나도 없으면 result를 생략합니다."),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "인증 실패",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "UNAUTHORIZED", "message": "로그인이 필요합니다."}
                            """))),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "500", description = "서버 오류",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "INTERNAL_ERROR", "message": "서버 오류가 발생했습니다."}
                            """)))
    })
    ResponseEntity<ApiResponse<CurrentContestResponse>> getCurrent();
}
