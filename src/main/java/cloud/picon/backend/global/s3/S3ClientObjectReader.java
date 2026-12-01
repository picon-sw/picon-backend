package cloud.picon.backend.global.s3;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.util.Optional;

@RequiredArgsConstructor
public class S3ClientObjectReader implements S3ObjectReader {

    private final ObjectProvider<S3Client> s3Client;
    private final S3Properties properties;

    @Override
    public Optional<byte[]> read(String key, long maxBytes) {
        requireBucket();
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(properties.bucket())
                .key(key)
                .build();
        try (ResponseInputStream<GetObjectResponse> input = s3Client.getObject().getObject(request)) {
            Long length = input.response().contentLength();
            if (length != null && length > maxBytes) {
                throw new IllegalStateException("Object is larger than allowed");
            }
            byte[] data = input.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, maxBytes + 1));
            if (data.length > maxBytes) {
                throw new IllegalStateException("Object is larger than allowed");
            }
            return Optional.of(data);
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (IllegalStateException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // SDK 메시지와 원인에는 객체 키 등이 담길 수 있어 넘기지 않음
            throw new IllegalStateException("Unable to read object");
        }
    }

    @Override
    public boolean exists(String key) {
        requireBucket();
        HeadObjectRequest request = HeadObjectRequest.builder()
                .bucket(properties.bucket())
                .key(key)
                .build();
        try {
            s3Client.getObject().headObject(request);
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return false;
            }
            throw new IllegalStateException("Unable to check object");
        } catch (RuntimeException e) {
            // SDK 메시지와 원인에는 객체 키 등이 담길 수 있어 넘기지 않음
            throw new IllegalStateException("Unable to check object");
        }
    }

    private void requireBucket() {
        if (!StringUtils.hasText(properties.bucket())) {
            throw new IllegalStateException("S3 버킷 설정이 필요합니다.");
        }
    }
}
