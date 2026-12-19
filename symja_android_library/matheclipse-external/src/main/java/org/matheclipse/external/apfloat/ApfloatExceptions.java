package org.matheclipse.external.apfloat;

import org.apfloat.ApfloatArithmeticException;

/**
 * Tests for the reason of an exception of the apfloat library.
 */
public final class ApfloatExceptions {

  private ApfloatExceptions() {}

  /** Test if the exception is an {@link ApfloatArithmeticException} with the localization key. */
  public static boolean hasKey(RuntimeException ex, String key) {
    return ex instanceof ApfloatArithmeticException
        && key.equals(((ApfloatArithmeticException) ex).getLocalizationKey());
  }

  /**
   * Test if the exception reports a division by zero: by the localization key
   * <code>divide.byZero</code> of an {@link ApfloatArithmeticException}, otherwise by the
   * message.
   */
  public static boolean isDivisionByZero(RuntimeException ex) {
    if (ex instanceof ApfloatArithmeticException) {
      return "divide.byZero".equals(((ApfloatArithmeticException) ex).getLocalizationKey());
    }
    return "Division by zero".equals(ex.getMessage());
  }
}
