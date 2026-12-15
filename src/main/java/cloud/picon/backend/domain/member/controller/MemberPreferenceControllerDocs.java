package cloud.picon.backend.domain.member.controller;

import cloud.picon.backend.domain.member.dto.MemberPreferenceRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Members", description = "회원")
public interface MemberPreferenceControllerDocs {

    @Operation(summary = "관심 분야 및 사진 취향 수정", security = @SecurityRequirement(name = "bearerAuth"),
            description = """
                    온보딩을 완료한 로그인 회원 본인의 취향 전체를 교체합니다.
                    serviceType과 moods를 함께 전달하세요. 분위기는 null과 중복 없이 1~3개입니다.
                    선택 순서는 저장하지 않습니다. 수정 후 GET /api/members/me에서 확인할 수 있습니다.
                    """)
    @ApiResponse(responseCode = "200", description = "취향 수정 완료",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {"isSuccess": true, "code": "OK", "message": "요청에 성공했습니다."}
                    """)))
    @ApiResponse(responseCode = "400", description = "필수값 누락, 잘못된 값, 개수 또는 중복",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {"isSuccess": false, "code": "INVALID_REQUEST", "message": "요청 값이 올바르지 않습니다."}
                    """)))
    @ApiResponse(responseCode = "401", description = "인증 실패 또는 회원 미존재",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {"isSuccess": false, "code": "UNAUTHORIZED", "message": "로그인이 필요합니다."}
                    """)))
    @ApiResponse(responseCode = "409", description = "온보딩 미완료",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {"isSuccess": false, "code": "INVALID_STATUS", "message": "현재 상태에서는 처리할 수 없습니다."}
                    """)))
    @ApiResponse(responseCode = "500", description = "저장 오류",
            content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                    {"isSuccess": false, "code": "INTERNAL_ERROR", "message": "서버 오류가 발생했습니다."}
                    """)))
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<Void>> replace(
            @Parameter(hidden = true) Long memberId, MemberPreferenceRequest request);
}
