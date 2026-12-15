package cloud.picon.backend.global.s3;

import java.util.Map;

public final class ImageUploadPolicy {

    public static final long MAX_BYTES = 10_485_760;
    public static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp");

    private ImageUploadPolicy() {
    }
}
