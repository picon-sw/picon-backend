package cloud.picon.backend.global.s3;

import java.util.Optional;

public interface S3ObjectReader {

    // 객체가 없으면 빈 값. maxBytes보다 크거나 읽을 수 없으면 예외
    Optional<byte[]> read(String key, long maxBytes);
}
