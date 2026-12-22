package org.matheclipse.core.reflection.system;

import org.matheclipse.external.apfloat.ApcomplexZetaMath;
import org.matheclipse.external.apfloat.ApfloatFunctions;
import org.matheclipse.external.apfloat.ApfloatNumbers;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.interfaces.INumber;
import org.apfloat.ApfloatRuntimeException;
import org.matheclipse.core.basic.Config;
import org.matheclipse.external.apfloat.ZetaWorkaround;
import org.matheclipse.core.interfaces.Attribute;
import static org.matheclipse.core.expression.F.BernoulliB;
import static org.matheclipse.core.expression.F.C1;
import static org.matheclipse.core.expression.F.C1D2;
import static org.matheclipse.core.expression.F.C2;
import static org.matheclipse.core.expression.F.CComplexInfinity;
import static org.matheclipse.core.expression.F.CN1;
import static org.matheclipse.core.expression.F.CN1D2;
import static org.matheclipse.core.expression.F.Factorial;
import static org.matheclipse.core.expression.F.NIL;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Power;
import static org.matheclipse.core.expression.F.QQ;
import static org.matheclipse.core.expression.F.Times;
import static org.matheclipse.core.expression.F.Zeta;
import static org.matheclipse.core.expression.S.Pi;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.apfloat.FixedPrecisionApfloatHelper;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.CompensatedSum;
import org.matheclipse.core.eval.exception.ThrowException;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractArg12;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.functions.HurwitzZetaKernel;
import org.matheclipse.core.numerics.functions.ZetaJS;

public class Zeta extends AbstractArg12 {

  /**
   * From this real part on a machine argument is summed with the Dirichlet series, which has its
   * terms above the precision of a double then.
   */
  private static final double LARGE_MACHINE_ARGUMENT = 16.0;

  /**
   * Below this even integer the value is written with <code>Pi</code> and a Bernoulli number,
   * whose numerator has thousands of digits from here on.
   */
  private static final int MAX_EVEN_CLOSED_FORM = 1000;

  /**
   * The largest absolute value of an integer-valued inexact second argument for which
   * <code>Zeta(s, a)</code> is reduced to <code>Zeta(s)</code> and a sum of that many terms.
   */
  private static final int MAX_REDUCED_INTEGER = 1000;

  /**
   * <code>Zeta(s)</code> for an <code>s</code> next to the pole at <code>1</code>. The value is
   * <code>1/(s-1)+EulerGamma+...</code>, so it has only as many digits as <code>s-1</code> has,
   * which are fewer than those of <code>s</code> by the number of zeros after the <code>1</code>.
   * A number of fixed precision would show the missing digits filled up with noise:
   * <code>N(Zeta(1+10^-10),30)</code> was wrong from the 21st digit on. The argument is taken as
   * the decimal number it shows, and the digits which are lost are added to it first.
   *
   * @param s the argument
   * @param precision the precision of the result
   * @return <code>null</code> if <code>s</code> is not near to the pole
   */
  private static Apcomplex zetaNearPole(Apcomplex s, long precision) {
    Apcomplex distance = s.subtract(Apcomplex.ONE);
    if (distance.real().signum() == 0 && distance.imag().signum() == 0) {
      return null;
    }
    long lostDigits = 1 - distance.scale();
    if (lostDigits <= 1 || lostDigits > Config.MAX_PRECISION_APFLOAT) {
      return null;
    }
    long workingPrecision = precision + lostDigits + 5;
    Apcomplex extended =
        new Apcomplex(s.real().precision(workingPrecision), s.imag().precision(workingPrecision));
    return ZetaWorkaround.zeta(extended);
  }

  @Override
  public IExpr e1ApfloatArg(Apfloat arg1) {
    FixedPrecisionApfloatHelper h = EvalEngine.getApfloat();
    try {
      // Zeta(a): delegates directly to HurwitzZeta(s, 1)) (in apfloat zeta(a) is hurwitzZeta(a,1))
      Apcomplex nearPole = zetaNearPole(arg1, h.precision());
      if (nearPole != null) {
        return F.num(h.valueOf(nearPole.real()));
      }
      // the Dirichlet series for a large argument
      Apcomplex large = ApcomplexZetaMath.zetaOfLargeRealPart(arg1.precision(h.precision()));
      if (large != null) {
        return F.num(large.real());
      }
      if (arg1.isInteger() && arg1.signum() > 0 && arg1.scale() < 10 && arg1.longValue() >= 2) {
        // integer powers in the alternating series
        return F.num(ApcomplexZetaMath.zetaOfInteger(arg1.longValue(), h.precision(), arg1.radix()));
      }
      Apfloat value = h.zeta(arg1);
      if (value.signum() == 0) {
        // a trivial zero at a negative even integer is the exact 0
        return F.C0;
      }
      return F.num(value);
    } catch (Exception ce) {
      Errors.rethrowsInterruptException(ce);

    }
    return F.NIL;
  }

  @Override
  public IExpr e1ApcomplexArg(Apcomplex arg1) {
    FixedPrecisionApcomplexHelper h = EvalEngine.getApfloat();
    try {
      // Zeta(a): delegates directly to HurwitzZeta(s, 1)) (in apfloat zeta(a) is hurwitzZeta(a,1))
      Apcomplex nearPole = zetaNearPole(arg1, h.precision());
      if (nearPole != null) {
        return F.complexNum(h.valueOf(nearPole));
      }
      final long precision = h.precision();
      Apcomplex large =
          ApcomplexZetaMath.zetaOfLargeRealPart(ApfloatNumbers.precisionOfParts(arg1, precision));
      if (large != null) {
        return F.complexNum(large);
      }
      if (arg1.real().compareTo(REFLECTION_BOUND) < 0) {
        final Apcomplex reflected = ApfloatFunctions.reflectedZeta(arg1, precision);
        if (reflected != null) {
          return F.complexNum(reflected);
        }
      }
      return F.complexNum(h.zeta(arg1));
    } catch (Exception ce) {
      Errors.rethrowsInterruptException(ce);
    }
    return F.NIL;
  }

  /** Below this real part the functional equation gives the value. */
  private static final Apfloat REFLECTION_BOUND = new Apfloat(-1000);

  @Override
  public IExpr e1DblArg(INum num) {
    double machine = HurwitzZetaKernel.hurwitzZeta(num.doubleValue(), 1.0);
    if (!Double.isNaN(machine)) {
      return F.num(machine);
    }
    FixedPrecisionApcomplexHelper h = EvalEngine.getApfloatDouble();
    try {
      if (num.doubleValue() >= LARGE_MACHINE_ARGUMENT) {
        // 1 + 2^-s + ...: the routine of the library doesn't return for 10^10, and is 0 from 10^20
        Apcomplex large = ApcomplexZetaMath
            .zetaOfLargeRealPart(ApfloatNum.apfloatOf(num.doubleValue(), h.precision()));
        if (large != null) {
          return F.num(large.real().doubleValue());
        }
      }
      Apcomplex zeta = h.zeta(num.apfloatValue());
      return F.num(zeta.doubleValue());
    } catch (Exception ce) {
      Errors.rethrowsInterruptException(ce);
    }
    return F.NIL;
  }

  @Override
  public IExpr e1DblComArg(IComplexNum cNum) {
    Complex machine = HurwitzZetaKernel.hurwitzZeta(
        new Complex(cNum.reDoubleValue(), cNum.imDoubleValue()), Complex.ONE);
    if (machine != null) {
      return F.complexNum(machine);
    }
    FixedPrecisionApcomplexHelper h = EvalEngine.getApfloatDouble();
    try {
      if (cNum.reDoubleValue() >= LARGE_MACHINE_ARGUMENT) {
        Apcomplex large = ApcomplexZetaMath.zetaOfLargeRealPart(
            new Apcomplex(ApfloatNum.apfloatOf(cNum.reDoubleValue(), h.precision()),
                ApfloatNum.apfloatOf(cNum.imDoubleValue(), h.precision())));
        if (large != null) {
          return F.complexNum(large.real().doubleValue(), large.imag().doubleValue());
        }
      }
      if (cNum.reDoubleValue() < REFLECTION_BOUND.doubleValue()) {
        // the digits of the double as they are
        final Apcomplex exact = new Apcomplex(ApfloatNum.apfloatOf(cNum.reDoubleValue(), h.precision()),
            ApfloatNum.apfloatOf(cNum.imDoubleValue(), h.precision()));
        final Apcomplex reflected = ApfloatFunctions.reflectedZeta(exact, h.precision());
        if (reflected != null) {
          final double re = reflected.real().doubleValue();
          final double im = reflected.imag().doubleValue();
          // beyond the range of a double: an arbitrary precision number of machine precision
          return Double.isFinite(re) && Double.isFinite(im) ? F.complexNum(re, im)
              : F.complexNum(reflected);
        }
      }
      Apcomplex zeta = h.zeta(cNum.apcomplexValue());
      return F.complexNum(zeta.real().doubleValue(), zeta.imag().doubleValue());
    } catch (Exception ce) {
      Errors.rethrowsInterruptException(ce);
    }
    return F.NIL;
  }

  @Override
  public IExpr e2ApfloatArg(ApfloatNum a1, ApfloatNum a2) {
    // Zeta(s, a) is HurwitzZeta(s, a)
    return HurwitzZeta.e2ApfloatArg(a1, a2);
  }

  @Override
  public IExpr e2ApcomplexArg(ApcomplexNum a1, ApcomplexNum a2) {
    // Zeta(s, a) is HurwitzZeta(s, a)
    return HurwitzZeta.e2ApcomplexArg(a1, a2);
  }

  @Override
  public IExpr e1ObjArg(final IExpr arg1) {
    // a regular point with the value -1/2
    if (arg1.isZero()) {
      // an inexact zero gives -1/2 with the precision of the zero
      return arg1.isInexactNumber() ? numberOfPrecision(CN1D2, (INumber) arg1) : CN1D2;
    }
    if (arg1.isInexactNumber() && ((INumber) arg1).isFuzzyZero()) {
      // a number next to 0, which the series do not reach: -1/2-Log(2*Pi)/2*s
      return F.Plus(CN1D2, F.Times(CN1D2, F.Log(F.Times(F.C2, S.Pi)), arg1));
    }
    if (arg1.isOne()) {
      return CComplexInfinity;
    }
    if (arg1.isMinusOne() && arg1.isInteger()) {
      // -1/12
      return QQ(-1, 12);
    }
    if (arg1.isInteger()) {
      IInteger n = (IInteger) arg1;

      if (!n.isPositive()) {
        if (n.isEven()) {
          return F.C0;
        }
        // http://fungrim.org/entry/51fd98/
        // Zeta(-n) := ((-1)^n/(n + 1))*BernoulliB(n + 1)
        n = n.negate();
        IExpr n1 = n.add(C1);
        return Times(Power(CN1, n), Power(n1, -1), BernoulliB(n1));
      }
      if (n.isEven() && n.isLT(F.ZZ(MAX_EVEN_CLOSED_FORM))) {
        // http://fungrim.org/entry/72ccda/
        // Zeta(2*n) := ((((-1)^(n-1)*2^(-1+2*n)*Pi^(2*n))/(2*n)!)*BernoulliB(2*n)
        n = n.shiftRight(1);
        return Times(Power(CN1, Plus(CN1, n)), Power(C2, Plus(CN1, Times(C2, n))),
            Power(Pi, Times(C2, n)), Power(Factorial(Times(C2, n)), -1), BernoulliB(Times(C2, n)));
      }

    } else if (arg1.isInfinity()) {
      return C1;
    } else if (arg1.isAST(S.ZetaZero, 2) && arg1.first().isInteger() && arg1.first().isPositive()) {
      return F.C0;
    }
    return NIL;
  }

  @Override
  public IExpr e2ObjArg(IExpr s, IExpr a) {
    if (s.isOne() && !a.isDirectedInfinity()) {
      // the pole of the Hurwitz zeta function at s == 1 is there for every a, also a symbolic one:
      // otherwise the derivative -s*Zeta(s+1, a) at s == 0 would be 0*Zeta(1, a) == 0
      return CComplexInfinity;
    }
    if (a.isInexactNumber()) {
      return inexactHurwitzZeta(s, (INumber) a);
    }
    IExpr reduced = reducedHurwitzZeta(s, a);
    if (reduced.isPresent()) {
      return reduced;
    }
    return numericHurwitzZeta(s, a);
  }

  /**
   * <code>Zeta(s, a)</code> for an inexact <code>a</code>. For an integer value of <code>a</code>
   * the value is reduced to <code>Zeta(s)</code> like for the exact integer, which keeps the
   * treatment of <code>Zeta(s)</code> next to the pole and at the trivial zeros; the result is a
   * number of the precision of <code>a</code> then.
   *
   * @param s the first argument
   * @param a the inexact second argument
   * @return <code>F.NIL</code> if no value is computed
   */
  @AllowNIL
  private IExpr inexactHurwitzZeta(IExpr s, INumber a) {
    if (!s.isNumber()) {
      return F.NIL;
    }
    if (a.isNumIntValue()) {
      int aInt = a.re().toIntDefault();
      if (F.isPresent(aInt) && Math.abs(aInt) <= MAX_REDUCED_INTEGER) {
        if (s.isZero() && s.isInexactNumber()) {
          // Zeta(0, a) is 1/2 - a, and -1/2 - a for an integer a <= 0, where the term with
          // k + a == 0 is left out; a zero of given accuracy has no digits to compute with
          IInteger m = F.ZZ(aInt);
          IExpr value = aInt > 0 ? F.C1D2.subtract(m) : F.CN1D2.subtract(m);
          return numberOfPrecision(value, (INumber) s);
        }
        IExpr reduced = reducedHurwitzZeta(s, F.ZZ(aInt));
        if (reduced.isPresent()) {
          if (!s.isInexactNumber()) {
            return numberOfPrecision(reduced, a);
          }
          // the inexact s gives the precision; an exact value is made a number of it, except the
          // exact 0 of a trivial zero
          IExpr value = EvalEngine.get().evaluate(reduced);
          if (value.isZero()) {
            return F.C0;
          }
          if (value.isNumber() && !value.isInexactNumber()) {
            return numberOfPrecision(value, (INumber) s);
          }
          return value;
        }
      }
    }
    return numericHurwitzZeta(s, a);
  }

  /**
   * The reductions of <code>Zeta(s, a)</code> to <code>Zeta(s)</code> for a rational
   * <code>a</code>.
   *
   * @param s the first argument
   * @param a an exact second argument
   * @return <code>F.NIL</code> if no reduction applies
   */
  @AllowNIL
  private static IExpr reducedHurwitzZeta(IExpr s, IExpr a) {
    // Zeta(s, 0) and Zeta(s, 1) evaluate to Zeta(s)
    if (a.isZero() || a.isOne()) {
      return Zeta(s);
    }
    if (a.isMinusOne()) {
      return Plus(C1, Zeta(s));
    }

    if (s.isInteger() && !s.isPositive() && a.isFraction()
        && (a.isPositive() || ((IInteger) s).isEven())) {
      // -BernoulliB(n+1, a)/(n+1) for s == -n. Below zero this function sums the absolute values
      // of k+a, which is the same for an even n only.
      IExpr n1 = F.C1.subtract(s);
      return F.Times(F.CN1, F.Power(n1, F.CN1), F.BernoulliB(n1, a));
    }

    int aInt = a.toIntDefault();
    if (aInt == 1) {
      return F.Zeta(s);
    }
    // Exact Hurwitz Zeta reduction for positive integers > 1
    if (aInt > 1) {
      int sInt = s.toIntDefault();
      if (sInt > 0 && sInt < aInt) {
        // Zeta(s, m) := Zeta(s) - Sum(1/k^s, {k, 1, m-1})
        IExpr sum = F.sum(k -> Power(Power(k, s), -1), 1, aInt - 1);
        return Plus(Zeta(s), Times(CN1, sum));
      }
    }

    int sInt = s.toIntDefault();
    if (F.isPresent(sInt)) {
      if (sInt <= 0 || (sInt % 2) == 0) {
        if (aInt < 0 && aInt != Integer.MIN_VALUE) {
          int n = aInt * -1;
          // Zeta(s, -n) := Zeta(s) + Sum(1/k^s, {k, 1, n})
          return Plus(F.sum(k -> Power(Power(k, s), -1), 1, n), Zeta(s));
        }
      }
    }

    if (a.isNumEqualRational(C2)) {
      return Plus(CN1, Zeta(s));
    }
    if (a.isNumEqualRational(C1D2)) {
      return Times(Plus(CN1, F.Power(F.C2, s)), Zeta(s));
    }
    return F.NIL;
  }

  /**
   * The numeric value of <code>Zeta(s, a)</code> in machine or arbitrary precision mode.
   *
   * @param s the first argument
   * @param a the second argument
   * @return <code>F.NIL</code> outside a numeric mode or for arguments which are not numbers
   */
  @AllowNIL
  private IExpr numericHurwitzZeta(IExpr s, IExpr a) {
    if (!s.isNumber() || !a.isNumber()) {
      return F.NIL;
    }
    EvalEngine engine = EvalEngine.get();
    if (engine.isDoubleMode()) {
      try {
        if (a.re().isPositive()) {
          double sDouble = s.evalfNaN();
          double aDouble = a.evalfNaN();
          if (aDouble < 0.0 || Double.isNaN(sDouble) || Double.isNaN(aDouble)) {
            Complex sc = s.evalfc();
            Complex ac = a.evalfc();
            return F.complexNum(ZetaJS.hurwitzZeta(sc, ac));
          } else {
            if (aDouble >= 0 && sDouble != 1.0) {
              return F.num(ZetaJS.hurwitzZeta(sDouble, aDouble));
            }
          }
        } else if (a.re().isNegative()) {
          double sDouble = s.evalfNaN();
          double aDouble = a.evalfNaN();
          Complex sc = s.evalfc();
          Complex ac = a.evalfc();
          double aReal = ac.getReal();

          if (!Double.isNaN(aReal)) {
            // the definition of Zeta[s, a] when Re(a) <= 0:
            // Zeta[s, a] = Zeta[s, a + m] + Sum[((a + k)^2)^(-s/2), {k, 0, m - 1}]
            // where any term with a + k == 0 is excluded.
            int m = (int) Math.floor(-aReal) + 1;
            if (m > 0 && m <= engine.getIterationLimit()) {
              final CompensatedSum re = new CompensatedSum();
              final CompensatedSum im = new CompensatedSum();
              // Equivalent to -s/2
              Complex negSHalf = sc.divide(new Complex(-2.0));

              for (int k = 0; k < m; k++) {
                Complex ak = ac.add(k);
                // Exclude term where k + a == 0
                if (ak.getReal() == 0.0 && ak.getImaginary() == 0.0) {
                  continue;
                }
                // ((a + k)^2)^(-s/2)
                Complex term = ak.multiply(ak).pow(negSHalf);
                re.add(term.getReal());
                im.add(term.getImaginary());
              }
              Complex sum = new Complex(re.value(), im.value());

              Complex z = ZetaJS.hurwitzZeta(sc, ac.add(m));
              Complex result = z.add(sum);

              // Fallback to complex result if any inputs were complex
              if (Double.isNaN(sDouble) || Double.isNaN(aDouble)) {
                return F.complexNum(result);
              } else {
                if (F.isZero(result.getImaginary())) {
                  return F.num(result.getReal());
                }
                return F.complexNum(result);
              }
            }
          }
        }
      } catch (ValidateException ve) {
        return Errors.printMessage(S.Zeta, ve, engine);
      } catch (ThrowException te) {
        Errors.printMessage(S.Zeta, te, engine);
        return te.getValue();
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        Errors.printMessage(S.Zeta, rex, engine);
      }
      return F.NIL;
    }
    if (engine.isArbitraryMode()) {
      if (a.re().isPositive()) {
        if (s instanceof ApfloatNum && a instanceof ApfloatNum) {
          return exactZero(e2ApfloatArg(((ApfloatNum) s), ((ApfloatNum) a)));
        }
        if (s instanceof ApcomplexNum && a instanceof ApcomplexNum) {
          return exactZero(e2ApcomplexArg((ApcomplexNum) s, (ApcomplexNum) a));
        }
      }
      if (s instanceof INumber && a instanceof INumber) {
        // a real and a complex argument, or a second argument without a positive real part, where
        // the terms with a + k == 0 are left out and the other ones are ((a + k)^2)^(-s/2)
        try {
          // CPD-OFF parallel apfloat Zeta kernels
          Apcomplex value = ApcomplexZetaMath.generalizedZeta(((INumber) s).apcomplexValue(),
              ((INumber) a).apcomplexValue());
          if (value.imag().signum() == 0) {
            return value.real().signum() == 0 ? F.C0 : F.num(value.real());
          }
          return F.complexNum(value);
        } catch (ArithmeticException | ApfloatRuntimeException ex) {
          Errors.rethrowsInterruptException(ex);
        }
      }
      // CPD-ON
    }
    return F.NIL;
  }

  /**
   * The digits to compute with for a precision: an exact number turned into an arbitrary
   * precision number has an infinite precision, and is computed with the precision of the engine.
   *
   * @param precision the precision of a number
   * @return the number of digits
   */
  private static long digitsOf(long precision) {
    if (precision == Apfloat.INFINITE) {
      return EvalEngine.get().getNumericPrecision();
    }
    return Math.max(1L, precision);
  }

  /**
   * The numeric value of an exact expression with the precision of an inexact number.
   *
   * @param value an exact expression
   * @param like a machine or arbitrary precision number
   * @return <code>N(value)</code> or <code>N(value, precision)</code>
   */
  private static IExpr numberOfPrecision(IExpr value, INumber like) {
    if (like instanceof ApfloatNum) {
      return F.N(value, digitsOf(((ApfloatNum) like).precision()));
    }
    if (like instanceof ApcomplexNum) {
      return F.N(value, digitsOf(((ApcomplexNum) like).precision()));
    }
    return F.N(value);
  }

  /**
   * An arbitrary precision zero computed at a zero of the function is the exact 0: it has an
   * infinite precision.
   *
   * @param value a computed value
   * @return the exact <code>0</code> for a zero, otherwise <code>value</code>
   */
  private static IExpr exactZero(IExpr value) {
    return value.isZero() ? F.C0 : value;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.LISTABLE, Attribute.NUMERICFUNCTION);
    super.setUp(newSymbol);
  }

}
