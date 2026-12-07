package constant;

public enum ImageMaxValue {
    WEBP_MAX_VALUE(1280, 0.7f, 100 * 1024 * 1024, 500_000_000L, 2);

    private final int maxSize;
    private final float maxQuality;
    private final int maxBytes;
    private final long maxPixels;
    private final int subsamplingMargin;

    ImageMaxValue(int maxSize, float maxQuality, int maxBytes, long maxPixels, int subsamplingMargin) {
        this.maxSize = maxSize;
        this.maxQuality = maxQuality;
        this.maxBytes = maxBytes;
        this.maxPixels = maxPixels;
        this.subsamplingMargin = subsamplingMargin;
    }

    public int getMaxSize() { return maxSize; }
    public float getMaxQuality() { return maxQuality; }
    public int getMaxBytes() { return maxBytes; }
    public long getMaxPixels() { return maxPixels; }
    public int getSubsamplingMargin() { return subsamplingMargin; }
}