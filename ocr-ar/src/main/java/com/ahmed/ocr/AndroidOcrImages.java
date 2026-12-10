package com.ahmed.ocr;

import android.graphics.Bitmap;

/** Bridges Android bitmaps to the portable {@link OcrImage}. The only Android-aware class here. */
public final class AndroidOcrImages {

  private AndroidOcrImages() {}

  public static OcrImage fromBitmap(Bitmap bitmap) {
    if (bitmap == null) {
      throw new IllegalArgumentException("bitmap == null");
    }
    int width = bitmap.getWidth();
    int height = bitmap.getHeight();
    int[] pixels = new int[width * height];
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
    return OcrImage.of(width, height, pixels);
  }
}
