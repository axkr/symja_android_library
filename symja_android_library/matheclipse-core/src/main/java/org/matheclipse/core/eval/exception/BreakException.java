package org.matheclipse.core.eval.exception;

import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Exception for the <a href=
 * "https://github.com/axkr/symja_android_library/blob/master/symja_android_library/doc/functions/Break.md">Break</a>
 * function. <code>Break()</code> leaves the innermost loop with <code>Null</code>,
 * <code>Break(value)</code> with <code>value</code> and <code>Break(value, head)</code> the
 * innermost loop of that head.
 */
public class BreakException extends FlowControlException {
  public static final BreakException CONST = new BreakException();

  private static final long serialVersionUID = 3859495776051748837L;

  /** The value the loop is left with. */
  private final transient IExpr value;

  /** The head of the loop which is left, or <code>null</code> for the innermost loop. */
  private final transient IExpr form;

  public BreakException() {
    this(S.Null, null);
  }

  /**
   * @param value the value the loop is left with
   * @param form the head of the loop which is left, or <code>null</code> for the innermost loop
   */
  public BreakException(IExpr value, IExpr form) {
    this.value = value;
    this.form = form;
  }

  /** The value the loop is left with. */
  public IExpr getValue() {
    return value;
  }

  /**
   * Test if the loop with the head <code>head</code> is the one which is left. A break which names
   * a head is only taken by a loop of that head: without one around it, it reaches the top level.
   *
   * @param head the head of the loop, like <code>Do</code>, <code>For</code> or <code>While</code>
   */
  public boolean isFor(IExpr head) {
    return form == null || form.equals(head);
  }

  /** The <code>Break(...)</code> expression this exception was thrown for. */
  public IExpr toBreak() {
    if (form == null && value == S.Null) {
      return org.matheclipse.core.expression.F.Break();
    }
    return form == null ? org.matheclipse.core.expression.F.unaryAST1(S.Break, value)
        : org.matheclipse.core.expression.F.binaryAST2(S.Break, value, form);
  }
}
