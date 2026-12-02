package cloud.picon.backend.domain.request.controller;

import cloud.picon.backend.domain.edititem.EditItem;
import cloud.picon.backend.domain.request.dto.ExpertRecommendationResponse;
import cloud.picon.backend.domain.request.dto.RequestCreateRequest;
import cloud.picon.backend.domain.request.dto.RequestCreateResponse;
import cloud.picon.backend.domain.request.entity.enums.RequestServiceType;
import cloud.picon.backend.domain.request.service.ExpertRecommendationService;
import cloud.picon.backend.domain.request.service.RequestCreateService;
import cloud.picon.backend.global.apipayload.ApiResponse;
import cloud.picon.backend.global.apipayload.code.SuccessCode;
import cloud.picon.backend.global.jwt.LoginMemberId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/requests")
@RequiredArgsConstructor
public class RequestController implements RequestControllerDocs {

    private final RequestCreateService createService;
    private final ExpertRecommendationService recommendationService;

    @Override
    @PostMapping
    public ResponseEntity<ApiResponse<RequestCreateResponse>> create(
            @Valid @RequestBody RequestCreateRequest request, @LoginMemberId Long memberId) {
        return ResponseEntity.status(SuccessCode.CREATED.getStatus())
                .body(ApiResponse.onSuccess(SuccessCode.CREATED, createService.create(memberId, request)));
    }

    // 필수·금지 값은 서비스 유형마다 달라서 모두 선택으로 받고 서비스에서 검사
    @Override
    @GetMapping("/expert-recommendations")
    public ResponseEntity<ApiResponse<List<ExpertRecommendationResponse>>> recommendExperts(
            @RequestParam(required = false) RequestServiceType serviceType,
            @RequestParam(required = false) Long photoStyleId,
            @RequestParam(required = false) Long regionCode,
            @RequestParam(required = false) List<EditItem> editItems,
            @LoginMemberId Long memberId) {
        return ResponseEntity.ok(ApiResponse.onSuccess(
                recommendationService.recommend(memberId, serviceType, photoStyleId, regionCode, editItems)));
    }
}
