package cloud.picon.backend.domain.contest.controller;

import cloud.picon.backend.domain.contest.dto.ContestEntryPageResponse;
import cloud.picon.backend.domain.contest.dto.ContestEntrySort;
import cloud.picon.backend.domain.contest.entity.ContestCategory;
import cloud.picon.backend.domain.contest.service.ContestEntryService;
import cloud.picon.backend.global.apipayload.ApiResponse;
import cloud.picon.backend.global.jwt.LoginMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ContestEntryController implements ContestEntryControllerDocs {
    private final ContestEntryService service;

    @Override
    @GetMapping("/api/contests/{contestId}/entries")
    public ResponseEntity<ApiResponse<ContestEntryPageResponse>> find(
            @PathVariable long contestId,
            @RequestParam(required = false) ContestCategory category,
            @RequestParam(defaultValue = "POPULAR") ContestEntrySort sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @LoginMemberId Long memberId) {
        return ResponseEntity.ok(ApiResponse.onSuccess(service.find(contestId, category, sort, page, size, memberId)));
    }
}
