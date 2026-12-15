package cloud.picon.backend.domain.member.controller;

import cloud.picon.backend.domain.member.dto.OnboardingRequest;
import cloud.picon.backend.domain.member.dto.ProfileImageUploadUrlRequest;
import cloud.picon.backend.domain.member.dto.ProfileImageUploadUrlResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Members", description = "회원")
public interface MemberControllerDocs {

    @Operation(security = @SecurityRequirement(name = "bearerAuth"),
            summary = "프로필 이미지 업로드 URL 발급", description = """
            로그인 회원은 온보딩 전후 모두 사진 1장(image/jpeg, image/png, image/webp, 1~10,485,760바이트)을
            업로드할 URL을 발급받을 수 있습니다. expiresIn 초 이내에 uploadUrl로 원본 파일을 직접 PUT합니다.
            Content-Type은 요청값과 같아야 하며 Content-Length는 size와 일치해야 합니다.
            브라우저에서는 File을 본문으로 보내 길이를 자동 설정합니다. multipart는 사용하지 않습니다.
            발급만으로 사진이 저장되지 않습니다. PUT 성공 후 온보딩 시 imageKey를 profileImageKey로 전달합니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "업로드 URL 발급", useReturnTypeSchema = true),
            @ApiResponse(responseCode = "400", description = "INVALID_REQUEST: 형식 또는 파일 크기 오류",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "INVALID_REQUEST", "message": "요청 값이 올바르지 않습니다."}
                            """))),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 인증 실패 또는 회원 없음",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "UNAUTHORIZED", "message": "로그인이 필요합니다."}
                            """))),
            @ApiResponse(responseCode = "500", description = "INTERNAL_ERROR: URL 발급 실패",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "INTERNAL_ERROR", "message": "서버 오류가 발생했습니다."}
                            """)))
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<ProfileImageUploadUrlResponse>> issueUploadUrl(
            @Parameter(hidden = true) Long memberId, ProfileImageUploadUrlRequest request);

    @Operation(
            security = @SecurityRequirement(name = "bearerAuth"),
            summary = "온보딩 완료",
            description = """
                    약관 동의부터 프로필 입력까지 한 번에 받아 온보딩을 완료합니다. 한 번만 할 수 있습니다.
                    profileImageKey는 업로드가 완료된 본인 프로필 이미지 키만 허용합니다.
                    생략 또는 null이면 기존 사진을 유지하며 사진 없이도 완료할 수 있습니다.
                    moods: BRIGHT(밝음), NATURAL(자연스러움), CALM(차분함), SOPHISTICATED(세련됨),
                    DREAMY(몽환적), DISTINCTIVE(개성적), DRAMATIC(극적 표현) 중 1~3개
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "온보딩 완료"),
            @ApiResponse(responseCode = "400", description = "필수값 누락, 형식 오류, 필수 약관 미동의, 허용되지 않은 분위기 값 또는 프로필 이미지 키",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "INVALID_REQUEST", "message": "요청 값이 올바르지 않습니다."}
                            """))),
            @ApiResponse(responseCode = "401", description = "토큰 누락·만료·위조, 또는 회원이 없음",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "UNAUTHORIZED", "message": "로그인이 필요합니다."}
                            """))),
            @ApiResponse(responseCode = "404", description = "IMAGE_NOT_FOUND: 업로드된 사진을 찾을 수 없습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "IMAGE_NOT_FOUND", "message": "업로드된 사진을 찾을 수 없습니다."}
                            """))),
            @ApiResponse(responseCode = "500", description = "INTERNAL_ERROR: 사진 확인 또는 서버 오류",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "INTERNAL_ERROR", "message": "서버 오류가 발생했습니다."}
                            """))),
            @ApiResponse(responseCode = "409", description = "이미 온보딩을 완료한 회원",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess": false, "code": "INVALID_STATUS", "message": "현재 상태에서는 처리할 수 없습니다."}
                            """)))
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<Void>> completeOnboarding(
            @Parameter(hidden = true) Long memberId, OnboardingRequest request);
}