package cloud.picon.backend.domain.request.draft;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class ReferenceImageResizerTest {

    private final ReferenceImageResizer resizer = new ReferenceImageResizer();

    @Test
    void shrinksLongEdgeAndConvertsTransparentPngToJpeg() throws IOException {
        // 투명 PNG: JPEG로 바꾸면 투명 영역은 흰색이 됨
        byte[] png = encode(new BufferedImage(4000, 2000, BufferedImage.TYPE_INT_ARGB), "png");

        BufferedImage result = decodeJpeg(resizer.toJpeg(png, 1568).orElseThrow());

        assertThat(result.getWidth()).isEqualTo(1568);
        assertThat(result.getHeight()).isEqualTo(784);
        assertThat(result.getRGB(10, 10) & 0xFFFFFF).isGreaterThan(0xF0F0F0);
    }

    @Test
    void keepsSizeOfSmallImage() throws IOException {
        byte[] jpeg = encode(new BufferedImage(300, 500, BufferedImage.TYPE_INT_RGB), "jpg");

        BufferedImage result = decodeJpeg(resizer.toJpeg(jpeg, 1568).orElseThrow());

        assertThat(result.getWidth()).isEqualTo(300);
        assertThat(result.getHeight()).isEqualTo(500);
    }

    @Test
    void returnsEmptyForUnreadableFile() {
        assertThat(resizer.toJpeg("not an image".getBytes(), 1568)).isEmpty();
        assertThat(resizer.toJpeg(new byte[0], 1568)).isEmpty();
    }

    private static byte[] encode(BufferedImage image, String format) throws IOException {
        var output = new ByteArrayOutputStream();
        assertThat(ImageIO.write(image, format, output)).isTrue();
        return output.toByteArray();
    }

    private static BufferedImage decodeJpeg(byte[] bytes) throws IOException {
        assertThat(bytes[0]).isEqualTo((byte) 0xFF);
        assertThat(bytes[1]).isEqualTo((byte) 0xD8);
        return ImageIO.read(new ByteArrayInputStream(bytes));
    }
}
