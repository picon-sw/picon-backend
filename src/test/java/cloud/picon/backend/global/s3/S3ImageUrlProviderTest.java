package cloud.picon.backend.global.s3;

import com.github.benmanes.caffeine.cache.Ticker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import cloud.picon.backend.global.apipayload.handler.GlobalExceptionHandler;
import org.springframework.beans.factory.ObjectProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class S3ImageUrlProviderTest {

    @Test
    @SuppressWarnings("unchecked")
    void signsGetUrlForTenMinutesAndEncodesObjectKeyWithoutNetworkAccess() {
        // 고정된 가짜 테스트 자격 증명이며 AWS에 연결하지 않는다.
        try (S3Presigner presigner = S3Presigner.builder()
                .region(Region.AP_NORTHEAST_2)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create("test-access-key", "test-secret-key")))
                .build()) {
            ObjectProvider<S3Presigner> bean = mock(ObjectProvider.class);
            when(bean.getObject()).thenReturn(presigner);
            var provider = new PresignedS3ImageUrlProvider(bean,
                    new S3Properties("test-bucket", "ap-northeast-2", Duration.ofMinutes(10)));

            String url = provider.getImageUrl("portfolio/사진 a+b.jpg");

            assertThat(url).startsWith("https://test-bucket.s3.ap-northeast-2.amazonaws.com/portfolio/")
                    .contains("%EC%82%AC%EC%A7%84%20a%2Bb.jpg")
                    .contains("X-Amz-Expires=600")
                    .contains("X-Amz-Signature=");
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void missingBucketFailsBeforeCredentialsAreResolved() {
        ObjectProvider<S3Presigner> bean = mock(ObjectProvider.class);
        var provider = new PresignedS3ImageUrlProvider(bean,
                new S3Properties("", "", Duration.ofMinutes(10)));
        assertThatIllegalStateException().isThrownBy(() -> provider.getImageUrl("image.jpg"));
        verifyNoInteractions(bean);
    }
    @Test
    @SuppressWarnings("unchecked")
    void sdkFailureDoesNotExposeSensitiveMessageOrCause() {
        ObjectProvider<S3Presigner> bean = mock(ObjectProvider.class);
        when(bean.getObject()).thenThrow(new IllegalStateException(
                "secret-key https://bucket.example/private-object"));
        var provider = new PresignedS3ImageUrlProvider(bean,
                new S3Properties("test-bucket", "ap-northeast-2", Duration.ofMinutes(10)));

        assertThatThrownBy(() -> provider.getImageUrl("private-object"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Unable to generate image URL")
                .hasNoCause();
    }
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    @SuppressWarnings("unchecked")
    void globalErrorLoggingDoesNotReceiveSdkSecrets(CapturedOutput output) {
        ObjectProvider<S3Presigner> bean = mock(ObjectProvider.class);
        when(bean.getObject()).thenThrow(new IllegalStateException(
                "sensitive-object-key https://private.example/object aws-secret-value"));
        var provider = new PresignedS3ImageUrlProvider(bean,
                new S3Properties("test-bucket", "ap-northeast-2", Duration.ofMinutes(10)));
        try {
            provider.getImageUrl("sensitive-object-key");
            fail("Expected signing failure");
        } catch (IllegalStateException exception) {
            assertThat(new GlobalExceptionHandler().handleUnexpected(exception).getStatusCode().value())
                    .isEqualTo(500);
        }
        assertThat(output.getAll()).doesNotContain("sensitive-object-key", "private.example", "aws-secret-value");
    }

    @Test
    @SuppressWarnings("unchecked")
    void reusesUrlForSameKeyDuringHalfOfExpiration() {
        try (S3Presigner presigner = testPresigner()) {
            ObjectProvider<S3Presigner> bean = mock(ObjectProvider.class);
            when(bean.getObject()).thenReturn(presigner);
            FakeTicker ticker = new FakeTicker();
            var provider = new PresignedS3ImageUrlProvider(bean,
                    new S3Properties("test-bucket", "ap-northeast-2", Duration.ofMinutes(10)), ticker);

            String first = provider.getImageUrl("portfolio/a.jpg");
            ticker.advance(Duration.ofMinutes(4).plusSeconds(59));
            assertThat(provider.getImageUrl("portfolio/a.jpg")).isEqualTo(first);
            verify(bean, times(1)).getObject();

            // 유효시간의 절반(5분)이 지나면 새로 서명
            ticker.advance(Duration.ofSeconds(2));
            provider.getImageUrl("portfolio/a.jpg");
            verify(bean, times(2)).getObject();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void differentKeysAreSignedSeparately() {
        try (S3Presigner presigner = testPresigner()) {
            ObjectProvider<S3Presigner> bean = mock(ObjectProvider.class);
            when(bean.getObject()).thenReturn(presigner);
            var provider = new PresignedS3ImageUrlProvider(bean,
                    new S3Properties("test-bucket", "ap-northeast-2", Duration.ofMinutes(10)));

            assertThat(provider.getImageUrl("portfolio/a.jpg")).isNotEqualTo(provider.getImageUrl("portfolio/b.jpg"));
            verify(bean, times(2)).getObject();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void urlAsksBrowserToKeepImageForReusePeriod() {
        try (S3Presigner presigner = testPresigner()) {
            ObjectProvider<S3Presigner> bean = mock(ObjectProvider.class);
            when(bean.getObject()).thenReturn(presigner);
            var provider = new PresignedS3ImageUrlProvider(bean,
                    new S3Properties("test-bucket", "ap-northeast-2", Duration.ofMinutes(10)));

            String decoded = URLDecoder.decode(provider.getImageUrl("portfolio/a.jpg"), StandardCharsets.UTF_8);

            assertThat(decoded).contains("response-cache-control=private, max-age=300, immutable");
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void signingFailureIsNotCached() {
        try (S3Presigner presigner = testPresigner()) {
            ObjectProvider<S3Presigner> bean = mock(ObjectProvider.class);
            when(bean.getObject()).thenThrow(new IllegalStateException("temporary")).thenReturn(presigner);
            var provider = new PresignedS3ImageUrlProvider(bean,
                    new S3Properties("test-bucket", "ap-northeast-2", Duration.ofMinutes(10)));

            assertThatIllegalStateException().isThrownBy(() -> provider.getImageUrl("portfolio/a.jpg"));
            assertThat(provider.getImageUrl("portfolio/a.jpg")).contains("X-Amz-Signature=");
        }
    }

    // 고정된 가짜 테스트 자격 증명이며 AWS에 연결하지 않는다.
    private static S3Presigner testPresigner() {
        return S3Presigner.builder()
                .region(Region.AP_NORTHEAST_2)
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create("test-access-key", "test-secret-key")))
                .build();
    }

    private static final class FakeTicker implements Ticker {
        private long nanos;

        @Override
        public long read() {
            return nanos;
        }

        void advance(Duration duration) {
            nanos += duration.toNanos();
        }
    }
}
