package org.matheclipse.core.eval.util;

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
}
