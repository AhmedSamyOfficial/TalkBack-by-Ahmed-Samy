package com.ahmed.ocr;

import android.content.Context;

/**
 * Development flavor: the ONNX Runtime engine, ready for a model as soon as one lands in
 * {@code assets/ocr/model.onnx}. Without the model it still reports not-ready, so installing it is a
 * no-op.
 */
public final class DefaultEngineFactory {

  private DefaultEngineFactory() {}

  public static OcrEngine create(Context context) {
    return new OnnxOcrEngine(context, OcrContract.defaults());
  }
}
