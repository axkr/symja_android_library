package org.matheclipse.core.reflection.system;

import java.util.LinkedHashMap;
import java.util.Map;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Infinite series whose terms have a structure which a hypergeometric term doesn't have, or whose
 * hypergeometric value is elementary:
 *
 * <ul>
 * <li>powers with a quadratic exponent, <code>q^(k^2)</code>: theta functions
 * <li><code>SquaresR(d, k)*x^k</code>: powers of a theta function
 * <li>periodic factors, <code>Mod(k, m)</code> and <code>(-1)^Floor(k/m)</code>: the sum over the
 * residue classes
 * <li><code>w^k/(q*k+j)</code>, where <code>w</code> is the q-th power of a rational number:
 * logarithms and arcustangents
 * <li><code>p(k)*w^k/Binomial(2*k, k)</code> with a polynomial <code>p</code>
 * <li><code>HarmonicNumber(k, s)/k^s</code>, <code>HarmonicNumber(k)/(k*(k+m))</code> and the
 * other linear sums of {@link SumEuler}
 * <li><code>k^s/(E^(2*Pi*k)-1)</code> with an odd <code>s</code>: Eisenstein series at the
 * lemniscatic point
 * </ul>
 */
final class SumStructured {

  /** The largest number of terms which are added or subtracted for another lower limit. */
  private static final int MAX_HEAD = 20;

  /** The largest period of the terms which is split into residue classes. */
  private static final int MAX_PERIOD = 12;

  private static final long PERIODIC_MILLIS = 3000L;

  private final IExpr term;

  private final ISymbol k;

  private final EvalEngine engine;

  private SumStructured(IExpr term, ISymbol k, EvalEngine engine) {
    this.term = term;
    this.k = k;
    this.engine = engine;
  }

  /**
   * <code>Sum(term, {k, from, Infinity})</code> for an integer <code>from</code> or
   * <code>-Infinity</code>.
   *
   * @return {@link F#NIL} if the terms have none of these structures or the series isn't known to
   *         converge
   */
  static @AllowNIL IExpr sum(IExpr term, ISymbol k, IExpr from, EvalEngine engine) {
    if (engine.isNumericMode()) {
      return F.NIL;
    }
    final SumStructured series = new SumStructured(term, k, engine);
    if (from.isNegativeInfinity()) {
      IExpr theta = series.thetaSeries(Integer.MIN_VALUE);
      if (theta.isNIL()) {
        theta = series.jacobiThetaSeries();
      }
      return theta.isPresent() ? engine.evaluate(theta) : F.NIL;
    }
    if (!term.isFree(x -> x.isInexactNumber(), false)) {
      return F.NIL;
    }
    final int start = from.toIntDefault();
    if (F.isNotPresent(start) || Math.abs(start) > MAX_HEAD) {
      return F.NIL;
    }
    IExpr result = series.thetaSeries(start);
    if (result.isNIL()) {
      result = series.cosineThetaSeries(start);
    }
    if (result.isNIL() && start >= 0) {
      result = series.squaresSeries(start);
      if (result.isNIL()) {
        result = series.reciprocalSeries(start);
      }
      if (result.isNIL()) {
        result = series.centralBinomialSeries(start);
      }
      if (result.isNIL()) {
        result = series.harmonicSeries(start);
        if (result.isPresent()) {
          // an identity for all exponents: the terms for 3/2 converge too slowly for a comparison
          return engine.evaluate(result);
        }
        result = SumEuler.sum(term, k, start, engine);
        if (result.isPresent()) {
          return result;
        }
        result = series.lemniscaticSeries(start);
        if (result.isNIL()) {
          result = series.hyperbolicZetaSeries(start);
        }
        if (result.isNIL()) {
          result = series.logarithmOfProduct(start);
        }
      }
    }
    if (result.isNIL()) {
      result = TimeLimits.callOrNil(engine, () -> series.periodicSeries((IInteger) from),
          MachineProfile.millis(PERIODIC_MILLIS));
    }
    if (result.isNIL()) {
      return F.NIL;
    }
    result = engine.evaluate(result);
    if (!result.isFreeAST(S.Sum)
        || result.has(x -> x.isDirectedInfinity() || x.isIndeterminate(), true)
        || (start >= 0 && !SumSeries.agrees(term, k, start, result, engine))) {
      return F.NIL;
    }
    return result;
  }

  private IExpr termAt(int i) {
    return F.xreplace(term, k, F.ZZ(i));
  }

  /** The series from <code>first</code> as one from <code>start</code>. */
  private IExpr withStart(IExpr series, int first, int start) {
    if (first == start) {
      return series;
    }
    final IASTAppendable result = F.PlusAlloc(Math.abs(start - first) + 1);
    result.append(series);
    for (int i = first; i < start; i++) {
      result.append(F.Negate(termAt(i)));
    }
    for (int i = start; i < first; i++) {
      result.append(termAt(i));
    }
    return result;
  }

  /**
   * The series of <code>c*(-1)^k*b^(a*k^2+a1*k+a0)</code>, where <code>a1</code> is an integer
   * multiple of <code>a</code>. With <code>q = b^a</code> and the index shifted by an integer it is
   * the one of <code>q^(j^2)</code> or <code>q^(j^2+j)</code>.
   *
   * @param start the lower limit, or {@link Integer#MIN_VALUE} for <code>-Infinity</code>
   */
  private @AllowNIL IExpr thetaSeries(int start) {
    final IASTAppendable constant = F.TimesAlloc(4);
    boolean alternating = false;
    IExpr base = F.NIL;
    IExpr[] a = null;
    for (IExpr factor : term.isTimes() ? (IAST) term : F.List(term)) {
      if (factor.isFree(k, true)) {
        constant.append(factor);
        continue;
      }
      if (!factor.isPower() || !factor.base().isFree(k, true)) {
        return F.NIL;
      }
      final IExpr[] coefficients = quadratic(factor.exponent());
      if (coefficients == null) {
        return F.NIL;
      }
      if (factor.base().isMinusOne()) {
        if (!coefficients[0].isInteger() || !coefficients[1].isInteger()
            || !coefficients[2].isInteger()) {
          return F.NIL;
        }
        // k^2 has the parity of k
        if (((IInteger) coefficients[1]).add((IInteger) coefficients[2]).isOdd()) {
          alternating = !alternating;
        }
        constant.append(F.Power(F.CN1, coefficients[0]));
        continue;
      }
      if (base.isNIL()) {
        base = factor.base();
        a = coefficients;
      } else if (base.equals(factor.base())) {
        for (int i = 0; i < 3; i++) {
          a[i] = engine.evaluate(F.Plus(a[i], coefficients[i]));
        }
      } else {
        return F.NIL;
      }
    }
    if (base.isNIL() || a[2].isZero()) {
      return F.NIL;
    }
    final IExpr q = engine.evaluate(F.Power(base, a[2]));
    if (q.isNumericFunction(true) && !engine.evalTrue(F.Less(F.Abs(q), F.C1))) {
      return F.NIL;
    }
    final int m = engine.evaluate(F.Divide(a[1], a[2])).toIntDefault();
    if (F.isNotPresent(m) || Math.abs(m) > MAX_HEAD) {
      return F.NIL;
    }
    constant.append(F.Power(base, a[0]));
    final boolean odd = m % 2 != 0;
    final int shift = Math.floorDiv(m, 2);
    // k^2+m*k == j^2-shift^2 or j^2+j-shift*(shift+1) with j == k+shift
    constant.append(F.Power(q, F.ZZ(odd ? -shift * (shift + 1) : -shift * shift)));
    if (alternating && shift % 2 != 0) {
      constant.append(F.CN1);
    }
    final IExpr factor = constant;
    if (start == Integer.MIN_VALUE) {
      if (odd && alternating) {
        // the terms for j and -1-j cancel
        return F.C0;
      }
      return F.Times(factor, odd ? triangular(q)
          : F.EllipticTheta(alternating ? F.C4 : F.C3, F.C0, q));
    }
    if (odd && alternating) {
      return F.NIL;
    }
    final int first = start + shift;
    final IASTAppendable sum = F.PlusAlloc(4);
    // the term for j == 0 of (1+EllipticTheta(a, 0, q))/2 isn't written as 1/2-1
    final boolean withoutZero = !odd && first > 0;
    // twice the terms which aren't in the theta function
    final int scale;
    if (odd) {
      // the terms for j and -1-j are equal
      sum.append(F.Times(F.C1D2, triangular(q)));
      scale = 1;
    } else {
      sum.append(F.EllipticTheta(alternating ? F.C4 : F.C3, F.C0, q));
      sum.append(withoutZero ? F.CN1 : F.C1);
      constant.append(F.C1D2);
      scale = 2;
    }
    final boolean signs = alternating;
    for (int j = withoutZero ? 1 : Math.min(first, 0); j < Math.max(first, 0); j++) {
      final long exponent = odd ? (long) j * j + j : (long) j * j;
      sum.append(F.Times(F.ZZ((first > 0 ? -scale : scale) * (signs && j % 2 != 0 ? -1 : 1)),
          F.Power(q, F.ZZ(exponent))));
    }
    return F.Times(factor, sum);
  }

  /**
   * <code>Sum(c*q^(k^2)*w^k*Cos(t*k), {k, -Infinity, Infinity})</code> with <code>q^(k^2)*w^k</code>
   * as the product of powers <code>b^(a2*k^2+a1*k+a0)</code>: with <code>w == E^(2*I*z)</code> it is
   * <code>EllipticTheta(3, z, q)</code>. The cosine is the mean of the values for <code>z+t/2</code>
   * and <code>z-t/2</code>, which are equal for <code>w == 1</code>.
   */
  private @AllowNIL IExpr jacobiThetaSeries() {
    final IASTAppendable constant = F.TimesAlloc(4);
    final IASTAppendable nome = F.TimesAlloc(4);
    final IASTAppendable logarithm = F.PlusAlloc(4);
    IExpr angle = F.NIL;
    boolean alternating = false;
    for (IExpr factor : term.isTimes() ? (IAST) term : F.List(term)) {
      if (factor.isFree(k, true)) {
        constant.append(factor);
        continue;
      }
      if (factor.isCos() && angle.isNIL()) {
        final IExpr[] linear = factor.first().linear(k);
        if (linear == null || !linear[0].isZero()) {
          return F.NIL;
        }
        angle = linear[1];
        continue;
      }
      if (!factor.isPower() || !factor.base().isFree(k, true)) {
        return F.NIL;
      }
      final IExpr base = factor.base();
      final IExpr[] a = quadratic(factor.exponent());
      if (a == null || base.isZero()) {
        return F.NIL;
      }
      constant.append(F.Power(base, a[0]));
      if (base.isMinusOne() && a[1].isInteger() && a[2].isInteger()) {
        alternating ^= ((IInteger) a[1]).add((IInteger) a[2]).isOdd();
        continue;
      }
      // b^(a1*k) == E^(k*a1*Log(b)) for each integer k
      logarithm.append(F.Times(a[1], F.Log(base)));
      nome.append(F.Power(base, a[2]));
    }
    final IExpr q = engine.evaluate(nome);
    if (q.isOne() || (q.isNumericFunction(true)
        && !engine.evalTrue(F.Less(F.Abs(q), F.C1)))) {
      return F.NIL;
    }
    final IExpr z = engine.evaluate(F.Times(F.CC(0L, 1L, -1L, 2L), logarithm));
    final IInteger kind = alternating ? F.C4 : F.C3;
    if (angle.isNIL()) {
      return F.Times(constant, F.EllipticTheta(kind, z, q));
    }
    final IExpr half = F.Times(F.C1D2, angle);
    return z.isZero() ? F.Times(constant, F.EllipticTheta(kind, half, q))
        : F.Times(F.C1D2, constant, F.Plus(F.EllipticTheta(kind, F.Plus(z, half), q),
            F.EllipticTheta(kind, F.Subtract(z, half), q)));
  }

  /**
   * <code>Sum(c*q^(k^2)*Cos(t*k), {k, start, Infinity})</code>: the terms for <code>k</code> and
   * <code>-k</code> are equal.
   */
  private @AllowNIL IExpr cosineThetaSeries(int start) {
    if (!term.isTimes() || !((IAST) term).exists(x -> x.isCos() && !x.isFree(k, true))
        || !engine.evaluate(F.Subtract(F.xreplace(term, k, F.Negate(k)), term)).isZero()) {
      return F.NIL;
    }
    final IExpr all = jacobiThetaSeries();
    if (all.isNIL()) {
      return F.NIL;
    }
    return start == 1 ? F.Times(F.C1D2, F.Subtract(all, termAt(0)))
        : withStart(F.Times(F.C1D2, F.Plus(all, termAt(0))), 0, start);
  }

  /** <code>Sum(q^(j^2+j), {j, -Infinity, Infinity})</code>. */
  private static IExpr triangular(IExpr q) {
    return F.Times(F.Power(q, F.QQ(-1, 4)), F.EllipticTheta(F.C2, F.C0, q));
  }

  /**
   * <code>{a0, a1, a2}</code> with <code>expr == a2*k^2 + a1*k + a0</code>, or <code>null</code>.
   */
  private IExpr[] quadratic(IExpr expr) {
    if (!expr.isPolynomial(k)) {
      return null;
    }
    final IExpr coefficients = engine.evaluate(F.CoefficientList(expr, k));
    if (!coefficients.isList() || coefficients.argSize() > 3) {
      return null;
    }
    final IExpr[] result = {F.C0, F.C0, F.C0};
    for (int i = 0; i < coefficients.argSize(); i++) {
      result[i] = ((IAST) coefficients).get(i + 1);
    }
    return result;
  }

  /** The other factors of the term if it has the factor <code>x</code>. */
  private @AllowNIL IExpr without(IExpr x) {
    if (term.equals(x)) {
      return F.C1;
    }
    final int i = term.isTimes() ? ((IAST) term).indexOf(factor -> factor.equals(x)) : -1;
    return i > 0 ? ((IAST) term).splice(i).oneIdentity1() : F.NIL;
  }

  /**
   * <code>{c, w}</code> with <code>expr == c*w^k</code>, or <code>null</code>.
   */
  private IExpr[] geometric(IExpr expr) {
    final IExpr c = engine.evalQuiet(F.xreplace(expr, k, F.C0));
    IExpr w = F.C1;
    for (IExpr factor : expr.isTimes() ? (IAST) expr : F.List(expr)) {
      if (factor.isFree(k, true)) {
        continue;
      }
      if (!factor.isPower() || !factor.base().isFree(k, true)) {
        return null;
      }
      final IExpr[] linear = factor.exponent().linear(k);
      if (linear == null) {
        return null;
      }
      w = F.Times(w, F.Power(factor.base(), linear[1]));
    }
    return new IExpr[] {c, engine.evaluate(w)};
  }

  /** <code>Sum(c*x^k*SquaresR(d, k))</code>: the d-th power of the theta series. */
  private @AllowNIL IExpr squaresSeries(int start) {
    for (IExpr factor : term.isTimes() ? (IAST) term : F.List(term)) {
      if (factor.isAST(S.SquaresR, 3) && factor.second().equals(k)
          && factor.first().isPositiveResult() && factor.first().isInteger()) {
        final IExpr[] cw = geometric(without(factor));
        if (cw == null || cw[1].isOne() || (cw[1].isNumericFunction(true)
            && !engine.evalTrue(F.Less(F.Abs(cw[1]), F.C1)))) {
          return F.NIL;
        }
        return withStart(
            F.Times(cw[0], F.Power(F.EllipticTheta(F.C3, F.C0, cw[1]), factor.first())), 0, start);
      }
    }
    return F.NIL;
  }

  /**
   * <code>Sum(c*w^k/(q*k+j))</code> for <code>w = x^q</code> with a rational <code>x</code> and
   * <code>q</code> one of 3, 4 and 6: with the roots of unity it is a sum of
   * <code>Log(1-E^(I*t)*x)</code> for multiples <code>t</code> of <code>2*Pi/q</code>.
   */
  private @AllowNIL IExpr reciprocalSeries(int start) {
    if (!term.isTimes()) {
      return F.NIL;
    }
    for (IExpr factor : (IAST) term) {
      if (!factor.isPower() || !factor.exponent().isMinusOne()) {
        continue;
      }
      final IExpr[] linear = factor.base().linear(k);
      if (linear == null || !linear[0].isInteger() || !linear[1].isInteger()) {
        continue;
      }
      final int q = linear[1].toIntDefault();
      final int j = linear[0].toIntDefault();
      if ((q != 3 && q != 4 && q != 6) || F.isNotPresent(j)) {
        return F.NIL;
      }
      final long p = (long) q * start + j;
      final IExpr[] cw = geometric(without(factor));
      if (p <= 0 || p > MAX_HEAD * q || cw == null || !cw[1].isRational()) {
        return F.NIL;
      }
      final boolean negative = cw[1].isNegative();
      final IExpr x = engine.evaluate(
          F.Times(negative ? F.CN1 : F.C1, F.Power(F.Abs(cw[1]), F.QQ(1, q))));
      if (!x.isRational() || (negative && q % 2 == 0) || !((IRational) x).abs().isLT(F.C1)
          || x.isZero()) {
        return F.NIL;
      }
      // Sum(x^n/n) over the n == p0 mod q, n >= p0
      final long p0 = (p - 1) % q + 1;
      final IASTAppendable sum = F.PlusAlloc(q * 2);
      // the arguments of the logarithms with the same coefficient
      final Map<IExpr, IExpr> logarithms = new LinkedHashMap<>();
      for (int i = 0; i <= q / 2; i++) {
        // the roots E^(I*t) and E^(-I*t) together
        final IExpr weight = F.QQ(i == 0 || 2 * i == q ? 1 : 2, q);
        final IExpr t = F.Times(F.QQ(2L * i, q), S.Pi);
        final IExpr cosine = F.Cos(t);
        final IExpr sine = F.Sin(t);
        final IExpr turned = F.Times(F.ZZ(p0), t);
        final IExpr coefficient = engine.evaluate(F.Times(F.C1D2, weight, F.Cos(turned)));
        final IExpr argument = F.Plus(F.C1, F.Times(F.CN2, x, cosine), F.Sqr(x));
        // -c*Log(a) == c*Log(1/a)
        final boolean positive = coefficient.isPositiveResult();
        logarithms.merge(positive ? coefficient : engine.evaluate(F.Negate(coefficient)),
            positive ? F.Power(argument, F.CN1) : argument, F::Times);
        sum.append(F.Times(weight, F.Sin(turned),
            F.ArcTan(F.Divide(F.Times(x, sine), F.Subtract(F.C1, F.Times(x, cosine))))));
      }
      logarithms.forEach(
          (coefficient, argument) -> sum.append(F.Times(coefficient, F.Log(argument))));
      for (long n = p0; n < p; n += q) {
        sum.append(F.Times(F.QQ(-1, n), F.Power(x, F.ZZ(n))));
      }
      return F.Expand(F.Times(cw[0], F.Power(x, F.ZZ(-j)), sum));
    }
    return F.NIL;
  }

  /**
   * <code>{r, p}</code> for a term <code>r*p/Binomial(2*k, k)</code>, where <code>p</code> has the
   * powers with a constant base, or <code>null</code>.
   */
  private IExpr[] centralBinomialFactors() {
    final IExpr rest = without(F.Power(F.Binomial(F.Times(F.C2, k), k), F.CN1));
    if (rest.isNIL()) {
      return null;
    }
    final IASTAppendable powers = F.TimesAlloc(4);
    final IASTAppendable others = F.TimesAlloc(4);
    for (IExpr factor : rest.isTimes() ? (IAST) rest : F.List(rest)) {
      (factor.isPower() && factor.base().isFree(k, true) ? powers : others).append(factor);
    }
    return new IExpr[] {others.oneIdentity1(), powers.oneIdentity1()};
  }

  /**
   * <code>Sum(p(k)*w^k/Binomial(2*k, k))</code> with a polynomial <code>p</code>: the operator
   * <code>w*d/dw</code> applied to the series for <code>p == 1</code>.
   */
  private @AllowNIL IExpr centralBinomialSeries(int start) {
    final IExpr[] factors = centralBinomialFactors();
    if (factors == null) {
      return F.NIL;
    }
    final IExpr polynomial = factors[0];
    if (polynomial.isFree(k, true) || !polynomial.isPolynomial(k)) {
      return F.NIL;
    }
    final IExpr coefficients = engine.evaluate(F.CoefficientList(polynomial, k));
    final IExpr[] cw = geometric(factors[1]);
    if (cw == null || !coefficients.isList() || coefficients.argSize() > 7
        || !cw[1].isRational() || !((IRational) cw[1]).abs().isLT(F.C4)) {
      return F.NIL;
    }
    final boolean negative = cw[1].isNegative();
    final ISymbol z = F.Dummy("z");
    final IExpr s = negative ? F.Plus(F.C4, z) : F.Subtract(F.C4, z);
    final IExpr root = F.Sqrt(z);
    // 4/(4-z)+4*Sqrt(z)*ArcSin(Sqrt(z)/2)/(4-z)^(3/2) with z == w, or ArcSinh with z == -w
    IExpr series = F.Plus(F.Divide(F.C4, s),
        F.Times(F.ZZ(negative ? -4 : 4), root, F.Power(s, F.QQ(-3, 2)),
            negative ? F.ArcSinh(F.Times(F.C1D2, root)) : F.ArcSin(F.Times(F.C1D2, root))));
    final IASTAppendable sum = F.PlusAlloc(coefficients.argSize());
    for (int i = 1; i <= coefficients.argSize(); i++) {
      if (i > 1) {
        series = engine.evaluate(F.Times(z, F.D(series, z)));
      }
      sum.append(F.Times(((IAST) coefficients).get(i), series));
    }
    final IExpr value =
        engine.evaluate(F.Expand(F.subst(sum, z, negative ? F.Negate(cw[1]) : cw[1])));
    return withStart(F.Times(cw[0], value), 0, start);
  }

  /**
   * Whether the series of <code>r(k)*w^k/Binomial(2*k, k)</code> diverges for a rational function
   * <code>r</code> of degree <code>d</code>: the terms grow like <code>k^(d+1/2)*(w/4)^k</code>.
   */
  static boolean isDivergentCentralBinomial(IExpr term, ISymbol k, EvalEngine engine) {
    final SumStructured series = new SumStructured(term, k, engine);
    final IExpr[] factors = series.centralBinomialFactors();
    if (factors == null) {
      return false;
    }
    final IExpr[] cw = series.geometric(factors[1]);
    if (cw == null || !cw[1].isRational() || ((IRational) cw[1]).abs().isLT(F.C4)) {
      return false;
    }
    final IExpr together = engine.evaluate(F.Together(factors[0]));
    final IExpr numerator = engine.evaluate(F.Numerator(together));
    final IExpr denominator = engine.evaluate(F.Denominator(together));
    if (together.isZero() || !numerator.isPolynomial(k) || !denominator.isPolynomial(k)) {
      return false;
    }
    if (!cw[1].equals(F.C4) && !cw[1].equals(F.CN4)) {
      return true;
    }
    final int p = engine.evaluate(F.Exponent(numerator, k)).toIntDefault();
    final int q = engine.evaluate(F.Exponent(denominator, k)).toIntDefault();
    return F.isPresent(p) && F.isPresent(q) && p - q >= (cw[1].isNegative() ? 0 : -1);
  }

  /**
   * <code>Sum(HarmonicNumber(k, s)/k^s)</code>, <code>Sum(HarmonicNumber(k-1, s)/k^s)</code> by the
   * symmetry of the double sum, and <code>Sum(HarmonicNumber(k)/(k*(k+m)))</code>.
   */
  private @AllowNIL IExpr harmonicSeries(int start) {
    for (IExpr factor : term.isTimes() ? (IAST) term : F.List(term)) {
      if (!factor.isAST(S.HarmonicNumber) || start < 1) {
        continue;
      }
      final IExpr rest = without(factor);
      final IExpr shift = engine.evaluate(F.Subtract(factor.first(), k));
      if (factor.argSize() == 2) {
        final IExpr s = factor.second();
        final IExpr c = engine.evaluate(F.Times(rest, F.Power(k, s)));
        if (!s.isFree(k, true) || !c.isFree(k, true)
            || (s.isNumericFunction(true) && !engine.evalTrue(F.Greater(s, F.C1)))
            || !(shift.isZero() || shift.isMinusOne())) {
          return F.NIL;
        }
        // Zeta(s)^2 has the pairs m<k, m>k and m==k
        return withStart(
            F.Times(F.C1D2, c, F.Plus(F.Sqr(F.Zeta(s)),
                F.Times(shift.isZero() ? F.C1 : F.CN1, F.Zeta(F.Times(F.C2, s))))),
            1, start);
      }
      if (factor.argSize() == 1 && shift.isZero()) {
        final IExpr quotient =
            engine.evaluate(F.Together(F.Power(F.Times(rest, k), F.CN1)));
        final IExpr[] linear = linear(quotient);
        if (linear == null || linear[1].isZero()) {
          return F.NIL;
        }
        // rest == 1/(linear[1]*k*(k+m))
        final int m = engine.evaluate(F.Divide(linear[0], linear[1])).toIntDefault();
        if (m < 1 || m > MAX_HEAD) {
          return F.NIL;
        }
        final IASTAppendable sum = F.PlusAlloc(m);
        sum.append(F.Zeta(F.C2));
        for (int i = 1; i < m; i++) {
          sum.append(F.Times(F.QQ(1, i), F.HarmonicNumber(F.ZZ(i))));
        }
        return F.Together(
            withStart(F.Times(F.Power(F.Times(linear[1], F.ZZ(m)), F.CN1), sum), 1, start));
      }
    }
    return F.NIL;
  }

  /** The largest exponent <code>s</code> in {@link #lemniscaticSeries(int)}. */
  private static final int MAX_EISENSTEIN_EXPONENT = 99;

  /**
   * <code>Sum(c*k^s/(E^(2*Pi*k)-1))</code> for an odd <code>s</code>. The series is
   * <code>(1-e)*BernoulliB(s+1)/(2*(s+1))</code> with the normalized Eisenstein series <code>e</code>
   * of the weight <code>s+1</code> at <code>I</code>, which is <code>3/Pi</code> for the weight
   * <code>2</code>, <code>0</code> if <code>4</code> doesn't divide the weight, and a rational
   * multiple of a power of <code>3*Gamma(1/4)^8/(2*Pi)^6</code> otherwise.
   */
  private @AllowNIL IExpr lemniscaticSeries(int start) {
    int s = 0;
    boolean found = false;
    final IASTAppendable constant = F.TimesAlloc(3);
    for (IExpr factor : term.isTimes() ? (IAST) term : F.List(term)) {
      if (factor.isFree(k, true)) {
        constant.append(factor);
      } else if (factor.equals(k)) {
        s = 1;
      } else if (factor.isPower() && factor.base().equals(k)) {
        s = factor.exponent().toIntDefault();
      } else if (!found && factor.isPower() && factor.exponent().isMinusOne()
          && engine.evaluate(F.Plus(factor.base(), F.C1, F.Negate(F.Exp(F.Times(F.C2, S.Pi, k)))))
              .isZero()) {
        found = true;
      } else {
        return F.NIL;
      }
    }
    if (!found || start < 1 || s < 1 || s % 2 == 0 || s > MAX_EISENSTEIN_EXPONENT) {
      return F.NIL;
    }
    final int weight = s + 1;
    final IExpr eisenstein;
    if (weight == 2) {
      eisenstein = F.Divide(F.C3, S.Pi);
    } else if (weight % 4 != 0) {
      eisenstein = F.C0;
    } else {
      final IExpr e4 = F.Times(F.C3, F.Power(F.Gamma(F.C1D4), F.C8),
          F.Power(F.Times(F.C2, S.Pi), F.ZZ(-6)));
      eisenstein = F.Times(eisensteinRatio(weight / 4), F.Power(e4, F.ZZ(weight / 4)));
    }
    // the terms before the start have the constant already
    return withStart(F.Expand(F.Times(constant, F.BernoulliB(F.ZZ(weight)),
        F.QQ(1, 2L * weight), F.Subtract(F.C1, eisenstein))), 1, start);
  }

  /** The largest exponent <code>s</code> in {@link #hyperbolicZetaSeries(int)}. */
  private static final int MAX_ZETA_EXPONENT = 99;

  /**
   * <code>Sum(1/(k^s*(E^(2*Pi*k)-1)))</code>, <code>Sum(Coth(Pi*k)/k^s)</code> and
   * <code>Sum((-1)^k*Csch(Pi*k)/k^s)</code> for <code>s == 3, 7, 11, ...</code>: by the formula of
   * Ramanujan for <code>Zeta(s)</code> at the fixed point <code>Pi</code>
   * <code>Sum(Coth(Pi*k)/k^s)</code> is <code>(2*Pi)^s/2</code> times the sum of
   * <code>(-1)^(j+1)*BernoulliB(2*j)*BernoulliB(s+1-2*j)/((2*j)!*(s+1-2*j)!)</code>. For the
   * alternating series the Bernoulli numbers are replaced by <code>BernoulliB(j, 1/2)</code>.
   */
  private @AllowNIL IExpr hyperbolicZetaSeries(int start) {
    int s = 0;
    // 0: 1/(E^(2*Pi*k)-1), 1: Coth, 2: Csch
    int kind = -1;
    boolean alternating = false;
    final IASTAppendable constant = F.TimesAlloc(3);
    for (IExpr factor : term.isTimes() ? (IAST) term : F.List(term)) {
      if (factor.isFree(k, true)) {
        constant.append(factor);
      } else if (factor.isPower() && factor.base().equals(k)) {
        s = -factor.exponent().toIntDefault();
      } else if (factor.isPower() && factor.base().isMinusOne() && factor.exponent().equals(k)) {
        alternating = true;
      } else if (kind < 0 && (factor.isAST(S.Coth, 2) || factor.isAST(S.Csch, 2))
          && engine.evaluate(F.Subtract(factor.first(), F.Times(S.Pi, k))).isZero()) {
        kind = factor.isAST(S.Coth, 2) ? 1 : 2;
      } else if (kind < 0 && factor.isPower() && factor.exponent().isMinusOne()
          && engine.evaluate(F.Plus(factor.base(), F.C1, F.Negate(F.Exp(F.Times(F.C2, S.Pi, k)))))
              .isZero()) {
        kind = 0;
      } else {
        return F.NIL;
      }
    }
    if (kind < 0 || start < 1 || s < 3 || s % 4 != 3 || s > MAX_ZETA_EXPONENT
        || alternating != (kind == 2)) {
      return F.NIL;
    }
    final IASTAppendable sum = F.PlusAlloc((s + 3) / 2);
    for (int j = 0; j <= s + 1; j += 2) {
      final IExpr even = F.ZZ(j);
      final IExpr other = F.ZZ(s + 1 - j);
      sum.append(F.Times(F.ZZ(j % 4 == 0 ? -1 : 1), bernoulli(even, alternating),
          bernoulli(other, alternating), F.Power(F.Factorial(even), F.CN1),
          F.Power(F.Factorial(other), F.CN1)));
    }
    final IExpr value =
        F.Times(F.C1D2, engine.evaluate(sum), F.Power(F.Times(F.C2, S.Pi), F.ZZ(s)));
    // Coth(Pi*k) == 1+2/(E^(2*Pi*k)-1)
    final IExpr series =
        kind == 0 ? F.Times(F.C1D2, F.Subtract(value, F.Zeta(F.ZZ(s)))) : value;
    return withStart(F.Expand(F.Times(constant, series)), 1, start);
  }

  private static IExpr bernoulli(IExpr n, boolean half) {
    return half ? F.BernoulliB(n, F.C1D2) : F.BernoulliB(n);
  }

  /**
   * <code>Sum(1/(k*(b^k-1)))</code> and <code>Sum(Log(1-q^k))</code>: with <code>q == 1/b</code> the
   * first one is the second one with the other sign, and that is
   * <code>Log(QPochhammer(q, q))</code>.
   */
  private @AllowNIL IExpr logarithmOfProduct(int start) {
    if (start < 1) {
      return F.NIL;
    }
    IExpr q = F.NIL;
    boolean reciprocal = false;
    boolean logarithm = false;
    final IASTAppendable constant = F.TimesAlloc(3);
    for (IExpr factor : term.isTimes() ? (IAST) term : F.List(term)) {
      if (factor.isFree(k, true)) {
        constant.append(factor);
      } else if (!reciprocal && factor.isPower() && factor.base().equals(k)
          && factor.exponent().isMinusOne()) {
        reciprocal = true;
      } else if (q.isNIL() && factor.isPower() && factor.exponent().isMinusOne()
          && factor.base().isPlus2() && factor.base().first().isMinusOne()) {
        final IExpr base = baseOfPower(factor.base().second());
        if (base.isNIL()) {
          return F.NIL;
        }
        q = engine.evaluate(F.Power(base, F.CN1));
      } else if (q.isNIL() && factor.isLog() && factor.first().isPlus2()
          && factor.first().first().isOne()) {
        q = baseOfPower(engine.evaluate(F.Negate(factor.first().second())));
        logarithm = true;
      } else {
        return F.NIL;
      }
    }
    if (q.isNIL() || reciprocal == logarithm || !q.isNumericFunction(true) || !q.isRealResult()
        || q.isZero() || !engine.evalTrue(F.Less(F.Abs(q), F.C1))) {
      return F.NIL;
    }
    final IExpr product = F.Log(F.binaryAST2(S.QPochhammer, q, q));
    return withStart(F.Times(constant, logarithm ? product : F.Negate(product)), 1, start);
  }

  /** <code>b</code> with <code>power == b^k</code>, for a number <code>b</code>. */
  private @AllowNIL IExpr baseOfPower(IExpr power) {
    if (!power.isPower() || !power.base().isFree(k, true)) {
      return F.NIL;
    }
    final IExpr exponent = engine.evaluate(F.Divide(power.exponent(), k));
    return exponent.isFree(k, true) ? engine.evaluate(F.Power(power.base(), exponent)) : F.NIL;
  }

  /**
   * The rational number <code>r</code> with <code>E(4*n) == r*E(4)^n</code> for the normalized
   * Eisenstein series at <code>I</code>, from the recurrence
   * <code>(2*m+1)*(m-3)*c(m) == 3*Sum(c(i)*c(m-i), {i, 2, m-2})</code> of the Laurent coefficients of
   * the Weierstrass function, where <code>c(m)</code> is a multiple of <code>E(2*m)</code>.
   */
  private IExpr eisensteinRatio(int n) {
    final IRational[] c = new IRational[n + 1];
    // c(2) without the powers of Pi, for E(4) == 1
    c[1] = F.QQ(1, 15);
    for (int i = 2; i <= n; i++) {
      IRational sum = F.C0;
      for (int j = 1; j < i; j++) {
        sum = sum.add(c[j].multiply(c[i - j]));
      }
      c[i] = sum.multiply(F.QQ(3, (4L * i + 1) * (2L * i - 3)));
    }
    // c(2*n) == (4*n-1)*2*Zeta(4*n)*E(4*n)
    return F.Divide(F.Times(c[n], F.Power(S.Pi, F.ZZ(4 * n))),
        F.Times(F.ZZ(2 * (4 * n - 1)), F.Zeta(F.ZZ(4 * n))));
  }

  /**
   * The series of a term in which the index occurs in <code>Mod(u, m)</code>, <code>Floor(u)</code>,
   * <code>Ceiling(u)</code> or in a function of the residue class of <code>u</code>, see
   * {@link #residuePeriod}, with a linear <code>u</code>: for the indices of one residue class
   * these are integers and linear functions of the new index.
   */
  private @AllowNIL IExpr periodicSeries(IInteger from) {
    final ISymbol j = F.Dummy("j");
    final IAST classes = residueClasses(from, j, true);
    if (classes.isNIL()) {
      return F.NIL;
    }
    final IAST range = F.List(j, F.C0, F.CInfinity);
    final IExpr together =
        engine.evalQuiet(F.Sum(engine.evaluate(F.Together(classes)), range));
    if (isClosed(together)) {
      return shorter(together);
    }
    final IASTAppendable result = F.PlusAlloc(classes.argSize());
    for (IExpr summand : classes) {
      final IExpr sum = engine.evalQuiet(F.Sum(summand, range));
      if (!isClosed(sum)) {
        return F.NIL;
      }
      result.append(sum);
    }
    return shorter(result);
  }

  /** The largest period of a term whose numerical sum is one over the periods. */
  private static final int MAX_NUMERICAL_PERIOD = 200;

  /**
   * The terms of one period as a sum in the number <code>j</code> of the period, a smooth function
   * of <code>j</code>: the numerical sum of a term as in {@link #periodicSeries(IInteger)}.
   *
   * @return {@link F#NIL} if <code>term</code> has no such function of <code>k</code>, and
   *         <code>Indeterminate</code> if the terms don't tend to <code>0</code>
   */
  static @AllowNIL IExpr periodSum(IExpr term, ISymbol k, IInteger from, ISymbol j,
      EvalEngine engine) {
    if (term.isFree(x -> isPeriodic(x) && !x.isFree(k, true), false)) {
      return F.NIL;
    }
    final SumStructured series = new SumStructured(term, k, engine);
    series.maxPeriod = MAX_NUMERICAL_PERIOD;
    final IExpr terms = TimeLimits.callOrNil(engine, () -> series.residueClasses(from, j, false),
        MachineProfile.millis(PERIODIC_MILLIS));
    return series.isDivergent ? S.Indeterminate : terms;
  }

  /** Whether {@link #residueClasses} found terms which don't tend to <code>0</code>. */
  private boolean isDivergent = false;

  /** The largest period of the terms. */
  private int maxPeriod = MAX_PERIOD;

  /**
   * The sum of the terms for <code>k == m*j+r</code> with the period <code>m</code>, one for each
   * residue class <code>r</code>.
   *
   * @param allLimits whether the terms of each class are tested to tend to <code>0</code>, else only
   *        those of the first class with a term
   */
  private @AllowNIL IAST residueClasses(IInteger from, ISymbol j, boolean allLimits) {
    final long[] period = {1L};
    final boolean[] unknown = {false};
    final boolean[] found = {false};
    term.has(x -> {
      if (isPeriodic(x) && !x.isFree(k, true)) {
        found[0] = true;
        final long residues = residuePeriod(x);
        if (residues != 0L) {
          if (residues < 0L || residues > maxPeriod || from.isNegative()) {
            unknown[0] = true;
            return true;
          }
          period[0] = period[0] / gcd(period[0], residues) * residues;
          return false;
        }
        final IExpr[] linear = linear(x.first());
        if (linear == null || !linear[0].isRational() || !linear[1].isRational()) {
          unknown[0] = true;
          return true;
        }
        IExpr slope = linear[1];
        if (x.isAST(S.Mod)) {
          if (!x.second().isRational() || x.second().isZero()) {
            unknown[0] = true;
            return true;
          }
          slope = engine.evaluate(F.Divide(slope, x.second()));
        }
        final long denominator = ((IRational) slope).denominator().toLongDefault();
        if (F.isNotPresent(denominator) || denominator > maxPeriod) {
          unknown[0] = true;
          return true;
        }
        period[0] = period[0] / gcd(period[0], denominator) * denominator;
      }
      return false;
    }, false);
    if (!found[0] || unknown[0] || period[0] > maxPeriod) {
      return F.NIL;
    }
    final int m = (int) period[0];
    boolean isTested = false;
    final IASTAppendable classes = F.PlusAlloc(m);
    for (int r = 0; r < m; r++) {
      // k == m*j + first
      final IInteger first = from.add(F.ZZ(r));
      final IExpr index = F.Plus(F.Times(F.ZZ(m), j), first);
      final IExpr values = F.subst(term, x -> {
        if (!isPeriodic(x) || x.isFree(k, true)) {
          return F.NIL;
        }
        final IExpr value = engine.evaluate(F.xreplace(x, k, first));
        if (x.isAST(S.Mod) || residuePeriod(x) != 0L) {
          return value;
        }
        final IExpr slope = linear(x.first())[1];
        return engine.evaluate(F.Plus(F.Times(slope, F.ZZ(m), j), value));
      });
      final IExpr summand = engine.evaluate(F.xreplace(values, k, index));
      if (!summand.isZero() && (allLimits || !isTested)) {
        isTested = true;
        // the sum over the periods may converge without the series
        final IExpr size = F.subst(summand, x -> {
          if (!x.isPower() || x.isFree(j, true)) {
            return F.NIL;
          }
          if (x.base().isMinusOne()) {
            return F.C1;
          }
          return vanishesForSomeParameter(x, j) ? F.C0 : F.NIL;
        });
        final IExpr limit = engine.evalQuiet(F.Limit(size, F.Rule(j, F.CInfinity)));
        if (!limit.isZero()) {
          isDivergent = limit.isNumericFunction(true) || limit.isDirectedInfinity();
          return F.NIL;
        }
      }
      classes.append(summand);
    }
    return classes;
  }

  /**
   * Whether the power tends to <code>0</code> for <code>j -> Infinity</code> and some values of its
   * parameters: <code>x^(2*j)</code> or <code>1/j^s</code>. The value of a series with such powers is
   * its generating function.
   */
  private static boolean vanishesForSomeParameter(IExpr power, ISymbol j) {
    final IExpr base = power.base();
    final IExpr exponent = power.exponent();
    if (base.isFree(j, true)) {
      return exponent.isPolynomial(j) && !power.isNumericFunction(j);
    }
    return exponent.isFree(j, true) && !exponent.isNumericFunction(true);
  }

  /**
   * <code>{a0, a1}</code> with <code>expr == a0+a1*k</code>, or <code>null</code>.
   */
  private IExpr[] linear(IExpr expr) {
    return engine.evaluate(F.Expand(expr)).linear(k);
  }

  /**
   * The shortest form of a sum: as one fraction, or with <code>PolyGamma(n, x)</code> of rational
   * numbers <code>0 &lt; x &lt;= 1</code>, which often have a value.
   */
  private IExpr shorter(IExpr sum) {
    final IExpr value = engine.evaluate(sum);
    final IExpr reduced = F.subst(value, x -> {
      if (!x.isAST(S.PolyGamma, 3) || !x.first().isInteger() || !x.first().isNonNegativeResult()
          || !x.second().isRational()) {
        return F.NIL;
      }
      final IExpr n = x.first();
      final IASTAppendable result = F.PlusAlloc(4);
      IRational z = (IRational) x.second();
      while (z.isGT(F.C1) && result.argSize() < MAX_HEAD) {
        // PolyGamma(n, z+1) == PolyGamma(n, z)+(-1)^n*n!/z^(n+1)
        z = z.subtract(F.C1);
        result.append(F.Times(F.Power(F.CN1, n), F.Factorial(n),
            F.Power(z, F.Subtract(F.CN1, n))));
      }
      result.append(F.PolyGamma(n, z));
      return result;
    });
    IExpr shortest = value;
    for (IExpr form : new IExpr[] {F.Together(value), F.Expand(F.FunctionExpand(reduced)),
        F.Together(F.Expand(reduced)), F.Expand(F.FunctionExpand(F.Expand(reduced)))}) {
      final IExpr other = engine.evaluate(form);
      if (other.leafCount() < shortest.leafCount()) {
        shortest = other;
      }
    }
    return shortest;
  }

  private static boolean isPeriodic(IExpr x) {
    return x.isAST(S.Mod, 3) || x.isAST(S.Floor, 2) || x.isAST(S.Ceiling, 2)
        || x.isAST(S.KroneckerSymbol, 3) || x.isAST(S.JacobiSymbol, 3) || x.isAST(S.GCD, 3)
        || x.isAST(S.DirichletCharacter, 4);
  }

  /**
   * The period of a function of the residue class of an integer <code>u == a*k+b</code>:
   * <code>KroneckerSymbol</code> and <code>JacobiSymbol</code> with an integer as the other
   * argument, <code>GCD(u, m)</code> and <code>DirichletCharacter(m, j, u)</code>. The second
   * argument of <code>JacobiSymbol</code> has to be odd.
   *
   * @return <code>0</code> for another function, <code>-1</code> if the period isn't known
   */
  private long residuePeriod(IExpr x) {
    final boolean symbol = x.isAST(S.KroneckerSymbol, 3) || x.isAST(S.JacobiSymbol, 3);
    if (!symbol && !x.isAST(S.GCD, 3) && !x.isAST(S.DirichletCharacter, 4)) {
      return 0L;
    }
    final IAST function = (IAST) x;
    final boolean character = x.isAST(S.DirichletCharacter, 4);
    final int position = character ? 3 : function.arg1().isFree(k, true) ? 2 : 1;
    final IExpr other = character ? function.arg1() : function.get(3 - position);
    final IExpr[] linear = linear(function.get(position));
    if (linear == null || !linear[0].isInteger() || !linear[1].isInteger()
        || !linear[0].isNonNegativeResult() || !linear[1].isPositive() || !other.isInteger()
        || character && !function.arg2().isInteger()) {
      return -1L;
    }
    final long m = other.toLongDefault();
    if (F.isNotPresent(m) || m == 0L || Math.abs(m) > maxPeriod || !symbol && m < 0L) {
      return -1L;
    }
    if (!symbol) {
      return m;
    }
    if (position == 1) {
      // (u/m) for a positive m: the factors (u/2) have the period 8
      return m < 0L || (m & 1L) == 0L && x.isAST(S.JacobiSymbol) ? -1L
          : (m & 3L) == 2L ? 4L * m : m;
    }
    final IInteger a = (IInteger) linear[1];
    final IInteger b = (IInteger) linear[0];
    if (x.isAST(S.JacobiSymbol) && (b.isEven() || a.isOdd())) {
      return -1L;
    }
    final long residue = Math.floorMod(m, 4L);
    if (residue == 3L) {
      // (m/2^e*v) == (m/2)^e*(m/v) with a period in the odd v only: the power of 2 in b+a*k has to
      // be the same one for all k
      if (b.isZero() || b.toBigNumerator().getLowestSetBit() >= a.toBigNumerator()
          .getLowestSetBit()) {
        return -1L;
      }
    }
    return residue <= 1L ? Math.abs(m) : 4L * Math.abs(m);
  }

  private static boolean isClosed(IExpr sum) {
    return sum.isFreeAST(S.Sum)
        && !sum.has(x -> x.isDirectedInfinity() || x.isIndeterminate(), true);
  }

  private static long gcd(long a, long b) {
    return b == 0L ? a : gcd(b, a % b);
  }
}
