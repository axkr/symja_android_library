package org.matheclipse.core.expression.data;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.interfaces.IExpr;

/** A trained function, whose properties <code>Information(f, name)</code> gives. */
public interface ITrainedFunction {

  /**
   * The value of a property of the function.
   *
   * @return {@link org.matheclipse.core.expression.F#NIL} if the function has no such property
   */
  @AllowNIL
  IExpr information(String name);
}
