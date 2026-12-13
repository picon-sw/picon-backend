package cloud.picon.backend.domain.member.controller;

import cloud.picon.backend.domain.member.dto.MyPageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Members")
public interface MyPageControllerDocs {
    @Operation(summary = "마이페이지 조회", security = @SecurityRequirement(name = "bearerAuth"),
            description = "로그인 회원의 프로필, 관심 분야, 취향과 활동 건수를 조회합니다. 온보딩 전에도 조회할 수 있습니다. "
                    + "미등록 프로필 정보와 관심 분야는 null, 취향은 빈 배열, 활동 건수는 0으로 반환합니다.")
    @ApiResponse(responseCode = "200", description = "마이페이지 조회 성공", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "토큰 누락·만료·위조, 또는 회원이 없음",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {"isSuccess": false, "code": "UNAUTHORIZED", "message": "로그인이 필요합니다."}
                    """)))
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<MyPageResponse>> find(
            @Parameter(hidden = true) Long memberId);
}
