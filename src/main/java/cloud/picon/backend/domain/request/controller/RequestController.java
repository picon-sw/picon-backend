package cloud.picon.backend.domain.request.controller;

import cloud.picon.backend.domain.request.dto.RequestCreateRequest;
import cloud.picon.backend.domain.request.dto.RequestCreateResponse;
import cloud.picon.backend.domain.request.service.RequestCreateService;
import cloud.picon.backend.global.apipayload.ApiResponse;
import cloud.picon.backend.global.apipayload.code.SuccessCode;
import cloud.picon.backend.global.jwt.LoginMemberId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/requests")
@RequiredArgsConstructor
public class RequestController implements RequestControllerDocs {

    private final RequestCreateService createService;

    @Override
    @PostMapping
    public ResponseEntity<ApiResponse<RequestCreateResponse>> create(
            @Valid @RequestBody RequestCreateRequest request, @LoginMemberId Long memberId) {
        return ResponseEntity.status(SuccessCode.CREATED.getStatus())
                .body(ApiResponse.onSuccess(SuccessCode.CREATED, createService.create(memberId, request)));
    }
}
