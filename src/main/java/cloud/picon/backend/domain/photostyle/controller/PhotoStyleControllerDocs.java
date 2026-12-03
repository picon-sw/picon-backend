package cloud.picon.backend.domain.photostyle.controller;

import cloud.picon.backend.domain.photostyle.dto.PhotoStyleResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

import java.util.List;

@Tag(name = "Photo Styles", description = "사진 스타일")
public interface PhotoStyleControllerDocs {

    @Operation(summary = "사진 스타일 목록 조회", security = @SecurityRequirement(name = "bearerAuth"), description = """
            저장된 사진 스타일 전체를 ID 오름차순의 평면 배열로 반환합니다.
            upperPhotoStyleId는 직계 부모 ID이며 대분류는 null입니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "OK: 조회 성공 (결과가 없으면 빈 배열)"),
            @ApiResponse(responseCode = "401", description = "UNAUTHORIZED: 인증 누락 또는 유효하지 않은 토큰"),
            @ApiResponse(responseCode = "500", description = "INTERNAL_ERROR: 서버 오류")
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<List<PhotoStyleResponse>>> getPhotoStyles();
}
