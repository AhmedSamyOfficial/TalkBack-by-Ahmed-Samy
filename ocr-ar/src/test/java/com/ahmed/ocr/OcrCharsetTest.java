package com.ahmed.ocr;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/**
 * Pins the locked 136-class charset. The anchors catch an off-by-one anywhere in the list, and the
 * round trip catches an edit that changes the list without changing the asset.
 */
public class OcrCharsetTest {

  @Test
  public void anchorsAreWhereTheContractSays() {
    String[] labels = OcrCharset.labels();
    assertEquals(136, labels.length);
    assertEquals("", labels[0]);
    assertEquals(" ", labels[1]);
    assertEquals("\u0621", labels[2]);
    assertEquals("\u0660", labels[38]);
    assertEquals("a", labels[58]);
    assertEquals(".", labels[110]);
    assertEquals("=", labels[135]);
  }

  @Test
  public void sectionsSitAtTheirOffsets() {
    String[] labels = OcrCharset.labels();
    assertEquals("\u064A", labels[37]);
    assertEquals("\u0669", labels[47]);
    assertEquals("0", labels[48]);
    assertEquals("9", labels[57]);
    assertEquals("z", labels[83]);
    assertEquals("A", labels[84]);
    assertEquals("Z", labels[109]);
    assertEquals(",", labels[111]);
    assertEquals("\u060C", labels[112]);
    assertEquals("\u061F", labels[116]);
    assertEquals("\u00AB", labels[126]);
    assertEquals("+", labels[134]);
  }

  @Test
  public void textRoundTripsThroughTheAssetFormat() {
    String[] parsed = OcrCharset.parse(OcrCharset.toText());
    assertNotNull(parsed);
    assertArrayEquals(OcrCharset.labels(), parsed);
  }

  @Test
  public void aShortFileIsRejectedRatherThanShiftIndexes() {
    assertNull(OcrCharset.parse("<blank>\n<space>\na\n"));
    assertNull(OcrCharset.parse(null));
  }
}
