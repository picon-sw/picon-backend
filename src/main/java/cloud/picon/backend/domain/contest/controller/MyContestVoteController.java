package cloud.picon.backend.domain.contest.controller;

import cloud.picon.backend.domain.contest.dto.MyContestVoteResponse;
import cloud.picon.backend.domain.contest.service.MyContestVoteService;
import cloud.picon.backend.global.apipayload.ApiResponse;
import cloud.picon.backend.global.apipayload.PageResponse;
import cloud.picon.backend.global.jwt.LoginMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MyContestVoteController implements MyContestVoteControllerDocs {
    private final MyContestVoteService service;

    @Override
    @GetMapping("/api/members/me/contest-votes")
    public ResponseEntity<ApiResponse<PageResponse<MyContestVoteResponse>>> find(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @LoginMemberId Long memberId) {
        return ResponseEntity.ok(ApiResponse.onSuccess(service.find(memberId, page, size)));
    }
}
