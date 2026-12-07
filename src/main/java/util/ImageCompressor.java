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

    private static final int DEFAULT_MAX_SIZE = ImageMaxValue.JPEG_MAX_VALUE.getMaxSize();
    private static final float DEFAULT_QUALITY = ImageMaxValue.JPEG_MAX_VALUE.getMaxQuality();
    private static final int MAX_BYTES = ImageMaxValue.JPEG_MAX_VALUE.getMaxBytes();
    private static final long MAX_PIXELS = ImageMaxValue.JPEG_MAX_VALUE.getMaxPixels();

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
            BufferedImage resized = resizeAndFlatten(original, maxSize);
            return encodeJpeg(resized, quality);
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

                int step = (int) Math.max(1L, Math.max(w, h) / ((long) maxSize * 2));
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);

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

    private static byte[] encodeJpeg(BufferedImage image, float quality) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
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