package org.matheclipse.core.eval.interfaces;

import org.matheclipse.core.interfaces.IAST;

/**
 * A core function which takes its arguments evaluated. The evaluation loop evaluates them before
 * the function is called, so that a value <code>Sequence(...)</code> is spliced into the call:
 * <code>x = Sequence(a, b); Length(x)</code> is <code>Length(a, b)</code>. A core function which
 * evaluates its arguments itself never sees the call with the values in place of them.
 * <p>
 * Only for functions without <code>Hold</code> attributes which evaluate the arguments in the usual
 * way.
 */
public interface IEvaluatedArguments {

  /**
   * @param ast the call of the function
   * @param position the position of an argument
   * @return <code>true</code> if the argument is evaluated before the function is called; the
   *         others, like the pattern of <code>MatchQ</code> or a written equation, are left to the
   *         function
   */
  default boolean isEvaluatedArgument(IAST ast, int position) {
    return true;
  }
}
