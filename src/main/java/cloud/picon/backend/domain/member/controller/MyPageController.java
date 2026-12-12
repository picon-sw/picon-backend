package cloud.picon.backend.domain.member.controller;

import cloud.picon.backend.domain.member.dto.MyPageResponse;
import cloud.picon.backend.domain.member.service.MyPageService;
import cloud.picon.backend.global.apipayload.ApiResponse;
import cloud.picon.backend.global.jwt.LoginMemberId;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MyPageController implements MyPageControllerDocs {
    private final MyPageService service;

    @Override
    @GetMapping("/api/members/me")
    public ResponseEntity<ApiResponse<MyPageResponse>> find(@LoginMemberId Long memberId) {
        return ResponseEntity.ok(ApiResponse.onSuccess(service.find(memberId)));
    }
}
