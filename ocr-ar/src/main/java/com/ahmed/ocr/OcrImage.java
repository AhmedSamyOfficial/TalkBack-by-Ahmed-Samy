package com.ahmed.ocr;

/**
 * A plain image buffer: width, height and one ARGB pixel per entry.
 *
 * <p>Deliberately free of Android types so the same recogniser and the same layout code can run on
 * a desktop build (for example the NVDA side) without being rewritten.
 */
public final class OcrImage {

  private final int width;
  private final int height;
  private final int[] argb;

  private OcrImage(int width, int height, int[] argb) {
    if (width <= 0 || height <= 0) {
      throw new IllegalArgumentException("Bad image size: " + width + "x" + height);
    }
    if (argb == null || argb.length < width * height) {
      throw new IllegalArgumentException("Pixel buffer is smaller than the image");
    }
    this.width = width;
    this.height = height;
    this.argb = argb;
  }

  public static OcrImage of(int width, int height, int[] argb) {
    return new OcrImage(width, height, argb);
  }

  public int width() {
    return width;
  }

  public int height() {
    return height;
  }

  public int[] pixels() {
    return argb;
  }

  public int pixel(int x, int y) {
    return argb[y * width + x];
  }
}
