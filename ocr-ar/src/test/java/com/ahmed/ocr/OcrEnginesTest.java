package com.ahmed.ocr;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import org.junit.Test;

/**
 * The seam contract: an engine that is not ready is never handed to callers, and releasing it closes
 * it. This is the "no model yet" case, tested without Android and without a model.
 */
public class OcrEnginesTest {

  private static final class FakeEngine implements OcrEngine {
    private final boolean ready;
    private boolean closed;

    FakeEngine(boolean ready) {
      this.ready = ready;
    }

    @Override
    public boolean isReady() {
      return ready;
    }

    @Override
    public boolean supports(Language language) {
      return true;
    }

    @Override
    public String modelId() {
      return ready ? "fake:ready" : "fake:unavailable";
    }

    @Override
    public Document recognize(OcrImage image, Language... hintLanguages) {
      return new Document(Collections.<Line>emptyList());
    }

    @Override
    public void close() {
      closed = true;
    }
  }

  @Test
  public void aNotReadyEngineIsNeverInstalled() {
    OcrEngines.install(new FakeEngine(false));
    assertNull(OcrEngines.installed());
    assertFalse(OcrEngines.isAvailable());
    OcrEngines.release();
  }

  @Test
  public void aReadyEngineIsInstalledAndReleased() {
    FakeEngine engine = new FakeEngine(true);
    OcrEngines.install(engine);
    assertSame(engine, OcrEngines.installed());
    assertTrue(OcrEngines.isAvailable());
    OcrEngines.release();
    assertNull(OcrEngines.installed());
    assertTrue(engine.closed);
  }

  @Test
  public void releasingTwiceIsSafe() {
    OcrEngines.release();
    OcrEngines.release();
    assertNull(OcrEngines.installed());
  }
}
