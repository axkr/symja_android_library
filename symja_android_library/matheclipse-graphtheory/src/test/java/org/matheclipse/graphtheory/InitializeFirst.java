package org.matheclipse.graphtheory;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.matheclipse.core.expression.F;

/**
 * Initializes Symja before the first test, when the test classes run at the same time. Two
 * threads which start with different classes of it would otherwise wait for each other in the static
 * initializers forever.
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
  }
}
