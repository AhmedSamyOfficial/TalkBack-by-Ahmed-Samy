package com.ahmed.ocr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class OcrContractTest {

  @Test
  public void defaultsMatchTheTrainedCheckpoint() {
    OcrContract c = OcrContract.defaults();
    assertEquals(32, c.inputHeight);
    assertEquals(1, c.channels);
    assertEquals(24, c.minWidth);
    assertEquals(384, c.maxWidth);
    assertEquals(4, c.widthMultiple);
    assertEquals(0, c.blankIndex);
    assertEquals(OcrContract.LOGICAL, c.outputOrder);
    assertFalse(c.needsReversal());
  }

  @Test
  public void readsTheAssetFormatAndIgnoresComments() {
    String text =
        "# from the engine track\nmodel=ocr/m1.onnx\noutputOrder=logical\nmaxWidth=512\n"
            + "unknownKey=whatever\n";
    OcrContract c = OcrContract.fromText(text);
    assertEquals("ocr/m1.onnx", c.modelAsset);
    assertEquals(OcrContract.LOGICAL, c.outputOrder);
    assertFalse(c.needsReversal());
    assertEquals(512, c.maxWidth);
    assertEquals(32, c.inputHeight);
  }

  @Test
  public void roundTripsThroughText() {
    OcrContract c = OcrContract.builder().maxWidth(256).outputOrder(OcrContract.LOGICAL).build();
    OcrContract again = OcrContract.fromText(c.toText());
    assertEquals(c.maxWidth, again.maxWidth);
    assertEquals(c.outputOrder, again.outputOrder);
    assertEquals(c.modelAsset, again.modelAsset);
  }

  @Test
  public void widthFollowsAspectClampAndMultipleOfFour() {
    OcrContract c = OcrContract.defaults();
    // 200x40 scaled to height 32 gives 160.
    assertEquals(160, c.widthFor(200, 40));
    // Very wide lines are clamped to the maximum.
    assertEquals(384, c.widthFor(4000, 32));
    // Tiny lines are clamped up to the minimum.
    assertEquals(24, c.widthFor(3, 32));
    // 30 is rounded up to a multiple of four.
    assertEquals(32, c.widthFor(30, 32));
    assertEquals(32 * 32, c.inputSize(32));
  }

  @Test
  public void legacyVisualCheckpointStillReverses() {
    OcrContract c = OcrContract.builder().outputOrder(OcrContract.VISUAL).build();
    assertTrue(c.needsReversal());
  }
}
