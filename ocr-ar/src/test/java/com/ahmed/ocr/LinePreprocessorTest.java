package com.ahmed.ocr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LinePreprocessorTest {

  private static OcrImage solid(int width, int height, int argb) {
    int[] pixels = new int[width * height];
    java.util.Arrays.fill(pixels, argb);
    return OcrImage.of(width, height, pixels);
  }

  @Test
  public void whiteStaysOneAndBlackStaysZero() {
    OcrContract c = OcrContract.defaults();
    float[] white = LinePreprocessor.prepare(solid(64, 32, 0xFFFFFFFF), c);
    float[] black = LinePreprocessor.prepare(solid(64, 32, 0xFF000000), c);
    for (float value : white) {
      assertEquals(1.0f, value, 0.02f);
    }
    for (float value : black) {
      assertEquals(0.0f, value, 0.02f);
    }
  }

  @Test
  public void padsOnTheRightWithWhiteToAMultipleOfFour() {
    OcrContract c = OcrContract.defaults();
    float[] out = LinePreprocessor.prepare(solid(30, 32, 0xFF000000), c);
    int modelWidth = c.widthFor(30, 32);
    assertEquals(32, modelWidth);
    assertEquals(c.inputSize(modelWidth), out.length);
    // Last two columns are padding, and the padding value is white.
    for (int y = 0; y < c.inputHeight; y++) {
      for (int x = 30; x < 32; x++) {
        assertEquals(1.0f, out[y * modelWidth + x], 0.001f);
      }
    }
  }

  @Test
  public void contentWidthIsClampedLikeTheContract() {
    OcrContract c = OcrContract.defaults();
    assertEquals(160, LinePreprocessor.contentWidth(200, 40, c));
    assertEquals(384, LinePreprocessor.contentWidth(4000, 32, c));
    assertEquals(24, LinePreprocessor.contentWidth(3, 32, c));
  }

  @Test
  public void transparentPixelsCompositeOverWhite() {
    OcrContract c = OcrContract.defaults();
    float[] out = LinePreprocessor.prepare(solid(32, 32, 0x00000000), c);
    assertTrue(out[0] > 0.9f);
  }
}
