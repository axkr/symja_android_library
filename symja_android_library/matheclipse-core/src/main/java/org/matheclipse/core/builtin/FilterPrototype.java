package org.matheclipse.core.builtin;

import org.apfloat.Apfloat;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.numerics.functions.WorkingPrecision;
import org.matheclipse.external.apfloat.ApfloatEllipticFilterMath;

/**
 * A normalized analog lowpass filter
 * <code>H(s) = H(0)*Product(1 + s^2/z(k)^2)/Product(1 + s/u(k))</code> with the negated poles
 * <code>u(k)</code> and the zeros <code>+-I*z(k)</code>, and the models which the frequency
 * transformations make of it.
 *
 * <p>
 * All values are exact expressions or, with a working precision, numbers.
 */
final class FilterPrototype {

  /** The families of filters. */
  enum Family {
    BUTTERWORTH, CHEBYSHEV1, CHEBYSHEV2, ELLIPTIC, BESSEL
  }

  /** The digits which numbers are computed with if the result has machine precision. */
  private static final long MACHINE_WORKING_DIGITS = 25L;

  /** The largest order of an exact Bessel filter whose cutoff is written with radicals. */
  private static final int MAX_RADICAL_ORDER = 4;

  /**
   * The precision of the results: <code>-1</code> for exact values, <code>0</code> for machine
   * numbers, otherwise a number of digits.
   */
  private final long precision;
  private final EvalEngine engine;

  /** the negated poles */
  private IExpr[] u;
  /** the squares of the zeros on the imaginary axis, one for each pair */
  private IExpr[] zSquared;
  /** <code>H(0)</code> */
  private IExpr dcGain = F.C1;
  /** <code>H(0)*Product(u(k))/Product(z(k)^2)</code>, the quotient of the leading coefficients */
  private IExpr leading = F.C1;

  /** the coefficients of the Bessel polynomial, by ascending powers, or <code>null</code> */
  private IExpr[] bessel;

  private FilterPrototype(long precision, EvalEngine engine) {
    this.precision = precision;
    this.engine = engine;
  }

  /** An intermediate value, a number with some guard digits if the result is numeric. */
  private IExpr intermediate(IExpr expr) {
    return precision < 0 ? engine.evaluate(expr)
        : engine.evaluate(F.N(expr,
            F.ZZ(precision == 0 ? MACHINE_WORKING_DIGITS : precision + 10)));
  }

  /** The value in the precision of the result. */
  private IExpr result(IExpr expr) {
    if (precision < 0) {
      return engine.evaluate(expr);
    }
    if (precision > 0) {
      return engine.evaluate(F.N(expr, F.ZZ(precision)));
    }
    final Complex value = expr.evalfc();
    return value.getImaginary() == 0.0 ? F.num(value.getReal())
        : F.complexNum(value.getReal(), value.getImaginary());
  }

  private IExpr[] results(IExpr[] values) {
    IExpr[] results = new IExpr[values.length];
    for (int i = 0; i < values.length; i++) {
      results[i] = result(values[i]);
    }
    return results;
  }

  /**
   * The filter of the order <code>n</code>.
   *
   * @param passRatio <code>1/H^2 - 1</code> at the end of the passband; used for the Chebyshev
   * filters
   *        of the first kind and the elliptic filters
   * @param stopRatio <code>1/H^2 - 1</code> of the ripples in the stopband; used for the Chebyshev
   *        filters of the second kind and the elliptic filters
   * @param unitPassband whether the passband of a Chebyshev filter of the second kind ends at
   *        <code>1</code>, where <code>1/H^2 - 1</code> is <code>passRatio</code>, instead of the
   *        stopband beginning there
   * @param precision <code>-1</code> for exact values, <code>0</code> for machine numbers,
   * otherwise a
   *        number of digits
   * @return <code>null</code> if there is no such filter
   */
  static FilterPrototype of(Family family, int n, IExpr passRatio, IExpr stopRatio,
      boolean unitPassband, long precision, EvalEngine engine) {
    FilterPrototype prototype = new FilterPrototype(precision, engine);
    switch (family) {
      case BUTTERWORTH:
        prototype.butterworth(n);
        break;
      case CHEBYSHEV1:
        prototype.chebyshev1(n, passRatio);
        break;
      case CHEBYSHEV2:
        prototype.chebyshev2(n, passRatio, stopRatio, unitPassband);
        break;
      case ELLIPTIC:
        prototype.elliptic(n, passRatio, stopRatio);
        break;
      default:
        if (!prototype.bessel(n)) {
          return null;
        }
        return prototype;
    }
    prototype.u = prototype.results(prototype.u);
    prototype.zSquared = prototype.results(prototype.zSquared);
    prototype.dcGain = prototype.result(prototype.dcGain);
    prototype.leading = prototype.result(prototype.leading);
    return prototype;
  }

  /** The poles are on the unit circle: <code>u(k) = -Exp(I*Pi*(2*k+n-1)/(2*n))</code>. */
  private void butterworth(int n) {
    u = new IExpr[n];
    zSquared = new IExpr[0];
    for (int k = 1; k <= n; k++) {
      u[k - 1] = engine.evaluate(F.ComplexExpand(
          F.Negate(F.Exp(F.Times(F.CI, S.Pi, F.QQ(2 * k + n - 1, 2 * n))))));
    }
  }

  /** The angles <code>Pi*(2*k-n-1)/(2*n)</code>, <code>k = 1..n</code>, of the poles. */
  private static IExpr angle(int n, int k) {
    return F.Times(S.Pi, F.QQ(2 * k - n - 1, 2 * n));
  }

  /** <code>Sinh(mu)*Cos(t) + I*Cosh(mu)*Sin(t)</code> for the angles <code>t</code>. */
  private IExpr[] ellipse(int n, IExpr mu) {
    final IExpr sinh = intermediate(F.Sinh(mu));
    final IExpr cosh = intermediate(F.Cosh(mu));
    IExpr[] points = new IExpr[n];
    for (int k = 1; k <= n; k++) {
      points[k - 1] = intermediate(F.Plus(F.Times(sinh, F.Cos(angle(n, k))),
          F.Times(F.CI, cosh, F.Sin(angle(n, k)))));
    }
    return points;
  }

  private void chebyshev1(int n, IExpr passRatio) {
    final IExpr inverse = F.Power(passRatio, F.CN1D2);
    u = ellipse(n, F.Times(F.QQ(1, n), F.ArcSinh(inverse)));
    zSquared = new IExpr[0];
    dcGain = evenOrderGain(n, passRatio);
    leading = intermediate(F.Times(inverse, F.Power(F.C2, F.ZZ(1 - n))));
  }

  /** The gain at the frequency <code>0</code> of filters with ripples in the passband. */
  private IExpr evenOrderGain(int n, IExpr passRatio) {
    return n % 2 == 0 ? intermediate(F.Power(F.Plus(F.C1, passRatio), F.CN1D2)) : F.C1;
  }

  private void chebyshev2(int n, IExpr passRatio, IExpr stopRatio, boolean unitPassband) {
    final IExpr root = F.Sqrt(stopRatio);
    // the beginning of the stopband
    final IExpr edge = unitPassband
        ? intermediate(F.Cosh(F.Times(F.QQ(1, n),
            F.ArcCosh(F.Sqrt(F.Divide(stopRatio, passRatio))))))
        : F.C1;
    IExpr[] points = ellipse(n, F.Times(F.QQ(1, n), F.ArcSinh(root)));
    u = new IExpr[n];
    for (int k = 0; k < n; k++) {
      u[k] = intermediate(F.Divide(edge, points[k]));
    }
    zSquared = new IExpr[n / 2];
    for (int k = 1; k <= n / 2; k++) {
      zSquared[k - 1] = intermediate(
          F.Times(F.Sqr(edge), F.Power(F.Cos(F.Times(S.Pi, F.QQ(2 * k - 1, 2 * n))), F.CN2)));
    }
    leading = intermediate(n % 2 == 0 ? F.Power(F.Plus(F.C1, stopRatio), F.CN1D2)
        : F.Times(F.ZZ(n), edge, F.Power(root, F.CN1)));
  }

  private void elliptic(int n, IExpr passRatio, IExpr stopRatio) {
    dcGain = evenOrderGain(n, passRatio);
    if (n == 1) {
      // there is no zero, as for a Chebyshev filter
      u = new IExpr[] {intermediate(F.Power(passRatio, F.CN1D2))};
      zSquared = new IExpr[0];
      leading = u[0];
      return;
    }
    if (precision >= 0) {
      ellipticNumbers(n, passRatio, stopRatio);
      return;
    }
    final IExpr m1 = intermediate(F.Divide(passRatio, stopRatio));
    // the degree equation n*K(1-m)/K(m) == K(1-m1)/K(m1)
    final IExpr m =
        intermediate(F.unaryAST1(S.InverseEllipticNomeQ,
            F.Power(F.EllipticNomeQ(m1), F.QQ(1, n))));
    final IExpr period = intermediate(F.EllipticK(m));
    final IExpr complement = intermediate(F.Subtract(F.C1, m));
    final IExpr v = intermediate(F.Times(period, F.Power(F.Times(F.ZZ(n), F.EllipticK(m1)), F.CN1),
        F.EllipticF(F.ArcTan(F.Power(passRatio, F.CN1D2)), F.Subtract(F.C1, m1))));
    final IExpr snV = intermediate(F.JacobiSN(v, complement));
    final IExpr cnV = intermediate(F.JacobiCN(v, complement));
    final IExpr dnV = intermediate(F.JacobiDN(v, complement));
    u = new IExpr[n];
    zSquared = new IExpr[n / 2];
    IASTAppendable product = F.TimesAlloc(n + 1);
    int index = 0;
    for (int j = 1 - n % 2; j < n; j += 2) {
      engine.checkTimeLimit();
      final IExpr w = F.Times(F.QQ(j, n), period);
      final IExpr sn = j == 0 ? F.C0 : intermediate(F.JacobiSN(w, m));
      final IExpr cn = j == 0 ? F.C1 : intermediate(F.JacobiCN(w, m));
      final IExpr dn = j == 0 ? F.C1 : intermediate(F.JacobiDN(w, m));
      final IExpr denominator = F.Subtract(F.C1, F.Sqr(F.Times(dn, snV)));
      final IExpr re = intermediate(F.Divide(F.Times(cn, dn, snV, cnV), denominator));
      if (j == 0) {
        u[index++] = re;
        product.append(re);
        continue;
      }
      final IExpr im = intermediate(F.Divide(F.Times(sn, dnV), denominator));
      u[index++] = intermediate(F.Plus(re, F.Times(F.CI, im)));
      u[index++] = intermediate(F.Subtract(re, F.Times(F.CI, im)));
      final IExpr z = intermediate(F.Power(F.Times(m, F.Sqr(sn)), F.CN1));
      zSquared[(j - 1) / 2] = z;
      product.append(F.Divide(F.Plus(F.Sqr(re), F.Sqr(im)), z));
    }
    leading = intermediate(n % 2 == 0 ? F.Power(F.Plus(F.C1, stopRatio), F.CN1D2) : product);
  }

  /** The numbers of an elliptic filter of the order <code>n > 1</code>. */
  private void ellipticNumbers(int n, IExpr passRatio, IExpr stopRatio) {
    final int digits = (int) (precision == 0 ? MACHINE_WORKING_DIGITS : precision + 10) + 10;
    final ApfloatEllipticFilterMath filter = new ApfloatEllipticFilterMath(n,
        apfloat(passRatio, digits), apfloat(stopRatio, digits), digits);
    u = new IExpr[n];
    zSquared = new IExpr[n / 2];
    Apfloat product = new Apfloat(1, digits);
    int index = 0;
    for (int j = 1 - n % 2; j < n; j += 2) {
      engine.checkTimeLimit();
      final Apfloat[] pair = filter.pair(j);
      final Apfloat re = pair[0];
      if (j == 0) {
        u[index++] = F.num(re);
        product = product.multiply(re);
        continue;
      }
      final Apfloat im = pair[1];
      u[index++] = F.complexNum(re, im);
      u[index++] = F.complexNum(re, im.negate());
      zSquared[(j - 1) / 2] = F.num(pair[2]);
      product = product.multiply(re.multiply(re).add(im.multiply(im)).divide(pair[2]));
    }
    leading = n % 2 == 0 ? intermediate(F.Power(F.Plus(F.C1, stopRatio), F.CN1D2))
        : F.num(product);
  }

  private Apfloat apfloat(IExpr expr, int digits) {
    return WorkingPrecision.apcomplex(engine.evaluate(F.N(expr, F.ZZ(digits))), digits).real();
  }

  /**
   * The Bessel filter <code>c(0)/Sum(c(k)*(w*s)^k)</code> with
   * <code>c(k) = (2*n-k)!/(2^(n-k)*k!*(n-k)!)</code>, where <code>w</code> is the frequency with
   * the squared gain <code>1/2</code>.
   */
  private boolean bessel(int n) {
    final IExpr x = F.Dummy("x");
    IExpr[] c = new IExpr[n + 1];
    IASTAppendable even = F.PlusAlloc(n + 1);
    IASTAppendable odd = F.PlusAlloc(n + 1);
    for (int k = 0; k <= n; k++) {
      c[k] = engine.evaluate(F.Divide(F.Factorial(F.ZZ(2 * n - k)),
          F.Times(F.Power(F.C2, F.ZZ(n - k)), F.Factorial(F.ZZ(k)), F.Factorial(F.ZZ(n - k)))));
      // the real and the imaginary part of the value at I*Sqrt(x)
      IExpr sign = k % 4 < 2 ? F.C1 : F.CN1;
      (k % 2 == 0 ? even : odd).append(F.Times(sign, c[k], F.Power(x, F.ZZ(k / 2))));
    }
    final IExpr polynomial = engine.evaluate(F.Expand(F.Plus(F.Sqr(even), F.Times(x, F.Sqr(odd)),
        F.Times(F.CN2, F.Sqr(c[0])))));
    final IExpr w;
    if (n == 1) {
      w = F.C1;
    } else if (precision < 0 && n > MAX_RADICAL_ORDER) {
      // the only positive root is the largest one of the real roots, which are the first ones
      final int index = engine.evaluate(F.binaryAST2(S.CountRoots, polynomial, x)).toIntDefault();
      if (index < 1) {
        return false;
      }
      w = engine.evaluate(
          F.Sqrt(F.Root(F.Function(F.subst(polynomial, x, F.Slot1)), F.ZZ(index))));
    } else if (precision < 0) {
      IExpr solution = engine.evaluate(F.Solve(
          F.And(F.Equal(polynomial, F.C0), F.Greater(x, F.C0)), x, S.Reals));
      if (!solution.isList1() || !solution.first().isList1()
          || !solution.first().first().isRule()) {
        return false;
      }
      w = engine.evaluate(F.Sqrt(solution.first().first().second()));
    } else {
      // all coefficients but the constant one are positive: Newton's steps from the right side of
      // the only positive root decrease to it
      final IExpr derivative = engine.evaluate(F.D(polynomial, x));
      IExpr root = intermediate(F.ZZ(2 * n));
      for (int i = 0; i < 1000; i++) {
        engine.checkTimeLimit();
        final IExpr next = intermediate(F.Subtract(root,
            F.Divide(F.subst(polynomial, x, root), F.subst(derivative, x, root))));
        if (!next.isReal() || !next.isPositive()) {
          return false;
        }
        final boolean done = next.greaterEqual(root).isTrue();
        root = next;
        if (done) {
          break;
        }
      }
      w = intermediate(F.Sqrt(root));
    }
    bessel = new IExpr[n + 1];
    for (int k = 0; k <= n; k++) {
      bessel[k] = result(F.Times(c[k], F.Power(w, F.ZZ(k))));
    }
    return true;
  }

  /** The model of the lowpass filter with the edge <code>cutoff</code>. */
  IAST lowpass(IExpr cutoff, IExpr s) {
    if (bessel != null) {
      return besselModel(F.Divide(s, cutoff), F.C1, s);
    }
    IASTAppendable numerator = F.TimesAlloc(zSquared.length + 1);
    IASTAppendable denominator = F.TimesAlloc(u.length + 1);
    IExpr gain = engine
        .evaluate(F.Times(leading, F.Power(cutoff, F.ZZ(u.length - 2 * zSquared.length))));
    numerator.append(engine.evaluate(F.Numerator(gain)));
    denominator.append(engine.evaluate(F.Denominator(gain)));
    for (IExpr z : zSquared) {
      numerator.append(F.Plus(F.Sqr(s), F.Times(F.Sqr(cutoff), z)));
    }
    for (IExpr uk : u) {
      denominator.append(F.Plus(s, F.Times(cutoff, uk)));
    }
    return model(numerator, denominator, s);
  }

  /** The model of the highpass filter with the edge <code>cutoff</code>. */
  IAST highpass(IExpr cutoff, IExpr s) {
    if (bessel != null) {
      return besselModel(cutoff, s, s);
    }
    IASTAppendable numerator = F.TimesAlloc(zSquared.length + 2);
    IASTAppendable denominator = F.TimesAlloc(u.length);
    numerator.append(dcGain);
    numerator.append(F.Power(s, F.ZZ(u.length - 2 * zSquared.length)));
    for (IExpr z : zSquared) {
      numerator.append(F.Plus(F.Sqr(s), F.Divide(F.Sqr(cutoff), z)));
    }
    for (IExpr uk : u) {
      denominator.append(F.Plus(s, F.Divide(cutoff, uk)));
    }
    return model(numerator, denominator, s);
  }

  /** The model of the bandpass filter with the width <code>b</code> and the squared center. */
  IAST bandpass(IExpr b, IExpr centerSquared, IExpr s) {
    final IExpr base = F.Plus(centerSquared, F.Sqr(s));
    if (bessel != null) {
      return besselModel(base, F.Times(b, s), s);
    }
    IASTAppendable numerator = F.TimesAlloc(zSquared.length + 2);
    IASTAppendable denominator = F.TimesAlloc(u.length);
    numerator.append(leading);
    numerator.append(F.Power(F.Times(b, s), F.ZZ(u.length - 2 * zSquared.length)));
    for (IExpr z : zSquared) {
      numerator.append(F.Plus(F.Sqr(base), F.Times(z, F.Sqr(b), F.Sqr(s))));
    }
    for (IExpr uk : u) {
      denominator.append(F.Plus(centerSquared, F.Times(b, uk, s), F.Sqr(s)));
    }
    return model(numerator, denominator, s);
  }

  /** The model of the bandstop filter with the width <code>b</code> and the squared center. */
  IAST bandstop(IExpr b, IExpr centerSquared, IExpr s) {
    final IExpr base = F.Plus(centerSquared, F.Sqr(s));
    if (bessel != null) {
      return besselModel(F.Times(b, s), base, s);
    }
    IASTAppendable numerator = F.TimesAlloc(zSquared.length + 2);
    IASTAppendable denominator = F.TimesAlloc(u.length);
    numerator.append(dcGain);
    numerator.append(F.Power(base, F.ZZ(u.length - 2 * zSquared.length)));
    for (IExpr z : zSquared) {
      numerator.append(F.Plus(F.Sqr(base), F.Divide(F.Times(F.Sqr(b), F.Sqr(s)), z)));
    }
    for (IExpr uk : u) {
      denominator.append(F.Plus(centerSquared, F.Times(b, F.Power(uk, F.CN1), s), F.Sqr(s)));
    }
    return model(numerator, denominator, s);
  }

  /** The Bessel filter with the variable replaced by <code>p/q</code>. */
  private IAST besselModel(IExpr p, IExpr q, IExpr s) {
    final int n = bessel.length - 1;
    IASTAppendable denominator = F.PlusAlloc(n + 1);
    for (int k = 0; k <= n; k++) {
      denominator.append(F.Times(bessel[k], F.Power(p, F.ZZ(k)), F.Power(q, F.ZZ(n - k))));
    }
    return model(F.Times(bessel[0], F.Power(q, F.ZZ(n))), denominator, s);
  }

  private IAST model(IExpr numerator, IExpr denominator, IExpr s) {
    return F.binaryAST2(S.TransferFunctionModel,
        F.list(F.list(F.list(engine.evaluate(numerator))),
            F.list(F.list(engine.evaluate(denominator)))),
        s);
  }

  /** The filter as the model of its kind, or {@link F#NIL} for an unknown kind. */
  @AllowNIL
  IAST model(String kind, IExpr cutoff, IExpr centerSquared, IExpr s) {
    switch (kind) {
      case "Lowpass":
        return lowpass(cutoff, s);
      case "Highpass":
        return highpass(cutoff, s);
      case "Bandpass":
        return bandpass(cutoff, centerSquared, s);
      case "Bandstop":
        return bandstop(cutoff, centerSquared, s);
      default:
        return F.NIL;
    }
  }
}
