package com.ahmed.ocr;

/**
 * The tensor contract for our own recogniser, in one editable place.
 *
 * <p>Read off the trained checkpoint, not guessed. The engine track owns the model and its shapes
 * may still change, so nothing here is hard-coded in the inference code: the contract is read from
 * {@code ocr/contract.txt} when that asset exists, otherwise {@link #defaults()} applies. Swapping
 * the model, the contract or the golden-output test vector is a one-file change.
 *
 * <pre>
 * INPUT   float32 [1, 1, 32, W]   single channel grayscale, W variable, multiple of 4
 *                                 values are pixel/255 in [0, 1]; ink near 0, paper near 1
 * OUTPUT  float32 [1, T, 38]      T = W / 4, last axis is the class axis
 * CLASSES 0 = CTC blank, 1 = space, 2..37 = the 36 Arabic letters in {@link ArabicAlphabet}
 * </pre>
 *
 * <p>Text format, one {@code key=value} per line, {@code #} starts a comment:
 *
 * <pre>
 * model=ocr/model.onnx     # model file inside assets
 * contract=ocr/contract.txt
 * inputHeight=32
 * minWidth=24
 * maxWidth=384
 * widthMultiple=4
 * channels=1
 * layout=CHW
 * scale=0.0039215686       # 1/255; there is no mean and no standard deviation
 * padValue=1.0             # white padding on the right
 * blankIndex=0
 * outputOrder=visual       # visual = the model emits the line as drawn (raster order) and the line
 *                          # must be reordered to logical order by RtlLayout; this is what the
 *                          # shipped checkpoint needs, because CTC aligns left to right
 *                          # logical = a model that already emits reading order
 * </pre>
 *
 * <p>The charset is data, not a constant: it is read from {@code ocr/charset.txt}, one class per
 * line with {@code <blank>} and {@code <space>} for the two invisible ones. The list is locked at
 * 136 classes; see {@link OcrCharset}.
 */
public final class OcrContract {

  public final String modelAsset;
  /** Tensor names; empty means "whatever the model's first input/output is". */
  public final String inputName;

  public final String outputName;
  public final int inputHeight;
  public final int minWidth;
  public final int maxWidth;
  public final int widthMultiple;
  public final int channels;
  public final boolean chw;
  public final float scale;
  public final float padValue;
  public final int blankIndex;
  /** Whether the model's own output is raster order ({@link #VISUAL}) or reading order. */
  public final String outputOrder;

  private OcrContract(Builder b) {
    this.modelAsset = b.modelAsset;
    this.inputName = b.inputName;
    this.outputName = b.outputName;
    this.inputHeight = b.inputHeight;
    this.minWidth = b.minWidth;
    this.maxWidth = b.maxWidth;
    this.widthMultiple = b.widthMultiple;
    this.channels = b.channels;
    this.chw = b.chw;
    this.scale = b.scale;
    this.padValue = b.padValue;
    this.blankIndex = b.blankIndex;
    this.outputOrder = b.outputOrder;
  }

  /** The model emits raster order; the decoder reverses it. */
  public static final String VISUAL = "visual";

  /** The model already emits reading order; the decoder reverses nothing. */
  public static final String LOGICAL = "logical";

  /** True when the decoder has to reverse the model's output to get reading order. */
  public boolean needsReversal() {
    return VISUAL.equalsIgnoreCase(outputOrder);
  }

  public static OcrContract defaults() {
    return builder().build();
  }

  public static Builder builder() {
    return new Builder();
  }

  /** Parses the {@code key=value} text format. Unknown keys are ignored on purpose. */
  public static OcrContract fromText(String text) {
    Builder b = builder();
    if (text == null) {
      return b.build();
    }
    for (String rawLine : text.split("\n")) {
      String line = rawLine;
      int comment = line.indexOf('#');
      if (comment >= 0) {
        line = line.substring(0, comment);
      }
      line = line.trim();
      int eq = line.indexOf('=');
      if (eq <= 0) {
        continue;
      }
      String key = line.substring(0, eq).trim();
      String value = line.substring(eq + 1).trim();
      switch (key) {
        case "model":
          b.modelAsset = value;
          break;
        case "inputName":
          b.inputName = value;
          break;
        case "outputName":
          b.outputName = value;
          break;
        case "inputHeight":
          b.inputHeight = Integer.parseInt(value);
          break;
        case "minWidth":
          b.minWidth = Integer.parseInt(value);
          break;
        case "maxWidth":
          b.maxWidth = Integer.parseInt(value);
          break;
        case "widthMultiple":
          b.widthMultiple = Integer.parseInt(value);
          break;
        case "channels":
          b.channels = Integer.parseInt(value);
          break;
        case "layout":
          b.chw = !"HWC".equalsIgnoreCase(value);
          break;
        case "scale":
          b.scale = Float.parseFloat(value);
          break;
        case "padValue":
          b.padValue = Float.parseFloat(value);
          break;
        case "blankIndex":
          b.blankIndex = Integer.parseInt(value);
          break;
        case "outputOrder":
          b.outputOrder = LOGICAL.equalsIgnoreCase(value) ? LOGICAL : VISUAL;
          break;
        default:
          break;
      }
    }
    return b.build();
  }

  public String toText() {
    StringBuilder sb = new StringBuilder();
    sb.append("model=").append(modelAsset).append('\n');
    sb.append("inputName=").append(inputName).append('\n');
    sb.append("outputName=").append(outputName).append('\n');
    sb.append("inputHeight=").append(inputHeight).append('\n');
    sb.append("minWidth=").append(minWidth).append('\n');
    sb.append("maxWidth=").append(maxWidth).append('\n');
    sb.append("widthMultiple=").append(widthMultiple).append('\n');
    sb.append("channels=").append(channels).append('\n');
    sb.append("layout=").append(chw ? "CHW" : "HWC").append('\n');
    sb.append("scale=").append(scale).append('\n');
    sb.append("padValue=").append(padValue).append('\n');
    sb.append("blankIndex=").append(blankIndex).append('\n');
    sb.append("outputOrder=").append(outputOrder).append('\n');
    return sb.toString();
  }

  /**
   * Width the model will actually see for an image of this size: aspect preserved to the contract
   * height, clamped to [minWidth, maxWidth], then rounded up to a multiple of {@code widthMultiple}.
   */
  public int widthFor(int imageWidth, int imageHeight) {
    int scaled = (int) Math.round(imageWidth * (double) inputHeight / Math.max(1, imageHeight));
    scaled = Math.max(minWidth, Math.min(maxWidth, scaled));
    int multiple = Math.max(1, widthMultiple);
    return ((scaled + multiple - 1) / multiple) * multiple;
  }

  /** Floats consumed by one inference call for a given model width. */
  public int inputSize(int modelWidth) {
    return channels * inputHeight * modelWidth;
  }

  /** Mutable builder; every field has a documented default. */
  public static final class Builder {
    private String modelAsset = "ocr/model.onnx";
    private String inputName = "";
    private String outputName = "";
    private int inputHeight = 32;
    private int minWidth = 24;
    private int maxWidth = 384;
    private int widthMultiple = 4;
    private int channels = 1;
    private boolean chw = true;
    private float scale = 1f / 255f;
    private float padValue = 1.0f;
    private int blankIndex = OcrCharset.BLANK_INDEX;
    private String outputOrder = VISUAL;

    public Builder modelAsset(String value) {
      this.modelAsset = value;
      return this;
    }

    public Builder inputHeight(int value) {
      this.inputHeight = value;
      return this;
    }

    public Builder maxWidth(int value) {
      this.maxWidth = value;
      return this;
    }

    public Builder outputOrder(String value) {
      this.outputOrder = LOGICAL.equalsIgnoreCase(value) ? LOGICAL : VISUAL;
      return this;
    }

    public OcrContract build() {
      return new OcrContract(this);
    }
  }
}
