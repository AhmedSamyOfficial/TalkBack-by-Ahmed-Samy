package com.ahmed.ocr;

import java.io.Closeable;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Optical character recognition for Arabic-script text, with no assumption about the recogniser
 * behind it.
 *
 * <p>An engine returns a {@link Document}: lines already ordered for reading, each line split into
 * words that carry their box, confidence and the language the engine thinks they are. Callers such
 * as a screen reader never deal with image coordinates or with direction rules themselves.
 */
public interface OcrEngine extends Closeable {

  /** Languages the engine is expected to handle. */
  enum Language {
    ARABIC("ar"),
    PERSIAN("fa"),
    ENGLISH("en");

    private final String tag;

    Language(String tag) {
      this.tag = tag;
    }

    public String tag() {
      return tag;
    }

    /** Maps a locale tag such as "ar-EG" or "fa" to a language, or null when it is not ours. */
    public static Language forLocale(String locale) {
      if (locale == null) {
        return null;
      }
      String tag = locale.toLowerCase(Locale.ROOT);
      if (tag.startsWith("ar")) {
        return ARABIC;
      }
      if (tag.startsWith("fa")) {
        return PERSIAN;
      }
      if (tag.startsWith("en")) {
        return ENGLISH;
      }
      return null;
    }
  }

  /** Pixel box, in image coordinates. */
  final class Box {
    public final int left;
    public final int top;
    public final int right;
    public final int bottom;

    public Box(int left, int top, int right, int bottom) {
      this.left = left;
      this.top = top;
      this.right = right;
      this.bottom = bottom;
    }

    public int centerY() {
      return (top + bottom) / 2;
    }

    public int height() {
      return Math.max(1, bottom - top);
    }

    /** How much of the shorter box's height the two boxes share, 0..1. */
    public float verticalOverlap(Box other) {
      int overlap = Math.min(bottom, other.bottom) - Math.max(top, other.top);
      if (overlap <= 0) {
        return 0f;
      }
      return overlap / (float) Math.min(height(), other.height());
    }
  }

  /** One recognised word, with everything a caller needs to order and speak it. */
  final class Word {
    public final String text;
    public final Box box;
    /** 0..100 as reported by the recogniser; 0 when it does not report one. */
    public final int confidence;
    /** Best guess at the word's language, or null when the engine cannot tell. */
    public final Language language;

    public Word(String text, Box box, int confidence, Language language) {
      this.text = text;
      this.box = box;
      this.confidence = confidence;
      this.language = language;
    }

    public Word(String text, Box box, int confidence) {
      this(text, box, confidence, null);
    }
  }

  /** One recognised line, already ordered for reading. */
  final class Line {
    public final String text;
    public final Box box;
    public final boolean rtl;
    public final Language language;

    public Line(String text, Box box, boolean rtl, Language language) {
      this.text = text;
      this.box = box;
      this.rtl = rtl;
      this.language = language;
    }
  }

  /** The whole result: lines in reading order plus the flat text callers usually want. */
  final class Document {
    public final List<Line> lines;

    public Document(List<Line> lines) {
      this.lines = lines == null ? Collections.<Line>emptyList() : lines;
    }

    public boolean isEmpty() {
      return text().isEmpty();
    }

    /** Lines joined by newlines, top to bottom, ready to be spoken or shown. */
    public String text() {
      StringBuilder sb = new StringBuilder();
      for (Line line : lines) {
        if (line.text == null || line.text.isEmpty()) {
          continue;
        }
        if (sb.length() > 0) {
          sb.append('\n');
        }
        sb.append(line.text);
      }
      return sb.toString();
    }
  }

  /** True once the model is loaded and {@link #recognize} can run. */
  boolean isReady();

  /** Whether this engine claims a language. Lets callers route before paying for a model load. */
  boolean supports(Language language);

  /** Identifier and version of the recogniser, for reports and for cache invalidation. */
  String modelId();

  /**
   * Recognises the image. {@code hintLanguages} is a preference, not a filter: the engine may
   * return words in other languages when the image mixes scripts.
   */
  Document recognize(OcrImage image, Language... hintLanguages);

  @Override
  void close();
}
