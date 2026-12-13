package org.matheclipse.core.integrate;

import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Numeric check of <code>D(antiderivative, x) == integrand</code>.
 *
 * <p>
 * The derivative and the integrand are compared at fixed sample points of both signs. Points where
 * the integrand is not a finite real number are skipped, because outside the real domain the two
 * sides may be continued on different branches. The stages call this before the symbolic
 * <code>Together</code>/<code>Simplify</code> checks: for an antiderivative with nested radical
 * constants those can take seconds, the numeric comparison milliseconds.
 *
 * <p>
 * Every evaluation of a check is quiet: an underflow of a high power at a sample point, or a
 * message of a <code>Simplify</code> of the difference, belongs to the check and not to the
 * integral which was asked for.
 */
public final class AntiderivativeCheck {

  public enum Verdict {
    /** every real sample point agrees, and there are enough of them */
    AGREES,
    /** at least one real sample point disagrees */
    DISAGREES,
    /** too few real sample points */
    INCONCLUSIVE
  }

  private static final double[] POINTS = {0.37, 0.61, 1.37, 2.19, -0.43, 0.17, 0.93, 2.9, -1.3};

  /** Real and imaginary part in hundredths, one point in each quadrant. */
  private static final int[][] OFF_LINE_POINTS =
      {{43, 45}, {-67, 140}, {-140, -183}, {250, -75}};

  private static final int OFF_LINE_DIGITS = 30;

  /**
   * The time in milliseconds for the symbolic diff-back check of {@link #verifySymbolic}, before
   * the sample points decide.
   */
  private static final long SYMBOLIC_CHECK_MILLIS = 4_000L;

  private AntiderivativeCheck() {}

  /**
   * Compare <code>D(antiderivative, x)</code> with <code>integrand</code> at the sample points.
   *
   * @param minPoints the number of agreeing real sample points needed for {@link Verdict#AGREES}
   */
  public static Verdict differentiatesBack(IExpr antiderivative, IExpr integrand, IExpr x,
      int minPoints, EvalEngine engine) {
    return derivativeAgrees(engine.evalQuiet(F.D(antiderivative, x)), integrand, x, minPoints,
        engine);
  }

  /**
   * Compare <code>derivative</code> with <code>integrand</code> at the real sample points.
   *
   * @param minPoints the number of agreeing real sample points needed for {@link Verdict#AGREES}
   */
  private static Verdict derivativeAgrees(IExpr derivative, IExpr integrand, IExpr x,
      int minPoints, EvalEngine engine) {
    int checked = 0;
    for (double point : POINTS) {
      double deviation = deviationAt(derivative, integrand, x, point, engine);
      if (Double.isNaN(deviation)) {
        continue;
      }
      if (deviation < 0.0 || deviation > 1e-8) {
        return Verdict.DISAGREES;
      }
      checked++;
    }
    return checked >= minPoints ? Verdict.AGREES : Verdict.INCONCLUSIVE;
  }

  /**
   * Whether <code>D(antiderivative, x)</code> has a numerical value which differs from the
   * integrand at a real sample point where the integrand is real. A point where the derivative has
   * no numerical value decides nothing.
   */
  public static boolean contradicts(IExpr antiderivative, IExpr integrand, IExpr x,
      EvalEngine engine) {
    IExpr derivative = engine.evalQuiet(F.D(antiderivative, x));
    for (double point : POINTS) {
      if (deviationAt(derivative, integrand, x, point, engine) > 1e-6) {
        return true;
      }
    }
    return false;
  }

  /**
   * The deviation of the derivative from the integrand at the point, relative to
   * <code>1+|integrand|</code>.
   *
   * @return <code>NaN</code> if the integrand isn't a finite real number at the point,
   *         <code>-1.0</code> if the derivative has no numerical value or the deviation none
   */
  private static double deviationAt(IExpr derivative, IExpr integrand, IExpr x, double point,
      EvalEngine engine) {
    IExpr f = engine.evalQuiet(F.N(F.subst(integrand, x, F.num(point))));
    if (!f.isReal()) {
      return Double.NaN;
    }
    double scale = Math.abs(f.evalf());
    if (Double.isNaN(scale) || Double.isInfinite(scale)) {
      return Double.NaN;
    }
    IExpr d = engine.evalQuiet(F.N(F.subst(derivative, x, F.num(point))));
    if (!d.isNumber()) {
      return -1.0;
    }
    double deviation = engine.evalQuiet(F.Abs(F.Subtract(d, f))).evalfNaN();
    return Double.isNaN(deviation) ? -1.0 : deviation / (1.0 + scale);
  }

  /** <code>true</code> if at least three real sample points agree and none disagrees. */
  public static boolean agrees(IExpr antiderivative, IExpr integrand, IExpr x, EvalEngine engine) {
    return differentiatesBack(antiderivative, integrand, x, 3, engine) == Verdict.AGREES;
  }

  /**
   * Differentiate-back check of a stage result: <code>D(result, x) - integrand</code> must vanish
   * under <code>Together</code>, <code>Simplify</code> or (with <code>tryTrigReduce</code>)
   * <code>Simplify(TrigReduce(...))</code>. If none of them proves it, a result whose difference
   * vanishes numerically at four sample points in <code>(0, Pi)</code> is accepted as well: that
   * accepts some results which no symbolic step proved.
   *
   * @return <code>false</code> for a missing result, one that still contains <code>Integrate</code>
   *         or special values, and a difference that is not zero
   */
  static boolean verifySymbolicOrSampled(IExpr result, IExpr integrand, IExpr x,
      boolean tryTrigReduce, EvalEngine engine) {
    if (result.isNIL() || !result.isFreeAST(S.Integrate) || !result.isSpecialsFree()) {
      return false;
    }
    try {
      IExpr diff = F.Subtract(F.D(result, x), integrand);
      if (engine.evalQuiet(F.Together(diff)).isZero()) {
        return true;
      }
      if (engine.evalQuiet(F.Simplify(diff)).isZero()) {
        return true;
      }
      if (tryTrigReduce && engine.evalQuiet(F.Simplify(F.TrigReduce(diff))).isZero()) {
        return true;
      }
      // special function and half-angle antiderivatives often do not reduce symbolically (Log
      // branch identities, Tan(x/2)); the sample points decide
      return vanishesAtSamplePoints(diff, x, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    }
  }

  /** True iff {@code expr} numerically vanishes at every sample point (all chosen in (0, Pi)). */
  static boolean vanishesAtSamplePoints(IExpr expr, IExpr x, EvalEngine engine) {
    final double[] points = {0.35, 0.9, 1.4, 2.3};
    for (double pt : points) {
      IExpr check;
      try {
        check =
            engine.evalQuiet(F.Less(F.Abs(F.ReplaceAll(expr, F.Rule(x, F.num(pt)))), F.num(1.0e-9)));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return false;
      }
      if (!check.isTrue()) {
        return false;
      }
    }
    return true;
  }

  /**
   * Diff-back check of a stage result: <code>D(result, x) - integrand</code> must vanish under
   * <code>Together</code> or <code>Simplify</code>. If they take longer than
   * {@link #SYMBOLIC_CHECK_MILLIS}, the derivative has to agree with the integrand at the real
   * sample points and at the points off the real line. If too few real sample points have a value
   * to decide, the symbolic check runs to its end.
   *
   * @return <code>false</code> for a missing result, one that still contains <code>Integrate</code>
   *         or special values, and a difference that is not zero
   */
  static boolean verifySymbolic(IExpr result, IExpr integrand, IExpr x, EvalEngine engine) {
    if (result.isNIL() || !result.isFreeAST(S.Integrate) || !result.isSpecialsFree()) {
      return false;
    }
    try {
      final IExpr[] derivative = new IExpr[1];
      // only the own time limit ends the check early; a size or recursion limit rejects the result
      IExpr verdict = TimeLimits.call(engine, () -> {
        derivative[0] = engine.evalQuiet(F.D(result, x));
        return isZeroDifference(derivative[0], integrand, engine) ? S.True : S.False;
      }, MachineProfile.millis(SYMBOLIC_CHECK_MILLIS), () -> F.NIL);
      if (verdict.isPresent()) {
        return verdict.isTrue();
      }
      if (derivative[0] != null) {
        // the common denominator of the difference is too large to be formed in time, like the
        // one of twelfth roots of 1+x^12: every real sample point and the points off the real
        // line, where a wrong branch of a radical shows, decide
        Verdict real = derivativeAgrees(derivative[0], integrand, x, POINTS.length - 2, engine);
        if (real == Verdict.DISAGREES) {
          return false;
        }
        if (real == Verdict.AGREES) {
          return derivativeAgreesOffTheRealLine(derivative[0], integrand, x,
              OFF_LINE_POINTS.length, engine);
        }
      }
      // the integrand has a value at too few sample points to decide
      IExpr d = derivative[0] != null ? derivative[0] : engine.evalQuiet(F.D(result, x));
      return isZeroDifference(d, integrand, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    }
  }

  /**
   * Whether <code>derivative - integrand</code> is zero by <code>Together</code> or
   * <code>Simplify</code>.
   */
  private static boolean isZeroDifference(IExpr derivative, IExpr integrand, EvalEngine engine) {
    IExpr diff = engine.evalQuiet(F.Together(F.Subtract(derivative, integrand)));
    if (diff.isZero()) {
      return true;
    }
    return engine.evalQuiet(F.Simplify(diff)).isZero();
  }

  /**
   * Compare <code>D(antiderivative, x)</code> with <code>integrand</code> at points off the real
   * line, where an antiderivative with a factor like <code>Sqrt(t^2)/t</code> may be wrong although
   * it is right on the real line. A machine value which agrees decides; one which doesn't may have
   * lost its digits in a large answer, so that {@link #OFF_LINE_DIGITS} digits at the exact point
   * decide.
   *
   * @param points the number of points, at most 4
   * @return <code>true</code> if at least two points give numbers, and these agree
   */
  public static boolean agreesOffTheRealLine(IExpr antiderivative, IExpr integrand, IExpr x,
      int points, EvalEngine engine) {
    return derivativeAgreesOffTheRealLine(engine.evalQuiet(F.D(antiderivative, x)), integrand, x,
        points, engine);
  }

  /** {@link #agreesOffTheRealLine} for the derivative of the antiderivative. */
  private static boolean derivativeAgreesOffTheRealLine(IExpr derivative, IExpr integrand,
      IExpr x, int points, EvalEngine engine) {
    int compared = 0;
    for (int i = 0; i < points && i < OFF_LINE_POINTS.length; i++) {
      int[] point = OFF_LINE_POINTS[i];
      IExpr machine = F.complexNum(point[0] / 100.0, point[1] / 100.0);
      IExpr.COMPARE_TERNARY agrees = compareAt(derivative, integrand, x, machine, 0, 1e-8, engine);
      if (agrees != IExpr.COMPARE_TERNARY.TRUE) {
        IExpr exact = F.CC(F.QQ(point[0], 100), F.QQ(point[1], 100));
        agrees = compareAt(derivative, integrand, x, exact, OFF_LINE_DIGITS, 1e-15, engine);
      }
      if (agrees == IExpr.COMPARE_TERNARY.FALSE) {
        return false;
      }
      if (agrees == IExpr.COMPARE_TERNARY.TRUE) {
        compared++;
      }
    }
    return compared >= 2;
  }

  /**
   * Does <code>D(antiderivative, x)</code> differ from <code>integrand</code> at one of the points
   * of {@link #agreesOffTheRealLine} in the right half plane, one above and one below the real
   * line? Rewrites like <code>Log(x^2) -&gt; 2*Log(x)</code> hold there, a branch which is right on
   * one side of the positive reals only, like <code>Log(-x) -&gt; Log(x)+I*Pi</code>, fails on the
   * other side. A point where either side is no number decides nothing, so an antiderivative of
   * functions which are only defined on the real line passes.
   */
  public static boolean contradictedOffTheRealLine(IExpr antiderivative, IExpr integrand, IExpr x,
      EvalEngine engine) {
    IExpr derivative = engine.evalQuiet(F.D(antiderivative, x));
    for (int[] point : OFF_LINE_POINTS) {
      if (point[0] <= 0) {
        continue;
      }
      IExpr machine = F.complexNum(point[0] / 100.0, point[1] / 100.0);
      IExpr.COMPARE_TERNARY agrees = compareAt(derivative, integrand, x, machine, 0, 1e-8, engine);
      if (agrees == IExpr.COMPARE_TERNARY.FALSE) {
        IExpr exact = F.CC(F.QQ(point[0], 100), F.QQ(point[1], 100));
        agrees = compareAt(derivative, integrand, x, exact, OFF_LINE_DIGITS, 1e-15, engine);
        if (agrees == IExpr.COMPARE_TERNARY.FALSE) {
          return true;
        }
      }
    }
    return false;
  }

  /** The values at <code>z</code>, with <code>digits</code> digits or machine values for 0. */
  private static IExpr.COMPARE_TERNARY compareAt(IExpr derivative, IExpr integrand, IExpr x, IExpr z,
      int digits, double tolerance, EvalEngine engine) {
    IExpr f = engine.evalQuiet(numeric(F.subst(integrand, x, z), digits));
    IExpr d = engine.evalQuiet(numeric(F.subst(derivative, x, z), digits));
    if (!f.isNumber() || !d.isNumber() || !f.isSpecialsFree() || !d.isSpecialsFree()) {
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }
    double deviation = engine.evalQuiet(F.Abs(F.Subtract(d, f))).evalfNaN();
    double scale = engine.evalQuiet(F.Abs(f)).evalfNaN();
    return Double.isNaN(deviation) || deviation > tolerance * (1.0 + scale)
        ? IExpr.COMPARE_TERNARY.FALSE
        : IExpr.COMPARE_TERNARY.TRUE;
  }

  private static IExpr numeric(IExpr expr, int digits) {
    return digits > 0 ? F.N(expr, F.ZZ(digits)) : F.N(expr);
  }

  /**
   * Diff-back check of a stage result: real sample points ({@link #agrees}), then
   * <code>Together</code> and <code>Simplify</code> of <code>D(result, x) - integrand</code>, and
   * last the difference at <code>points</code> ({@link #vanishesNumerically}).
   *
   * @return <code>false</code> for a missing result, one that still contains <code>Integrate</code>
   *         or special values, and a difference that is not zero
   */
  static boolean verifyWithNumericFallback(IExpr result, IExpr integrand, IExpr x,
      double[] points, EvalEngine engine) {
    if (result.isNIL() || !result.isFreeAST(S.Integrate) || !result.isSpecialsFree()) {
      return false;
    }
    try {
      if (agrees(result, integrand, x, engine)) {
        return true;
      }
      IExpr diff = F.Subtract(F.D(result, x), integrand);
      if (engine.evalQuiet(F.Together(diff)).isZero()) {
        return true;
      }
      if (engine.evalQuiet(F.Simplify(diff)).isZero()) {
        return true;
      }
      return vanishesNumerically(diff, x, points, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    }
  }

  /**
   * True iff {@code expr} numerically vanishes at the {@code points} where it can be evaluated to a
   * number at all (at least two of them must be usable).
   */
  static boolean vanishesNumerically(IExpr expr, IExpr x, double[] points, EvalEngine engine) {
    int evaluated = 0;
    for (double point : points) {
      IExpr value;
      try {
        value = engine.evalQuiet(F.N(F.ReplaceAll(expr, F.Rule(x, F.num(point)))));
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return false;
      }
      if (!value.isNumber() || !value.isSpecialsFree()) {
        continue;
      }
      evaluated++;
      if (!engine.evalQuiet(F.Less(F.Abs(value), F.num(1.0e-8))).isTrue()) {
        return false;
      }
    }
    return evaluated >= 2;
  }
}
