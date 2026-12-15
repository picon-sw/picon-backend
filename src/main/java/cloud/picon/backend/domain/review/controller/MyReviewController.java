package cloud.picon.backend.domain.review.controller;

import cloud.picon.backend.domain.review.dto.MyReviewResponse;
import cloud.picon.backend.domain.review.service.MyReviewService;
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
public class MyReviewController implements MyReviewControllerDocs {
    private final MyReviewService service;

    @Override
    @GetMapping("/api/members/me/reviews")
    public ResponseEntity<ApiResponse<PageResponse<MyReviewResponse>>> find(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @LoginMemberId Long memberId) {
        return ResponseEntity.ok(ApiResponse.onSuccess(service.find(memberId, page, size)));
    }
}
