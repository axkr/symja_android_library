package org.matheclipse.core.expression;

import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Functions for <code>CenteredInterval(c, r)</code>, the rectangle of the complex numbers within
 * the radius <code>r</code> (real and imaginary part separately) of the center <code>c</code>. The
 * arithmetic of a real centered interval goes through the <code>Interval({c - r, c + r})</code>
 * functions of {@link IntervalSym}.
 */
public final class CenteredIntervalSym {

  private CenteredIntervalSym() {}

  /**
   * The rectangle <code>{reMin, reMax, imMin, imMax}</code> covered by
   * <code>CenteredInterval(c, r)</code>, a real or complex number or the bounding box of a real
   * <code>Interval</code>.
   *
   * @param expr the expression
   * @param engine the evaluation engine
   * @return <code>null</code> if <code>expr</code> has no numeric rectangle
   */
  public static IExpr[] rectangle(IExpr expr, EvalEngine engine) {
    if (expr.isAST(S.CenteredInterval, 3)) {
      IExpr center = expr.first();
      IExpr radius = expr.second();
      if (!center.isNumericFunction(true) || !radius.isNumericFunction(true)) {
        return null;
      }
      IExpr reCenter = engine.evaluate(F.Re(center));
      IExpr imCenter = engine.evaluate(F.Im(center));
      IExpr reRadius = engine.evaluate(F.Abs(F.Re(radius)));
      IExpr imRadius = engine.evaluate(F.Abs(F.Im(radius)));
      if (reCenter.isRealResult() && imCenter.isRealResult() && reRadius.isRealResult()
          && imRadius.isRealResult()) {
        return new IExpr[] {engine.evaluate(F.Subtract(reCenter, reRadius)),
            engine.evaluate(F.Plus(reCenter, reRadius)),
            engine.evaluate(F.Subtract(imCenter, imRadius)),
            engine.evaluate(F.Plus(imCenter, imRadius))};
      }
      return null;
    }
    if (expr.isInterval()) {
      IAST interval = IntervalSym.normalize((IAST) expr);
      if (interval.isPresent() && interval.argSize() > 0) {
        IExpr min = interval.first().first();
        IExpr max = interval.last().second();
        if (min.isRealResult() && max.isRealResult()) {
          return new IExpr[] {min, max, F.C0, F.C0};
        }
      }
      return null;
    }
    if (expr.isNumericFunction(true)) {
      IExpr re = engine.evaluate(F.Re(expr));
      IExpr im = engine.evaluate(F.Im(expr));
      if (re.isRealResult() && im.isRealResult()) {
        return new IExpr[] {re, re, im, im};
      }
    }
    return null;
  }

  /**
   * Test if the rectangle <code>inner</code> lies inside the rectangle <code>outer</code>.
   *
   * @param outer <code>{reMin, reMax, imMin, imMax}</code>
   * @param inner <code>{reMin, reMax, imMin, imMax}</code>
   * @param engine the evaluation engine
   */
  public static boolean rectangleContains(IExpr[] outer, IExpr[] inner, EvalEngine engine) {
    return engine.evalLessEqual(outer[0], inner[0]) && engine.evalLessEqual(inner[1], outer[1])
        && engine.evalLessEqual(outer[2], inner[2]) && engine.evalLessEqual(inner[3], outer[3]);
  }

  /**
   * The part of <code>CenteredInterval(c, r)</code> on the real axis as an <code>Interval</code>.
   *
   * @param expr a <code>CenteredInterval(c, r)</code> expression
   * @param realOnly if <code>true</code> only a centered interval without imaginary extent is
   *        converted
   * @param engine the evaluation engine
   * @return {@link F#NIL} if <code>expr</code> isn't a numeric centered interval
   */
  public static @AllowNIL IAST centeredToInterval(IExpr expr, boolean realOnly, EvalEngine engine) {
    if (expr.isAST(S.CenteredInterval, 3)) {
      IExpr[] rect = rectangle(expr, engine);
      if (rect != null) {
        if (realOnly && !(rect[2].isZero() && rect[3].isZero())) {
          return F.NIL;
        }
        if (engine.evalLessEqual(rect[2], F.C0) && engine.evalLessEqual(F.C0, rect[3])) {
          return F.Interval(F.list(rect[0], rect[1]));
        }
        return F.CEmptyInterval;
      }
    }
    return F.NIL;
  }

  /**
   * Evaluate a numeric function <code>ast</code> with real <code>CenteredInterval(c, r)</code>
   * arguments by the interval arithmetic of their <code>Interval({c - r, c + r})</code>. A result
   * <code>Interval({a, b})</code> becomes <code>CenteredInterval((a + b)/2, (b - a)/2)</code>; a
   * result of several intervals becomes the centered interval of their hull.
   *
   * @param ast a function call with the <code>NumericFunction</code> attribute
   * @param engine the evaluation engine
   * @return {@link F#NIL} if <code>ast</code> has no real centered interval argument or the
   *         interval arithmetic gives no interval
   */
  public static @AllowNIL IExpr centeredIntervalFunction(final IAST ast, EvalEngine engine) {
    IASTMutable intervalAST = F.NIL;
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isAST(S.CenteredInterval, 3)) {
        IAST interval = centeredToInterval(arg, true, engine);
        if (interval.isNIL() || interval.argSize() == 0) {
          return F.NIL;
        }
        if (intervalAST.isNIL()) {
          intervalAST = ast.copy();
        }
        intervalAST.set(i, interval);
      }
    }
    if (intervalAST.isNIL()) {
      return F.NIL;
    }
    return intervalToCentered(engine.evaluate(intervalAST), engine);
  }

  /**
   * The <code>CenteredInterval(c, r)</code> which covers the real <code>Interval</code>
   * <code>value</code>.
   *
   * @return {@link F#NIL} if <code>value</code> isn't a nonempty real interval with finite ends
   */
  public static @AllowNIL IExpr intervalToCentered(final IExpr value, EvalEngine engine) {
    if (!value.isInterval()) {
      return F.NIL;
    }
    IAST interval = IntervalSym.normalize((IAST) value);
    if (interval.isNIL() || interval.argSize() == 0) {
      return F.NIL;
    }
    IExpr min = interval.first().first();
    IExpr max = interval.last().second();
    if (!min.isRealResult() || !max.isRealResult() || min.isInfinity()
        || min.isNegativeInfinity() || max.isInfinity() || max.isNegativeInfinity()) {
      return F.NIL;
    }
    if (min.isRational() && max.isRational()) {
      IExpr center = engine.evaluate(F.Times(F.C1D2, F.Plus(min, max)));
      IExpr radius = engine.evaluate(F.Times(F.C1D2, F.Subtract(max, min)));
      return F.binaryAST2(S.CenteredInterval, center, radius);
    }
    if (min instanceof ApfloatNum || max instanceof ApfloatNum) {
      return apfloatCentered(min, max, engine);
    }
    // machine reals, or exact ends which aren't rational: an exact end such as Sin(13/10) would
    // nest in every further operation, so the ends become machine reals
    return machineCentered(min, max);
  }

  /**
   * The centered interval of the ends <code>min</code> and <code>max</code> in machine reals. The
   * radius is widened by a few units of the last place so that rounding keeps both ends inside.
   */
  private static @AllowNIL IExpr machineCentered(IExpr min, IExpr max) {
    double a;
    double b;
    try {
      a = min.evalf();
      b = max.evalf();
    } catch (RuntimeException rex) {
      return F.NIL;
    }
    if (!Double.isFinite(a) || !Double.isFinite(b)) {
      return F.NIL;
    }
    double c = a / 2.0 + b / 2.0;
    double r = Math.max(b - c, c - a) + 4.0 * Math.ulp(Math.max(Math.abs(a), Math.abs(b)));
    return F.binaryAST2(S.CenteredInterval, F.num(c), F.num(r));
  }

  /**
   * The centered interval of the ends <code>min</code> and <code>max</code>, at least one of them
   * an arbitrary precision real, at the smaller precision of the two. The radius is widened by a
   * few units of the last digit so that rounding keeps both ends inside.
   */
  private static @AllowNIL IExpr apfloatCentered(IExpr min, IExpr max, EvalEngine engine) {
    long precision = Long.MAX_VALUE;
    if (min instanceof ApfloatNum) {
      precision = ((ApfloatNum) min).precision();
    }
    if (max instanceof ApfloatNum) {
      precision = Math.min(precision, ((ApfloatNum) max).precision());
    }
    IExpr minN = engine.evalN(min, precision);
    IExpr maxN = engine.evalN(max, precision);
    if (!(minN instanceof ApfloatNum) || !(maxN instanceof ApfloatNum)) {
      return machineCentered(min, max);
    }
    Apfloat a = ((ApfloatNum) minN).apfloatValue();
    Apfloat b = ((ApfloatNum) maxN).apfloatValue();
    Apfloat two = new Apfloat(2, precision);
    Apfloat c = a.add(b).divide(two);
    Apfloat r = ApfloatMath.max(b.subtract(c), c.subtract(a));
    Apfloat magnitude = ApfloatMath.max(ApfloatMath.abs(a), ApfloatMath.abs(b));
    if (magnitude.signum() != 0) {
      // 4 units of the last digit of the larger end
      Apfloat unit = ApfloatMath.scale(new Apfloat(4, precision),
          magnitude.scale() - precision);
      r = r.add(unit);
    }
    return F.binaryAST2(S.CenteredInterval, F.num(c), F.num(r));
  }

  /**
   * Replace the <code>CenteredInterval(c, r)</code> arguments of <code>ast</code> by their part on
   * the real axis.
   *
   * @param ast the function call
   * @param realOnly if <code>true</code> only centered intervals without imaginary extent are
   *        converted
   * @param engine the evaluation engine
   * @return {@link F#NIL} if no argument was replaced
   */
  public static @AllowNIL IAST argsToIntervals(final IAST ast, boolean realOnly,
      EvalEngine engine) {
    IASTAppendable result = F.NIL;
    for (int i = 1; i < ast.size(); i++) {
      IAST interval = centeredToInterval(ast.get(i), realOnly, engine);
      if (interval.isPresent()) {
        if (result.isNIL()) {
          result = ast.copyAppendable();
        }
        result.set(i, interval);
      }
    }
    return result;
  }
}
