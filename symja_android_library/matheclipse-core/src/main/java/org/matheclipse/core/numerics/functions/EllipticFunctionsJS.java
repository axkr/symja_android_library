package org.matheclipse.core.numerics.functions;

import static org.matheclipse.core.numerics.functions.EllipticIntegralsJS.ellipticK;
import org.hipparchus.complex.Complex;
import org.hipparchus.special.elliptic.jacobi.CopolarC;
import org.hipparchus.special.elliptic.jacobi.CopolarD;
import org.hipparchus.special.elliptic.jacobi.CopolarN;
import org.hipparchus.special.elliptic.jacobi.FieldCopolarC;
import org.hipparchus.special.elliptic.jacobi.FieldCopolarD;
import org.hipparchus.special.elliptic.jacobi.FieldCopolarN;
import org.hipparchus.special.elliptic.jacobi.FieldJacobiElliptic;
import org.hipparchus.special.elliptic.jacobi.JacobiElliptic;
import org.hipparchus.special.elliptic.jacobi.JacobiEllipticBuilder;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.IterationLimitExceeded;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;

/**
 * Ported from JavaScript file <a href=
 * "https://github.com/paulmasson/math/blob/master/src/functions/elliptic-functions.js">elliptic-functions.js</a>
 */
public class EllipticFunctionsJS extends JS {
  private EllipticFunctionsJS() {}

  public static Complex jacobiTheta(int n, double x, double q) {
    return jacobiTheta(n, x, q, SERIES_EPSILON);
  }

  public static Complex jacobiTheta(int n, double x, double q, double tolerance) {
    if (Math.abs(q) >= 1) {
      throw new ArgumentTypeException("unsupported elliptic nome");
    }

    if (n < 1 || n > 4) {
      throw new ArgumentTypeException("undefined Jacobi theta index");
    }

    if (F.isZero(q)) {
      switch (n) {
        case 1:
        case 2:
          return Complex.ZERO;
        case 3:
        case 4:
          return Complex.ONE;
      }
    }
    // dlmf.nist.gov/20.2 to reduce overflow
    if (Math.abs(x) > Math.PI) {

      double p = trunc(x / Math.PI);
      x = x - p * Math.PI;

      switch (n) {
        case 1:
        case 2:
          return new Complex(Math.pow(-1, p)).multiply(jacobiTheta(n, x, q));

        case 3:
        case 4:
          return jacobiTheta(n, x, q);
      }
    }

    long iterationLimit = EvalEngine.get().getIterationLimit();
    switch (n) {
      case 1:
        if (q < 0) {
          return jacobiTheta(n, new Complex(x), new Complex(q));
        }

        if (x == 0.0) {
          return Complex.ZERO;
        }
        double s = 0;
        double p = 1;
        int i = 0;

        // the size of a term is bounded by q^(i^2+i): a sine near 0 does not end the sum
        while (Math.pow(Math.abs(q), (i * i + i)) > tolerance * Math.abs(s) || i == 0) {
          p = Math.pow(-1, i) * Math.pow(q, (i * i + i)) * Math.sin((2 * i + 1) * x);
          s += p;
          if (i++ > iterationLimit && iterationLimit > 0) {
            IterationLimitExceeded.throwIt(i, S.EllipticTheta);
          }
        }
        return new Complex(2 * Math.pow(q, 0.25) * s);
      case 2:
        if (q < 0) {
          return jacobiTheta(n, new Complex(x), new Complex(q));
        }

        s = 0;
        p = 1;
        i = 0;

        // the size of a term is bounded by q^(i^2+i): a cosine near 0 does not end the sum
        while (Math.pow(Math.abs(q), (i * i + i)) > tolerance * Math.abs(s) || i == 0) {
          p = Math.pow(q, (i * i + i)) * Math.cos((2 * i + 1) * x);
          s += p;
          if (i++ > iterationLimit && iterationLimit > 0) {
            IterationLimitExceeded.throwIt(i, S.EllipticTheta);
          }
        }
        return new Complex(2 * Math.pow(q, 0.25) * s);
      case 3:
        s = 0;
        p = 1;
        i = 1;
        // the size of a term is bounded by q^(i^2), the value is 1 + 2*s
        while (Math.pow(Math.abs(q), (i * i)) > tolerance * Math.abs(1 + 2 * s)) {
          p = Math.pow(q, (i * i)) * Math.cos(2 * i * x);
          s += p;
          if (i++ > iterationLimit && iterationLimit > 0) {
            IterationLimitExceeded.throwIt(i, S.EllipticTheta);
          }
        }
        return new Complex(1 + 2 * s);
      case 4:
        s = 0;
        p = 1;
        i = 1;

        // the size of a term is bounded by q^(i^2), the value is 1 + 2*s
        while (Math.pow(Math.abs(q), (i * i)) > tolerance * Math.abs(1 + 2 * s)) {
          p = Math.pow(-q, (i * i)) * Math.cos(2 * i * x);
          s += p;
          if (i++ > iterationLimit && iterationLimit > 0) {
            IterationLimitExceeded.throwIt(i, S.EllipticTheta);
          }
        }

        return new Complex(1 + 2 * s);
    }
    throw new ArgumentTypeException("undefined Jacobi theta index");
  }

  public static Complex jacobiTheta(int n, Complex x, Complex q) {
    return jacobiTheta(n, x, q, SERIES_EPSILON);
  }

  public static Complex jacobiTheta(int n, Complex x, Complex q, double tolerance) {

    if (cabs(q) >= 1) {
      throw new ArgumentTypeException("unsupported elliptic nome");
    }

    if (n < 1 || n > 4) {
      throw new ArgumentTypeException("undefined Jacobi theta index");
    }

    if (F.isZero(q)) {
      switch (n) {
        case 1:
        case 2:
          return Complex.ZERO;
        case 3:
        case 4:
          return Complex.ONE;
      }
    }

    Complex piTau = q.log().divide(Complex.I);

    // dlmf.nist.gov/20.2 to reduce overflow
    if (Math.abs(x.getImaginary()) > Math.abs(piTau.getImaginary())
        || Math.abs(x.getReal()) > Math.PI) {

      double pt = trunc(x.getImaginary() / piTau.getImaginary());
      x = x.subtract(piTau.multiply(pt));

      double p = trunc(x.getReal() / Math.PI);
      x = x.subtract(p * Math.PI);

      Complex qFactor = q.pow(-pt * pt);
      Complex eFactor = x.multiply(Complex.I).multiply(-2 * pt).exp();

      // factors can become huge, so chop spurious parts first
      switch (n) {
        case 1:
          return qFactor.multiply(eFactor).multiply(F.chopComplex(jacobiTheta(n, x, q), Config.SPECIAL_FUNCTIONS_TOLERANCE))
              .multiply(Math.pow((-1), (p + pt)));

        case 2:
          return qFactor.multiply(eFactor).multiply(F.chopComplex(jacobiTheta(n, x, q), Config.SPECIAL_FUNCTIONS_TOLERANCE))
              .multiply(Math.pow((-1), p));

        case 3:
          return qFactor.multiply(eFactor).multiply(F.chopComplex(jacobiTheta(n, x, q), Config.SPECIAL_FUNCTIONS_TOLERANCE));
        case 4:
          return qFactor.multiply(eFactor).multiply(F.chopComplex(jacobiTheta(n, x, q), Config.SPECIAL_FUNCTIONS_TOLERANCE))
              .multiply(Math.pow((-1), pt));
      }
    }
    Complex s = Complex.ZERO;
    Complex p = Complex.ONE;
    long iterationLimit = EvalEngine.get().getIterationLimit();
    int i = 0;
    switch (n) {
      case 1:
        if (x.isZero()) {
          return Complex.ZERO;
        }
        while (p.norm() > tolerance * s.norm() || (s.isZero() && !p.isZero())) {
          p = q.pow(i * i + i).multiply(x.multiply(2 * i + 1).sin()).multiply(Math.pow(-1, i));
          s = s.add(p);
          if (i++ > iterationLimit && iterationLimit > 0) {
            IterationLimitExceeded.throwIt(i, S.EllipticTheta);
          }
        }

        return q.pow(0.25).multiply(s).multiply(2);
      case 2:
        while (p.norm() > tolerance * s.norm() || (s.isZero() && !p.isZero())) {
          p = q.pow(i * i + i).multiply(x.multiply(2 * i + 1).cos());
          s = s.add(p);
          if (i++ > iterationLimit && iterationLimit > 0) {
            IterationLimitExceeded.throwIt(i, S.EllipticTheta);
          }
        }
        return q.pow(0.25).multiply(s).multiply(2);
      case 3:
        i = 1;
        while (p.norm() > tolerance * s.multiply(2.0).add(1.0).norm()) {
          p = q.pow(i * i).multiply(x.multiply(2 * i).cos());
          s = s.add(p);
          if (i++ > iterationLimit && iterationLimit > 0) {
            IterationLimitExceeded.throwIt(i, S.EllipticTheta);
          }
        }
        return s.multiply(2.0).add(1.0);
      case 4:
        i = 1;
        while (p.norm() > tolerance * s.multiply(2.0).add(1.0).norm()) {
          p = q.negate().pow(i * i).multiply(x.multiply(2 * i).cos());
          s = s.add(p);
          if (i++ > iterationLimit && iterationLimit > 0) {
            IterationLimitExceeded.throwIt(i, S.EllipticTheta);
          }
        }
        return s.multiply(2.0).add(1.0);
    }

    throw new ArgumentTypeException("undefined Jacobi theta index");
  }

  public static Complex ellipticNome(Complex m) {
    return EllipticIntegralsJS.ellipticK(m.negate().add(1.0)).multiply(-Math.PI)
        .divide(EllipticIntegralsJS.ellipticK(m)).exp();
  }

  public static Complex ellipticNome(double m) {
    if (m > 1) {
      return ellipticNome(new Complex(m));
    }
    if (m < 0) {
      return EllipticIntegralsJS.ellipticK(1.0 / (1.0 - m))
          .divide(EllipticIntegralsJS.ellipticK(m / (m - 1.0))).multiply(-Math.PI).exp().negate();
    }
    return EllipticIntegralsJS.ellipticK(1 - m).divide(EllipticIntegralsJS.ellipticK(m))
        .multiply(-Math.PI).exp();
  }

  public static Complex jacobiSC(Complex x, Complex m) {
    final FieldJacobiElliptic<Complex> je = JacobiEllipticBuilder.build(m);
    final FieldCopolarC<Complex> valuesC = je.valuesC(x);
    return valuesC.sc();
  }

  public static double jacobiSC(double x, double m) {
    final JacobiElliptic je = JacobiEllipticBuilder.build(m);
    final CopolarC valuesC = je.valuesC(x);
    return valuesC.sc();
  }

  public static Complex jacobiSD(Complex x, Complex m) {
    final FieldJacobiElliptic<Complex> je = JacobiEllipticBuilder.build(m);
    final FieldCopolarD<Complex> valuesD = je.valuesD(x);
    return valuesD.sd();
  }

  public static double jacobiSD(double x, double m) {
    final JacobiElliptic je = JacobiEllipticBuilder.build(m);
    final CopolarD valuesD = je.valuesD(x);
    return valuesD.sd();
  }

  /**
   * JacobiSN function for complex values.
   *
   * @param x
   * @param m
   * @return
   */
  public static Complex jacobiSN(Complex x, Complex m) {
    final FieldJacobiElliptic<Complex> je = JacobiEllipticBuilder.build(m);
    final FieldCopolarN<Complex> valuesN = je.valuesN(x);
    return valuesN.sn();
    // Complex q = ellipticNome(m);
    //
    // // if ( m > 1 || isComplex(x) || isComplex(m) ) {
    //
    // Complex a2 = jacobiTheta(3, Complex.ZERO, q);
    // a2 = a2.multiply(a2);
    // Complex t = x.divide(a2);
    //
    // return jacobiTheta(3, Complex.ZERO, q)
    // .divide(jacobiTheta(2, Complex.ZERO, q))
    // .multiply(jacobiTheta(1, t, q).divide(jacobiTheta(4, t, q)));
  }

  /**
   * JacobiSN function for real values.
   *
   * @param x
   * @param m
   * @return
   */
  public static double jacobiSN(double x, double m) {
    final JacobiElliptic je = JacobiEllipticBuilder.build(m);
    final CopolarN valuesN = je.valuesN(x);
    return valuesN.sn();
    // if (m > 1) {
    // return jacobiSN(new Complex(x), new Complex(m));
    // }
    //
    // // dlmf.nist.gov/22.5#ii
    // if (m == 0) {
    // return new Complex(Math.sin(x));
    // }
    // if (m == 1) {
    // return new Complex(Math.tanh(x));
    // }
    //
    // Complex q = ellipticNome(new Complex(m));
    // Complex a2 = jacobiTheta(3, Complex.ZERO, q);
    // a2 = a2.multiply(a2);
    // Complex t = new Complex(x).divide(a2);
    //
    // if (m < 0) {
    // return jacobiTheta(3, Complex.ZERO, q)
    // .divide(jacobiTheta(4, t, q))
    // .multiply(jacobiTheta(1, t, q).divide(jacobiTheta(2, Complex.ZERO, q)).getReal());
    // }
    // return jacobiTheta(3, Complex.ZERO, q)
    // .divide(jacobiTheta(2, Complex.ZERO, q))
    // .multiply(jacobiTheta(1, t, q).divide(jacobiTheta(4, t, q)));
  }

  /**
   * JacobiCN function for real values.
   *
   * @param x
   * @param m
   * @return
   */
  public static Complex jacobiCN(Complex x, Complex m) {
    final FieldJacobiElliptic<Complex> je = JacobiEllipticBuilder.build(m);
    final FieldCopolarN<Complex> valuesN = je.valuesN(x);
    return valuesN.cn();
    // Complex q = ellipticNome(m);
    // // if ( m > 1 || isComplex(x) || isComplex(m) ) {
    // Complex a2 = jacobiTheta(3, Complex.ZERO, q);
    // a2 = a2.multiply(a2);
    // Complex t = x.divide(a2);
    //
    // return jacobiTheta(4, Complex.ZERO, q)
    // .divide(jacobiTheta(2, Complex.ZERO, q))
    // .multiply(jacobiTheta(2, t, q).divide(jacobiTheta(4, t, q)));
  }

  /**
   * JacobiCN function for real values.
   *
   * @param x
   * @param m
   * @return
   */
  public static double jacobiCN(double x, double m) {
    final JacobiElliptic je = JacobiEllipticBuilder.build(m);
    final CopolarN valuesN = je.valuesN(x);
    return valuesN.cn();
    // if (m > 1) {
    // return jacobiCN(new Complex(x), new Complex(m));
    // }
    //
    // // dlmf.nist.gov/22.5#ii
    // if (m == 0) {
    // return new Complex(Math.cos(x));
    // }
    // if (m == 1) {
    // // sech(x)
    // return new Complex(1.0D / Math.cosh(x));
    // }
    //
    // Complex q = ellipticNome(new Complex(m));
    // Complex a2 = jacobiTheta(3, Complex.ZERO, q);
    // a2 = a2.multiply(a2);
    // Complex t = new Complex(x).divide(a2);
    //
    // if (m < 0) {
    // return jacobiTheta(4, Complex.ZERO, q)
    // .divide(jacobiTheta(4, t, q))
    // .multiply(jacobiTheta(2, t, q).divide(jacobiTheta(2, Complex.ZERO, q)).getReal());
    // }
    // return jacobiTheta(4, Complex.ZERO, q)
    // .divide(jacobiTheta(2, Complex.ZERO, q))
    // .multiply(jacobiTheta(2, t, q).divide(jacobiTheta(4, t, q)));
  }

  public static Complex jacobiCD(Complex x, Complex m) {
    final FieldJacobiElliptic<Complex> je = JacobiEllipticBuilder.build(m);
    final FieldCopolarD<Complex> valuesD = je.valuesD(x);
    return valuesD.cd();
  }

  public static double jacobiCD(double x, double m) {
    final JacobiElliptic je = JacobiEllipticBuilder.build(m);
    final CopolarD valuesD = je.valuesD(x);
    return valuesD.cd();
  }

  /**
   * JacobiDN function for complex values.
   *
   * @param x
   * @param m
   * @return
   */
  public static Complex jacobiDN(Complex x, Complex m) {
    final FieldJacobiElliptic<Complex> je = JacobiEllipticBuilder.build(m);
    final FieldCopolarN<Complex> valuesN = je.valuesN(x);
    return valuesN.dn();
    // Complex q = ellipticNome(m);
    //
    // // if ( m > 1 || isComplex(x) || isComplex(m) ) {
    //
    // Complex a2 = jacobiTheta(3, Complex.ZERO, q);
    // a2 = a2.multiply(a2);
    // Complex t = x.divide(a2);
    //
    // return jacobiTheta(4, Complex.ZERO, q)
    // .divide(jacobiTheta(3, Complex.ZERO, q))
    // .multiply(jacobiTheta(3, t, q).divide(jacobiTheta(4, t, q)));
  }

  /**
   * JacobiDN function for real values.
   *
   * @param x
   * @param m
   * @return
   */
  public static double jacobiDN(double x, double m) {
    final JacobiElliptic je = JacobiEllipticBuilder.build(m);
    final CopolarN valuesN = je.valuesN(x);
    return valuesN.dn();
    // if (m > 1) {
    // return jacobiDN(new Complex(x), new Complex(m));
    // }
    //
    // // dlmf.nist.gov/22.5#ii
    // if (m == 0) {
    // return Complex.ONE;
    // }
    // if (m == 1) {
    // // sech(x)
    // return new Complex(1.0D / Math.cosh(x));
    // }
    //
    // Complex q = ellipticNome(new Complex(m));
    // Complex a2 = jacobiTheta(3, Complex.ZERO, q);
    // a2 = a2.multiply(a2);
    // Complex t = new Complex(x).divide(a2);
    //
    // return jacobiTheta(4, Complex.ZERO, q)
    // .divide(jacobiTheta(3, Complex.ZERO, q))
    // .multiply(jacobiTheta(3, t, q).divide(jacobiTheta(4, t, q)));
  }

  public static Complex jacobiAmplitude(Complex x, Complex m) {
    if (m.getReal() > 1.0) {
      return jacobiAmplitudeAboveOne(x, m);
    }
    if (x.getReal() < 0.0 || (x.getReal() == 0.0 && x.getImaginary() < 0.0)) {
      // odd in x, which also settles the ties between Pi and -Pi on the imaginary axis
      return jacobiAmplitude(x.negate(), m).negate();
    }

    // am(x + 2 K) = am(x) + Pi moves x into the strip around 0; there the amplitude is the angle
    // whose sine and cosine are sn and cn, which a shift by an imaginary period may both flip
    Complex twoK = m.getImaginary() == 0.0
        ? new Complex(2.0 * EllipticIntegralsJS.ellipticK(m.getReal()).getReal())
        : EllipticIntegralsJS.ellipticK(m).multiply(2.0);
    long n = Math.round(x.divide(twoK).getReal());
    Complex y = x.subtract(twoK.multiply(n));
    Complex amplitude = amplitudeOf(jacobiSN(y, m), jacobiCN(y, m)).add(n * Math.PI);
    // the branch whose real part is nearest to Pi times the coordinate of x along 2 K
    double alpha = latticeCoordinate(x, m, twoK);
    long turns = Math.round((Math.PI * alpha - amplitude.getReal()) / (2.0 * Math.PI));
    return turns == 0 ? amplitude : amplitude.add(2.0 * Math.PI * turns);
  }

  /**
   * The real coordinate <code>&alpha;</code> of <code>x = &alpha; 2K + &beta; 2iK'</code> in the
   * period lattice, with <code>K = K(m)</code> and <code>iK' = i K(1 - m)</code>. For a real
   * <code>m &lt; 0</code> the period is <code>iK' = K + i P</code> with
   * <code>P = K(1/(1 - m))/&radic;(1 - m)</code>, the limit from <code>Im(m) &gt; 0</code>:
   * <code>K(1 - m)</code> has its cut there, below it the period is <code>-K + i P</code>; for a
   * real <code>m &ge; 0</code> it is imaginary and <code>&alpha; = Re(x)/(2K)</code>.
   */
  private static double latticeCoordinate(Complex x, Complex m, Complex twoK) {
    if (m.getImaginary() == 0.0) {
      double alpha = x.getReal() / twoK.getReal();
      double mr = m.getReal();
      if (mr >= 0.0 || x.getImaginary() == 0.0) {
        return alpha;
      }
      double twoP =
          2.0 * EllipticIntegralsJS.ellipticK(1.0 / (1.0 - mr)).getReal() / Math.sqrt(1.0 - mr);
      return alpha - x.getImaginary() / twoP;
    }
    Complex twoIKp = EllipticIntegralsJS.ellipticK(Complex.ONE.subtract(m)).multiply(Complex.I)
        .multiply(2.0);
    double det = twoK.getReal() * twoIKp.getImaginary() - twoK.getImaginary() * twoIKp.getReal();
    return (x.getReal() * twoIKp.getImaginary() - x.getImaginary() * twoIKp.getReal()) / det;
  }

  /**
   * The angle with the sine <code>sn</code> and the cosine <code>cn</code> whose real part is in
   * <code>(-&pi;, &pi;]</code>: <code>-i log(cn + i sn)</code>, which unlike the ArcSin of
   * <code>sn</code> keeps its digits where <code>sn</code> is near <code>&plusmn;1</code>.
   */
  private static Complex amplitudeOf(Complex sn, Complex cn) {
    return cn.add(sn.multiply(Complex.I)).log().multiply(Complex.I).negate();
  }

  /**
   * The amplitude for a parameter with <code>Re(m) &gt; 1</code>, continuous with the real case
   * <code>m &gt; 1</code>: with <code>&phi; = am(&radic;m x, 1/m)</code> the value is
   * the angle with the sine <code>sin(&phi;)/&radic;m</code> and the cosine <code>cn(x, m)</code>
   * plus <code>2&pi;</code> times the nearest integer of <code>Re(&phi;)/(2&pi;)</code>, odd in
   * <code>x</code>.
   */
  private static Complex jacobiAmplitudeAboveOne(Complex x, Complex m) {
    if (x.getReal() < 0.0 || (x.getReal() == 0.0 && x.getImaginary() < 0.0)) {
      return jacobiAmplitudeAboveOne(x.negate(), m).negate();
    }
    Complex k = m.sqrt();
    Complex outer = jacobiAmplitude(x.multiply(k), m.reciprocal());
    long turns = Math.round(outer.getReal() / (2.0 * Math.PI));
    return amplitudeOf(outer.sin().divide(k), jacobiCN(x, m)).add(2.0 * Math.PI * turns);
  }

  public static Complex jacobiAmplitude(double x, double m) {
    if (m > 1) {
      return Complex.valueOf(jacobiAmplitudeAboveOne(x, m));
    }

    Complex K = EllipticIntegralsJS.ellipticK(m);
    long n = Math.round(x / 2.0 / K.getReal()); // ??? .getReal() inserted
    x = x - 2 * n * K.getReal(); // ??? .getReal() inserted

    // the angle from sn and cn keeps its digits where sn is near +-1
    return Complex.valueOf(Math.atan2(jacobiSN(x, m), jacobiCN(x, m)) + (n * Math.PI));
  }

  /**
   * The amplitude for a real parameter <code>m &gt; 1</code>, where <code>sn(x, m)</code> stays
   * between <code>&plusmn;1/&radic;m</code>: the angle <code>arcsin(sn(|x|, m))</code> taken in
   * <code>[0, 2&pi;)</code> plus <code>2&pi;</code> for every full real period
   * <code>4 K(1/m)/&radic;m</code> of <code>sn</code> in <code>|x|</code>, odd in <code>x</code>.
   * Uses <code>sn(x, m) = sn(&radic;m x, 1/m)/&radic;m</code>.
   */
  private static double jacobiAmplitudeAboveOne(double x, double m) {
    if (x == 0.0) {
      return x;
    }
    double k = Math.sqrt(m);
    double reciprocal = 1.0 / m;
    double w = k * Math.abs(x);
    double period = 4.0 * EllipticIntegralsJS.ellipticK(reciprocal).getReal();
    double n = Math.floor(w / period);
    double amplitude = Math.asin(jacobiSN(w - n * period, reciprocal) / k);
    if (amplitude < 0.0) {
      amplitude += 2.0 * Math.PI;
    }
    amplitude += 2.0 * Math.PI * n;
    return x < 0.0 ? -amplitude : amplitude;
  }

  private static Complex cubicTrigSolution(Complex p, Complex q, int n) {
    // p, q both negative in defining cubic
    return p.sqrt().multiply(q.multiply(p.pow(-1.5)).multiply(3.0 * Math.sqrt(3.0) / 2.0).acos()
        .divide(3.0).subtract(2.0 * Math.PI * n / 3.0).cos()).multiply(2.0 / Math.sqrt(3));
  }

  /** The primitive cube root of unity <code>(-1+I*Sqrt(3))/2</code>. */
  private static final Complex CUBE_ROOT_OF_UNITY = new Complex(-0.5, Math.sqrt(3.0) / 2.0);

  /**
   * The three roots of <code>4*t^3-g2*t-g3</code>, i.e. of the depressed cubic
   * <code>t^3-(g2/4)*t-(g3/4)</code>.
   *
   * @param g2 the first Weierstrass invariant
   * @param g3 the second Weierstrass invariant
   */
  public static Complex[] weierstrassRoots(Complex g2, Complex g3) {
    g2 = g2.divide(4);
    g3 = g3.divide(4);

    if (g2.getReal() == 0.0 && g2.getImaginary() == 0.0) {
      // the equianharmonic case: t^3-g3/4 == 0 is solved by the cube roots of g3/4.
      // cubicTrigSolution() cannot be used here, because it evaluates (g2/4)^(-3/2)
      Complex e1 = g3.pow(1.0 / 3.0);
      Complex e2 = e1.multiply(CUBE_ROOT_OF_UNITY);
      Complex e3 = e2.multiply(CUBE_ROOT_OF_UNITY);
      return new Complex[] {e1, e2, e3};
    }

    Complex e1 = cubicTrigSolution(g2, g3, 0);
    Complex e2 = cubicTrigSolution(g2, g3, 1);
    Complex e3 = cubicTrigSolution(g2, g3, 2);

    return new Complex[] {e1, e2, e3};
  }

  public static Complex[] weierstrassHalfPeriods(Complex g2, Complex g3) {

    Complex[] sol = weierstrassRoots(g2, g3);
    Complex e1 = sol[0];
    Complex e2 = sol[1];
    Complex e3 = sol[2];
    Complex lambda = e1.subtract(e3).sqrt();
    Complex m = e2.subtract(e3).divide(e1.subtract(e3));

    Complex w1 = ellipticK(m).divide(lambda);
    Complex w3 = Complex.I.multiply(ellipticK(Complex.ONE.subtract(m))).divide(lambda);

    return new Complex[] {w1, w3};

    // Complex e1 = sol[0];
    // Complex e2 = sol[1];
    // Complex e3 = sol[2];
    // Complex w1 = inverseWeierstrassP(e1, g2, g3);
    // Complex w2 = inverseWeierstrassP(e2, g2, g3);
    // Complex w3 = inverseWeierstrassP(e3, g2, g3);
    //
    // Complex[] w = new Complex[] { w1, w2, w3 };
    // Arrays.sort(w, (a, b) -> (int) Math.signum((a.abs() - b.abs())));
    // // w.sort( (a,b) => abs(a) - abs(b) );
    // Complex smallest = w[0];
    // Complex[] v = new Complex[] { w[1], w[2], //
    // w[1].subtract(smallest), w[2].subtract(smallest) };
    // // w.sort( (a,b) => abs(a) - abs(b) );
    // Arrays.sort(v, (a, b) -> (int) Math.signum((a.abs() - b.abs())));
    // return new Complex[] { smallest, v[0] };

  }

  public static Complex[] weierstrassInvariants(Complex w1, Complex w3) {

    Complex ratio = w3.divide(w1);
    if (ratio.getImaginary() < 0) {
      // the same lattice with the upper half plane as the place of the quotient
      Complex temp = w1;
      w1 = w3;
      w3 = temp;
      ratio = w3.divide(w1);
    }

    Complex q = Complex.I.multiply(Math.PI).multiply(ratio).exp();

    // en.wikipedia.org/wiki/Weierstrass's_elliptic_functions
    // modified for input of half periods

    Complex a = jacobiTheta(2, Complex.ZERO, q);
    Complex b = jacobiTheta(3, Complex.ZERO, q);

    Complex aPow4 = a.multiply(a);
    aPow4 = aPow4.multiply(aPow4);
    Complex aPow8 = aPow4.multiply(aPow4);

    Complex bPow4 = b.multiply(b);
    bPow4 = bPow4.multiply(bPow4);
    Complex bPow8 = bPow4.multiply(bPow4);

    Complex g2 =
        w1.multiply(2).pow(-4).multiply(aPow8.add(aPow4.multiply(bPow4).negate()).add(bPow8))
            .multiply(4.0 / 3.0 * Math.pow(Math.PI, 4));

    Complex g3 = w1.multiply(2.0).pow(-6.0).multiply(8.0 / 27.0 * Math.pow(Math.PI, 6.0))
        .multiply(a.pow(12).add(aPow8.multiply(bPow4).multiply(-1.5))
            .add(aPow4.multiply(bPow8).multiply(-1.5)).add(b.pow(12)));


    return new Complex[] {g2, g3};
  }

  public static Complex weierstrassP(Complex x, Complex g2, Complex g3) {

    // if ( !isComplex(x) ) x = complex(x);

    Complex[] sol = weierstrassRoots(g2, g3);
    Complex e1 = sol[0];
    Complex e2 = sol[1];
    Complex e3 = sol[2];
    // Whittaker & Watson, Section 22.351

    Complex m = e2.subtract(e3).divide(e1.subtract(e3));

    Complex pow = jacobiSN(x.multiply(e1.subtract(e3).sqrt()), m).reciprocal();
    pow = pow.multiply(pow);
    return e3.add(e1.subtract(e3).multiply(pow));
  }

  public static Complex weierstrassPPrime(Complex x, Complex g2, Complex g3) {

    // if ( !isComplex(x) ) x = complex(x);

    Complex[] sol = weierstrassRoots(g2, g3);
    Complex e1 = sol[0];
    Complex e2 = sol[1];
    Complex e3 = sol[2];

    // Whittaker & Watson, Section 22.351

    Complex m = e2.subtract(e3).divide(e1.subtract(e3));

    Complex argument = x.multiply(e1.subtract(e3).sqrt());

    return e1.subtract(e3).pow(1.5).multiply(jacobiCN(argument, m)).multiply(jacobiDN(argument, m))
        .multiply(jacobiSN(argument, m).pow(-3)).multiply(-2);
  }

  public static Complex inverseWeierstrassP(Complex x, Complex g2, Complex g3) {

    Complex[] sol = weierstrassRoots(g2, g3);
    Complex e1 = sol[0];
    Complex e2 = sol[1];
    Complex e3 = sol[2];

    // Johansson arxiv.org/pdf/1806.06725.pdf p.17
    // sign of imaginary part on real axis differs from MMA

    return EllipticIntegralsJS.carlsonRF(x.subtract(e1), x.subtract(e2), x.subtract(e3));
  }
}
