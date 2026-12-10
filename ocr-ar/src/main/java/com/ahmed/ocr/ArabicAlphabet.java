package com.ahmed.ocr;

/**
 * The recogniser's fixed output alphabet, exactly as the checkpoint was trained.
 *
 * <p>Index 0 is the CTC blank, index 1 is a space, indices 2..37 are these 36 letters in this order.
 * There is no digits, no Latin, no punctuation and no tashkeel: the model was trained on 18 to 46
 * character synthetic lines of Arabic letters only.
 */
public final class ArabicAlphabet {

  /** Class 0. */
  public static final int BLANK_INDEX = 0;
  /** Class 1. */
  public static final int SPACE_INDEX = 1;
  /** Number of output classes, including blank and space. */
  public static final int CLASS_COUNT = 38;

  private static final String LETTERS =
      "\u0621\u0622\u0623\u0624\u0625\u0626\u0627\u0628\u0629\u062A\u062B\u062C\u062D\u062E\u062F"
          + "\u0630\u0631\u0632\u0633\u0634\u0635\u0636\u0637\u0638\u0639\u063A\u0641\u0642\u0643\u0644"
          + "\u0645\u0646\u0647\u0648\u0649\u064A";

  private static final String[] LABELS;

  static {
    String[] labels = new String[CLASS_COUNT];
    labels[BLANK_INDEX] = "";
    labels[SPACE_INDEX] = " ";
    for (int i = 0; i < LETTERS.length(); i++) {
      labels[SPACE_INDEX + 1 + i] = String.valueOf(LETTERS.charAt(i));
    }
    LABELS = labels;
  }

  private ArabicAlphabet() {}

  /** Class index to text, with the blank at index 0 and the space at index 1. */
  public static String[] labels() {
    return LABELS.clone();
  }

  public static String letters() {
    return LETTERS;
  }
}
