package com.ssafy.bu0305.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import com.ssafy.bu0305.exception.ApiException;

class ImageMetadataStripperTest {

    private static final String GPS = "GPSLatitude=35.123456;GPSLongitude=129.123456";

    @Test
    void jpeg은_GPS와_주석을_빼고_방향과_ICC를_보존한다() throws Exception {
        byte[] raw = image("jpg");
        byte[] tiff = { 'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0 };
        byte[] exif = join(ascii("Exif\0\0"), tiff, ascii(GPS));
        byte[] icc = join(ascii("ICC_PROFILE\0"), new byte[] { 1, 1 },
                java.awt.color.ICC_Profile.getInstance(java.awt.color.ColorSpace.CS_sRGB).getData());
        byte[] decorated = join(Arrays.copyOf(raw, 2), jpegSegment(0xe1, exif),
                jpegSegment(0xe1, ascii("http://ns.adobe.com/xap/1.0/\0" + GPS)),
                jpegSegment(0xed, ascii("Photoshop 3.0\0" + GPS)), jpegSegment(0xfe, ascii(GPS)),
                Arrays.copyOfRange(raw, 2, raw.length - 2), jpegSegment(0xe2, icc),
                Arrays.copyOfRange(raw, raw.length - 2, raw.length));

        byte[] clean = ImageMetadataStripper.strip(decorated, "jpeg").bytes();

        String metadata = new String(clean, StandardCharsets.ISO_8859_1);
        assertThat(metadata).doesNotContain(GPS, "Photoshop 3.0", "ns.adobe.com");
        assertThat(metadata).contains(new String(join(ascii("Exif\0\0"), tiff), StandardCharsets.ISO_8859_1));
        assertThat(metadata).contains("ICC_PROFILE");
        assertThat(ImageIO.read(new ByteArrayInputStream(clean)).getWidth()).isEqualTo(4);
    }

    @Test
    void png는_메타데이터_청크를_빼고_ImageIO로_읽힌다() throws Exception {
        byte[] raw = image("png");
        byte[] decorated = join(Arrays.copyOf(raw, 33), pngChunk("tEXt", ascii("Comment\0" + GPS)),
                pngChunk("zTXt", ascii(GPS)), pngChunk("iTXt", ascii(GPS)), pngChunk("tIME", new byte[7]),
                pngChunk("eXIf", ascii(GPS)), Arrays.copyOfRange(raw, 33, raw.length));

        byte[] clean = ImageMetadataStripper.strip(decorated, "png").bytes();

        assertThat(clean).isEqualTo(raw);
        assertThat(ImageIO.read(new ByteArrayInputStream(clean)).getHeight()).isEqualTo(3);
    }

    @Test
    void webp는_EXIF_XMP_플래그와_RIFF_길이를_갱신한다() {
        byte[] original = Base64.getDecoder().decode("UklGRjoAAABXRUJQVlA4IC4AAADQAQCdASoCAAIAAUAmJaACdLoB+AADsAD+82mX/mwIGaH0wf+mkeNI8aR8poAA");
        var extended = webpChunk("VP8X", new byte[] { 12, 0, 0, 0, 1, 0, 0, 1, 0, 0 });
        byte[] image = Arrays.copyOfRange(original, 12, original.length);
        byte[] decorated = join(ascii("RIFF"), new byte[4], ascii("WEBP"), extended, image,
                webpChunk("EXIF", ascii(GPS)), webpChunk("XMP ", ascii(GPS)));
        ByteBuffer.wrap(decorated, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(decorated.length - 8);

        byte[] clean = ImageMetadataStripper.strip(decorated, "webp").bytes();

        assertThat(new String(clean, StandardCharsets.ISO_8859_1)).doesNotContain("EXIF", "XMP ", GPS);
        assertThat(clean[20]).isZero();
        assertThat(ByteBuffer.wrap(clean, 4, 4).order(ByteOrder.LITTLE_ENDIAN).getInt()).isEqualTo(clean.length - 8);
        assertThat(Arrays.copyOfRange(clean, 30, clean.length)).isEqualTo(image);
    }

    @Test
    void 손상_또는_확장자를_바꾼_파일은_거절한다() throws Exception {
        byte[] png = image("png");
        assertThrows(ApiException.class, () -> ImageMetadataStripper.strip(png, "jpg"));
        assertThrows(ApiException.class, () -> ImageMetadataStripper.strip(Arrays.copyOf(png, 37), "png"));
    }

    private static byte[] image(String format) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 3, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    private static byte[] jpegSegment(int marker, byte[] body) {
        var header = ByteBuffer.allocate(4).put((byte) 0xff).put((byte) marker).putShort((short) (body.length + 2));
        return join(header.array(), body);
    }

    private static byte[] pngChunk(String type, byte[] payload) {
        byte[] content = join(ascii(type), payload);
        CRC32 crc = new CRC32();
        crc.update(content);
        return join(ByteBuffer.allocate(4).putInt(payload.length).array(), content,
                ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());
    }

    private static byte[] webpChunk(String type, byte[] payload) {
        return join(ascii(type), ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(payload.length).array(),
                payload, new byte[payload.length % 2]);
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] join(byte[]... arrays) {
        var out = new ByteArrayOutputStream();
        for (byte[] bytes : arrays) {
            out.writeBytes(bytes);
        }
        return out.toByteArray();
    }
}
