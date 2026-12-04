package cloud.picon.backend.domain.photostyle.controller;

import cloud.picon.backend.domain.photostyle.dto.PhotoStyleResponse;
import cloud.picon.backend.domain.photostyle.service.PhotoStyleService;
import cloud.picon.backend.global.apipayload.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/photo-styles")
@RequiredArgsConstructor
public class PhotoStyleController implements PhotoStyleControllerDocs {

    private final PhotoStyleService photoStyleService;

    @Override
    @GetMapping
    public ResponseEntity<ApiResponse<List<PhotoStyleResponse>>> getPhotoStyles() {
        return ResponseEntity.ok(ApiResponse.onSuccess(photoStyleService.findPhotoStyles()));
    }
}
