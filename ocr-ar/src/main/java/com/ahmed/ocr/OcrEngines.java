package com.ahmed.ocr;

import android.content.Context;

/**
 * Holds the engine the app should use.
 *
 * <p>Until our own recogniser is ready nothing is installed and {@link #installed()} returns null,
 * so callers keep their current behaviour. Which engine a build can offer is a flavor decision:
 * {@code standard} bundles no runtime and always returns null, {@code ocrDev} offers the ONNX engine.
 */
public final class OcrEngines {

  private static volatile OcrEngine installed;

  private OcrEngines() {}

  public static void install(OcrEngine engine) {
    installed = engine;
  }

  /** The installed engine, or null when the app has none ready. */
  public static OcrEngine installed() {
    OcrEngine engine = installed;
    return engine != null && engine.isReady() ? engine : null;
  }

  public static boolean isAvailable() {
    return installed() != null;
  }

  /**
   * Creates this build's default engine and installs it when it can actually run. With no model
   * asset this is a no-op: {@link #installed()} keeps returning null and callers keep their current
   * behaviour.
   *
   * @return true when an engine was installed
   */
  public static boolean installDefault(Context context) {
    OcrEngine engine = DefaultEngineFactory.create(context);
    if (engine == null) {
      return false;
    }
    if (!engine.isReady()) {
      engine.close();
      return false;
    }
    install(engine);
    return true;
  }

  public static void release() {
    OcrEngine engine = installed;
    installed = null;
    if (engine != null) {
      engine.close();
    }
  }
}
