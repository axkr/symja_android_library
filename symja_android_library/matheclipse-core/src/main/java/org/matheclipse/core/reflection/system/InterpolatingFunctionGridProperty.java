package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * <code>InterpolatingFunctionCoordinates(f)</code> - the list of the grid points along each axis
 * of the interpolating function <code>f</code>; <code>InterpolatingFunctionGrid(f)</code> - the
 * array of the grid points <code>{x1, x2, ...}</code>;
 * <code>InterpolatingFunctionValuesOnGrid(f)</code> - the array of the values at the grid points.
 *
 * <p>
 * Each reads the property <code>f("Coordinates")</code>, <code>f("Grid")</code> or
 * <code>f("ValuesOnGrid")</code>; a function which doesn't know its grid leaves the call
 * unevaluated.
 */
public class InterpolatingFunctionGridProperty extends AbstractFunctionEvaluator {

  private final String property;

  /**
   * @param property <code>"Coordinates"</code>, <code>"Grid"</code> or <code>"ValuesOnGrid"</code>
   */
  public InterpolatingFunctionGridProperty(String property) {
    this.property = property;
  }

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr function = ast.arg1();
    if (function.isAST() || function.head() != S.InterpolatingFunction) {
      return F.NIL;
    }
    IExpr value = engine.evaluate(F.unaryAST1(function, F.stringx(property)));
    return value.isList() ? value : F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }
}
