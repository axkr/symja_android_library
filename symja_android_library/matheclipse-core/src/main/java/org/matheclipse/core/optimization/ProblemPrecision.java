package org.matheclipse.core.optimization;

import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.patternmatching.IPatternMatcher;

/**
 * The numbers of a problem which is solved with the option <code>WorkingPrecision -&gt; p</code>.
 * An inexact number with less than <code>p</code> digits is taken at its stored value: the digits
 * which it doesn't have are zeros in base 2.
 */
public final class ProblemPrecision {

  private ProblemPrecision() {}

  /**
   * <code>expr</code> with every inexact number of less than <code>precision</code> digits replaced
   * by the exact value which it stores.
   */
  public static IExpr exact(IExpr expr, int precision, EvalEngine engine) {
    return expr.replaceAll(x -> isBelow(x, precision) //
        ? engine.evaluate(F.binaryAST2(S.SetPrecision, x, F.CInfinity))
        : F.NIL).orElse(expr);
  }

  /**
   * The value of <code>expr</code> with <code>precision</code> digits. A zero is known to these
   * digits only, it isn't the integer <code>0</code>.
   */
  public static IExpr numeric(IExpr expr, int precision, EvalEngine engine) {
    final IExpr value = engine.evalN(expr, precision);
    return value.isZero() ? ApfloatNum.zero(precision) : value;
  }

  /** Whether <code>expr</code> contains an inexact number of less than <code>precision</code> digits. */
  public static boolean isLower(IExpr expr, int precision) {
    return !expr.isFree(x -> isBelow(x, precision), true);
  }

  /**
   * Print the message <code>precw</code> if <code>expr</code> has numbers of less than
   * <code>precision</code> digits.
   */
  public static void warn(ISymbol head, IExpr expr, int precision, EvalEngine engine) {
    if (isLower(expr, precision)) {
      // The precision of the argument function (`1`) is less than WorkingPrecision (`2`).
      Errors.printMessage(head, "precw", F.list(expr, F.ZZ(precision)), engine);
    }
  }

  /**
   * Check the values of the options which every numerical search has.
   *
   * @param workingPrecision the value of <code>WorkingPrecision</code>
   * @return <code>false</code> after a message about an invalid value
   */
  public static boolean isValidWorkingPrecision(ISymbol head, IExpr workingPrecision,
      EvalEngine engine) {
    if (workingPrecision == S.MachinePrecision || workingPrecision.isAutomatic()) {
      return true;
    }
    final double digits = workingPrecision.isNumericFunction(true) ? workingPrecision.evalfNaN()
        : Double.NaN;
    if (digits > 0.0 && digits < Integer.MAX_VALUE) {
      return true;
    }
    // The value of the option WorkingPrecision -> `1` is not a positive machine-sized real or
    // integer.
    Errors.printMessage(head, "wprec", F.List(workingPrecision), engine);
    return false;
  }

  /**
   * Define the message <code>bdmtd</code> of a function with the option <code>Method</code>.
   *
   * @param methods the names of its methods
   */
  public static void putMethodMessage(ISymbol head, String... methods) {
    final StringBuilder text = new StringBuilder("The value of the option `1` is not Automatic");
    for (int i = 0; i < methods.length; i++) {
      text.append(i == methods.length - 1 ? " or \"" : ", \"").append(methods[i]).append('"');
    }
    head.putMessage(IPatternMatcher.SET, "bdmtd", F.stringx(text.append('.').toString()));
  }

  /**
   * <code>ast</code> without the option rules named by one of <code>names</code>, which are
   * accepted and have no influence on the result.
   *
   * @param from the first position of an option
   */
  public static IAST withoutOptions(IAST ast, int from, String... names) {
    IAST result = ast;
    for (int i = ast.argSize(); i >= from; i--) {
      final IExpr arg = ast.get(i);
      if (arg.isRuleAST() && (arg.first().isSymbol() || arg.first() instanceof IStringX)) {
        final String name = arg.first().toString();
        for (String accepted : names) {
          if (accepted.equalsIgnoreCase(name)) {
            result = result.removeAtCopy(i);
            break;
          }
        }
      }
    }
    return result;
  }

  private static boolean isBelow(IExpr x, int precision) {
    if (x instanceof INum) {
      return ((INum) x).precision() < precision && !x.isIndeterminate() && !x.isInfinity();
    }
    return x instanceof IComplexNum && ((IComplexNum) x).precision() < precision;
  }
}
