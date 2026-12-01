package cloud.picon.backend.domain.request.controller;

import cloud.picon.backend.domain.request.dto.RequestCreateRequest;
import cloud.picon.backend.domain.request.dto.RequestCreateResponse;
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
public interface RequestControllerDocs {

    @Operation(summary = "요청서 등록", security = @SecurityRequirement(name = "bearerAuth"), description = """
            요청서를 저장하고 고른 전문가(1~5명)에게 한 번에 보냅니다. 온보딩을 마친 회원만 등록할 수 있습니다.
            사진은 업로드 URL 발급 API로 먼저 올린 뒤 그 키를 보냅니다. 한 번 쓴 사진 키는 다시 쓸 수 없습니다.
            촬영(SHOOTING): photoStyleId(소분류), regionCode, locationDetail, preferredDate(오늘 이후),
            preferredTime(HH:mm), peopleCount(1~20), budgetRange가 필수이고 moods(0~3)는 선택입니다.
            보정(EDITING): editIntensity, editItems(1~6), toEditImageKeys(1~30)가 필수입니다.
            다른 유형의 값이 함께 오면 400입니다.
            전문가는 검색에 노출되고 해당 분야(촬영/보정)를 제공해야 하며, 본인은 고를 수 없습니다.
            요청서 상태는 REQUESTED, 받은 전문가별 응답 상태는 PENDING으로 시작합니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "CREATED: 등록 성공"),
            @ApiResponse(responseCode = "400", description = "INVALID_REQUEST: 값 누락·형식 오류, 유형과 맞지 않는 값, "
                    + "소분류가 아닌 스타일, 없는 지역, 지난 날짜, 본인 키가 아님, 이미 쓴 사진, 전문가 ID 중복·본인 포함",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INVALID_REQUEST", value = """
                            {"isSuccess":false,"code":"INVALID_REQUEST","message":"요청 값이 올바르지 않습니다."}
                            """))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 인증 누락, 유효하지 않은 토큰 또는 없는 회원",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "UNAUTHORIZED", value = """
                            {"isSuccess":false,"code":"UNAUTHORIZED","message":"로그인이 필요합니다."}
                            """))),
            @ApiResponse(responseCode = "403", description = "ONBOARDING_REQUIRED: 온보딩 미완료",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "ONBOARDING_REQUIRED", value = """
                            {"isSuccess":false,"code":"ONBOARDING_REQUIRED","message":"온보딩을 먼저 완료해 주세요."}
                            """))),
            @ApiResponse(responseCode = "404", description = "IMAGE_NOT_FOUND: 사진이 업로드되지 않음 / "
                    + "EXPERT_NOT_FOUND: 없는 전문가, 노출되지 않는 전문가, 해당 분야를 제공하지 않는 전문가",
                    content = @Content(mediaType = "application/json", examples = {
                            @ExampleObject(name = "IMAGE_NOT_FOUND", value = """
                                    {"isSuccess":false,"code":"IMAGE_NOT_FOUND","message":"업로드된 사진을 찾을 수 없습니다."}
                                    """),
                            @ExampleObject(name = "EXPERT_NOT_FOUND", value = """
                                    {"isSuccess":false,"code":"EXPERT_NOT_FOUND","message":"전문가 정보를 찾을 수 없습니다."}
                                    """)})),
            @ApiResponse(responseCode = "500", description = "INTERNAL_ERROR: 서버 오류",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INTERNAL_ERROR", value = """
                            {"isSuccess":false,"code":"INTERNAL_ERROR","message":"서버 오류가 발생했습니다."}
                            """)))
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<RequestCreateResponse>> create(
            RequestCreateRequest request, @Parameter(hidden = true) Long memberId);
}
