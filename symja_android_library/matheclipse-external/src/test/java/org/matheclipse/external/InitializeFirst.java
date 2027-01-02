package org.matheclipse.external;

import org.apfloat.Apfloat;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Initializes the apfloat library before the first test, when the test classes run at the same time. Two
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
        Apfloat.ZERO.signum();
        initialized = true;
      }
    }
  }
}
