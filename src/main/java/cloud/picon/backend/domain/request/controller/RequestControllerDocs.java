package cloud.picon.backend.domain.request.controller;

import cloud.picon.backend.domain.request.dto.RequestCreateRequest;
import cloud.picon.backend.domain.request.dto.RequestCreateResponse;
import cloud.picon.backend.domain.edititem.EditItem;
import cloud.picon.backend.domain.request.dto.ExpertRecommendationResponse;
import cloud.picon.backend.domain.request.entity.enums.RequestServiceType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

import java.util.List;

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


    @Operation(summary = "요청서 기반 작가 추천", security = @SecurityRequirement(name = "bearerAuth"), description = """
            작성 중인 요청서 조건으로 요청을 보낼 작가를 최대 20명 추천합니다. 저장하지 않으며 희망 날짜·시간은 반영하지 않습니다.
            온보딩을 마친 회원만 조회할 수 있습니다.
            촬영: ?serviceType=SHOOTING&photoStyleId={소분류 ID}&regionCode={지역 목록 API의 regionCode}
            보정: ?serviceType=EDITING&editItems=SKIN,COLOR (1~6개, 중복 불가)
            서비스 유형과 맞지 않는 값이 함께 오면 400입니다.
            대상은 검색에 노출되고 해당 분야를 제공하는 작가이며 본인은 제외합니다.
            촬영은 사진 스타일(같은 중분류 30점, 같은 대분류 15점)과 지역(같은 시군구 20점, 같은 시도 10점) 점수가
            0보다 큰 작가만 점수 → 별점 → 리뷰 수 → 작가 ID 큰 순으로 반환합니다.
            보정은 보정 작가 전체를 겹치는 보정 항목 수 → 보정 포트폴리오 보유 → 별점 → 리뷰 수 → 작가 ID 큰 순으로 반환합니다.
            basePrice는 요청 유형의 최소 가격, portfolioImages는 요청 유형 포트폴리오 최신 최대 3장 URL입니다.
            이미지 URL은 최대 600초 뒤 만료됩니다. 조건에 맞는 작가가 없으면 빈 배열입니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OK: 추천 성공 (없으면 빈 배열)"),
            @ApiResponse(responseCode = "400", description = "INVALID_REQUEST: 값 누락·형식 오류, 유형과 맞지 않는 값, "
                    + "소분류가 아닌 스타일, 없는 지역, 보정 항목 개수·중복 오류",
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
            @ApiResponse(responseCode = "500", description = "INTERNAL_ERROR: 데이터 무결성·이미지 설정 또는 서버 오류",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INTERNAL_ERROR", value = """
                            {"isSuccess":false,"code":"INTERNAL_ERROR","message":"서버 오류가 발생했습니다."}
                            """)))
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<List<ExpertRecommendationResponse>>> recommendExperts(
            @Parameter(description = "SHOOTING 또는 EDITING (필수)") RequestServiceType serviceType,
            @Parameter(description = "촬영: 사진 스타일 소분류 ID") Long photoStyleId,
            @Parameter(description = "촬영: 지역 목록 API의 regionCode") Long regionCode,
            @Parameter(description = "보정: 보정 항목 1~6개, 쉼표로 구분 (예: SKIN,COLOR)") List<EditItem> editItems,
            @Parameter(hidden = true) Long memberId);
}
