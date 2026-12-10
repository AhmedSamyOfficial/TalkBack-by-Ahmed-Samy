package com.ahmed.ocr;

import java.util.Arrays;

/**
 * Turns a cropped line image into the float buffer the recogniser expects.
 *
 * <p>Grayscale, bicubic resize to the contract height with the aspect ratio kept, width clamped to
 * the contract range, then white padding on the right up to a multiple of the contract's width
 * multiple. Values are plain {@code pixel / 255}: the model has no mean and no standard deviation.
 *
 * <p>Pure Java, so it is unit tested on the JVM.
 */
public final class LinePreprocessor {

  /** Catmull-Rom cubic, the same kernel PIL and torchvision use for BICUBIC. */
  private static final float A = -0.5f;

  private LinePreprocessor() {}

  public static float[] prepare(OcrImage image, OcrContract contract) {
    int height = contract.inputHeight;
    int modelWidth = contract.widthFor(image.width(), image.height());
    float[] out = new float[contract.inputSize(modelWidth)];
    Arrays.fill(out, contract.padValue);
    if (image == null || image.width() <= 0 || image.height() <= 0) {
      return out;
    }
    int contentWidth = contentWidth(image.width(), image.height(), contract);
    for (int y = 0; y < height; y++) {
      float sourceY = (y + 0.5f) * image.height() / height - 0.5f;
      for (int x = 0; x < contentWidth; x++) {
        float sourceX = (x + 0.5f) * image.width() / contentWidth - 0.5f;
        float gray = bicubic(image, sourceX, sourceY);
        float value = (gray / 255f) * 255f * contract.scale;
        if (contract.channels == 1) {
          out[offset(contract, modelWidth, 0, y, x)] = value;
        } else {
          for (int c = 0; c < contract.channels; c++) {
            out[offset(contract, modelWidth, c, y, x)] = value;
          }
        }
      }
    }
    return out;
  }

  /** Width of the actual line content, before the padding to a multiple of four. */
  public static int contentWidth(int imageWidth, int imageHeight, OcrContract contract) {
    int scaled = (int) Math.round(imageWidth * (double) contract.inputHeight / Math.max(1, imageHeight));
    return Math.max(contract.minWidth, Math.min(contract.maxWidth, scaled));
  }

  private static float bicubic(OcrImage image, float x, float y) {
    int x0 = (int) Math.floor(x);
    int y0 = (int) Math.floor(y);
    float dx = x - x0;
    float dy = y - y0;
    float result = 0f;
    for (int m = -1; m <= 2; m++) {
      float wy = cubic(dy - m);
      if (wy == 0f) {
        continue;
      }
      float row = 0f;
      for (int n = -1; n <= 2; n++) {
        float wx = cubic(dx - n);
        if (wx == 0f) {
          continue;
        }
        row += wx * gray(image, x0 + n, y0 + m);
      }
      result += wy * row;
    }
    return Math.max(0f, Math.min(255f, result));
  }

  private static float cubic(float t) {
    float at = Math.abs(t);
    if (at <= 1f) {
      return (A + 2f) * at * at * at - (A + 3f) * at * at + 1f;
    }
    if (at < 2f) {
      return A * at * at * at - 5f * A * at * at + 8f * A * at - 4f * A;
    }
    return 0f;
  }

  private static float gray(OcrImage image, int x, int y) {
    int cx = Math.max(0, Math.min(image.width() - 1, x));
    int cy = Math.max(0, Math.min(image.height() - 1, y));
    int pixel = image.pixel(cx, cy);
    int a = (pixel >>> 24) & 0xFF;
    int r = (pixel >>> 16) & 0xFF;
    int g = (pixel >>> 8) & 0xFF;
    int b = pixel & 0xFF;
    // Composite over white so transparent screenshots do not read as black ink.
    r = (r * a + 255 * (255 - a)) / 255;
    g = (g * a + 255 * (255 - a)) / 255;
    b = (b * a + 255 * (255 - a)) / 255;
    return 0.299f * r + 0.587f * g + 0.114f * b;
  }

  private static int offset(OcrContract contract, int modelWidth, int channel, int y, int x) {
    if (contract.chw) {
      return (channel * contract.inputHeight + y) * modelWidth + x;
    }
    return (y * modelWidth + x) * contract.channels + channel;
  }
}
