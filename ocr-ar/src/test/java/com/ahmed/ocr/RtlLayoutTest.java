package com.ahmed.ocr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/** Runs on the JVM in CI: no device, no model, no engine. */
public class RtlLayoutTest {

  private static OcrEngine.Word w(int left, int right, int top, int bottom, String text) {
    return new OcrEngine.Word(text, new OcrEngine.Box(left, top, right, bottom), 90);
  }

  private static String layout(OcrEngine.Word... words) {
    return RtlLayout.layout(
            new ArrayList<>(Arrays.asList(words)), /* normalizeDigits= */ true, /* bidi= */ false)
        .text();
  }

  @Test
  public void readsArabicLineFromRightToLeft() {
    // On screen the rightmost word is read first.
    assertEquals(
        "السلام عليكم ورحمة",
        layout(
            w(700, 900, 10, 50, "السلام"),
            w(400, 690, 10, 50, "عليكم"),
            w(100, 390, 10, 50, "ورحمة")));
  }

  @Test
  public void ordersLinesTopToBottom() {
    assertEquals("الأول\nالثاني", layout(w(100, 400, 200, 240, "الثاني"), w(100, 400, 10, 50, "الأول")));
  }

  @Test
  public void keepsMixedArabicNumbersAndLatinInOrder() {
    assertEquals(
        "الإصدار 12.5 beta",
        layout(
            w(700, 980, 10, 50, "الإصدار"),
            w(500, 690, 10, 50, "12.5"),
            w(300, 490, 10, 50, "beta")));
  }

  @Test
  public void normalisesArabicIndicAndPersianDigits() {
    assertEquals("123", RtlLayout.normalizeDigits("١٢٣"));
    assertEquals("456", RtlLayout.normalizeDigits("۴۵۶"));
    assertEquals("سنة 2026", RtlLayout.normalizeDigits("سنة ٢٠٢٦"));
  }

  @Test
  public void keepsPersianLetters() {
    assertEquals("پ چ ژ گ ی ک", layout(w(100, 500, 10, 50, "پ چ ژ گ ی ک")));
  }

  @Test
  public void detectsScriptLanguage() {
    assertEquals(OcrEngine.Language.PERSIAN, RtlLayout.detectArabicScriptLanguage("کتاب خوبی"));
    assertEquals(OcrEngine.Language.ARABIC, RtlLayout.detectArabicScriptLanguage("كتاب جميل"));
    assertEquals(OcrEngine.Language.ARABIC, RtlLayout.detectArabicScriptLanguage("مرحبا"));
    assertTrue(RtlLayout.containsArabicScript("سنة 2026"));
    assertFalse(RtlLayout.containsArabicScript("2026 only"));
  }

  @Test
  public void detectsDirectionAndMixes() {
    assertTrue(RtlLayout.isRtlText("مرحبا"));
    assertTrue(RtlLayout.isRtlText("سلام Hello"));
    assertFalse(RtlLayout.isRtlText("Hello مرحبا"));
    assertFalse(RtlLayout.isRtlText("12345"));
    assertTrue(RtlLayout.isMixedDirection("الإصدار 12.5 beta"));
    assertFalse(RtlLayout.isMixedDirection("الإصدار 12.5"));
  }

  @Test
  public void isolatesMixedLines() {
    String isolated = RtlLayout.isolate("الإصدار 12.5 beta");
    assertEquals('\u2067', isolated.charAt(0));
    assertEquals('\u2069', isolated.charAt(isolated.length() - 1));
    assertEquals('\u2066', RtlLayout.isolate("beta الإصدار").charAt(0));
  }

  @Test
  public void emptyInputGivesEmptyDocument() {
    List<OcrEngine.Word> none = new ArrayList<>();
    assertTrue(RtlLayout.layout(none, true, true).isEmpty());
  }
}
