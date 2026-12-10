package com.ahmed.ocr;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Pins the decode rules: argmax per frame, collapse repeats, drop blanks, and the order flag. */
public class CtcDecoderTest {

  private static final int CLASSES = OcrCharset.CLASS_COUNT;

  private static float[] frame(int best) {
    float[] row = new float[CLASSES];
    for (int i = 0; i < CLASSES; i++) {
      row[i] = i == best ? 1f : 0f;
    }
    return row;
  }

  private static float[][] frames(int... best) {
    float[][] rows = new float[best.length][];
    for (int i = 0; i < best.length; i++) {
      rows[i] = frame(best[i]);
    }
    return rows;
  }

  @Test
  public void collapsesRepeatsAndDropsBlanks() {
    // م ر ر blank ح ب ا  ->  مرحبا in logical order (no reversal)
    float[][] logits = frames(32, 18, 18, 0, 14, 9, 8);
    assertEquals(
        "مرحبا",
        CtcDecoder.decode(logits, OcrCharset.BLANK_INDEX, OcrCharset.labels(), false));
  }

  @Test
  public void reversesWhenTheModelEmitsRasterOrder() {
    // The same frames read in raster order become logical order once reversed.
    float[][] logits = frames(8, 9, 14, 0, 18, 18, 32);
    assertEquals(
        "مرحبا",
        CtcDecoder.decode(logits, OcrCharset.BLANK_INDEX, OcrCharset.labels(), true));
  }

  @Test
  public void keepsSpacesFromClassOne() {
    float[][] logits = frames(32, 1, 18);
    assertEquals(
        "م ر",
        CtcDecoder.decode(logits, OcrCharset.BLANK_INDEX, OcrCharset.labels(), false));
  }

  @Test
  public void decodesFlatBufferAndIgnoresTrailingGarbage() {
    int timeSteps = 3;
    float[] flat = new float[timeSteps * CLASSES + 5];
    System.arraycopy(frame(32), 0, flat, 0, CLASSES);
    System.arraycopy(frame(0), 0, flat, CLASSES, CLASSES);
    System.arraycopy(frame(18), 0, flat, 2 * CLASSES, CLASSES);
    assertEquals(
        "مر",
        CtcDecoder.decode(flat, timeSteps, CLASSES, OcrCharset.BLANK_INDEX,
            OcrCharset.labels(), false));
  }

  @Test
  public void allBlankFramesProduceNothing() {
    assertEquals("", CtcDecoder.decode(frames(0, 0, 0), 0, OcrCharset.labels()));
  }

  @Test
  public void aRepeatedLetterSurvivesWhenABlankSeparatesIt() {
    assertEquals("\u0645\u0645", CtcDecoder.decode(frames(32, 0, 32), 0, OcrCharset.labels(), false));
  }

  @Test
  public void equalScoresPickTheFirstClass() {
    float[] row = new float[OcrCharset.CLASS_COUNT];
    java.util.Arrays.fill(row, 0.5f);
    assertEquals(0, CtcDecoder.argmax(row));
    assertEquals("", CtcDecoder.decode(new float[][] {row}, 0, OcrCharset.labels()));
  }

  @Test
  public void aClassIndexPastTheLabelListIsSkipped() {
    String[] shortLabels = new String[4];
    shortLabels[0] = "";
    shortLabels[1] = " ";
    shortLabels[2] = "\u0627";
    shortLabels[3] = "\u0628";
    assertEquals("\u0627", CtcDecoder.decode(frames(2, 40, 0), 0, shortLabels, false));
  }

  @Test
  public void aTruncatedBufferDecodesWhatItHas() {
    int classes = OcrCharset.CLASS_COUNT;
    float[] flat = new float[classes];
    System.arraycopy(frame(32), 0, flat, 0, classes);
    assertEquals("\u0645", CtcDecoder.decode(flat, 5, classes, 0, OcrCharset.labels(), false));
  }

  @Test
  public void nullLabelsDecodeToNothing() {
    assertEquals("", CtcDecoder.decode(frames(32, 18), 0, null, false));
  }

  @Test
  public void emptyInputIsEmptyString() {
    assertEquals("", CtcDecoder.decode((float[][]) null, 0, OcrCharset.labels()));
    assertEquals("", CtcDecoder.decode(new float[0], 0, 0, 0, OcrCharset.labels()));
  }
}
