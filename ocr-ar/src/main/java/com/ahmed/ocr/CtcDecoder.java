package com.ahmed.ocr;

/**
 * Greedy CTC decoding: best class per frame, collapse repeats, drop blanks, then reverse.
 *
 * <p>Decoding itself only turns frames into characters; it never reorders them. The shipped model
 * emits the line as drawn (visual order), and the visual-to-logical reorder belongs to
 * {@link RtlLayout#visualToLogical(String)}, which handles mixed Arabic/Latin/digit lines as well as
 * plain Arabic. The optional reversal here exists only for a model that already emits logical order.
 */
public final class CtcDecoder {

  private CtcDecoder() {}

  /** Decodes {@code [timeSteps][classes]} scores and returns logical order. */
  public static String decode(float[][] logits, int blankIndex, String[] labels) {
    return decode(logits, blankIndex, labels, false);
  }

  public static String decode(
      float[][] logits, int blankIndex, String[] labels, boolean reverse) {
    if (logits == null || labels == null) {
      return "";
    }
    StringBuilder sb = new StringBuilder();
    int previous = -1;
    for (float[] row : logits) {
      if (row == null || row.length == 0) {
        continue;
      }
      int best = argmax(row);
      if (best != blankIndex && best != previous && best < labels.length) {
        sb.append(labels[best]);
      }
      previous = best;
    }
    return reverse ? sb.reverse().toString() : sb.toString();
  }

  /** Decodes a flat buffer holding {@code [timeSteps][classes]}. */
  public static String decode(
      float[] flat, int timeSteps, int classes, int blankIndex, String[] labels) {
    return decode(flat, timeSteps, classes, blankIndex, labels, false);
  }

  public static String decode(
      float[] flat,
      int timeSteps,
      int classes,
      int blankIndex,
      String[] labels,
      boolean reverse) {
    if (flat == null || timeSteps <= 0 || classes <= 0) {
      return "";
    }
    int usable = Math.min(timeSteps, flat.length / classes);
    float[][] rows = new float[usable][classes];
    for (int t = 0; t < usable; t++) {
      System.arraycopy(flat, t * classes, rows[t], 0, classes);
    }
    return decode(rows, blankIndex, labels, reverse);
  }

  public static int argmax(float[] row) {
    int best = 0;
    float bestScore = row[0];
    for (int i = 1; i < row.length; i++) {
      if (row[i] > bestScore) {
        bestScore = row[i];
        best = i;
      }
    }
    return best;
  }
}
