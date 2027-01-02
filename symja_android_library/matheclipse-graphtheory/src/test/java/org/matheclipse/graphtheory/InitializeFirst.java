package org.matheclipse.graphtheory;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;

/**
 * Initializes Symja before the first test, when the test classes run at the same time. Two
 * threads which start with different classes of it would otherwise wait for each other in the static
 * initializers forever.
 *
 * <p>
 * Each test class starts with a new <code>EvalEngine</code> on its thread, which ran other classes
 * before.
 *
 * <p>
 * Registered in <code>META-INF/services</code>; the build turns the detection on together with the
 * concurrent run.
 */
public class InitializeFirst implements BeforeAllCallback {
  private static boolean initialized = false;

  @Override
  public void beforeAll(ExtensionContext context) {
    synchronized (InitializeFirst.class) {
      if (!initialized) {
        F.initSymja();
        initialized = true;
      }
    }
    // the values which another class assigned in the engine of this thread
    EvalEngine.remove();
  }
}
