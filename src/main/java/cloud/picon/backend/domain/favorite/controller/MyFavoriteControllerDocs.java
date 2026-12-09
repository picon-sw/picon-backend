package cloud.picon.backend.domain.favorite.controller;

import cloud.picon.backend.domain.expert.entity.Specialty;
import cloud.picon.backend.domain.favorite.dto.MyFavoritePageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.ResponseEntity;

public interface MyFavoriteControllerDocs {

    @Operation(summary = "내 찜 목록 조회", security = @SecurityRequirement(name = "bearerAuth"),
            description = "로그인한 회원이 찜한 노출 대상 전문가를 최근 찜한 순으로 조회합니다. "
                    + "시작가는 등록된 촬영·편집 분야의 기본가 중 최솟값입니다. "
                    + "대표 이미지는 탐색과 동일하게 선택한 분야를 우선하고, 최신 등록 시각과 이미지 ID 순으로 선택합니다. 이미지가 없으면 null입니다. "
                    + "specialties는 탐색과 동일한 등록 분야 및 기본가 배열이며, 등록 분야가 없으면 빈 배열입니다. "
                    + "사진 스타일은 전문가가 직접 등록한 중분류만 반환하며, 해당 스타일이 없으면 빈 photoStyles 배열을 반환합니다. "
                    + "specialty를 생략하면 전체를 조회하고, 지정하면 해당 분야를 등록한 전문가만 포함합니다. "
                    + "totalElements는 선택한 탭의 전체 개수입니다. tabCounts는 선택한 탭과 페이지에 관계없이 전체·촬영·편집 개수를 반환합니다. "
                    + "겸업 전문가는 전체에서 한 번 집계되고 촬영과 편집에 각각 포함됩니다. "
                    + "조회할 항목이 없으면 빈 content를 반환합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "찜 목록 조회 성공"),
            @ApiResponse(responseCode = "400", description = "잘못된 분야, 페이지 번호 또는 크기",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess":false,"code":"INVALID_REQUEST","message":"요청 값이 올바르지 않습니다."}
                            """))),
            @ApiResponse(responseCode = "401", description = "인증 실패",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess":false,"code":"UNAUTHORIZED","message":"로그인이 필요합니다."}
                            """))),
            @ApiResponse(responseCode = "500", description = "서버 오류",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
                            {"isSuccess":false,"code":"INTERNAL_ERROR","message":"서버 오류가 발생했습니다."}
                            """)))
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<MyFavoritePageResponse>> find(
            @Parameter(description = "0부터 시작하는 페이지 번호") int page,
            @Parameter(description = "페이지 크기 (1~100)") int size,
            @Parameter(description = "등록 분야 (SHOOTING 또는 EDITING). 생략하면 전체 조회") Specialty specialty,
            @Parameter(hidden = true) Long memberId);
}
