package cloud.picon.backend.domain.expert.controller;

import cloud.picon.backend.domain.expert.dto.ExpertDetailResponse;
import cloud.picon.backend.domain.expert.dto.ExpertImageResponse;
import cloud.picon.backend.domain.expert.dto.ExpertResponse;
import cloud.picon.backend.domain.expert.entity.Specialty;
import cloud.picon.backend.global.apipayload.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.Explode;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.enums.ParameterStyle;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;

import java.util.List;

@Tag(name = "Experts", description = "전문가 검색")
public interface ExpertControllerDocs {

    int MAX_REGION_CODES = 20;

    @Operation(summary = "전문가 검색 및 목록 조회",
            parameters = @Parameter(name = "regionCodes", in = ParameterIn.QUERY,
                    style = ParameterStyle.FORM, explode = Explode.TRUE,
                    array = @ArraySchema(maxItems = MAX_REGION_CODES, schema = @Schema(type = "integer", format = "int64")),
                    description = "선택적 반복 키입니다 (regionCodes=CODE_A&regionCodes=CODE_B). "
                            + "지역 코드는 정확 일치하며 지역끼리는 OR로 결합하고 중복은 제거합니다. "
                            + "중복 제거 전 최대 " + MAX_REGION_CODES + "개까지 전달할 수 있으며, 초과하면 400 INVALID_REQUEST입니다. "
                            + "regionCode와 동시 전달, 빈 값, 잘못된 형식, CSV 및 배열 키는 400입니다. "
                            + "미등록 숫자 코드는 매칭되지 않으며 시·도 하위 지역을 확장하지 않습니다."),
            description = """
            등록 전문가 중 닉네임이 있는 회원을 조회합니다. 온보딩 완료 여부로 제한하지 않습니다.
            keyword는 앞뒤 공백을 제거한 뒤 닉네임·소개·직접 등록한 사진 스타일 이름과 등록 활동 지역의 시·도 및 시·군·구 명칭에서 부분 검색합니다.
            소분류 스타일명이 일치하면 해당 소분류의 부모 중분류를 직접 등록한 전문가도 검색 후보에 포함합니다.
            photoStyleId 필터는 직접 등록한 스타일 ID와 정확히 일치해야 합니다.
            %, _는 일반 문자이며 서로 다른 필터는 AND 조건입니다.
            specialty와 최소·최대 가격은 같은 분야 행에 적용합니다. 분야 미지정 시 한 분야라도 가격 범위를 충족하면 포함합니다.
            지역·사진 스타일은 정확한 ID로 일치하며, 없는 ID는 빈 결과입니다.
            응답에는 전체 분야·가격과 전체 활동 지역을 반환합니다. 동일 분야 중복 데이터는 INTERNAL_ERROR입니다.
            photoStyles는 전문가가 직접 등록한 중분류 스타일의 photoStyleId와 name을 ID 오름차순으로 반환합니다.
            대분류와 소분류 연결은 목록에서 제외하며, 해당하는 스타일이 없으면 []를 반환합니다.
            sort는 rating(기본: 평점·리뷰 수·전문가 ID 내림차순), latest(전문가 등록일·ID 내림차순)입니다.
            page는 0부터, size는 기본 10·최대 100입니다. 범위 밖 페이지는 200과 빈 content입니다.
            대표 이미지는 선택 분야 최신 이미지를 우선하며 없으면 전체 최신 이미지로 대체합니다.
            이미지 생성 시각이 같으면 이미지 ID 내림차순입니다. 이미지가 없으면 null입니다.
            profile_image는 S3 키만 허용하고 null·공백이면 null입니다. 완성 URL 저장값은 서명하지 않고 INTERNAL_ERROR로 처리합니다.
            이미지 GET Presigned URL 만료 설정은 600초이며 자격 증명 만료·정책 변경에 따라 더 짧을 수 있습니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OK: 전문가 페이지 조회 성공"),
            @ApiResponse(responseCode = "400", description = "INVALID_REQUEST: 잘못된 검색·가격·경력·정렬·페이지 값",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INVALID_REQUEST", value = """
                            {"isSuccess": false, "code": "INVALID_REQUEST", "message": "요청 값이 올바르지 않습니다."}
                            """))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 토큰 누락·만료·위조 또는 잘못된 회원 ID",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "UNAUTHORIZED", value = """
                            {"isSuccess": false, "code": "UNAUTHORIZED", "message": "로그인이 필요합니다."}
                            """))),
            @ApiResponse(responseCode = "500", description = "INTERNAL_ERROR: 데이터 무결성·이미지 설정 또는 서버 오류",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INTERNAL_ERROR", value = """
                            {"isSuccess": false, "code": "INTERNAL_ERROR", "message": "서버 오류가 발생했습니다."}
                            """)))
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<PageResponse<ExpertResponse>>> search(
            String keyword, Specialty specialty, Long photoStyleId, Long regionCode,
            Integer minPrice, Integer maxPrice, Integer minCareerYears,
            @Parameter(description = "포함 경력 상한(연수). minCareerYears와 함께 사용할 수 있습니다. "
                    + "하한이 상한보다 크면 400 INVALID_REQUEST이며, 생략하면 기존 검색 동작을 유지합니다.",
                    schema = @Schema(type = "integer", format = "int32", minimum = "0")) Integer maxCareerYears,
            String sort, int page, int size,
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) MultiValueMap<String, String> parameters);

    @Operation(summary = "취향 맞춤 전문가 추천 (홈)", description = """
            로그인한 회원이 온보딩에서 고른 필요한 도움(serviceType)에 맞는 전문가를 추천합니다.
            SHOOTING은 촬영, EDITING은 보정 분야를 등록한 전문가만, SHOOTING_EDITING은 분야 제한 없이 조회합니다.
            정렬과 응답 항목은 전문가 검색의 rating 정렬과 같습니다(평점·리뷰 수·전문가 ID 내림차순).
            size는 기본 10, 1~20입니다. 범위를 벗어나면 400 INVALID_REQUEST입니다.
            온보딩 또는 개인정보 수집·이용 동의를 마치지 않은 회원은 403 ONBOARDING_REQUIRED입니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OK: 추천 전문가 목록 (없으면 [])"),
            @ApiResponse(responseCode = "400", description = "INVALID_REQUEST: 잘못된 size",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INVALID_REQUEST", value = """
                            {"isSuccess": false, "code": "INVALID_REQUEST", "message": "요청 값이 올바르지 않습니다."}
                            """))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 토큰 누락·만료·위조 또는 잘못된 회원 ID",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "UNAUTHORIZED", value = """
                            {"isSuccess": false, "code": "UNAUTHORIZED", "message": "로그인이 필요합니다."}
                            """))),
            @ApiResponse(responseCode = "403", description = "ONBOARDING_REQUIRED: 온보딩 미완료",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "ONBOARDING_REQUIRED", value = """
                            {"isSuccess": false, "code": "ONBOARDING_REQUIRED", "message": "온보딩을 먼저 완료해 주세요."}
                            """))),
            @ApiResponse(responseCode = "500", description = "INTERNAL_ERROR: 데이터 무결성·이미지 설정 또는 서버 오류",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INTERNAL_ERROR", value = """
                            {"isSuccess": false, "code": "INTERNAL_ERROR", "message": "서버 오류가 발생했습니다."}
                            """)))
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<List<ExpertResponse>>> recommendByTaste(
            @Parameter(description = "추천 개수 (기본 10, 1~20)",
                    schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "20", defaultValue = "10")) int size,
            @Parameter(hidden = true) Long memberId);

    @Operation(summary = "전문가 상세 정보 조회", description = """
            등록 전문가 중 닉네임이 설정된 회원의 상세 정보를 조회합니다. 온보딩 완료 여부와 관계없이 조회할 수 있습니다.
            specialties는 분야와 기본 가격, regions는 활동 지역을 담습니다.
            photoStyles는 전문가에게 직접 연결된 중분류를 ID 오름차순으로 반환합니다.
            관계 데이터가 없으면 해당 필드는 빈 배열입니다.
            profileImage는 만료될 수 있는 이미지 조회 URL이며, 이미지가 없으면 null입니다.
            rating과 reviewCount는 평점과 리뷰 수입니다. reviewSummary는 저장된 AI 리뷰 요약이며, 비어 있으면 null입니다.
            isFavorite는 로그인한 회원이 해당 전문가를 찜했는지 나타냅니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OK: 전문가 상세 조회 성공"),
            @ApiResponse(responseCode = "400", description = "INVALID_REQUEST: 양수가 아니거나 Long으로 해석할 수 없는 ID",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INVALID_REQUEST", value = """
                            {"isSuccess": false, "code": "INVALID_REQUEST", "message": "요청 값이 올바르지 않습니다."}
                            """))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 인증 실패 또는 잘못된 JWT 회원 ID",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "UNAUTHORIZED", value = """
                            {"isSuccess": false, "code": "UNAUTHORIZED", "message": "로그인이 필요합니다."}
                            """))),
            @ApiResponse(responseCode = "404", description = "EXPERT_NOT_FOUND: 미등록 전문가 또는 닉네임이 비어 있는 전문가",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "EXPERT_NOT_FOUND", value = """
                            {"isSuccess": false, "code": "EXPERT_NOT_FOUND", "message": "전문가 정보를 찾을 수 없습니다."}
                            """))),
            @ApiResponse(responseCode = "500", description = "INTERNAL_ERROR: 중복 분야 데이터 또는 서버 오류",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INTERNAL_ERROR", value = """
                            {"isSuccess": false, "code": "INTERNAL_ERROR", "message": "서버 오류가 발생했습니다."}
                            """)))
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<ExpertDetailResponse>> getDetail(
            @Parameter(description = "전문가 회원 ID", required = true) Long expertId,
            @Parameter(hidden = true) Long memberId);

    @Operation(summary = "전문가 포트폴리오 이미지 목록 조회", description = """
            닉네임이 설정된 등록 전문가의 이미지를 최신순으로 반환합니다. 생성 시각이 같으면 이미지 ID가 큰 항목이 먼저 표시됩니다.
            specialty는 SHOOTING 또는 EDITING이며, 생략하면 전체 분야를 조회합니다.
            page는 0부터 시작하고 기본값은 0입니다. size는 기본 10이며 1~100을 허용합니다.
            이미지가 없거나 범위를 벗어난 페이지의 content는 빈 배열입니다.
            imageUrl은 만료될 수 있는 이미지 조회 URL입니다. createdAt은 UTC 오프셋(Z)을 포함한 ISO 8601 형식입니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OK: 이미지 페이지 조회 성공"),
            @ApiResponse(responseCode = "400", description = "INVALID_REQUEST: 잘못된 전문가 ID·분야·페이지·크기",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INVALID_REQUEST", value = """
                            {"isSuccess": false, "code": "INVALID_REQUEST", "message": "요청 값이 올바르지 않습니다."}
                            """))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 인증 실패 또는 잘못된 JWT 회원 ID",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "UNAUTHORIZED", value = """
                            {"isSuccess": false, "code": "UNAUTHORIZED", "message": "로그인이 필요합니다."}
                            """))),
            @ApiResponse(responseCode = "404", description = "EXPERT_NOT_FOUND: 미등록 전문가 또는 닉네임이 비어 있는 전문가",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "EXPERT_NOT_FOUND", value = """
                            {"isSuccess": false, "code": "EXPERT_NOT_FOUND", "message": "전문가 정보를 찾을 수 없습니다."}
                            """))),
            @ApiResponse(responseCode = "500", description = "INTERNAL_ERROR: 서버가 이미지 목록 요청을 처리하지 못함",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(name = "INTERNAL_ERROR", value = """
                            {"isSuccess": false, "code": "INTERNAL_ERROR", "message": "서버 오류가 발생했습니다."}
                            """)))
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<PageResponse<ExpertImageResponse>>> getImages(
            @Parameter(description = "전문가 회원 ID", required = true) Long expertId,
            Specialty specialty, int page, int size, @Parameter(hidden = true) Long memberId);
}
