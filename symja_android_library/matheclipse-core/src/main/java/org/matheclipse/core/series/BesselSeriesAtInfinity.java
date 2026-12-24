package org.matheclipse.core.series;

import java.util.function.IntFunction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;

/**
 * The expansions of <code>BesselJ</code>, <code>BesselY</code>, <code>BesselI</code>,
 * <code>BesselK</code>, <code>HankelH1</code> and <code>HankelH2</code> at <code>Infinity</code>.
 * With
 * <code>a(k) = (4*v^2-1)*(4*v^2-9)*...*(4*v^2-(2*k-1)^2)/(k!*8^k)</code> and
 * <code>w = (1+2*v)*Pi/4 - z</code> they are
 *
 * <pre>
 * J(v,z) ~ Sqrt(2/(Pi*z)) * (Cos(w)*P + Sin(w)*Q)
 * Y(v,z) ~ Sqrt(2/(Pi*z)) * (Cos(w)*Q - Sin(w)*P)
 * K(v,z) ~ Sqrt(Pi/(2*z)) * E^(-z) * Sum(a(k)/z^k)
 * I(v,z) ~ (E^z*Sum((-1)^k*a(k)/z^k) + I*E^(I*Pi*v-z)*Sum(a(k)/z^k)) / Sqrt(2*Pi*z)
 * H1(v,z) ~ Sqrt(2/(Pi*z)) * E^(-I*w) * Sum(I^k*a(k)/z^k)
 * H2(v,z) ~ Sqrt(2/(Pi*z)) * E^(I*w) * Sum((-I)^k*a(k)/z^k)
 * </pre>
 *
 * with <code>P = Sum((-1)^k*a(2*k)/z^(2*k))</code> and
 * <code>Q = Sum((-1)^k*a(2*k+1)/z^(2*k+1))</code>. The oscillating or exponential factor of each
 * series stays in front of it as a function of a series.
 *
 * @see <a href="https://dlmf.nist.gov/10.17">DLMF 10.17</a>
 * @see <a href="https://dlmf.nist.gov/10.40">DLMF 10.40</a>
 */
public final class BesselSeriesAtInfinity {

  /** The largest number of terms of a series. */
  private static final int MAX_TERMS = 100;

  private final IExpr x;
  private final int n;
  private final EvalEngine engine;

  /** The order of the Bessel function. */
  private IExpr order;
  /** The factor <code>c &gt; 0</code> of its argument <code>c*x</code>. */
  private IExpr scale;
  /** The constant factor. */
  private IExpr constant;
  /** The exponent <code>r</code> of a factor <code>x^r</code>. */
  private IRational power;
  /** The factor <code>s</code> of the exponent of a factor <code>E^(s*x)</code>. */
  private IExpr rate;
  /** Has the Bessel function a factor? */
  private boolean isProduct;

  private BesselSeriesAtInfinity(IExpr x, int n, EvalEngine engine) {
    this.x = x;
    this.n = n;
    this.engine = engine;
  }

  /** Is <code>f</code> one of these Bessel functions with <code>x</code> in its argument? */
  public static boolean isBessel(IExpr f, IExpr x) {
    return (f.isAST(S.BesselJ, 3) || f.isAST(S.BesselY, 3) || f.isAST(S.BesselI, 3)
        || f.isAST(S.BesselK, 3) || f.isAST(S.HankelH1, 3) || f.isAST(S.HankelH2, 3)) && f.first().isFree(x) && !f.second().isFree(x);
  }

  /**
   * The series of one Bessel function of <code>c*x</code> with <code>c &gt; 0</code>, times
   * constants, powers of <code>x</code> and exponentials <code>E^(s*x)</code>.
   *
   * @param n the order of the series; the leading term is always given
   * @return {@link F#NIL} if <code>function</code> hasn't this form
   */
  public static @AllowNIL IExpr series(IExpr function, IExpr x, int n, EvalEngine engine) {
    if (n < 0 || n >= MAX_TERMS) {
      return F.NIL;
    }
    IAST factors = function.isTimes() ? (IAST) function : F.Times(function);
    int position = factors.indexOf(f -> isBessel(f, x));
    if (position <= 0) {
      return F.NIL;
    }
    BesselSeriesAtInfinity bessel = new BesselSeriesAtInfinity(x, n, engine);
    IAST function2 = (IAST) factors.get(position);
    if (!bessel.setFactors(factors, position, function2)) {
      return F.NIL;
    }
    return bessel.expand((IBuiltInSymbol) function2.head());
  }

  private boolean setFactors(IAST factors, int position, IAST bessel) {
    order = bessel.arg1();
    scale = engine.evaluate(F.Divide(bessel.arg2(), x));
    if (!scale.isFree(x) || !scale.isPositiveResult()) {
      return false;
    }
    isProduct = factors.argSize() > 1;
    IASTAppendable constants = F.TimesAlloc(factors.argSize());
    power = F.C0;
    rate = F.C0;
    for (int i = 1; i < factors.size(); i++) {
      IExpr factor = factors.get(i);
      if (i == position) {
        continue;
      }
      if (factor.isFree(x)) {
        constants.append(factor);
      } else if (factor.equals(x)) {
        power = power.add(F.C1);
      } else if (factor.isPower() && factor.base().equals(x) && factor.exponent().isRational()) {
        power = power.add((IRational) factor.exponent());
      } else if (factor.isPower() && factor.base().isE()) {
        IExpr slope = engine.evaluate(F.Divide(factor.exponent(), x));
        if (!slope.isFree(x)) {
          return false;
        }
        rate = engine.evaluate(F.Plus(rate, slope));
      } else {
        return false;
      }
    }
    constant = engine.evaluate(constants.oneIdentity1());
    return power.numerator().toIntDefault() != Integer.MIN_VALUE
        && Math.abs(power.doubleValue()) < MAX_TERMS && power.denominator().toIntDefault() > 0
        && power.denominator().toIntDefault() < MAX_TERMS;
  }

  private @AllowNIL IExpr expand(IBuiltInSymbol head) {
    if (head.equals(S.BesselK)) {
      return exponential(scale.negate(), F.C0, F.C1, Unit.SQRT_HALF_PI, k -> F.C1);
    }
    if (head.equals(S.BesselI)) {
      IExpr growing = exponential(scale, F.C0, F.C1, Unit.ONE_BY_SQRT_2_PI,
          k -> (k & 1) == 0 ? F.C1 : F.CN1);
      // I*E^(I*Pi*v), which is a constant for a multiple of 1/2
      IExpr phase = engine.evaluate(F.Times(F.CI, S.Pi, order));
      boolean isUnit = engine.evaluate(F.Times(F.C2, order)).isInteger();
      IExpr decaying = exponential(scale.negate(), isUnit ? F.C0 : phase,
          F.Times(F.CI, isUnit ? F.Exp(phase) : F.C1), Unit.ONE_BY_SQRT_2_PI, k -> F.C1);
      return growing.isPresent() && decaying.isPresent() ? F.Plus(decaying, growing) : F.NIL;
    }
    if (head.equals(S.HankelH1) || head.equals(S.HankelH2)) {
      final IExpr i = head.equals(S.HankelH1) ? F.CI : F.CNI;
      IExpr phase = engine
          .evaluate(F.Times(F.CN1D4, i, S.Pi, F.Expand(F.Plus(F.C1, F.Times(F.C2, order)))));
      return exponential(engine.evaluate(F.Times(i, scale)), phase, F.C1, Unit.SQRT_2_BY_PI,
          k -> F.Power(i, F.ZZ(k)));
    }
    return oscillating(head.equals(S.BesselY));
  }

  /** <code>E^(slope*x+offset)*factor*unit*Sum(sign(k)*a(k)/(c*x)^k)/Sqrt(c*x)</code> */
  private @AllowNIL IExpr exponential(IExpr slope, IExpr offset, IExpr factor, Unit unit,
      IntFunction<IExpr> sign) {
    IExpr sum = engine.evaluate(F.Plus(slope, rate));
    if (sum.isZero()) {
      return amplitude(0, 1, sign, F.Times(factor, F.Exp(offset)), unit);
    }
    IExpr amplitude = amplitude(0, 1, sign, factor, unit);
    return amplitude.isNIL() ? F.NIL : F.Times(F.Power(S.E, linear(sum, offset)), amplitude);
  }

  /** The two terms of <code>BesselJ</code> or <code>BesselY</code>. */
  private @AllowNIL IExpr oscillating(boolean secondKind) {
    // w = turns*Pi/2 + sign*phi with phi = direction*c*x + offset*Pi
    IExpr turnsOfPhase = engine.evaluate(F.Times(F.C1D4, F.Plus(F.C1, F.Times(F.C2, order))));
    IExpr offset = turnsOfPhase;
    int turns = 0;
    int sign = 1;
    if (turnsOfPhase.isRational()) {
      IRational phase = (IRational) turnsOfPhase;
      IInteger half = phase.multiply(F.C2).floor();
      if (half.toIntDefault() == Integer.MIN_VALUE) {
        return F.NIL;
      }
      IRational rest = phase.subtract(half.multiply(F.C1D2));
      turns = Math.floorMod(half.toIntDefault(), 4);
      offset = rest;
      final int quarter = rest.compareTo(F.C1D4);
      if (quarter > 0 || quarter == 0 && (turns & 1) == 1) {
        turns = (turns + 1) & 3;
        sign = -1;
        offset = F.C1D2.subtract(rest);
      } else if (rest.isZero()) {
        // phi = c*x
        sign = -1;
      }
    }
    final boolean increasing = sign < 0;
    IExpr argument =
        linear(increasing ? scale : scale.negate(), engine.evaluate(F.Times(offset, S.Pi)));
    // Cos(w) and Sin(w): the function of phi and its sign
    final boolean isCosine = (turns & 1) == 0;
    final int cosSign = isCosine ? 1 - turns : (turns == 1 ? -sign : sign);
    final int sinSign = isCosine ? (1 - turns) * sign : 2 - turns;
    final IExpr even = secondKind == isCosine ? F.Sin(argument) : F.Cos(argument);
    final IExpr odd = secondKind == isCosine ? F.Cos(argument) : F.Sin(argument);
    final int evenSign = secondKind ? -sinSign : cosSign;
    final int oddSign = secondKind ? cosSign : sinSign;
    IExpr p = amplitude(0, 2, k -> F.ZZ((k & 2) == 0 ? evenSign : -evenSign), F.C1,
        Unit.SQRT_2_BY_PI);
    IExpr q = orderOfBessel() == 0 ? F.C0
        : amplitude(1, 2, k -> F.ZZ((k & 2) == 0 ? oddSign : -oddSign), F.C1, Unit.SQRT_2_BY_PI);
    if (p.isNIL() || q.isNIL()) {
      return F.NIL;
    }
    IExpr sum = F.Plus(F.Times(even, p), F.Times(odd, q));
    return rate.isZero() ? sum : F.Times(F.Power(S.E, linear(rate, F.C0)), F.Expand(sum));
  }

  /** The order of the Bessel function's series, which a factor <code>x^r</code> raises. */
  private int orderOfBessel() {
    return n + Math.max(0, power.ceil().toIntDefault());
  }

  /**
   * The series <code>slope*x + offset</code>. Its error term is that of the Bessel function: a
   * factor <code>x^r</code> takes <code>r</code> more orders of it.
   */
  private IExpr linear(IExpr slope, IExpr offset) {
    int truncate = orderOfBessel() + 1;
    if (isProduct) {
      truncate = Math.max(truncate, 2);
    }
    return new ASTSeriesData(x, F.CInfinity, F.List(slope, offset), -1, truncate, 1);
  }

  /** The constant <code>2^two*Pi^pi</code> of an expansion. */
  private enum Unit {
    SQRT_2_BY_PI(F.C1D2, F.CN1D2), SQRT_HALF_PI(F.CN1D2, F.C1D2), ONE_BY_SQRT_2_PI(F.CN1D2,
        F.CN1D2);

    private final IRational two;
    private final IRational pi;

    private Unit(IRational two, IRational pi) {
      this.two = two;
      this.pi = pi;
    }

    private IExpr toExpr() {
      switch (this) {
        case SQRT_2_BY_PI:
          return F.Sqrt(F.Divide(F.C2, S.Pi));
        case SQRT_HALF_PI:
          return F.Sqrt(F.CPiHalf);
        default:
          return F.Power(F.C2Pi, F.CN1D2);
      }
    }
  }

  /**
   * <code>constant*x^power*factor*unit*Sum(sign(j)*a(k)/(c*x)^k,{k,first,Infinity,step})/Sqrt(c*x)
   * </code> with <code>j=k-first</code>. The Bessel function has the terms down to
   * <code>x^(-n)</code>, the product those down to <code>x^(-n)</code>, too, but at least one term.
   *
   * @return <code>0</code> if all of the coefficients are zero
   */
  private @AllowNIL IExpr amplitude(int first, int step, IntFunction<IExpr> sign, IExpr factor,
      Unit unit) {
    final int denominator = power.denominator().toIntDefault();
    final int d = (denominator & 1) == 0 ? denominator : 2 * denominator;
    final int shift = -power.multiply(F.ZZ(d)).numerator().toIntDefault();
    // the exponents of 1/x are (min + k*d)/d
    final int min = d / 2 + first * d + shift;
    int truncate;
    int terms = 1;
    if (shift > 0) {
      truncate = Math.min(n * d + d / 2 + shift, (n + 1) * d);
      while (min + terms * d < truncate) {
        terms++;
      }
      truncate = Math.max(truncate, min + 1);
    } else {
      while (min + terms * d <= n * d) {
        terms++;
      }
      truncate = min > n * d ? min + 1 : min + terms * d;
    }
    if (terms > MAX_TERMS) {
      return F.NIL;
    }
    IASTAppendable coefficients = F.ListAlloc((terms - 1) * d + 1);
    boolean isZero = true;
    IExpr product = F.C1;
    IRational reciprocal = F.C1;
    int k = 0;
    for (int i = 0; i < terms; i++) {
      engine.checkTimeLimit();
      final int target = first + i;
      while (k < target) {
        k++;
        // 4*v^2 - (2*k-1)^2
        product = engine.evaluate(F.Expand(F.Times(product,
            F.Subtract(F.Times(F.C4, F.Sqr(order)), F.ZZ((2L * k - 1L) * (2L * k - 1L))))));
        reciprocal = reciprocal.multiply(F.QQ(1, 8L * k));
      }
      for (int j = i == 0 ? 0 : 1; j < (i == 0 ? 0 : d); j++) {
        coefficients.append(F.C0);
      }
      IExpr coefficient = i % step != 0 ? F.C0
          : engine.evaluate(
              F.Times(sign.apply(i), factor, coefficient(reciprocal, product, target, unit)));
      isZero &= coefficient.isZero();
      coefficients.append(coefficient);
    }
    return isZero ? F.C0
        : new ASTSeriesData(x, F.CInfinity, coefficients, min, truncate, d);
  }

  /**
   * <code>constant*reciprocal*product*unit/c^(k+1/2)</code> with the powers of 2 and of
   * <code>Pi</code> in one place: <code>3/(4*Sqrt(2*Pi))</code>, not <code>3/8*Sqrt(2/Pi)</code>.
   */
  private IExpr coefficient(IRational reciprocal, IExpr product, int k, Unit unit) {
    IRational number = reciprocal;
    IASTAppendable result = F.TimesAlloc(6);
    if (product.isRational()) {
      number = number.multiply((IRational) product);
    } else {
      result.append(product);
    }
    if (constant.isRational()) {
      number = number.multiply((IRational) constant);
    } else {
      result.append(constant);
    }
    final IRational exponent = F.QQ(-2 * k - 1, 2);
    final IExpr turns = engine.evaluate(F.Divide(scale, S.Pi));
    if (turns.isRational()) {
      result.append(F.Power(F.C2, unit.two));
      result.append(F.Power(S.Pi, unit.pi.add(exponent)));
      result.append(F.Power(turns, exponent));
    } else {
      Unit reduced = unit;
      if (unit == Unit.SQRT_2_BY_PI && (scale.isOne() || !scale.isRational())
          && number.denominator().isEven()) {
        number = number.multiply(F.C2);
        reduced = Unit.ONE_BY_SQRT_2_PI;
      }
      result.append(reduced.toExpr());
      result.append(F.Power(scale, exponent));
    }
    result.append(number);
    return result;
  }
}
