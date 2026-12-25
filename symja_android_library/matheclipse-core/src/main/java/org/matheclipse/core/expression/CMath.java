package org.matheclipse.core.expression;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.numerics.functions.BesselJS;
import org.matheclipse.core.numerics.functions.GammaJS;
import org.matheclipse.core.numerics.functions.HypergeometricJS;

public class CMath {
  /** The complex double as an arbitrary precision number with the digits of a double. */
  public static Apcomplex apcomplex(Complex c) {
    return new Apcomplex(new Apfloat(c.getReal()), new Apfloat(c.getImaginary()));
  }

  /**
   * The complex double as an arbitrary precision number with <code>precision</code> digits; a part
   * which is zero stays an exact zero.
   *
   * @throws ArithmeticException if a part is not finite
   */
  public static Apcomplex apcomplex(Complex c, long precision) {
    if (!c.isFinite()) {
      throw new ArithmeticException("not a finite number");
    }
    Apfloat re = c.getReal() == 0.0 ? Apfloat.ZERO : new Apfloat(c.getReal(), precision);
    Apfloat im =
        c.getImaginary() == 0.0 ? Apfloat.ZERO : new Apfloat(c.getImaginary(), precision);
    return new Apcomplex(re, im);
  }

  public static Complex toComplex(Apcomplex c) {
    return new Complex(c.real().doubleValue(), c.imag().doubleValue());
  }

  // --- Missing Arc- and Hyperbolic Trig Functions ---

  public static Complex acosh(Complex z) {
    // ArcCosh[z] = Log[z + Sqrt[z + 1] * Sqrt[z - 1]]
    return z.add(1.0).sqrt().multiply(z.subtract(1.0).sqrt()).add(z).log();
  }

  public static Complex asinh(Complex z) {
    // ArcSinh[z] = Log[z + Sqrt[z^2 + 1]]
    return z.multiply(z).add(1.0).sqrt().add(z).log();
  }

  /**
   * The inverse hyperbolic tangent of a machine complex number.
   *
   * <p>
   * Off the real axis it is <code>1/4*Log1p(4*x/((1-x)^2+y^2)) + I/2*ArcTan((1-x)*(1+x)-y^2, 2*y)</code>
   * for <code>z == x+I*y</code>: the real part keeps its digits for a small <code>z</code> and next
   * to the branch points <code>+-1</code>, where <code>Log((1+z)/(1-z))</code> cancels. On the
   * branch cuts <code>1/2*Log((1+z)/(1-z))</code> is used, which keeps their side, and a very large
   * argument goes through its reciprocal.
   */
  public static Complex atanh(Complex z) {
    final double x = z.getReal();
    final double y = z.getImaginary();
    if (y == 0.0 && !(Math.abs(x) < 1.0) || Double.isNaN(x) || Double.isNaN(y)) {
      // ArcTanh[z] = 1/2 * Log[(1 + z) / (1 - z)]
      return z.add(1.0).divide(Complex.ONE.subtract(z)).log().multiply(0.5);
    }
    if (!(Math.abs(x) < 1.0e150 && Math.abs(y) < 1.0e150)) {
      // ArcTanh(z) == ArcTanh(1/z) + I*Pi/2*Sign(y) off the real axis, without overflow
      Complex reciprocal = atanh(z.reciprocal());
      return new Complex(reciprocal.getReal(),
          reciprocal.getImaginary() + Math.copySign(0.5 * Math.PI, y));
    }
    if (x < 0.0) {
      // ArcTanh is odd; for x >= 0 the argument of Log1p isn't close to -1
      return atanh(z.negate()).negate();
    }
    final double oneMinusX = 1.0 - x;
    final double distance = oneMinusX * oneMinusX + y * y;
    // next to the branch point 1 the squared distance underflows: the logarithms of the two
    // distances to +-1 don't
    final double re = distance < 1.0e-280
        ? 0.5 * (Math.log(Math.hypot(1.0 + x, y)) - Math.log(Math.hypot(oneMinusX, y)))
        : 0.25 * Math.log1p(4.0 * x / distance);
    final double im = 0.5 * Math.atan2(2.0 * y, oneMinusX * (1.0 + x) - y * y);
    return new Complex(re, im);
  }

  public static Complex csc(Complex z) {
    return z.sin().reciprocal();
  }

  public static Complex sec(Complex z) {
    return z.cos().reciprocal();
  }

  public static Complex cot(Complex z) {
    return z.tan().reciprocal();
  }

  public static Complex csch(Complex z) {
    return z.sinh().reciprocal();
  }

  public static Complex sech(Complex z) {
    return z.cosh().reciprocal();
  }

  public static Complex coth(Complex z) {
    return z.tanh().reciprocal();
  }

  public static Complex acsc(Complex z) {
    // ArcCsc[z] = ArcSin[1/z]
    return z.reciprocal().asin();
  }

  public static Complex asec(Complex z) {
    // ArcSec[z] = ArcCos[1/z]
    return z.reciprocal().acos();
  }

  public static Complex acot(Complex z) {
    // ArcCot[z] = ArcTan[1/z]
    return z.isZero() ? new Complex(Math.PI / 2.0, 0.0) : z.reciprocal().atan();
  }

  public static Complex acsch(Complex z) {
    // ArcCsch[z] = ArcSinh[1/z]
    return asinh(z.reciprocal());
  }

  public static Complex asech(Complex z) {
    // ArcSech[z] = ArcCosh[1/z]
    return acosh(z.reciprocal());
  }

  public static Complex acoth(Complex z) {
    // ArcCoth[z] = ArcTanh[1/z]
    return atanh(z.reciprocal());
  }

  // --- Existing Special Functions ---

  public static Complex agm(Complex a, Complex b) {
    return toComplex(EvalEngine.getApfloatDouble().agm(apcomplex(a), apcomplex(b)));
  }

  public static Complex airyAi(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().airyAi(apcomplex(z)));
  }

  public static Complex airyAiPrime(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().airyAiPrime(apcomplex(z)));
  }

  public static Complex airyBi(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().airyBi(apcomplex(z)));
  }

  public static Complex airyBiPrime(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().airyBiPrime(apcomplex(z)));
  }

  public static Complex angerJ(Complex v, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().angerJ(apcomplex(v), apcomplex(z)));
  }

  public static Complex barnesG(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().barnesG(apcomplex(z)));
  }

  public static Complex besselI(Complex v, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().besselI(apcomplex(v), apcomplex(z)));
  }

  public static Complex besselJ(Complex v, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().besselJ(apcomplex(v), apcomplex(z)));
  }

  public static Complex besselK(Complex v, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().besselK(apcomplex(v), apcomplex(z)));
  }

  public static Complex besselY(Complex v, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().besselY(apcomplex(v), apcomplex(z)));
  }

  public static Complex beta(Complex a, Complex b) {
    return toComplex(EvalEngine.getApfloatDouble().beta(apcomplex(a), apcomplex(b)));
  }

  public static Complex beta(Complex z, Complex a, Complex b) {
    return toComplex(EvalEngine.getApfloatDouble().beta(apcomplex(z), apcomplex(a), apcomplex(b)));
  }

  public static Complex beta(Complex x2, Complex a, Complex b, Complex c) {
    return toComplex(EvalEngine.getApfloatDouble().beta(apcomplex(x2), apcomplex(a), apcomplex(b),
        apcomplex(c)));
  }

  public static Complex chebyshevT(Complex v, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().chebyshevT(apcomplex(v), apcomplex(z)));
  }

  public static Complex chebyshevU(Complex v, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().chebyshevU(apcomplex(v), apcomplex(z)));
  }

  public static Complex coshIntegral(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().coshIntegral(apcomplex(z)));
  }

  public static Complex cosIntegral(Complex z) {
    return GammaJS.cosIntegral(z);
  }

  public static Complex dawsonF(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().dawsonF(apcomplex(z)));
  }

  public static Complex digamma(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().digamma(apcomplex(z)));
  }

  public static Complex ellipticE(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().ellipticE(apcomplex(z)));
  }

  public static Complex ellipticK(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().ellipticK(apcomplex(z)));
  }

  public static Complex erf(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().erf(apcomplex(z)));
  }

  public static Complex erfc(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().erfc(apcomplex(z)));
  }

  public static Complex erfi(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().erfi(apcomplex(z)));
  }

  public static Complex expIntegralE(Complex v, Complex z) {
    return GammaJS.expIntegralE(v, z);
  }

  public static Complex expIntegralEi(Complex z) {
    return GammaJS.expIntegralEi(z);
  }

  public static Complex fibonacci(Complex n, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().fibonacci(apcomplex(n), apcomplex(z)));
  }

  public static Complex fresnelC(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().fresnelC(apcomplex(z)));
  }

  public static Complex fresnelS(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().fresnelS(apcomplex(z)));
  }

  public static Complex gamma(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().gamma(apcomplex(z)));
  }

  public static Complex gamma(Complex a, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().gamma(apcomplex(a), apcomplex(z)));
  }

  public static Complex gamma(Complex a, Complex z0, Complex z1) {
    return toComplex(
        EvalEngine.getApfloatDouble().gamma(apcomplex(a), apcomplex(z0), apcomplex(z1)));
  }

  public static Complex gegenbauerC(Complex v, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().gegenbauerC(apcomplex(v), apcomplex(z)));
  }

  public static Complex gegenbauerC(Complex n, Complex v, Complex z) {
    return toComplex(
        EvalEngine.getApfloatDouble().gegenbauerC(apcomplex(n), apcomplex(v), apcomplex(z)));
  }

  public static Complex harmonicNumber(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().harmonicNumber(apcomplex(z)));
  }

  public static Complex harmonicNumber(Complex z, Complex r) {
    return toComplex(EvalEngine.getApfloatDouble().harmonicNumber(apcomplex(z), apcomplex(r)));
  }

  public static Complex hermiteH(Complex v, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().hermiteH(apcomplex(v), apcomplex(z)));
  }

  public static Complex hypergeometric0F1(Complex a, Complex z) {
    if (a.getImaginary() == 0.0 && z.getImaginary() == 0.0) {
      double m = org.matheclipse.core.numerics.functions.KummerM.hypergeometric0F1(a.getReal(),
          z.getReal());
      if (!Double.isNaN(m)) {
        return new Complex(m);
      }
    }
    return HypergeometricJS.hypergeometric0F1(a, z);
  }

  public static Complex hypergeometric0F1Regularized(Complex a, Complex z) {
    return toComplex(
        EvalEngine.getApfloatDouble().hypergeometric0F1Regularized(apcomplex(a), apcomplex(z)));
  }

  public static Complex hypergeometric1F1(Complex a, Complex b, Complex z) {
    if (a.getImaginary() == 0.0 && b.getImaginary() == 0.0 && z.getImaginary() == 0.0) {
      double m = org.matheclipse.core.numerics.functions.KummerM.hypergeometric1F1(a.getReal(),
          b.getReal(), z.getReal());
      if (!Double.isNaN(m)) {
        return new Complex(m);
      }
    }
    return HypergeometricJS.hypergeometric1F1(a, b, z);
  }

  public static Complex hypergeometric1F1Regularized(Complex a, Complex b, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().hypergeometric1F1Regularized(apcomplex(a),
        apcomplex(b), apcomplex(z)));
  }

  public static Complex hypergeometric2F1(Complex a, Complex b, Complex c, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().hypergeometric2F1(apcomplex(a), apcomplex(b),
        apcomplex(c), apcomplex(z)));
  }

  public static Complex hypergeometric2F1Regularized(Complex a, Complex b, Complex c, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().hypergeometric2F1Regularized(apcomplex(a),
        apcomplex(b), apcomplex(c), apcomplex(z)));
  }

  public static Complex hypergeometricU(Complex a, Complex b, Complex z) {
    if (a.getImaginary() == 0.0 && b.getImaginary() == 0.0 && z.getImaginary() == 0.0) {
      double u = org.matheclipse.core.numerics.functions.TricomiU.hypergeometricU(a.getReal(),
          b.getReal(), z.getReal());
      if (!Double.isNaN(u)) {
        return new Complex(u);
      }
    }
    return toComplex(
        EvalEngine.getApfloatDouble().hypergeometricU(apcomplex(a), apcomplex(b), apcomplex(z)));
  }

  public static Complex jacobiP(Complex n, Complex a, Complex b, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().jacobiP(apcomplex(n), apcomplex(a), apcomplex(b),
        apcomplex(z)));
  }

  public static Complex laguerreL(Complex v, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().laguerreL(apcomplex(v), apcomplex(z)));
  }

  public static Complex laguerreL(Complex n, Complex v, Complex z) {
    return toComplex(
        EvalEngine.getApfloatDouble().laguerreL(apcomplex(n), apcomplex(v), apcomplex(z)));
  }

  public static Complex legendreP(Complex v, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().legendreP(apcomplex(v), apcomplex(z)));
  }

  public static Complex legendreP(Complex v, Complex mu, Complex z) {
    return toComplex(
        EvalEngine.getApfloatDouble().legendreP(apcomplex(v), apcomplex(mu), apcomplex(z)));
  }

  public static Complex legendreQ(Complex v, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().legendreQ(apcomplex(v), apcomplex(z)));
  }

  public static Complex legendreQ(Complex v, Complex mu, Complex z) {
    return toComplex(
        EvalEngine.getApfloatDouble().legendreQ(apcomplex(v), apcomplex(mu), apcomplex(z)));
  }

  public static Complex logBarnesG(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().logBarnesG(apcomplex(z)));
  }

  public static Complex logGamma(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().logGamma(apcomplex(z)));
  }

  public static Complex logIntegral(Complex z) {
    return GammaJS.logIntegral(z);
  }

  public static Complex logisticSigmoid(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().logisticSigmoid(apcomplex(z)));
  }

  public static Complex pochhammer(Complex a, Complex n) {
    return toComplex(EvalEngine.getApfloatDouble().pochhammer(apcomplex(a), apcomplex(n)));
  }

  public static Complex polyGamma(Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().digamma(apcomplex(z)));
  }

  public static Complex polyGamma(Complex n, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().polygamma((long) n.getReal(), apcomplex(z)));
  }

  public static Complex polyLog(Complex n, Complex z) {
    return toComplex(EvalEngine.getApfloatDouble().polylog(apcomplex(n), apcomplex(z)));
  }

  public static Complex sinhIntegral(Complex z) {
    return GammaJS.sinhIntegral(z);
  }

  public static Complex sinIntegral(Complex z) {
    return GammaJS.sinIntegral(z);
  }

  public static Complex struveH(Complex v, Complex z) {
    return BesselJS.struveH(v, z);
  }

  public static Complex struveL(Complex v, Complex z) {
    return BesselJS.struveL(v, z);
  }
}
