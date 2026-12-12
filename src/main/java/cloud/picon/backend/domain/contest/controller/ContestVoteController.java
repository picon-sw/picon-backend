package cloud.picon.backend.domain.contest.controller;

import cloud.picon.backend.domain.contest.service.ContestVoteService;
import cloud.picon.backend.global.apipayload.ApiResponse;
import cloud.picon.backend.global.jwt.LoginMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/contest-entries/{entryId}/vote")
@RequiredArgsConstructor
public class ContestVoteController implements ContestVoteControllerDocs {
    private final ContestVoteService service;

    @Override
    @PostMapping
    public ResponseEntity<ApiResponse<Void>> add(@PathVariable long entryId, @LoginMemberId Long memberId) {
        service.add(entryId, memberId);
        return ResponseEntity.ok(ApiResponse.onSuccess(null));
    }

    @Override
    @DeleteMapping
    public ResponseEntity<ApiResponse<Void>> remove(@PathVariable long entryId, @LoginMemberId Long memberId) {
        service.remove(entryId, memberId);
        return ResponseEntity.ok(ApiResponse.onSuccess(null));
    }
}
