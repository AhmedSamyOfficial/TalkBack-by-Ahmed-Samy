package com.ahmed.ocr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Turns a bag of recognised words into lines that read correctly for Arabic-script text.
 *
 * <p>Plain Java, no Android and no engine types, so it is unit tested on the JVM on every push and
 * can be reused unchanged on a desktop build.
 */
public final class RtlLayout {

  private static final char RLI = '\u2067';
  private static final char LRI = '\u2066';
  private static final char PDI = '\u2069';

  private RtlLayout() {}

  /**
   * Groups words into lines, orders each line right-to-left when it is Arabic script, and orders
   * the lines top to bottom.
   *
   * @param normalizeDigits rewrite Arabic-Indic and Persian digits as ASCII digits, which reads
   *     correctly in text to speech
   * @param bidiIsolates wrap mixed-direction lines in Unicode isolates so a speech engine keeps the
   *     Arabic run in order
   */
  public static OcrEngine.Document layout(
      List<OcrEngine.Word> words, boolean normalizeDigits, boolean bidiIsolates) {
    List<OcrEngine.Line> lines = new ArrayList<>();
    for (List<OcrEngine.Word> group : groupIntoLines(words)) {
      boolean rtl = isRtlLine(group);
      String text = join(group, rtl);
      if (normalizeDigits) {
        text = normalizeDigits(text);
      }
      if (bidiIsolates && isMixedDirection(text)) {
        text = isolate(text);
      }
      text = collapseSpaces(text);
      if (text.isEmpty()) {
        continue;
      }
      lines.add(new OcrEngine.Line(text, bounds(group), rtl, dominantLanguage(group)));
    }
    return new OcrEngine.Document(lines);
  }

  /**
   * Direction of a whole line, decided by counting strong characters rather than by the first one:
   * a line that starts with a Latin word can still be an Arabic line ("beta 12.5 \u0627\u0644\u0625\u0635\u062f\u0627\u0631" read
   * from a screenshot that mixes scripts).
   */
  private static boolean isRtlLine(List<OcrEngine.Word> group) {
    int rtl = 0;
    int ltr = 0;
    for (OcrEngine.Word word : group) {
      if (word.text == null) {
        continue;
      }
      for (int i = 0; i < word.text.length(); i++) {
        char c = word.text.charAt(i);
        if (isStrongRtl(c)) {
          rtl++;
        } else if (isStrongLtr(c)) {
          ltr++;
        }
      }
    }
    return rtl > 0 && rtl >= ltr;
  }

  private static List<List<OcrEngine.Word>> groupIntoLines(List<OcrEngine.Word> words) {
    List<OcrEngine.Word> sorted = new ArrayList<>(words);
    Collections.sort(sorted, Comparator.comparingInt(w -> w.box.centerY()));
    List<List<OcrEngine.Word>> groups = new ArrayList<>();
    for (OcrEngine.Word word : sorted) {
      List<OcrEngine.Word> match = null;
      for (List<OcrEngine.Word> group : groups) {
        if (bounds(group).verticalOverlap(word.box) > 0.5f) {
          match = group;
          break;
        }
      }
      if (match == null) {
        match = new ArrayList<>();
        groups.add(match);
      }
      match.add(word);
    }
    Collections.sort(groups, Comparator.comparingInt(g -> bounds(g).top));
    return groups;
  }

  private static String join(List<OcrEngine.Word> group, boolean rtl) {
    List<OcrEngine.Word> ordered = new ArrayList<>(group);
    if (rtl) {
      Collections.sort(ordered, (a, b) -> Integer.compare(b.box.left, a.box.left));
    } else {
      Collections.sort(ordered, (a, b) -> Integer.compare(a.box.left, b.box.left));
    }
    StringBuilder sb = new StringBuilder();
    for (OcrEngine.Word word : ordered) {
      if (sb.length() > 0) {
        sb.append(' ');
      }
      sb.append(word.text);
    }
    return sb.toString();
  }

  private static OcrEngine.Box bounds(List<OcrEngine.Word> group) {
    int left = Integer.MAX_VALUE;
    int top = Integer.MAX_VALUE;
    int right = 0;
    int bottom = 0;
    for (OcrEngine.Word word : group) {
      left = Math.min(left, word.box.left);
      top = Math.min(top, word.box.top);
      right = Math.max(right, word.box.right);
      bottom = Math.max(bottom, word.box.bottom);
    }
    if (left == Integer.MAX_VALUE) {
      return new OcrEngine.Box(0, 0, 0, 0);
    }
    return new OcrEngine.Box(left, top, right, bottom);
  }

  private static OcrEngine.Language dominantLanguage(List<OcrEngine.Word> group) {
    int arabic = 0;
    int persian = 0;
    int english = 0;
    for (OcrEngine.Word word : group) {
      if (word.language == OcrEngine.Language.ARABIC) {
        arabic++;
      } else if (word.language == OcrEngine.Language.PERSIAN) {
        persian++;
      } else if (word.language == OcrEngine.Language.ENGLISH) {
        english++;
      }
    }
    if (persian > arabic && persian >= english) {
      return OcrEngine.Language.PERSIAN;
    }
    if (arabic >= persian && arabic >= english && arabic > 0) {
      return OcrEngine.Language.ARABIC;
    }
    return english > 0 ? OcrEngine.Language.ENGLISH : null;
  }

  /**
   * Reorders a line that was recognised in raster (visual) order back to logical order.
   *
   * <p>This is the shipping path for a model whose output order is {@code visual}: CTC aligns labels
   * left to right, and Arabic reads right to left, so the model can only produce the line as drawn.
   * Plain reversal is not enough, because it would also reverse the Latin and digit runs inside a
   * mixed line. This applies the UAX#9 level reordering for the single-level case a line of Arabic
   * with embedded Latin and numbers actually has: split the visual line into runs of one direction,
   * reverse the order of the runs, and reverse the characters inside each right-to-left run only.
   *
   * <p>Neutral characters (spaces and punctuation) are kept as their own runs so the spacing lands
   * on the correct side after the reversal.
   */
  public static String visualToLogical(String visual) {
    if (visual == null || visual.isEmpty()) {
      return visual;
    }
    List<String> runs = new ArrayList<>();
    StringBuilder current = new StringBuilder();
    int currentType = -1;
    for (int i = 0; i < visual.length(); i++) {
      char c = visual.charAt(i);
      int type = runType(c);
      if (currentType == -1 || type == currentType) {
        current.append(c);
      } else {
        runs.add(current.toString());
        current.setLength(0);
        current.append(c);
      }
      currentType = type;
    }
    if (current.length() > 0) {
      runs.add(current.toString());
    }
    runs = mergeNumbers(runs);
    Collections.reverse(runs);
    StringBuilder out = new StringBuilder(visual.length());
    for (String run : runs) {
      if (runType(run.charAt(0)) == RTL) {
        out.append(new StringBuilder(run).reverse());
      } else {
        out.append(run);
      }
    }
    return out.toString();
  }

  /**
   * Keeps a number such as {@code 12.5} in one run: a neutral run sitting between two left-to-right
   * runs is absorbed into them, so the decimal point is not treated as a separate direction change.
   */
  private static List<String> mergeNumbers(List<String> runs) {
    List<String> merged = new ArrayList<>();
    for (int i = 0; i < runs.size(); i++) {
      String run = runs.get(i);
      if (runType(run.charAt(0)) == NEUTRAL
          && !merged.isEmpty()
          && runType(merged.get(merged.size() - 1).charAt(0)) == LTR
          && i + 1 < runs.size()
          && runType(runs.get(i + 1).charAt(0)) == LTR) {
        merged.set(merged.size() - 1, merged.get(merged.size() - 1) + run + runs.get(i + 1));
        i++;
        continue;
      }
      merged.add(run);
    }
    return merged;
  }

  private static final int RTL = 0;
  private static final int LTR = 1;
  private static final int NEUTRAL = 2;

  private static int runType(char c) {
    if (isStrongRtl(c)) {
      return RTL;
    }
    if (isStrongLtr(c) || (c >= '0' && c <= '9') || isArabicDigit(c)) {
      return LTR;
    }
    return NEUTRAL;
  }

  /** True when the first strong character in the text is Arabic script. */
  public static boolean isRtlText(String text) {
    if (text == null) {
      return false;
    }
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (isStrongRtl(c)) {
        return true;
      }
      if (isStrongLtr(c)) {
        return false;
      }
    }
    return false;
  }

  public static boolean isStrongRtl(char c) {
    return (c >= 0x0590 && c <= 0x05FF)
        || (c >= 0x0600 && c <= 0x06FF)
        || (c >= 0x0750 && c <= 0x077F)
        || (c >= 0x08A0 && c <= 0x08FF)
        || (c >= 0xFB50 && c <= 0xFDFF)
        || (c >= 0xFE70 && c <= 0xFEFF);
  }

  public static boolean isStrongLtr(char c) {
    return (c >= 'A' && c <= 'Z')
        || (c >= 'a' && c <= 'z')
        || (c >= 0x00C0 && c <= 0x024F)
        || (c >= 0x0370 && c <= 0x03FF);
  }

  public static boolean containsArabicScript(String text) {
    if (text == null) {
      return false;
    }
    for (int i = 0; i < text.length(); i++) {
      if (isStrongRtl(text.charAt(i))) {
        return true;
      }
    }
    return false;
  }

  /**
   * Guesses whether Arabic-script text is Persian or Arabic from the letters that differ between
   * the two: Persian keeps پ چ ژ گ and uses ی/ک, Arabic uses ي/ك.
   */
  public static OcrEngine.Language detectArabicScriptLanguage(String text) {
    if (text == null) {
      return null;
    }
    int persian = 0;
    int arabic = 0;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      switch (c) {
        case '\u067E': // peh
        case '\u0686': // tcheh
        case '\u0698': // jeh
        case '\u06AF': // gaf
        case '\u06CC': // farsi yeh
        case '\u06A9': // keheh
          persian++;
          break;
        case '\u064A': // yeh
        case '\u0643': // kaf
          arabic++;
          break;
        default:
          break;
      }
    }
    if (persian == 0 && arabic == 0) {
      return containsArabicScript(text) ? OcrEngine.Language.ARABIC : null;
    }
    return persian > arabic ? OcrEngine.Language.PERSIAN : OcrEngine.Language.ARABIC;
  }

  public static boolean isArabicDigit(char c) {
    return (c >= 0x0660 && c <= 0x0669) || (c >= 0x06F0 && c <= 0x06F9);
  }

  /** Rewrites Arabic-Indic (٠-٩) and Persian (۰-۹) digits as ASCII digits. */
  public static String normalizeDigits(String text) {
    if (text == null) {
      return null;
    }
    StringBuilder sb = new StringBuilder(text.length());
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c >= 0x0660 && c <= 0x0669) {
        sb.append((char) ('0' + (c - 0x0660)));
      } else if (c >= 0x06F0 && c <= 0x06F9) {
        sb.append((char) ('0' + (c - 0x06F0)));
      } else {
        sb.append(c);
      }
    }
    return sb.toString();
  }

  /** True when the line holds both Arabic script and Latin letters. */
  public static boolean isMixedDirection(String text) {
    if (text == null) {
      return false;
    }
    boolean rtl = false;
    boolean ltr = false;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      rtl |= isStrongRtl(c);
      ltr |= isStrongLtr(c);
      if (rtl && ltr) {
        return true;
      }
    }
    return false;
  }

  /** Wraps a mixed line in a Unicode isolate matching its base direction. */
  public static String isolate(String text) {
    if (text == null || text.isEmpty()) {
      return text;
    }
    char open = isRtlText(text) ? RLI : LRI;
    return open + text + PDI;
  }

  private static String collapseSpaces(String text) {
    return text.replaceAll("[ \\t\\u00A0]+", " ").trim();
  }

  /** Locale tag helper for callers that hold a {@link Locale}. */
  public static String tagOf(Locale locale) {
    return locale == null ? null : locale.toLanguageTag();
  }
}
