package cloud.picon.backend.domain.request.controller;

import cloud.picon.backend.domain.request.dto.MyRequestPageResponse;
import cloud.picon.backend.domain.request.service.MyRequestService;
import cloud.picon.backend.global.apipayload.ApiResponse;
import cloud.picon.backend.global.jwt.LoginMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/members/me/requests")
@RequiredArgsConstructor
public class MyRequestController implements MyRequestControllerDocs {
    private final MyRequestService service;

    @Override
    @GetMapping
    public ResponseEntity<ApiResponse<MyRequestPageResponse>> find(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @LoginMemberId Long memberId) {
        return ResponseEntity.ok(ApiResponse.onSuccess(service.find(memberId, status, page, size)));
    }
}
