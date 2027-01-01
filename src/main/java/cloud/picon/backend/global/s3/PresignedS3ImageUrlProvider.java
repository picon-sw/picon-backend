package cloud.picon.backend.global.s3;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.time.Duration;

public class PresignedS3ImageUrlProvider implements S3ImageUrlProvider {

    // 서버 한 대가 보관하는 URL 수 상한 (URL 한 개 약 1.5KB)
    private static final long MAX_CACHED_URLS = 5_000;

    private final ObjectProvider<S3Presigner> presigner;
    private final S3Properties properties;
    private final String cacheControl;
    private final Cache<String, String> urls;

    public PresignedS3ImageUrlProvider(ObjectProvider<S3Presigner> presigner, S3Properties properties) {
        this(presigner, properties, Ticker.systemTicker());
    }

    PresignedS3ImageUrlProvider(ObjectProvider<S3Presigner> presigner, S3Properties properties, Ticker ticker) {
        this.presigner = presigner;
        this.properties = properties;
        // URL 유효시간의 절반 동안만 재사용해, 내주는 URL은 항상 유효시간이 절반 이상 남아 있게 한다
        Duration reuseFor = properties.presignedUrlExpiration().dividedBy(2);
        // 업로드마다 새 키를 만들어 같은 키의 사진은 바뀌지 않으므로, 재사용 기간 동안 브라우저가 다시 받지 않게 한다
        this.cacheControl = "private, max-age=" + reuseFor.toSeconds() + ", immutable";
        this.urls = Caffeine.newBuilder()
                .expireAfterWrite(reuseFor)
                .maximumSize(MAX_CACHED_URLS)
                .ticker(ticker)
                .build();
    }

    // 같은 사진에 같은 URL을 돌려줘야 브라우저 캐시가 동작한다. 서명에 실패하면 캐시에 남기지 않는다
    @Override
    public String getImageUrl(String imageKey) {
        if (imageKey == null) {
            return sign(null);
        }
        return urls.get(imageKey, this::sign);
    }

    private String sign(String imageKey) {
        try {
            if (!StringUtils.hasText(properties.bucket())) {
                throw new IllegalStateException("S3 버킷 설정이 필요합니다.");
            }
            GetObjectRequest objectRequest = GetObjectRequest.builder()
                    .bucket(properties.bucket())
                    .key(imageKey)
                    .responseCacheControl(cacheControl)
                    .build();
            GetObjectPresignRequest request = GetObjectPresignRequest.builder()
                    .signatureDuration(properties.presignedUrlExpiration())
                    .getObjectRequest(objectRequest)
                    .build();
            return presigner.getObject().presignGetObject(request).url().toExternalForm();
        } catch (RuntimeException exception) {
            // Do not propagate SDK messages or causes containing object keys or credentials.
            throw new IllegalStateException("Unable to generate image URL");
        }
    }
}
