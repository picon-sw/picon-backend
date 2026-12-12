package cloud.picon.backend.domain.contest.controller;

import cloud.picon.backend.domain.contest.dto.CurrentContestResponse;
import cloud.picon.backend.domain.contest.service.ContestService;
import cloud.picon.backend.global.apipayload.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/contests")
@RequiredArgsConstructor
public class ContestController implements ContestControllerDocs {

    private final ContestService contestService;

    @Override
    @GetMapping("/current")
    public ResponseEntity<ApiResponse<CurrentContestResponse>> getCurrent() {
        return ResponseEntity.ok(ApiResponse.onSuccess(contestService.getCurrent()));
    }
}
