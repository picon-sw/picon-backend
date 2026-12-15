package cloud.picon.backend.domain.contest.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Contests", description = "콘테스트")
public interface ContestVoteControllerDocs {
    String OK = """
            {"isSuccess":true,"code":"OK","message":"요청에 성공했습니다."}
            """;
    String INVALID_REQUEST = """
            {"isSuccess":false,"code":"INVALID_REQUEST","message":"요청 값이 올바르지 않습니다."}
            """;
    String UNAUTHORIZED = """
            {"isSuccess":false,"code":"UNAUTHORIZED","message":"로그인이 필요합니다."}
            """;
    String VOTE_NOT_ALLOWED = """
            {"isSuccess":false,"code":"VOTE_NOT_ALLOWED","message":"투표할 수 없습니다."}
            """;
    String ENTRY_NOT_FOUND = """
            {"isSuccess":false,"code":"ENTRY_NOT_FOUND","message":"출품작을 찾을 수 없습니다."}
            """;
    String ALREADY_VOTED = """
            {"isSuccess":false,"code":"ALREADY_VOTED","message":"이미 투표한 출품작입니다."}
            """;
    String INTERNAL_ERROR = """
            {"isSuccess":false,"code":"INTERNAL_ERROR","message":"서버 오류가 발생했습니다."}
            """;
    String CANCEL_FORBIDDEN = """
            {"isSuccess":false,"code":"VOTE_NOT_ALLOWED","message":"투표를 취소할 수 없습니다."}
            """;

    @Operation(summary = "콘테스트 투표 등록", security = @SecurityRequirement(name = "bearerAuth"),
            description = "다른 전문가의 서로 다른 작품에 각각 투표할 수 있습니다. "
                    + "회차 잠금 직후 한국 시간(KST) 시작일 00:00 이상, 종료일 다음 날 00:00 미만이면 "
                    + "저장 상태가 UPCOMING이어도 허용합니다. CLOSED는 재개하지 않습니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "요청에 성공했습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = OK))),
            @ApiResponse(responseCode = "400", description = "요청 값이 올바르지 않습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = INVALID_REQUEST))),
            @ApiResponse(responseCode = "401", description = "로그인이 필요합니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = UNAUTHORIZED))),
            @ApiResponse(responseCode = "403", description = "투표할 수 없습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = VOTE_NOT_ALLOWED))),
            @ApiResponse(responseCode = "404", description = "출품작을 찾을 수 없습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = ENTRY_NOT_FOUND))),
            @ApiResponse(responseCode = "409", description = "이미 투표한 출품작입니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = ALREADY_VOTED))),
            @ApiResponse(responseCode = "500", description = "서버 오류가 발생했습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = INTERNAL_ERROR)))
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<Void>> add(
            @Parameter(description = "출품작 ID") long entryId, @Parameter(hidden = true) Long memberId);

    @Operation(summary = "콘테스트 투표 취소", security = @SecurityRequirement(name = "bearerAuth"),
            description = "내 투표가 없으면 상태와 관계없이 성공합니다. 기존 투표는 등록과 동일하게 "
                    + "회차 잠금 직후 한국 시간(KST) 시작일 00:00 이상, 종료일 다음 날 00:00 미만에만 취소할 수 있습니다. "
                    + "기간 내에는 UPCOMING도 허용하며 재투표할 수 있습니다. CLOSED는 재개하지 않습니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "요청에 성공했습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = OK))),
            @ApiResponse(responseCode = "400", description = "요청 값이 올바르지 않습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = INVALID_REQUEST))),
            @ApiResponse(responseCode = "401", description = "로그인이 필요합니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = UNAUTHORIZED))),
            @ApiResponse(responseCode = "403", description = "투표를 취소할 수 없습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = CANCEL_FORBIDDEN))),
            @ApiResponse(responseCode = "404", description = "출품작을 찾을 수 없습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = ENTRY_NOT_FOUND))),
            @ApiResponse(responseCode = "500", description = "서버 오류가 발생했습니다.",
                    content = @Content(mediaType = "application/json", examples = @ExampleObject(value = INTERNAL_ERROR)))
    })
    ResponseEntity<cloud.picon.backend.global.apipayload.ApiResponse<Void>> remove(
            @Parameter(description = "출품작 ID") long entryId, @Parameter(hidden = true) Long memberId);
}
