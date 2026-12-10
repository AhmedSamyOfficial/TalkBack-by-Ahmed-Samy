package com.ahmed.ocr;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;
import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * {@link OcrEngine} that runs our own ONNX recogniser through ONNX Runtime.
 *
 * <p>No model ships yet, so on a fresh install the asset is missing, {@link #isReady()} is false and
 * {@link OcrEngines#installed()} returns null. Nothing else in the app changes until a model lands
 * in {@code assets/ocr/model.onnx} with a charset, and the tensor contract is edited in
 * {@link OcrContract} if the shapes differ.
 *
 * <p><b>Not a shippable recogniser.</b> The charset is locked at 136 classes, but a class existing
 * in the charset is a contract, not a claim of accuracy: accuracy depends on training data covering
 * that class. The model this seam was built for reports 8.3% character error on held-out synthetic
 * lines and has no real-image measurement at all. Nothing here may be presented as working Arabic
 * OCR in the UI.
 *
 * <p>The recogniser reads one line image and returns per-frame character scores, which
 * {@link CtcDecoder} turns into text. Ordering, digit normalisation and bidi isolation are not
 * repeated here: the decoded line goes through {@link RtlLayout}, the same pass the rest of the
 * module uses.
 *
 * <p>Every inference logs one line under the {@value #TIMING_TAG} tag with the preprocessing time,
 * the run time and the input width. That line is how a real device measurement is taken: the
 * development flavor is installed, a line is recognised, and the number is read out of logcat. A
 * desktop number is not a phone number, so the measurement has to come from the device.
 */
public final class OnnxOcrEngine implements OcrEngine {

  private static final String CONTRACT_ASSET = "ocr/contract.txt";
  private static final String CHARSET_ASSET = "ocr/charset.txt";

  /** Log tag for the on-device inference timing line. */
  public static final String TIMING_TAG = "OcrTiming";

  private final OcrContract contract;
  private final String[] labels;
  private final OrtSession session;
  private final String inputName;
  private final String outputName;
  private final String modelId;

  public OnnxOcrEngine(Context context, OcrContract requestedContract) {
    AssetManager assets = context.getApplicationContext().getAssets();
    this.contract = effectiveContract(assets, requestedContract);
    this.labels = readLabels(assets);

    OrtSession created = null;
    String in = "";
    String out = "";
    String id = "unavailable";
    try {
      byte[] model = readBytes(assets, contract.modelAsset);
      OrtEnvironment env = OrtEnvironment.getEnvironment();
      OrtSession.SessionOptions options = new OrtSession.SessionOptions();
      options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
      created = env.createSession(model, options);
      in = contract.inputName.isEmpty() ? firstOf(created.getInputNames()) : contract.inputName;
      out = contract.outputName.isEmpty() ? firstOf(created.getOutputNames()) : contract.outputName;
      id = contract.modelAsset + ":" + model.length;
    } catch (IOException | OrtException | RuntimeException e) {
      closeQuietly(created);
      created = null;
    }
    this.session = created;
    this.inputName = in;
    this.outputName = out;
    this.modelId = id;
  }

  private static OcrContract effectiveContract(AssetManager assets, OcrContract requested) {
    try {
      String text = readText(assets, CONTRACT_ASSET);
      if (text != null && !text.trim().isEmpty()) {
        return OcrContract.fromText(text);
      }
    } catch (IOException ignored) {
      // No contract asset yet: use what the caller passed.
    }
    return requested == null ? OcrContract.defaults() : requested;
  }

  @Override
  public boolean isReady() {
    return session != null && labels.length > 0;
  }

  @Override
  public boolean supports(Language language) {
    return language == Language.ARABIC
        || language == Language.PERSIAN
        || language == Language.ENGLISH;
  }

  @Override
  public String modelId() {
    return modelId;
  }

  /** The contract actually in force, after any asset override. */
  public OcrContract contract() {
    return contract;
  }

  @Override
  public Document recognize(OcrImage image, Language... hintLanguages) {
    if (!isReady() || image == null) {
      return new Document(Collections.<Line>emptyList());
    }
    long preprocessStartNanos = System.nanoTime();
    float[] input = LinePreprocessor.prepare(image, contract);
    int modelWidth = contract.widthFor(image.width(), image.height());
    long preprocessNanos = System.nanoTime() - preprocessStartNanos;
    long[] shape = new long[] {1, contract.channels, contract.inputHeight, modelWidth};
    try {
      OrtEnvironment env = OrtEnvironment.getEnvironment();
      try (OnnxTensor tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(input), shape)) {
        long runStartNanos = System.nanoTime();
        try (OrtSession.Result result =
            session.run(Collections.singletonMap(inputName, tensor))) {
          long runNanos = System.nanoTime() - runStartNanos;
          // The device measurement: `adb logcat -s OcrTiming` while the app recognises a line.
          Log.i(
              TIMING_TAG,
              "inference run_ms="
                  + (runNanos / 1_000_000L)
                  + " run_us="
                  + (runNanos / 1_000L)
                  + " preprocess_ms="
                  + (preprocessNanos / 1_000_000L)
                  + " width="
                  + modelWidth
                  + " image="
                  + image.width()
                  + "x"
                  + image.height()
                  + " model="
                  + modelId);
          OnnxValue value = result.get(outputName).orElse(null);
          if (value == null) {
            value = result.get(0);
          }
          if (!(value instanceof OnnxTensor)) {
            return new Document(Collections.<Line>emptyList());
          }
          OnnxTensor output = (OnnxTensor) value;
          long[] outputShape = ((TensorInfo) output.getInfo()).getShape();
          FloatBuffer buffer = output.getFloatBuffer();
          float[] flat = new float[buffer.remaining()];
          buffer.get(flat);
          int classes = classesIn(outputShape);
          int timeSteps = classes > 0 ? flat.length / classes : 0;
          if (timeSteps <= 0) {
            return new Document(Collections.<Line>emptyList());
          }
          String decoded = CtcDecoder.decode(flat, timeSteps, classes, contract.blankIndex, labels);
          if (contract.needsReversal()) {
            // The model emits the line as drawn; RtlLayout turns that into reading order,
            // including mixed Arabic/Latin/digit lines. Measured, not assumed: see DESIGN.md.
            decoded = RtlLayout.visualToLogical(decoded);
          }
          return toDocument(decoded, image);
        }
      }
    } catch (OrtException | RuntimeException e) {
      return new Document(Collections.<Line>emptyList());
    }
  }

  private Document toDocument(String decoded, OcrImage image) {
    String text = RtlLayout.normalizeDigits(decoded).trim();
    if (text.isEmpty()) {
      return new Document(Collections.<Line>emptyList());
    }
    boolean rtl = RtlLayout.isRtlText(text);
    if (RtlLayout.isMixedDirection(text)) {
      text = RtlLayout.isolate(text);
    }
    Box box = new Box(0, 0, image.width(), image.height());
    Language language = RtlLayout.detectArabicScriptLanguage(text);
    return new Document(Collections.singletonList(new Line(text, box, rtl, language)));
  }

  /** Classes per frame is the last dimension whether the model is time-major or not. */
  private static int classesIn(long[] shape) {
    if (shape == null || shape.length == 0) {
      return 0;
    }
    long value = shape[shape.length - 1];
    return value > 0 && value < Integer.MAX_VALUE ? (int) value : 0;
  }

  @Override
  public void close() {
    closeQuietly(session);
  }

  private static void closeQuietly(OrtSession target) {
    if (target == null) {
      return;
    }
    try {
      target.close();
    } catch (OrtException | RuntimeException ignored) {
      // Already closed.
    }
  }

  private static String firstOf(Set<String> names) {
    return names == null || names.isEmpty() ? "" : names.iterator().next();
  }

  /**
   * The class list, in index order. Read from {@code ocr/charset.txt} so a new model only needs a new
   * file, and falls back to the 38 classes of the current checkpoint.
   */
  private static String[] readLabels(AssetManager assets) {
    String text = null;
    try {
      text = readText(assets, CHARSET_ASSET);
    } catch (IOException ignored) {
      // No charset asset: use the built-in list for the current checkpoint.
    }
    if (text == null) {
      // No charset asset: the built-in list for the current checkpoint.
      return OcrCharset.labels();
    }
    // A charset asset that disagrees with the anchors is worse than no model at all: refuse it and
    // let the engine report not-ready instead of decoding every frame with shifted indexes.
    String[] parsed = OcrCharset.parse(text);
    return parsed == null ? new String[0] : parsed;
  }

  private static String readText(AssetManager assets, String asset) throws IOException {
    byte[] bytes = readBytes(assets, asset);
    return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
  }

  private static byte[] readBytes(AssetManager assets, String asset) throws IOException {
    try (InputStream in = assets.open(asset)) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[16 * 1024];
      int read;
      while ((read = in.read(buffer)) > 0) {
        out.write(buffer, 0, read);
      }
      return out.toByteArray();
    }
  }
}
