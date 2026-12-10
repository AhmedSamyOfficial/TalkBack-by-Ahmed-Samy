package com.ahmed.ocr;

import android.content.Context;

/**
 * Normal build: no inference runtime is bundled, so there is no default engine.
 *
 * <p>{@link OcrEngines#installDefault} therefore reports false and {@link OcrEngines#installed()}
 * keeps returning null, which leaves every caller on its existing behaviour.
 */
public final class DefaultEngineFactory {

  private DefaultEngineFactory() {}

  public static OcrEngine create(Context context) {
    return null;
  }
}
