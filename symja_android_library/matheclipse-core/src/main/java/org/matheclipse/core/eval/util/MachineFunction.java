package org.matheclipse.core.eval.util;

import java.util.List;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The evaluator of a function which computes a machine number from machine numbers, so that
 * {@link MachineExpression} can call it without the evaluation engine.
 */
public interface MachineFunction {

  /**
   * The value of the function.
   *
   * @param arguments the values of all arguments
   * @return <code>NaN</code> if the function has no real value there
   */
  double machineValue(double[] arguments);

  /**
   * A call of the function.
   *
   * @param numbers the expressions whose values the function needs
   * @param function the function of these values
   */
  record Call(List<IExpr> numbers, MachineFunction function) {
  }

  /**
   * The numbers in the arguments of a call. A function with an array or a string as an argument
   * returns only the numbers which change, and a function of them.
   *
   * @return <code>null</code> if the call can't be computed from machine numbers
   */
  default Call machineCall(IAST ast) {
    return new Call(ast.stream().toList(), this);
  }
}
