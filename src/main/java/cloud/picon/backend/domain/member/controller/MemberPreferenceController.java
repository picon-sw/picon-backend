package cloud.picon.backend.domain.member.controller;

import cloud.picon.backend.domain.member.dto.MemberPreferenceRequest;
import cloud.picon.backend.domain.member.service.MemberPreferenceService;
import cloud.picon.backend.global.apipayload.ApiResponse;
import cloud.picon.backend.global.jwt.LoginMemberId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberPreferenceController implements MemberPreferenceControllerDocs {

    private final MemberPreferenceService preferences;

    @Override
    @PutMapping("/me/preferences")
    public ResponseEntity<ApiResponse<Void>> replace(
            @LoginMemberId Long memberId,
            @Valid @RequestBody MemberPreferenceRequest request) {
        preferences.replace(memberId, request);
        return ResponseEntity.ok(ApiResponse.onSuccess(null));
    }
}