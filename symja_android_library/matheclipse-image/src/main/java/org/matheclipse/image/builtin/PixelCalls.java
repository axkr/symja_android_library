package org.matheclipse.image.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The calls of a function of the user on one pixel, as <code>ImageApply</code>,
 * <code>ImageFilter</code>, <code>Binarize(image, f)</code> and <code>ImageTransformation</code>
 * make them.
 *
 * <p>
 * A function evaluated for thousands of pixels would print the same messages thousands of times
 * (a machine underflow at every dark pixel, say), so a call is evaluated quietly; a
 * <code>Check</code> inside the function still sees the messages of its call. When a call gives
 * nothing the image can be built from, the function {@link #failed(IAST, EvalEngine) is evaluated
 * once more} with its messages, which tell why the function stays unevaluated, and which an
 * enclosing <code>Check</code> sees.
 */
final class PixelCalls {

  private PixelCalls() {}

  /** Evaluate <code>call</code>, the function of one pixel, without printing its messages. */
  static IExpr evaluate(IAST call, EvalEngine engine) {
    return engine.evalQuiet(call);
  }

  /**
   * <code>call</code> gave nothing the image can be built from: evaluate it once more with its
   * messages. A function with side effects runs one more time for it.
   *
   * @return {@link F#NIL}
   */
  static @AllowNIL IExpr failed(IAST call, EvalEngine engine) {
    engine.evaluate(call);
    return F.NIL;
  }
}
