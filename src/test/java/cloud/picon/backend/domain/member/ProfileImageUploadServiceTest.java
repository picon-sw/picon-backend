package cloud.picon.backend.domain.member;

import cloud.picon.backend.domain.member.dto.ProfileImageUploadUrlRequest;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import cloud.picon.backend.domain.member.service.ProfileImageUploadService;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import cloud.picon.backend.global.s3.S3ObjectReader;
import cloud.picon.backend.global.s3.S3Properties;
import cloud.picon.backend.global.s3.S3UploadUrlProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ProfileImageUploadServiceTest {

    private final MemberRepository members = mock(MemberRepository.class);
    private final S3ObjectReader objects = mock(S3ObjectReader.class);
    private final S3UploadUrlProvider uploads = mock(S3UploadUrlProvider.class);
    private final ProfileImageUploadService service = new ProfileImageUploadService(members, uploads,
            new S3Properties("bucket", "ap-northeast-2", Duration.ofSeconds(123)), objects);

    @ParameterizedTest
    @CsvSource({"image/jpeg,jpg", "image/png,png", "image/webp,webp"})
    void issuedKeysPassValidationForOwnerOnly(String type, String extension) {
        when(members.existsById(7L)).thenReturn(true);
        var request = new ProfileImageUploadUrlRequest(type, 42L);
        var result = service.issueUploadUrl(7, request);
        assertThat(result.expiresIn()).isEqualTo(123);
        assertThat(result.imageKey()).startsWith("profiles/7/").endsWith("." + extension)
                .isNotEqualTo(service.issueUploadUrl(7, request).imageKey());
        verify(uploads).getUploadUrl(result.imageKey(), type, 42L);
        when(objects.exists(result.imageKey())).thenReturn(true);
        service.validateUploadedKey(7, result.imageKey());
        verify(objects).exists(result.imageKey());
    }

    @Test
    void rejectsForeignAndMalformedKeysBeforeCheckingStorage() {
        String file = "550e8400-e29b-41d4-a716-446655440000.jpg";
        String key = "profiles/7/" + file;
        for (String invalid : List.of("", " ", "profiles/70/" + file, "requests/7/" + file,
                "contests/7/" + file, "portfolios/7/" + file, "profiles/7//" + file, "profiles/7/../" + file,
                "profiles/7/bad.jpg", key.replace(".jpg", ".gif"), "http://example.invalid/" + key,
                "https://example.invalid/" + key + "?X-Amz-Signature=test", key + "?signed", key + "x".repeat(500))) {
            assertThatThrownBy(() -> service.validateUploadedKey(7, invalid))
                    .isInstanceOfSatisfying(BusinessException.class,
                            error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.INVALID_REQUEST));
        }
        verifyNoInteractions(objects);
    }
}
