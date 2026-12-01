package cloud.picon.backend.domain.request.controller;

import cloud.picon.backend.domain.request.dto.RequestDraftRequest;
import cloud.picon.backend.domain.request.dto.RequestDraftResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Requests", description = "의뢰")
public interface RequestDraftControllerDocs {

    @Operation(summary = "요청 사항 초안 생성 (AI)", security = @SecurityRequirement(name = "bearerAuth"), description = """
            업로드한 참고 사진 1장을 AI가 분석해 요청서 작성 화면에 채울 초안을 만듭니다. 결과는 저장하지 않습니다.
            온보딩(개인정보 수집·이용 동의 포함)을 마친 회원만 호출할 수 있습니다.
            imageKey는 업로드 URL 발급 API로 받아 실제로 업로드한 본인의 키여야 합니다.
            valid가 false면 분석할 수 없는 사진(문서, 스크린샷, 흐린 사진 등)이고 나머지는 빈 값입니다.
            categoryGroupId / categoryTypeId / categoryId는 사진 스타일 대분류 / 중분류 / 소분류 ID이며,
            판단이 어려운 단계와 그 아래 단계는 null입니다.
            moods는 최대 3개, requestText는 최대 100자이며 쓸 내용이 없으면 빈 문자열입니다.
            보정 요청서에는 사진 스타일과 분위기가 없어서, 보정(EDITING)은 requestText만 채웁니다.
            회원당 하루(한국 시간) 20회까지 호출할 수 있습니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OK: 성공 (valid가 false인 경우 포함)"),
            @ApiResponse(responseCode = "400", description = "INVALID_REQUEST: 값 누락, 잘못된 serviceType, 본인 키가 아님",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INVALID_REQUEST", value = """
                            {"isSuccess":false,"code":"INVALID_REQUEST","message":"요청 값이 올바르지 않습니다."}
                            """))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 인증 누락, 유효하지 않은 토큰 또는 없는 회원",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "UNAUTHORIZED", value = """
                            {"isSuccess":false,"code":"UNAUTHORIZED","message":"로그인이 필요합니다."}
                            """))),
            @ApiResponse(responseCode = "403", description = "ONBOARDING_REQUIRED: 온보딩(개인정보 수집·이용 동의) 미완료",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "ONBOARDING_REQUIRED", value = """
                            {"isSuccess":false,"code":"ONBOARDING_REQUIRED","message":"온보딩을 먼저 완료해 주세요."}
                            """))),
            @ApiResponse(responseCode = "404", description = "IMAGE_NOT_FOUND: 사진이 업로드되지 않음",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "IMAGE_NOT_FOUND", value = """
                            {"isSuccess":false,"code":"IMAGE_NOT_FOUND","message":"업로드된 사진을 찾을 수 없습니다."}
                            """))),
            @ApiResponse(responseCode = "429", description = "TOO_MANY_REQUESTS: 하루 호출 횟수 초과",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "TOO_MANY_REQUESTS", value = """
                            {"isSuccess":false,"code":"TOO_MANY_REQUESTS","message":"오늘 사용할 수 있는 횟수를 모두 사용했습니다."}
                            """))),
            @ApiResponse(responseCode = "502", description = "AI_SERVER_ERROR: AI 호출 실패 또는 시간 초과",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "AI_SERVER_ERROR", value = """
                            {"isSuccess":false,"code":"AI_SERVER_ERROR","message":"AI 요청 사항을 만들지 못했습니다. 잠시 후 다시 시도해 주세요."}
                            """))),
            @ApiResponse(responseCode = "500", description = "INTERNAL_ERROR: 서버 오류",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INTERNAL_ERROR", value = """
                            {"isSuccess":false,"code":"INTERNAL_ERROR","message":"서버 오류가 발생했습니다."}
                            """)))
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<RequestDraftResponse>> createDraft(
            RequestDraftRequest request, @Parameter(hidden = true) Long memberId);
}
