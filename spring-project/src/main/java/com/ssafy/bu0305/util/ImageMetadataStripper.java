package com.ssafy.bu0305.util;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;
import java.util.zip.CRC32;

import javax.imageio.ImageIO;

import org.springframework.http.MediaType;

import com.ssafy.bu0305.exception.ApiException;

/** 업로드의 압축 이미지 데이터는 유지하고 개인정보가 들어갈 수 있는 메타데이터를 뺀다. */
public final class ImageMetadataStripper {

    private static final byte[] PNG = { (byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10 };
    private static final Set<String> PNG_METADATA = Set.of("eXIf", "tEXt", "iTXt", "zTXt", "tIME");

    private ImageMetadataStripper() {
    }

    public record Image(byte[] bytes, MediaType contentType) {
    }

    public static Image strip(byte[] bytes, String extension) {
        try {
            Image image = switch (extension) {
                case "jpg", "jpeg" -> new Image(jpeg(bytes), MediaType.IMAGE_JPEG);
                case "png" -> new Image(png(bytes), MediaType.IMAGE_PNG);
                case "gif" -> new Image(gif(bytes), MediaType.IMAGE_GIF);
                case "webp" -> new Image(webp(bytes), new MediaType("image", "webp"));
                default -> throw new IllegalArgumentException();
            };
            // JDK ImageIO 가 지원하는 형식은 실제 픽셀까지 읽어 검증한다.
            if (!"webp".equals(extension)) {
                validateDecoded(image.bytes());
            }
            return image;
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException e) {
            throw ApiException.badRequest("이미지 파일을 읽을 수 없어요. 다른 사진으로 해 주세요.");
        }
    }

    private static void validateDecoded(byte[] bytes) throws IOException {
        try (var input = new javax.imageio.stream.MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            require(readers.hasNext());
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                dimensions(reader.getWidth(0), reader.getHeight(0));
                require(reader.read(0) != null);
            } finally {
                reader.dispose();
            }
        }
    }

    private static byte[] jpeg(byte[] bytes) {
        require(u(bytes, 0) == 0xff && u(bytes, 1) == 0xd8);
        ByteArrayOutputStream out = new ByteArrayOutputStream(bytes.length);
        out.write(bytes, 0, 2);
        boolean inScan = false;
        boolean hadScan = false;
        int orientation = 0;
        int orientationOffset = 2;
        int pos = 2;
        while (pos < bytes.length) {
            if (inScan) {
                int end = scanEnd(bytes, pos);
                out.write(bytes, pos, end - pos);
                pos = end;
                inScan = false;
            }
            int start = pos;
            require(u(bytes, pos++) == 0xff);
            while (u(bytes, pos) == 0xff) {
                pos++;
            }
            int marker = u(bytes, pos++);
            if (marker == 0xd9) {
                require(hadScan);
                out.write(bytes, start, pos - start);
                byte[] clean = out.toByteArray();
                if (orientation == 0) {
                    return clean;
                }
                out.reset();
                out.write(clean, 0, orientationOffset);
                writeOrientation(out, orientation);
                out.write(clean, orientationOffset, clean.length - orientationOffset);
                return out.toByteArray();
            }
            require(marker != 0 && marker != 0xd8 && marker != 1 && (marker < 0xd0 || marker > 0xd7));
            int length = be16(bytes, pos);
            require(length >= 2 && pos + length <= bytes.length);
            int payload = pos + 2;
            int end = pos + length;
            boolean app = marker >= 0xe0 && marker <= 0xef;
            if (marker == 0xe1 && orientation == 0 && starts(bytes, payload, end, "Exif\0\0")) {
                orientation = exifOrientation(bytes, payload + 6, end);
            }
            // JFIF, ICC 와 Adobe 색상 변환 마커만 유지한다.
            if ((!app && marker != 0xfe)
                    || (marker == 0xe0 && length == 16 && starts(bytes, payload, end, "JFIF\0"))
                    || (marker == 0xe2 && starts(bytes, payload, end, "ICC_PROFILE\0"))
                    || (marker == 0xee && length == 14 && starts(bytes, payload, end, "Adobe"))) {
                out.write(bytes, start, end - start);
                if (marker == 0xe0 && out.size() == 2 + end - start) {
                    orientationOffset = out.size();
                }
            }
            pos = end;
            if (marker == 0xda) {
                inScan = true;
                hadScan = true;
            }
        }
        throw new IllegalArgumentException();
    }

    private static int scanEnd(byte[] bytes, int pos) {
        while (pos < bytes.length) {
            if (u(bytes, pos++) != 0xff) {
                continue;
            }
            int markerStart = pos - 1;
            while (u(bytes, pos) == 0xff) {
                pos++;
            }
            int marker = u(bytes, pos++);
            if (marker != 0 && (marker < 0xd0 || marker > 0xd7)) {
                return markerStart;
            }
        }
        throw new IllegalArgumentException();
    }

    private static int exifOrientation(byte[] bytes, int start, int end) {
        require(end - start >= 8);
        var tiff = ByteBuffer.wrap(bytes, start, end - start).slice();
        int byteOrder = tiff.getShort(0) & 0xffff;
        require(byteOrder == 0x4949 || byteOrder == 0x4d4d);
        tiff.order(byteOrder == 0x4949 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
        require(tiff.getShort(2) == 42);
        int ifd = tiff.getInt(4);
        require(ifd >= 8 && ifd <= tiff.limit() - 2);
        int count = tiff.getShort(ifd) & 0xffff;
        require(count <= (tiff.limit() - ifd - 2) / 12);
        for (int entry = ifd + 2; count > 0; count--, entry += 12) {
            if (tiff.getShort(entry) == 0x0112 && tiff.getShort(entry + 2) == 3 && tiff.getInt(entry + 4) == 1) {
                int value = tiff.getShort(entry + 8) & 0xffff;
                return value >= 1 && value <= 8 ? value : 0;
            }
        }
        return 0;
    }

    private static void writeOrientation(ByteArrayOutputStream out, int orientation) {
        out.writeBytes(new byte[] { (byte) 0xff, (byte) 0xe1, 0, 34, 'E', 'x', 'i', 'f', 0, 0,
                'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1, 1, 0x12, 0, 3,
                0, 0, 0, 1, 0, (byte) orientation, 0, 0, 0, 0, 0, 0 });
    }

    private static byte[] png(byte[] bytes) {
        require(bytes.length >= 8 && Arrays.equals(PNG, Arrays.copyOf(bytes, 8)));
        ByteArrayOutputStream out = new ByteArrayOutputStream(bytes.length);
        out.writeBytes(PNG);
        for (int pos = 8; pos <= bytes.length - 12;) {
            int length = ByteBuffer.wrap(bytes, pos, 4).getInt();
            require(length >= 0 && length <= bytes.length - pos - 12);
            String type = ascii(bytes, pos + 4, 4);
            CRC32 crc = new CRC32();
            crc.update(bytes, pos + 4, length + 4);
            require((int) crc.getValue() == ByteBuffer.wrap(bytes, pos + length + 8, 4).getInt());
            if (!PNG_METADATA.contains(type)) {
                out.write(bytes, pos, length + 12);
            }
            pos += length + 12;
            if ("IEND".equals(type)) {
                require(length == 0);
                return out.toByteArray();
            }
        }
        throw new IllegalArgumentException();
    }

    private static byte[] gif(byte[] bytes) {
        require(starts(bytes, 0, bytes.length, "GIF87a") || starts(bytes, 0, bytes.length, "GIF89a"));
        int pos = 13 + gifPalette(u(bytes, 10));
        dimensions(le16(bytes, 6), le16(bytes, 8));
        ByteArrayOutputStream out = new ByteArrayOutputStream(bytes.length);
        out.write(bytes, 0, pos);
        while (pos < bytes.length) {
            int start = pos;
            int block = u(bytes, pos++);
            if (block == 0x3b) {
                out.write(block);
                return out.toByteArray();
            }
            boolean keep;
            if (block == 0x2c) {
                dimensions(le16(bytes, pos + 4), le16(bytes, pos + 6));
                pos += 9 + gifPalette(u(bytes, pos + 8)) + 1;
                keep = true;
            } else {
                require(block == 0x21);
                int label = u(bytes, pos++);
                keep = label == 0xf9 || (label == 0xff && u(bytes, pos) == 11
                        && starts(bytes, pos + 1, bytes.length, "NETSCAPE2.0"));
            }
            int size;
            while ((size = u(bytes, pos++)) != 0) {
                pos += size;
            }
            if (keep) {
                out.write(bytes, start, pos - start);
            }
        }
        throw new IllegalArgumentException();
    }

    private static int gifPalette(int flags) {
        return (flags & 0x80) == 0 ? 0 : 3 * (2 << (flags & 7));
    }

    private static byte[] webp(byte[] bytes) {
        require(starts(bytes, 0, bytes.length, "RIFF") && starts(bytes, 8, bytes.length, "WEBP"));
        require(le32(bytes, 4) == bytes.length - 8);
        ByteArrayOutputStream out = new ByteArrayOutputStream(bytes.length);
        out.write(bytes, 0, 12);
        boolean extended = false;
        boolean animation = false;
        int images = 0;
        int pos = 12;
        while (pos < bytes.length) {
            int end = webpChunkEnd(bytes, pos, bytes.length);
            String type = ascii(bytes, pos, 4);
            int payload = pos + 8;
            int length = le32(bytes, pos + 4);
            switch (type) {
                case "EXIF", "XMP " -> { }
                case "VP8X" -> {
                    require(pos == 12 && length == 10);
                    extended = true;
                    int flags = u(bytes, payload);
                    animation = (flags & 0x02) != 0;
                    dimensions(le24(bytes, payload + 4) + 1, le24(bytes, payload + 7) + 1);
                    out.write(bytes, pos, 8);
                    out.write(flags & ~0x0c);
                    out.write(bytes, payload + 1, end - payload - 1);
                }
                case "VP8 ", "VP8L" -> {
                    require(!animation && images++ == 0);
                    validateWebpImage(bytes, payload, length, type);
                    out.write(bytes, pos, end - pos);
                }
                case "ANMF" -> {
                    require(animation && length >= 16);
                    validateWebpFrame(bytes, payload + 16, payload + length);
                    images++;
                    out.write(bytes, pos, end - pos);
                }
                case "ICCP", "ALPH", "ANIM" -> {
                    require(extended);
                    out.write(bytes, pos, end - pos);
                }
                // 알 수 없는 확장 청크는 이미지 표시와 무관하므로 버린다.
                default -> { }
            }
            pos = end;
        }
        require(images > 0);
        byte[] clean = out.toByteArray();
        ByteBuffer.wrap(clean, 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(clean.length - 8);
        return clean;
    }

    private static void validateWebpFrame(byte[] bytes, int pos, int end) {
        boolean image = false;
        while (pos < end) {
            int next = webpChunkEnd(bytes, pos, end);
            String type = ascii(bytes, pos, 4);
            if ("VP8 ".equals(type) || "VP8L".equals(type)) {
                require(!image);
                validateWebpImage(bytes, pos + 8, le32(bytes, pos + 4), type);
                image = true;
            } else {
                require(!image && "ALPH".equals(type));
            }
            pos = next;
        }
        require(image);
    }

    private static int webpChunkEnd(byte[] bytes, int pos, int end) {
        require(pos <= end - 8);
        int length = le32(bytes, pos + 4);
        require(length >= 0 && (long) length + (length & 1) <= end - pos - 8);
        return pos + 8 + length + (length & 1);
    }

    private static void validateWebpImage(byte[] bytes, int pos, int length, String type) {
        if ("VP8 ".equals(type)) {
            require(length > 10 && (u(bytes, pos) & 1) == 0 && u(bytes, pos + 3) == 0x9d
                    && u(bytes, pos + 4) == 1 && u(bytes, pos + 5) == 0x2a);
            require((le24(bytes, pos) >> 5) <= length - 10);
            dimensions(le16(bytes, pos + 6) & 0x3fff, le16(bytes, pos + 8) & 0x3fff);
        } else {
            require(length > 5 && u(bytes, pos) == 0x2f);
            int bits = le32(bytes, pos + 1);
            require((bits >>> 29) == 0);
            dimensions((bits & 0x3fff) + 1, ((bits >>> 14) & 0x3fff) + 1);
        }
    }

    private static void dimensions(int width, int height) {
        require(width > 0 && height > 0 && (long) width * height <= 25_000_000);
    }

    private static boolean starts(byte[] bytes, int pos, int end, String value) {
        return end - pos >= value.length() && value.equals(ascii(bytes, pos, value.length()));
    }

    private static String ascii(byte[] bytes, int pos, int length) {
        return new String(bytes, pos, length, StandardCharsets.US_ASCII);
    }

    private static int u(byte[] bytes, int pos) {
        return bytes[pos] & 0xff;
    }

    private static int be16(byte[] bytes, int pos) {
        return (u(bytes, pos) << 8) | u(bytes, pos + 1);
    }

    private static int le16(byte[] bytes, int pos) {
        return u(bytes, pos) | (u(bytes, pos + 1) << 8);
    }

    private static int le24(byte[] bytes, int pos) {
        return le16(bytes, pos) | (u(bytes, pos + 2) << 16);
    }

    private static int le32(byte[] bytes, int pos) {
        return le24(bytes, pos) | (u(bytes, pos + 3) << 24);
    }

    private static void require(boolean valid) {
        if (!valid) {
            throw new IllegalArgumentException();
        }
    }
}
