package com.ahmed.ocr;

/**
 * Holds the engine the app should use.
 *
 * <p>Until our own recogniser exists nothing is installed and {@link #installed()} returns null, so
 * callers keep their current behaviour. Installing an engine later needs no change on the caller
 * side.
 */
public final class OcrEngines {

  private static volatile OcrEngine installed;

  private OcrEngines() {}

  public static void install(OcrEngine engine) {
    installed = engine;
  }

  /** The installed engine, or null when the app has none yet. */
  public static OcrEngine installed() {
    OcrEngine engine = installed;
    return engine != null && engine.isReady() ? engine : null;
  }

  public static boolean isAvailable() {
    return installed() != null;
  }

  public static void release() {
    OcrEngine engine = installed;
    installed = null;
    if (engine != null) {
      engine.close();
    }
  }
}
