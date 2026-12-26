package org.matheclipse.semantic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;

/** The data of the module is read once, whatever happens to the evaluation which needs it. */
public class LazyTest {

  /** A time limit interrupts the thread of the evaluation. */
  @Test
  public void testInterruptDoesNotStopTheWork() {
    AtomicInteger count = new AtomicInteger();
    Lazy<Integer> lazy = new Lazy<>(() -> {
      EvalEngine.get().checkTimeLimit();
      return count.incrementAndGet();
    });
    Thread.currentThread().interrupt();
    int value;
    boolean isInterrupted;
    try {
      value = lazy.get();
    } finally {
      isInterrupted = Thread.interrupted();
    }
    assertEquals(1, value);
    assertTrue(isInterrupted, "the evaluation has to stop afterwards");
    assertEquals(1, lazy.get());
    assertFalse(Thread.interrupted());
  }

  @Test
  public void testFailedWorkIsDoneAgain() {
    AtomicInteger count = new AtomicInteger();
    Lazy<Integer> lazy = new Lazy<>(() -> {
      if (count.incrementAndGet() == 1) {
        throw new IllegalArgumentException("first");
      }
      return count.get();
    });
    assertThrows(IllegalStateException.class, lazy::get);
    assertEquals(2, lazy.get());
  }
}
