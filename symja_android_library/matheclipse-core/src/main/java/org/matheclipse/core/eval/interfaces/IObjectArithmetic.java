package org.matheclipse.core.eval.interfaces;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The evaluator of a built-in symbol whose expressions <code>head(...)</code> are objects with
 * their own sums and comparisons, such as the music objects of an optional module.
 * <code>Plus</code> and <code>Equal</code> ask the evaluator of the head of such an argument
 * before they evaluate in the usual way.
 */
public interface IObjectArithmetic {

  /**
   * The built-in symbols with an {@link IObjectArithmetic} evaluator, as flags indexed by the
   * symbol's ordinal, so that <code>Plus</code> and <code>Equal</code> test a head with one array
   * lookup.
   */
  final class Registry {
    private static volatile boolean[] objectHeads = new boolean[0];

    private Registry() {}

    /** Note that the built-in symbol got an {@link IObjectArithmetic} evaluator. */
    public static synchronized void markRegistered(IBuiltInSymbol symbol) {
      int ordinal = symbol.ordinal();
      if (ordinal < 0) {
        return;
      }
      boolean[] heads = objectHeads;
      boolean[] copy = java.util.Arrays.copyOf(heads, Math.max(heads.length, ordinal + 1));
      copy[ordinal] = true;
      objectHeads = copy;
    }

    /** Whether a built-in symbol has an {@link IObjectArithmetic} evaluator. */
    public static boolean isRegistered() {
      return objectHeads.length > 0;
    }

    /** Whether <code>head</code> is a built-in symbol with an {@link IObjectArithmetic} evaluator. */
    static boolean isObjectHead(IExpr head) {
      boolean[] heads = objectHeads;
      if (heads.length == 0 || !(head instanceof IBuiltInSymbol)) {
        return false;
      }
      int ordinal = ((IBuiltInSymbol) head).ordinal();
      return ordinal >= 0 && ordinal < heads.length && heads[ordinal];
    }
  }

  /**
   * Whether <code>expr</code> is <code>head(...)</code> for a built-in symbol <code>head</code>
   * whose evaluator is an {@link IObjectArithmetic}.
   */
  static boolean isObject(IExpr expr) {
    return expr.isAST() && Registry.isObjectHead(expr.head())
        && ((IBuiltInSymbol) expr.head()).getEvaluator() instanceof IObjectArithmetic;
  }

  /**
   * The {@link IObjectArithmetic} of the head of <code>expr</code>, or <code>null</code> if
   * <code>expr</code> is no such object.
   */
  static IObjectArithmetic of(IExpr expr) {
    return isObject(expr)
        ? (IObjectArithmetic) ((IBuiltInSymbol) expr.head()).getEvaluator()
        : null;
  }

  /**
   * Whether the summand <code>expr</code> is an object of an {@link IObjectArithmetic} or a
   * product with such a factor, like <code>-obj</code> or <code>2*obj</code>.
   */
  static boolean isSummand(IExpr expr) {
    if (!Registry.isRegistered()) {
      return false;
    }
    return isObject(expr) || (expr.isTimes() && ((IAST) expr).exists(IObjectArithmetic::isObject));
  }

  /**
   * The {@link IObjectArithmetic} of a summand which {@link #isSummand(IExpr)}, or
   * <code>null</code>.
   */
  static IObjectArithmetic ofSummand(IExpr expr) {
    if (isObject(expr)) {
      return of(expr);
    }
    if (expr.isTimes()) {
      for (IExpr factor : (IAST) expr) {
        if (isObject(factor)) {
          return of(factor);
        }
      }
    }
    return null;
  }

  /**
   * The value of the sum <code>sum</code> which has an object of this evaluator among its
   * arguments.
   *
   * @return {@link F#NIL} if the sum is evaluated in the usual way
   */
  @AllowNIL
  IExpr plus(IAST sum, EvalEngine engine);

  /**
   * The value of <code>Equal(a, b)</code> where <code>a</code> or <code>b</code> is an object of
   * this evaluator.
   *
   * @return {@link F#NIL} if the comparison is evaluated in the usual way
   */
  @AllowNIL
  default IExpr equal(IExpr a, IExpr b, EvalEngine engine) {
    return F.NIL;
  }
}
