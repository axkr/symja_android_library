package org.matheclipse.core.numerics.functions;

import static org.matheclipse.core.numerics.functions.HypergeometricJS.hypergeometric1F1;
import org.apfloat.Apcomplex;
import org.hipparchus.analysis.differentiation.DSFactory;
import org.hipparchus.analysis.differentiation.FiniteDifferencesDifferentiator;
import org.hipparchus.analysis.differentiation.UnivariateDifferentiableFunction;
import org.hipparchus.complex.Complex;
import org.hipparchus.special.Gamma;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.expression.CMath;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.NumberUtil;
import org.matheclipse.core.generic.UnaryNumerical;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import com.google.common.math.DoubleMath;

/**
 * Ported from JavaScript file
 * <a href="https://github.com/paulmasson/math/blob/master/src/functions/gamma.js">gamma.js</a>
 */
public class GammaJS extends JS {

  private GammaJS() {}

  private static final double DEFAULT_EPSILON = 1.E-14;
  private static final int MAX_ITERATIONS = 1500;

  /** Internal helper class for the continued fraction. */
  // static class RegularizedGammaFraction extends ContinuedFraction {
  // private final double a;
  //
  // public RegularizedGammaFraction(final double a) {
  // this.a = a;
  // }
  //
  // /*
  // * (non-Javadoc)
  // *
  // */
  // @Override
  // protected double getA0(final double x) {
  // return getAn(0, x);
  // }
  //
  // /*
  // * (non-Javadoc)
  // *
  // */
  // @Override
  // protected double getAn(final int n, final double x) {
  // return (2.0 * n + 1.0) - a + x;
  // }
  //
  // /*
  // * (non-Javadoc)
  // *
  // */
  // @Override
  // protected double getBn(final int n, final double x) {
  // return n * (a - n);
  // }
  //
  // /*
  // * (non-Javadoc)
  // *
  // */
  // @Override
  // public void accept(final Visitor<Function> visitor) {
  // visitor.visit(this);
  // }
  // }

  /**
   * Calculate the regularized gamma function P(a,x), with epsilon precision using maximal max
   * iterations. The algorithm uses series expansion 6.5.29 and formula 6.5.4 from A&amp;ST.
   *
   * @param a the a parameter.
   * @param x the value.
   * @param eps the desired accuracy
   * @param max maximum number of iterations to complete
   * @return the regularized gamma function P(a,x)
   */
  // private static double regGammaP(final double a, final double x, final double eps, final int
  // max) {
  // double ret = 0;
  // if ((a <= 0.0) || (x < 0.0)) {
  // throw new ArgumentTypeException(String.format("P(%f,%f)", a, x));
  // }
  // if (a >= 1 && x > a) {
  // ret = 1.0 - regGammaQ(a, x, eps, max);
  // } else if (x > 0) {
  // // calculate series expansion A&S 6.5.29
  // int n = 1;
  // final double ea = Math.exp(-x + (a * log(x)) - GammaJS.logGamma(a));
  // final double err = eps;
  // double an = 1.0 / a, so, sn = an;
  // do {
  // so = sn;
  // an *= x / (a + n);
  // sn += an;
  // } while (!hasConverged(sn, so, err, ++n, max));
  // // do the transformation 6.5.4
  // ret = ea * sn;
  // }
  // return ret;
  // }

  /**
   * Calculate the regularized gamma function Q(a,x) = 1 - P(a,x), with epsilon precision using
   * maximal maxIterations. The algorithm uses a continued fraction until convergence is reached.
   *
   * @param a the a parameter.
   * @param x the value.
   * @param epsilon the desired accuracy
   * @param maxIterations maximum number of iterations to complete
   * @return the regularized gamma function Q(a,x)
   */
  // private static double regGammaQ(final double a, final double x, final double epsilon,
  // final int maxIterations) {
  // double ret = 0;
  //
  // if ((a <= 0.0) || (x < 0.0)) {
  // throw new ArgumentTypeException(String.format("Q(%f,%f)", a, x));
  // }
  // if (x < a || a < 1.0) {
  // ret = 1.0 - regGammaP(a, x, epsilon, maxIterations);
  // } else if (x > 0) {
  // // create continued fraction analog to A&S 6.5.31 / 26.4.10 ?
  // // http://functions.wolfram.com/GammaBetaErf/GammaRegularized/10/0003/
  // final double ea = Math.exp(-x + (a * log(x)) - GammaJS.logGamma(a));
  // final double err = epsilon;
  // final ContinuedFraction cf = new RegularizedGammaFraction(a);
  // ret = 1.0 / cf.evaluate(x, err, maxIterations);
  // ret *= ea;
  // }
  // return ret;
  // }

  public static double factorialInt(double n) {
    if (n < 0.0) {
      throw new ArgumentTypeException("Factorial: n<0.0");
    }
    return DoubleMath.factorial(NumberUtil.toInt(n));
    // double result = 1.0;
    // for (int i = 2; i <= n; i++) {
    // result *= i;
    // }
    // return result;
  }

  public static Complex beta(Complex x, Complex y) {
    return ComplexNum.lanczosApproxGamma(x).multiply(ComplexNum.lanczosApproxGamma(y))
        .divide(ComplexNum.lanczosApproxGamma(x.add(y)));
  }

  public static Complex beta(Complex x, Complex y, Complex z) {
    return x.pow(y)
        .multiply(
            HypergeometricJS.hypergeometric2F1(y, new Complex(1.0).subtract(z), y.add(1.0), x))
        .divide(y);
  }

  public static Complex beta(Complex x, Complex y, Complex z, Complex w) {
    return beta(y, z, w).subtract(beta(x, z, w));
  }

  public static double beta(double x, double y) {
    return Gamma.gamma(x) * Gamma.gamma(y) / Gamma.gamma(x + y);
  }

  public static double beta(double x, double y, double z) {
    return Math.pow(x, y) * HypergeometricJS.hypergeometric2F1(y, 1.0 - z, y + 1.0, x) / y;
  }

  public static double beta(double x, double y, double z, double w) {
    return beta(y, z, w) - beta(x, z, w);
  }

  public static Complex betaRegularized(Complex x, Complex y, Complex z) {
    return beta(x, y, z).divide(beta(y, z));
  }

  public static Complex betaRegularized(Complex x, Complex y, Complex z, Complex w) {
    return beta(x, y, z, w).divide(beta(z, w));
  }

  public static double betaRegularized(double x, double y, double z) {
    // see github #203
    if (y < 0.0) {
      throw new ArgumentTypeException("y not positiv: " + y);
    }
    if (z < 0.0) {
      throw new ArgumentTypeException("z not positiv: " + z);
    }
    if (x < 0 || x > 1) {
      throw new ArgumentTypeException("x range wrong: " + x);
    }
    // a continued fraction which hasn't converged after this many steps throws instead of looping
    return org.hipparchus.special.Beta.regularizedBeta(x, y, z, BETA_EPSILON,
        BETA_MAX_ITERATIONS);
  }

  /** The relative accuracy of {@link #betaRegularized(double, double, double)}. */
  private static final double BETA_EPSILON = 1.0e-14;

  /**
   * The most steps of the continued fraction of {@link #betaRegularized(double, double, double)},
   * enough for parameters up to about <code>10^12</code> at the mean of the distribution.
   */
  private static final int BETA_MAX_ITERATIONS = 10_000_000;

  public static double betaRegularized(double x, double y, double z, double w) {
    return beta(x, y, z, w) / beta(z, w);
  }

  public static INumber incompleteBeta(double x, double y, double z) {
    if (x == -1 || x > 1) {
      return F.complexNum(beta(new Complex(x), new Complex(y), new Complex(z)));
    }
    return F.num(beta(x, y, z));
  }

  public static Complex fresnelS(Complex x) {
    Apcomplex apcomplex = CMath.apcomplex(x);
    Apcomplex fresnelS = EvalEngine.getApfloat().fresnelS(apcomplex);
    // Apcomplex fresnelS = ApcomplexNum.fresnelS(apcomplex, EvalEngine.getApfloatDouble());
    return new Complex(fresnelS.real().doubleValue(), fresnelS.imag().doubleValue());
  }

  public static Complex fresnelC(Complex x) {
    Apcomplex apcomplex = CMath.apcomplex(x);
    Apcomplex fresnelC = EvalEngine.getApfloat().fresnelC(apcomplex);
    // Apcomplex fresnelC = ApcomplexNum.fresnelC(apcomplex, EvalEngine.getApfloatDouble());
    return new Complex(fresnelC.real().doubleValue(), fresnelC.imag().doubleValue());
  }

  public static double gamma(double x) {
    return org.hipparchus.special.Gamma.gamma(x);
  }

  /**
   * Incomplete gamma function.
   *
   * @param x
   * @param y
   * @return
   */
  // public static double gamma(double x, double y) {
  // return org.hipparchus.special.Gamma.gamma(x) * regGammaQ(x, y, DEFAULT_EPSILON,
  // MAX_ITERATIONS);
  // }

  /**
   * Incomplete gamma function.
   *
   * @param x
   * @param y
   * @return
   */
  public static Complex gamma(Complex x, Complex y) {
    // patch lower end or evaluate exponential integral independently
    if (F.isZero(x)) {
      if (F.isZero(y)) {
        throw new ArgumentTypeException("Gamma function pole");
      }
      // if (Complex.equals(x, Complex.ZERO, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
      // // taylorSeries => (-EulerGamma - Log(y)) + x - 1/4 * x^2 + 1/18 * x^3 - 1/96 * x^4 + 1/600
      // * x^5
      // Complex result = y.log().add(ConstantDefinitions.EULER_GAMMA).negate();
      // double[] coeff = new double[] { 1.0, -0.25, 1.0 / 18.0, -1.0 / 96.0, 1.0 / 600.0 };
      // Complex yPow = y;
      // for (int i = 0; i < coeff.length; i++) {
      // result = result.add(yPow.multiply(coeff[i]));
      // yPow = yPow.multiply(y);
      // }
      // return result;

      Complex yLogNegate = y.log().negate();
      Complex result = expIntegralEi(y.negate()).negate().add( //
          y.negate().log().subtract(y.reciprocal().negate().log()).multiply(0.5)).add( //
              yLogNegate);
      if (F.isZero(y.getImaginary()) && y.getReal() > 0.0) {
        return new Complex(result.getReal());
      }
      return result;
    }

    double delta = 1e-5;
    if (cabs(x) < delta) {
      // TODO implement case for abs value near 0

      // return taylorSeries( t => gamma(t,y), mul( x, delta/x.abs( ) ), 2.0)(x);
    }

    // dlmf.nist.gov/8.4.15
    double xRe = x.getReal();
    if (xRe < 0.0 && F.isNumIntValue(xRe) && F.isZero(x.getImaginary())) {
      // xRe is a negative integer
      final int n = -(int) Math.rint(xRe);
      int iterationLimit = EvalEngine.get().getIterationLimit();
      final Complex t = y.negate().exp().multiply( //
          ZetaJS.complexSummation(
              k -> new Complex(Math.pow(-1.0, k) * factorialInt(k)).divide(y.pow(k + 1)), //
              0, n - 1, iterationLimit));
      // dlmf.nist.gov/8.4.4
      final double plusMinusOne = Math.pow(-1.0, n);
      return gamma(Complex.ZERO, y).subtract(t).multiply(plusMinusOne / factorialInt(n));
    }

    return ComplexNum.lanczosApproxGamma(x).subtract(gamma(x, 0.0, y));
  }

  public static Complex gamma(Complex x, double y, Complex z) {
    // a small y is not 0: Gamma(a, 0, y) is about y^a/a, which is not small for a small a
    if (y != 0.0) {
      return gamma(x, 0.0, z).subtract(gamma(x, 0.0, new Complex(y)));
    }

    return z.pow(x).multiply(x.reciprocal()).multiply(hypergeometric1F1(x, x.add(1.0), z.negate()));
  }

  public static double expIntegralEi(double x) {
    if (F.isEqual(x, -1.0)) {
      java.util.function.DoubleUnaryOperator f = arg -> expIntegralEi(arg);
      return (f.applyAsDouble(x + 1e-5) + f.applyAsDouble(x - 1e-5)) / 2.0;
    }

    double useAsymptotic = 26.0;

    if (x < 0.0) {
      return expIntegralEi(new Complex(x)).getReal();
    }

    if (Math.abs(x) > useAsymptotic) {

      double s = 1;
      double p = 1;
      double pLast = p;
      int i = 1;

      while (!isNegligible(p, s)) {
        p *= i / x;
        if (Math.abs(p) > Math.abs(pLast)) {
          break;
        }
        s += p;
        i++;
        pLast = p;
      }

      return s * Math.exp(x) / x;
    }

    double s = 0;
    double p = 1;
    int i = 1;

    // the sum is relative to the final value, which includes EulerGamma + Log(x)
    final double offset = INum.EULER_GAMMA + Math.log(Math.abs(x));
    while (!isNegligible(p / i, Math.abs(s) + Math.abs(offset)) || Math.abs(x / i) >= 0.5) {
      p *= x / i;
      s += p / i;
      i++;
    }

    return s + INum.EULER_GAMMA + Math.log(x);
  }

  public static Complex expIntegralEi(Complex x) {
    return expIntegralEi(x, false);
  }

  public static Complex expIntegralEi(final Complex x, boolean adjustImForGamma) {
    if (isUnity(neg(x))) {
      return complexAverage(arg -> expIntegralEi(arg, adjustImForGamma), x);
    }
    var ix = mul(x, Complex.I);
    if (isUnity(ix) || isUnity(neg(ix))) {
      return complexAverage(arg -> expIntegralEi(arg, adjustImForGamma), x);
    }
    double useAsymptotic = 26.0;
    if (cabs(x) > useAsymptotic) {
      Complex s = Complex.ONE;
      Complex p = Complex.ONE;
      Complex pLast = p;
      int i = 1;

      Complex xInverse = x.reciprocal();
      while (!isNegligible(p, s)) {
        p = p.multiply(i).multiply(xInverse);
        if (cabs(p) > cabs(pLast)) {
          break;
        }
        s = s.add(p);
        i++;
        pLast = p;
      }

      if (adjustImForGamma) {
        return mul(s, exp(x), inv(x));
      }
      // combination of logarithms adds/subtracts Complex(0,Pi)
      int sign = x.getImaginary() > 0 ? 1 : x.getImaginary() < 0 ? -1 : 0;

      return add(mul(s, exp(x), inv(x)), new Complex(0.0, sign * Math.PI));
    }

    Complex s = Complex.ZERO;
    Complex p = Complex.ONE;
    int i = 1;
    // the sum is relative to the final value, which includes EulerGamma + Log(x)
    final double offset = new Complex(INum.EULER_GAMMA).add(x.log()).norm();
    while (!isNegligible(p.divide(i), new Complex(s.norm() + offset))
        || x.norm() / i >= 0.5) {
      p = p.multiply(x).divide(i);
      s = s.add(p.divide(i));
      i++;
    }

    s = s.add(INum.EULER_GAMMA).add(x.log());

    if (adjustImForGamma) {
      int sign = x.getImaginary() > 0 ? -1 : x.getImaginary() < 0 ? 1 : 0;
      s = add(s, new Complex(0.0, sign * Math.PI));
    }

    // real on negative real axis, set phase explicitly rather than log combo
    if (x.getReal() < 0.0 && F.isZero(x.getImaginary())) {
      return new Complex(s.getReal(), 0.0);
    }

    return s;
  }

  public static double logIntegral(double x) {
    if (x <= 0) {
      throw new ArgumentTypeException("logIntegral: x<=0");
    }
    return expIntegralEi(Math.log(x));
  }

  public static Complex logIntegral(Complex x) {
    return expIntegralEi(x.log());
  }

  /** B(2k)/(2k) for k = 1..7, the coefficients of the asymptotic series of the digamma function. */
  private static final double[] DIGAMMA_SERIES = {1.0 / 12.0, -1.0 / 120.0, 1.0 / 252.0,
      -1.0 / 240.0, 1.0 / 132.0, -691.0 / 32760.0, 1.0 / 12.0};

  /**
   * The digamma function <code>PolyGamma(0, x)</code> to machine precision: reflected to the right
   * of 1/2, shifted up to 12 with the recurrence and summed there with its asymptotic series.
   *
   * @return <code>NaN</code> at a pole
   */
  public static double digamma(double x) {
    if (Double.isNaN(x) || x == Double.NEGATIVE_INFINITY) {
      return Double.NaN;
    }
    if (x == Double.POSITIVE_INFINITY) {
      return x;
    }
    double result = 0.0;
    if (x < 0.5) {
      if (x <= 0.0 && x == Math.rint(x)) {
        return Double.NaN;
      }
      // PolyGamma(0, x) == PolyGamma(0, 1-x) - Pi*Cot(Pi*x), with the argument of the cotangent
      // reduced to (-1/2, 1/2]
      double reduced = x - Math.rint(x);
      result = -Math.PI / Math.tan(Math.PI * reduced);
      x = 1.0 - x;
    }
    // the number of unit steps up to [12, 13)
    final int steps = x < 12.0 ? (int) Math.ceil(12.0 - x) : 0;
    for (int i = 0; i < steps; i++) {
      result -= 1.0 / x;
      x += 1.0;
    }
    double inverseSquare = 1.0 / (x * x);
    double series = 0.0;
    for (int k = DIGAMMA_SERIES.length - 1; k >= 0; k--) {
      series = (series + DIGAMMA_SERIES[k]) * inverseSquare;
    }
    return result + Math.log(x) - 0.5 / x - series;
  }

  /**
   * The digamma function <code>PolyGamma(0, z)</code> for a complex argument.
   *
   * @return <code>NaN</code> at a pole
   */
  public static Complex digamma(Complex z) {
    double re = z.getReal();
    double im = z.getImaginary();
    if (im == 0.0) {
      double value = digamma(re);
      return Double.isNaN(value) ? Complex.NaN : new Complex(value);
    }
    Complex result = Complex.ZERO;
    if (re < 0.5) {
      // Pi*Cot(Pi*z) with the real part of the argument reduced to (-1/2, 1/2]
      Complex reduced = new Complex(Math.PI * (re - Math.rint(re)), Math.PI * im);
      result = reduced.tan().reciprocal().multiply(-Math.PI);
      z = Complex.ONE.subtract(z);
    }
    while (z.getReal() < 12.0) {
      result = result.subtract(z.reciprocal());
      z = z.add(1.0);
    }
    Complex inverseSquare = z.multiply(z).reciprocal();
    Complex series = Complex.ZERO;
    for (int k = DIGAMMA_SERIES.length - 1; k >= 0; k--) {
      series = series.add(DIGAMMA_SERIES[k]).multiply(inverseSquare);
    }
    return result.add(z.log()).subtract(z.reciprocal().multiply(0.5)).subtract(series);
  }

  /**
   * The digamma function.
   *
   * @return
   */
  public static double polyGamma(double x) {
    // return diff( x => logGamma(x), x );
    ISymbol xSymbol = F.Dummy("x");
    FiniteDifferencesDifferentiator differentiator = new FiniteDifferencesDifferentiator(15, 0.01);
    UnivariateDifferentiableFunction f = differentiator.differentiate(
        new UnaryNumerical(F.LogGamma(xSymbol), xSymbol, Double.NaN, EvalEngine.get()));
    DSFactory factory = new DSFactory(1, 1);
    return f.value(factory.variable(0, x)).getPartialDerivative(1);
  }

  public static double polyGamma(int n, double x) {
    // if ( arguments.length === 1 ) {
    // return digamma(x);
    // }
    if (n <= 0) {
      throw new ArgumentTypeException("PolyGamma: Unsupported polygamma index");
    }

    return Math.pow(-1, n + 1) * factorialInt(n) * ZetaJS.hurwitzZeta((double) n + 1, x);
  }

  public static Complex cosIntegral(Complex x) {
    // complex for negative real argument
    Complex ix = Complex.I.multiply(x);

    return x.log().subtract(gammaZero(ix.negate()).add(gammaZero(ix)).add(ix.negate().log())
        .add(ix.log()).multiply(0.5));
  }

  public static Complex sinIntegral(Complex x) {
    if (F.isZero(x)) {
      return Complex.ZERO;
    }

    Complex ix = Complex.I.multiply(x);

    Complex result = new Complex(0, 0.5).multiply(gamma(Complex.ZERO, ix.negate())
        .add(gammaZero(ix).negate()).add(ix.negate().log()).add(ix.log().negate()));

    if (F.isZero(x.getImaginary())) {
      return new Complex(result.getReal());
    }
    // if ( isComplex(x) ) return result;
    // return result.re;
    return result;
  }

  public static Complex sinhIntegral(Complex x) {
    if (F.isZero(x)) {
      return Complex.ZERO;
    }

    Complex result = gammaZero(x).add(gammaZero(x.negate()).negate()).add(x.log())
        .add(x.negate().log().negate()).multiply(0.5);

    if (F.isZero(x.getImaginary())) {
      return new Complex(result.getReal());
    }
    // if ( isComplex(x) ) return result;
    // return result.re;
    return result;
  }

  public static Complex coshIntegral(Complex x) {
    // complex for negative real argument
    Complex xNegate = x.negate();
    Complex gamma1 = gammaZero(x);
    Complex gamma2 = gammaZero(xNegate);
    Complex result = gamma1.add(gamma2.add(x.log().negate()).add(xNegate.log())).multiply(-0.5);

    return result;
  }

  public static Complex gammaRegularized(Complex x, double y, Complex z) {
    return gamma(x, y, z).divide(gamma(x));
  }

  public static Complex gammaRegularized(Complex x, Complex y) {
    return gamma(x, y).divide(gamma(x));
  }

  /**
   * Above this order the prefactor of the continued fraction loses digits and the fraction needs
   * many steps.
   */
  private static final double LARGE_GAMMA_ORDER = 1.0e4;

  /** The regularized lower incomplete gamma function <code>P(a,z) == 1-Q(a,z)</code>. */
  public static double gammaRegularizedLower(double a, double z) {
    if (a > LARGE_GAMMA_ORDER && z >= 0.0 && !Double.isInfinite(a)) {
      return gammaRegularizedLargeOrder(a, z, true);
    }
    return org.hipparchus.special.Gamma.regularizedGammaP(a, z);
  }

  /**
   * The uniform asymptotic expansion of the regularized upper incomplete gamma function
   * <code>Q(a,z)</code> for a large <code>a</code>:
   *
   * <pre>
   * Erfc(eta*Sqrt(a/2))/2 + E^(-a*eta^2/2)/Sqrt(2*Pi*a) * (c0(eta) + c1(eta)/a + ...)
   * </pre>
   *
   * with <code>eta^2/2 == mu-Log(1+mu), mu == z/a-1</code>. See
   * <a href="https://dlmf.nist.gov/8.12">DLMF 8.12</a>.
   *
   * @param lower the lower function <code>P(a,z)</code>, which has the opposite signs of
   *        <code>eta</code> in <code>Erfc</code> and of the second summand
   */
  private static double gammaRegularizedLargeOrder(double a, double z, boolean lower) {
    final double mu = (z - a) / a;
    if (mu <= -1.0) {
      return lower ? 0.0 : 1.0;
    }
    if (mu == Double.POSITIVE_INFINITY) {
      return lower ? 1.0 : 0.0;
    }
    final double halfEtaSquare;
    if (Math.abs(mu) < 0.1) {
      // mu-Log(1+mu) = mu^2/2-mu^3/3+mu^4/4-...
      double sum = 0.0;
      for (int k = 18; k >= 2; k--) {
        sum = ((k & 1) == 0 ? 1.0 : -1.0) / k + mu * sum;
      }
      halfEtaSquare = mu * mu * sum;
    } else {
      halfEtaSquare = mu - Math.log1p(mu);
    }
    final double exponent = a * halfEtaSquare;
    if (exponent > 750.0) {
      return mu > 0.0 == lower ? 1.0 : 0.0;
    }
    final double eta = Math.copySign(Math.sqrt(2.0 * halfEtaSquare), mu);
    final double c0;
    final double c1;
    if (Math.abs(eta) < 0.03) {
      c0 = -1.0 / 3.0 + eta * (1.0 / 12.0 + eta * (-2.0 / 135.0
          + eta * (1.0 / 864.0 + eta * (1.0 / 2835.0 - eta * 139.0 / 777600.0))));
      c1 = -1.0 / 540.0 - eta / 288.0;
    } else {
      c0 = 1.0 / mu - 1.0 / eta;
      c1 = 1.0 / (eta * eta * eta) - 1.0 / (mu * mu * mu) - 1.0 / (mu * mu) - 1.0 / (12.0 * mu);
    }
    final double sign = lower ? -1.0 : 1.0;
    final double erfc =
        org.hipparchus.special.Erf.erfc(sign * Math.copySign(Math.sqrt(exponent), mu));
    return 0.5 * erfc
        + sign * Math.exp(-exponent) / Math.sqrt(2.0 * Math.PI * a) * (c0 + c1 / a);
  }

  public static double gammaRegularized(double x, double y, double z) {
    return gammaRegularized(x, y) - gammaRegularized(x, z);
    // Complex cx = new Complex(x);
    // return gamma(cx, y, new Complex(z)).divide(gamma(cx));
  }

  public static double gammaRegularized(double x, double y) {
    if (x > LARGE_GAMMA_ORDER && y >= 0.0 && !Double.isInfinite(x)) {
      return gammaRegularizedLargeOrder(x, y, false);
    }
    return org.hipparchus.special.Gamma.regularizedGammaQ(x, y);
    // return gamma(x, y) / gamma(x);
  }

  /**
   * Incomplete gamma function. Gamma(0, x).
   *
   * @param x
   * @return
   */
  private static Complex gammaZero(Complex x) {
    return gamma(Complex.ZERO, x);
  }

  public static Complex erf(Complex x) {
    int useAsymptotic = 5;
    double absArg = Math.abs(x.getArgument());
    if (x.norm() > useAsymptotic && (absArg < Math.PI / 4.0 || absArg > 3.0 * Math.PI / 4.0)) {
      return sub(1, erfc(x));
    }
    return mul(2.0 / Math.sqrt(Math.PI), x,
        HypergeometricJS.hypergeometric1F1(new Complex(0.5), new Complex(1.5), neg(mul(x, x))));
  }

  public static Complex erfc(Complex x) {
    int useAsymptotic = 5;
    double absArg = Math.abs(x.getArgument());
    if (x.norm() > useAsymptotic && (absArg < Math.PI / 4.0 || absArg > 3.0 * Math.PI / 4.0)) {
      // as per dlmf.nist.gov/7.12.1 this could be an independent sum for minor improvement
      // these numbers are tiny and need to stay in this function even though
      // there is some code duplication with erf
      Complex t = mul(1.0 / Math.sqrt(Math.PI), exp(neg(mul(x, x))), inv(x),
          HypergeometricJS.hypergeometric2F0(new Complex(0.5), Complex.ONE, neg(inv(mul(x, x)))));
      if (x.getReal() < 0) {
        return t.add(2.0);
      }
      return t;
    }

    return sub(1, erf(x));
  }

  public static Complex erfi(Complex x) {
    return mul(Complex.MINUS_I, erf(mul(Complex.I, x)));
  }

  public static Complex expIntegralE(Complex n, Complex x) {

    if (F.isZero(n)) {
      return x.negate().exp().divide(x);
    }

    final Complex nSubtract1 = n.subtract(1.0);
    // E_n(0) == 1/(n-1); next to 0 the value differs by about x/(n-2)
    if (x.isZero() && n.getReal() > 1.0) {
      return nSubtract1.reciprocal();
    }

    Complex p = pow(x, nSubtract1);
    // real on negative real axis for integer powers
    if (n.isMathematicalInteger() && x.getReal() < 0 && x.getImaginary() == 0.0) {
      // an integer power of a real number: the imaginary part is rounding noise of any size
      p = new Complex(p.getReal(), 0.0);
    }
    return p.multiply(gamma(Complex.ONE.subtract(n), x));
  }

  static final double[] c = {57.1562356658629235, -59.5979603554754912, 14.1360979747417471,
      -0.491913816097620199, .339946499848118887e-4, .465236289270485756e-4,
      -.983744753048795646e-4, .158088703224912494e-3, -.210264441724104883e-3,
      .217439618115212643e-3, -.164318106536763890e-3, .844182239838527433e-4,
      -.261908384015814087e-4, .368991826595316234e-5};

  public static Complex logGamma(Complex x) {

    if (x.isMathematicalInteger() && x.getReal() <= 0) {
      throw new ArgumentTypeException("Gamma function pole");
    }

    // reflection formula with modified Hare correction to imaginary part
    if (x.getReal() < 0.0) {
      Complex logRatio = div(Math.PI, mul(Math.PI, x).sin()).log();
      // rounding errors can lead to wrong side of branch point
      if (F.isFuzzyEquals(x.getReal() - trunc(x.getReal()), -0.5,
          Config.SPECIAL_FUNCTIONS_TOLERANCE) && trunc(x.getReal()) % 2 == 0) {
        logRatio = new Complex(logRatio.getReal(), Math.PI * (x.getImaginary() > 0 ? 1 : -1));
      }

      Complex t = sub(logRatio, logGamma(sub(1, x)));
      double s = x.getImaginary() < 0 ? -1.0 : 1.0;
      double d = F.isZero(x.getImaginary()) ? 0.25 : 0;
      double k = Math.ceil(x.getReal() / 2.0 - 0.75 + d);

      return add(t, new Complex(0, 2 * s * k * Math.PI));
    }

    Complex t = add(x, 5.24218750000000000);
    t = sub(mul(add(x, 0.5), t.log()), t);
    Complex s = new Complex(0.999999999999997092);
    for (int j = 0; j < 14; j++) {
      s = add(s, div(c[j], add(x, j + 1)));
    }
    Complex u = add(t, mul(2.5066282746310005, div(s, x)).log());
    u = t.add(s.divide(x).multiply(2.5066282746310005).log());

    // adjustment to keep imaginary part on same sheet
    if (s.getReal() < 0.0) {
      if (x.getImaginary() < 0.0 && s.divide(x).getImaginary() < 0) {
        u = u.add(new Complex(0.0, Math.PI + Math.PI));
      }
      if (x.getImaginary() > 0 && s.divide(x).getImaginary() > 0) {
        u = u.add(new Complex(0.0, -Math.PI + Math.PI));
      }
    }

    return u;
  }

  public static double logGamma(double x) {
    return org.hipparchus.special.Gamma.logGamma(x);
    // if (F.isNumIntValue(x) && x <= 0) {
    // throw new ArgumentTypeException("Gamma function pole");
    // }
    //
    // double t = x + 5.24218750000000000;
    // t = (x + 0.5) * Math.log(t) - t;
    // double s = 0.999999999999997092;
    // for (int j = 0; j < 14; j++) {
    // s += c[j] / (x + j + 1);
    // }
    // return t + Math.log(2.5066282746310005 * s / x);

  }
}
