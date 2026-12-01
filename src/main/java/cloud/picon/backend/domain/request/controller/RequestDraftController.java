package cloud.picon.backend.domain.request.controller;

import cloud.picon.backend.domain.request.dto.RequestDraftRequest;
import cloud.picon.backend.domain.request.dto.RequestDraftResponse;
import cloud.picon.backend.domain.request.service.RequestDraftService;
import cloud.picon.backend.global.apipayload.ApiResponse;
import cloud.picon.backend.global.jwt.LoginMemberId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/requests/drafts")
@RequiredArgsConstructor
public class RequestDraftController implements RequestDraftControllerDocs {

    private final RequestDraftService draftService;

    @Override
    @PostMapping
    public ResponseEntity<ApiResponse<RequestDraftResponse>> createDraft(
            @Valid @RequestBody RequestDraftRequest request, @LoginMemberId Long memberId) {
        return ResponseEntity.ok(ApiResponse.onSuccess(draftService.draft(memberId, request)));
    }
}
