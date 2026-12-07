package util;

import exception.InvalidImageOptionException;
import exception.UnsupportedImageTypeException;
import lombok.extern.slf4j.Slf4j;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

@Slf4j
public class ImageCompressor {

    private static final int DEFAULT_MAX_SIZE = 1280;
    private static final float DEFAULT_QUALITY = 0.7f;
    private static final int MAX_BYTES = 100 * 1024 * 1024;
    private static final long MAX_PIXELS = 500_000_000L;

    public static byte[] compressJpeg(byte[] imageBytes) {
        return compressJpeg(imageBytes, DEFAULT_QUALITY, DEFAULT_MAX_SIZE);
    }

    public static byte[] compressJpeg(byte[] imageBytes, int maxSize) {
        return compressJpeg(imageBytes, DEFAULT_QUALITY, maxSize);
    }

    public static byte[] compressJpeg(byte[] imageBytes, float quality) {
        return compressJpeg(imageBytes, quality, DEFAULT_MAX_SIZE);
    }

    public static byte[] compressJpeg(byte[] imageBytes, float quality, int maxSize) {
        // 개발자가 잘못 넘긴 값 → StructureException 계열
        if (quality < 0f || quality > 1f) {
            throw new InvalidImageOptionException("quality must be between 0.0 and 1.0: " + quality);
        }
        if (maxSize < 1) {
            throw new InvalidImageOptionException("maxSize must be positive: " + maxSize);
        }

        if (imageBytes == null || imageBytes.length == 0) {
            return imageBytes;
        }

        // 여기서부터는 유저가 올린 이미지 문제 → UnsupportedImageTypeException
        if (imageBytes.length > MAX_BYTES) {
            throw new UnsupportedImageTypeException("Image is too large (max 100MB)");
        }

        try {
            BufferedImage original = readDownscaled(imageBytes, maxSize);
            BufferedImage resized = resizeAndFlatten(original, maxSize);
            return encodeJpeg(resized, quality);
        } catch (UnsupportedImageTypeException | InvalidImageOptionException e) {
            throw e; // 우리가 분류해서 던진 예외는 그대로 전달
        } catch (IOException | RuntimeException e) {
            log.warn("Image processing failed", e);
            throw new UnsupportedImageTypeException("Failed to process image");
        } catch (OutOfMemoryError e) {
            log.error("Out of memory while processing image", e);
            throw new UnsupportedImageTypeException("Image is too large to process");
        }
    }

    /** 디코딩 단계에서 서브샘플링해 큰 이미지도 적은 메모리로 읽는다. */
    private static BufferedImage readDownscaled(byte[] imageBytes, int maxSize) throws IOException {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(imageBytes))) {
            if (iis == null) {
                throw new UnsupportedImageTypeException("Unsupported or corrupted image");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new UnsupportedImageTypeException("Unsupported or corrupted image");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || (long) w * h > MAX_PIXELS) {
                    throw new UnsupportedImageTypeException("Image dimensions too large");
                }

                int step = (int) Math.max(1L, Math.max(w, h) / ((long) maxSize * 2));
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);

                BufferedImage image = reader.read(0, param);
                if (image == null) {
                    throw new UnsupportedImageTypeException("Unsupported or corrupted image");
                }
                return image;
            } finally {
                reader.dispose();
            }
        }
    }

    private static byte[] encodeJpeg(BufferedImage image, float quality) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            // 사용자 잘못이 아니라 실행 환경 문제
            throw new InvalidImageOptionException("No JPEG writer available in this JVM");
        }
        ImageWriter writer = writers.next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(quality);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             ImageOutputStream ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            writer.write(null, new IIOImage(image, null, null), param);
            ios.flush();
            return out.toByteArray();
        } finally {
            writer.dispose();
        }
    }

    /** 비율 유지 축소 + 투명 PNG를 JPEG용 RGB로 변환(흰 배경) */
    private static BufferedImage resizeAndFlatten(BufferedImage src, int maxSize) {
        int w = src.getWidth();
        int h = src.getHeight();

        double scale = Math.min(1.0, (double) maxSize / Math.max(w, h));
        int newW = Math.max(1, (int) Math.round(w * scale));
        int newH = Math.max(1, (int) Math.round(h * scale));

        BufferedImage dst = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, newW, newH);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, newW, newH, null);
        } finally {
            g.dispose();
        }
        return dst;
    }
}