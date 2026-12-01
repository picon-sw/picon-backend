package cloud.picon.backend.global.s3;

import java.util.Optional;

// 로컬 가짜 모드에는 S3가 없어 항상 사진이 없는 것으로 처리
public class LocalFakeObjectReader implements S3ObjectReader {

    @Override
    public Optional<byte[]> read(String key, long maxBytes) {
        return Optional.empty();
    }
}
