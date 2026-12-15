package cloud.picon.backend.domain.member.service;

import cloud.picon.backend.domain.member.dto.ProfileImageUploadUrlRequest;
import cloud.picon.backend.domain.member.dto.ProfileImageUploadUrlResponse;
import cloud.picon.backend.domain.member.repository.MemberRepository;
import cloud.picon.backend.domain.request.code.RequestErrorCode;
import cloud.picon.backend.global.apipayload.code.ErrorCode;
import cloud.picon.backend.global.apipayload.exception.BusinessException;
import cloud.picon.backend.global.s3.ImageUploadPolicy;
import cloud.picon.backend.global.s3.S3ObjectReader;
import cloud.picon.backend.global.s3.S3Properties;
import cloud.picon.backend.global.s3.S3UploadUrlProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ProfileImageUploadService {

    private static final Pattern FILE_NAME = Pattern.compile(
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.("
                    + String.join("|", ImageUploadPolicy.EXTENSIONS.values()) + ")");

    private final MemberRepository memberRepository;
    private final S3UploadUrlProvider uploadUrlProvider;
    private final S3Properties properties;
    private final S3ObjectReader objectReader;

    public ProfileImageUploadUrlResponse issueUploadUrl(long memberId, ProfileImageUploadUrlRequest request) {
        if (!memberRepository.existsById(memberId)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        String extension = ImageUploadPolicy.EXTENSIONS.get(request.contentType());
        if (extension == null) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        String key = prefix(memberId) + UUID.randomUUID() + "." + extension;
        String url = uploadUrlProvider.getUploadUrl(key, request.contentType(), request.size());
        return new ProfileImageUploadUrlResponse(key, url, properties.presignedUrlExpiration().toSeconds());
    }

    public void validateUploadedKey(long memberId, String key) {
        String prefix = prefix(memberId);
        if (key == null || key.length() > 500 || !key.startsWith(prefix)
                || !FILE_NAME.matcher(key.substring(prefix.length())).matches()) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        if (!objectReader.exists(key)) {
            throw new BusinessException(RequestErrorCode.IMAGE_NOT_FOUND);
        }
    }

    private static String prefix(long memberId) {
        return "profiles/" + memberId + "/";
    }
}
