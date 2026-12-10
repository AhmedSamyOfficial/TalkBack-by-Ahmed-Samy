package com.ahmed.ocr;

/**
 * The locked class list of the recogniser: 136 classes, index 0 is the CTC blank.
 *
 * <p>This list is a contract with the model, not a claim that the model is accurate on every entry.
 * A class being present here only means the index exists; accuracy on a class depends on training
 * data covering it. Lowercase {@code j} currently has no training data source, and the engine track
 * does not claim accuracy on any class the data does not exercise.
 *
 * <p>Layout, pinned by {@code OcrCharsetTest}:
 *
 * <pre>
 * 0        blank
 * 1        space U+0020
 * 2..37    Arabic letters U+0621..U+064A in the order below
 * 38..47   Arabic-Indic digits U+0660..U+0669
 * 48..57   ASCII digits 0..9
 * 58..83   Latin lowercase a..z
 * 84..109  Latin uppercase A..Z
 * 110..135 punctuation, in the order in PUNCTUATION
 * </pre>
 *
 * <p>Future additions go at the end; nothing is ever reordered.
 */
public final class OcrCharset {

  public static final int BLANK_INDEX = 0;
  public static final int SPACE_INDEX = 1;
  public static final int CLASS_COUNT = 136;

  private static final String ARABIC_LETTERS =
      "\u0621\u0622\u0623\u0624\u0625\u0626\u0627\u0628\u0629\u062A\u062B\u062C\u062D\u062E\u062F"
          + "\u0630\u0631\u0632\u0633\u0634\u0635\u0636\u0637\u0638\u0639\u063A\u0641\u0642\u0643\u0644"
          + "\u0645\u0646\u0647\u0648\u0649\u064A";

  private static final String PUNCTUATION =
      ".,\u060C\u061B;:\u061F?!-_/()[]\u00AB\u00BB\"'%&@#+=";

  /** Token used in {@code ocr/charset.txt} for the blank class. */
  public static final String BLANK_TOKEN = "<blank>";

  /** Token used in {@code ocr/charset.txt} for the space class. */
  public static final String SPACE_TOKEN = "<space>";

  private static final String[] LABELS;

  static {
    String[] labels = new String[CLASS_COUNT];
    int index = 0;
    labels[index++] = "";
    labels[index++] = " ";
    for (int i = 0; i < ARABIC_LETTERS.length(); i++) {
      labels[index++] = String.valueOf(ARABIC_LETTERS.charAt(i));
    }
    for (char c = '\u0660'; c <= '\u0669'; c++) {
      labels[index++] = String.valueOf(c);
    }
    for (char c = '0'; c <= '9'; c++) {
      labels[index++] = String.valueOf(c);
    }
    for (char c = 'a'; c <= 'z'; c++) {
      labels[index++] = String.valueOf(c);
    }
    for (char c = 'A'; c <= 'Z'; c++) {
      labels[index++] = String.valueOf(c);
    }
    for (int i = 0; i < PUNCTUATION.length(); i++) {
      labels[index++] = String.valueOf(PUNCTUATION.charAt(i));
    }
    if (index != CLASS_COUNT) {
      throw new IllegalStateException("Charset has " + index + " classes, expected " + CLASS_COUNT);
    }
    LABELS = labels;
  }

  private OcrCharset() {}

  /** Class index to text. Index 0 is the blank, index 1 is a space. */
  public static String[] labels() {
    return LABELS.clone();
  }

  /**
   * Parses {@code ocr/charset.txt}: one class per line, in index order, with {@code <blank>} and
   * {@code <space>} for the two invisible classes.
   *
   * <p>Returns null when the file does not describe exactly {@link #CLASS_COUNT} classes, or when
   * any anchor disagrees with the built-in list. A charset that is one line short, or that reorders
   * a section, would silently mislabel every frame after the change, so a mismatch must fail loudly
   * at load time instead of producing plausible wrong text.
   */
  public static String[] parse(String text) {
    if (text == null) {
      return null;
    }
    java.util.List<String> parsed = new java.util.ArrayList<>();
    for (String line : text.split("\n", -1)) {
      String value = line.replace("\r", "");
      if (value.isEmpty()) {
        continue;
      }
      if (BLANK_TOKEN.equals(value)) {
        parsed.add("");
      } else if (SPACE_TOKEN.equals(value)) {
        parsed.add(" ");
      } else {
        parsed.add(value);
      }
    }
    if (parsed.size() != CLASS_COUNT) {
      return null;
    }
    String[] labels = parsed.toArray(new String[0]);
    return matchesAnchors(labels) ? labels : null;
  }

  /**
   * The five anchors that catch an off-by-one anywhere in the list: first Arabic letter, first
   * Arabic-Indic digit, first Latin lowercase, first punctuation and the last class.
   */
  public static boolean matchesAnchors(String[] labels) {
    if (labels == null || labels.length != CLASS_COUNT) {
      return false;
    }
    return "\u0621".equals(labels[2])
        && "\u0660".equals(labels[38])
        && "a".equals(labels[58])
        && ".".equals(labels[110])
        && "=".equals(labels[135]);
  }

  /** Serialises the built-in list in the {@code ocr/charset.txt} format. */
  public static String toText() {
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < LABELS.length; i++) {
      if (i == BLANK_INDEX) {
        sb.append(BLANK_TOKEN);
      } else if (i == SPACE_INDEX) {
        sb.append(SPACE_TOKEN);
      } else {
        sb.append(LABELS[i]);
      }
      sb.append('\n');
    }
    return sb.toString();
  }
}
