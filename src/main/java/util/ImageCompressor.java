package util;

import constant.ImageMaxValue;
import exception.InvalidImageOptionException;
import exception.UnsupportedImageException;
import lombok.extern.slf4j.Slf4j;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

@Slf4j
public class ImageCompressor {

    private static final int DEFAULT_MAX_SIZE = ImageMaxValue.WEBP_MAX_VALUE.getMaxSize();
    private static final float DEFAULT_QUALITY = ImageMaxValue.WEBP_MAX_VALUE.getMaxQuality();
    private static final int MAX_BYTES = ImageMaxValue.WEBP_MAX_VALUE.getMaxBytes();
    private static final long MAX_PIXELS = ImageMaxValue.WEBP_MAX_VALUE.getMaxPixels();
    private static final int SUBSAMPLING_MARGIN = ImageMaxValue.WEBP_MAX_VALUE.getSubsamplingMargin();

    public static byte[] compressImage(byte[] imageBytes) {
        return compressImage(imageBytes, DEFAULT_QUALITY, DEFAULT_MAX_SIZE);
    }

    public static byte[] compressImage(byte[] imageBytes, int maxSize) {
        return compressImage(imageBytes, DEFAULT_QUALITY, maxSize);
    }

    public static byte[] compressImage(byte[] imageBytes, float quality) {
        return compressImage(imageBytes, quality, DEFAULT_MAX_SIZE);
    }

    public static byte[] compressImage(byte[] imageBytes, float quality, int maxSize) {
        if (quality < 0f || quality > 1f) {
            throw new InvalidImageOptionException("quality must be between 0.0 and 1.0: " + quality);
        }
        if (maxSize < 1) {
            throw new InvalidImageOptionException("maxSize must be positive: " + maxSize);
        }

        if (imageBytes == null || imageBytes.length == 0) {
            return imageBytes;
        }

        if (imageBytes.length > MAX_BYTES) {
            throw new UnsupportedImageException("Image is too large (max 100MB)");
        }

        try {
            BufferedImage original = readDownscaled(imageBytes, maxSize);
            BufferedImage resized = resize(original, maxSize);
            return encodeWebp(resized, quality);
        } catch (UnsupportedImageException | InvalidImageOptionException e) {
            throw e; // 우리가 분류해서 던진 예외는 그대로 전달
        } catch (IOException | RuntimeException e) {
            log.warn("Image processing failed", e);
            throw new UnsupportedImageException("Failed to process image");
        } catch (OutOfMemoryError e) {
            log.error("Out of memory while processing image", e);
            throw new UnsupportedImageException("Image is too large to process");
        }
    }

    /** 디코딩 단계에서 서브샘플링해 큰 이미지도 적은 메모리로 읽는다. */
    private static BufferedImage readDownscaled(byte[] imageBytes, int maxSize) throws IOException {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(imageBytes))) {
            if (iis == null) {
                throw new UnsupportedImageException("Unsupported or corrupted image");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new UnsupportedImageException("Unsupported or corrupted image");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int w = reader.getWidth(0);
                int h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || (long) w * h > MAX_PIXELS) {
                    throw new UnsupportedImageException("Image dimensions too large");
                }

                int step = (int) Math.max(1L, Math.max(w, h) / ((long) maxSize * SUBSAMPLING_MARGIN));
                ImageReadParam param = reader.getDefaultReadParam();
                try {
                    param.setSourceSubsampling(step, step, 0, 0);
                } catch (IllegalArgumentException e) {
                    log.debug("Subsampling not supported by reader: {}", reader.getFormatName());
                }

                BufferedImage image = reader.read(0, param);
                if (image == null) {
                    throw new UnsupportedImageException("Unsupported or corrupted image");
                }
                return image;
            } finally {
                reader.dispose();
            }
        }
    }

    private static byte[] encodeWebp(BufferedImage image, float quality) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("webp");
        if (!writers.hasNext()) {
            // 유저 잘못이 아니라 의존성 누락/네이티브 로드 실패 같은 환경 문제
            throw new InvalidImageOptionException("No WebP writer available (check webp-imageio dependency)");
        }
        ImageWriter writer = writers.next();
        ImageWriteParam param = writer.getDefaultWriteParam();
        param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        String[] types = param.getCompressionTypes();
        if (types != null && types.length > 0) {
            param.setCompressionType(types[0]); // 보통 "Lossy"
        }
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

    /** 비율 유지 축소. WebP는 알파를 지원하므로 투명도를 유지한다. */
    private static BufferedImage resize(BufferedImage src, int maxSize) {
        int w = src.getWidth();
        int h = src.getHeight();

        double scale = Math.min(1.0, (double) maxSize / Math.max(w, h)); // 확대는 안 함
        int newW = Math.max(1, (int) Math.round(w * scale));
        int newH = Math.max(1, (int) Math.round(h * scale));

        BufferedImage dst = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, newW, newH, null);
        } finally {
            g.dispose();
        }
        return dst;
    }
}