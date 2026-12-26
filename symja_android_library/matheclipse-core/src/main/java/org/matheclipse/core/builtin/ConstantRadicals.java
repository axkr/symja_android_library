package org.matheclipse.core.builtin;

import java.util.function.Predicate;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;

/**
 * The normal form of a root of positive exact constants like <code>Pi</code>, <code>Log(2)</code> or
 * <code>1+Sqrt(2)</code>:
 *
 * <ul>
 * <li>all constants with the same exponent, up to its sign, are in one radicand:
 * <code>Sqrt(2/Pi)</code>;
 * <li>the radicand has no power other than reciprocals: <code>Sqrt(2)*Pi</code> for
 * <code>Sqrt(2*Pi^2)</code>;
 * <li>the exponent is negative only for a radicand without denominator:
 * <code>Sqrt(Pi/2)</code> for <code>1/Sqrt(2/Pi)</code>, but <code>1/Sqrt(2*Pi)</code>;
 * <li>powers of one constant are combined: <code>Sqrt(2)*Pi^(3/2)</code> for
 * <code>Pi*Sqrt(2*Pi)</code>.
 * </ul>
 */
final class ConstantRadicals {

  private static final Predicate<IExpr> INEXACT = x -> x.isInexactNumber();

  private ConstantRadicals() {}

  /** Whether the expression is a positive exact constant, but no number. */
  private static boolean isConstant(IExpr x) {
    return !x.isNumber() && x.isNumericFunction(true) && x.isFree(INEXACT, false)
        && x.isPositiveResult();
  }

  private static boolean isPositiveRational(IExpr x) {
    return x.isRational() && x.isPositive();
  }

  private static boolean isPositiveFactor(IExpr x) {
    return isPositiveRational(x) || isConstant(x);
  }

  /** Whether the expression is a positive exact constant or a product of them. */
  private static boolean isRadicand(IExpr x) {
    return x.isTimes() ? ((IAST) x).forAll(ConstantRadicals::isPositiveFactor)
        : isPositiveFactor(x);
  }

  /** Whether the exponent is a fraction between <code>-1</code> and <code>1</code>. */
  private static boolean isRootExponent(IExpr exponent) {
    return exponent.isFraction() && ((IFraction) exponent).abs().isLT(F.C1);
  }

  private static boolean isReciprocal(IExpr factor) {
    return factor.isPower() && factor.exponent().isReal() && factor.exponent().isNegative();
  }

  /**
   * The normal form of <code>radicand^exponent</code> for a product.
   *
   * @return {@link F#NIL} if the power is in normal form or a factor is no positive exact constant
   */
  static @AllowNIL IExpr power(IAST radicand, IFraction exponent) {
    if (!isRootExponent(exponent) || !radicand.isNumericFunction(true) || !isRadicand(radicand)) {
      return F.NIL;
    }
    boolean numerator = false;
    boolean denominator = false;
    boolean splits = false;
    for (int i = 1; i < radicand.size(); i++) {
      final IExpr factor = radicand.get(i);
      if (factor.isRational()) {
        numerator |= !((IRational) factor).numerator().isOne();
        denominator |= !((IRational) factor).denominator().isOne();
      } else if (isReciprocal(factor)) {
        denominator = true;
      } else {
        numerator = true;
      }
      splits |= isIntegerPower(factor);
    }
    if (splits) {
      final IASTAppendable result = F.TimesAlloc(radicand.size());
      final IASTAppendable rest = F.TimesAlloc(radicand.size());
      for (int i = 1; i < radicand.size(); i++) {
        final IExpr factor = radicand.get(i);
        if (isIntegerPower(factor)) {
          result.append(F.Power(factor.base(), factor.exponent().times(exponent)));
        } else {
          rest.append(factor);
        }
      }
      if (rest.argSize() > 0) {
        result.append(F.Power(rest.oneIdentity1(), exponent));
      }
      return result;
    }
    if (denominator && (!numerator || exponent.isNegative())) {
      return F.Power(radicand.mapThread(F.Power(F.Slot1, F.CN1), 1), exponent.negate());
    }
    return F.NIL;
  }

  /** <code>u^k</code> with a positive base and an integer <code>k</code> other than -1. */
  private static boolean isIntegerPower(IExpr factor) {
    return factor.isPower() && factor.exponent().isInteger() && !factor.exponent().isMinusOne()
        && isConstant(factor.base());
  }

  /**
   * The normal form of <code>base1^exponent1 * base2^exponent2</code>.
   *
   * @return {@link F#NIL} if the powers don't combine
   */
  static @AllowNIL IExpr times(IExpr base1, IExpr exponent1, IExpr base2, IExpr exponent2) {
    final boolean root1 = isRootExponent(exponent1);
    final boolean root2 = isRootExponent(exponent2);
    if (!root1 && !root2) {
      return F.NIL;
    }
    if (root2 && base2.isTimes()) {
      final IExpr result = sharedConstant(base1, exponent1, (IAST) base2, (IFraction) exponent2);
      if (result.isPresent()) {
        return result;
      }
    }
    if (root1 && base1.isTimes()) {
      final IExpr result = sharedConstant(base2, exponent2, (IAST) base1, (IFraction) exponent1);
      if (result.isPresent()) {
        return result;
      }
    }
    if (root1 && root2 && exponent1.negate().equals(exponent2)
        && !(base1.isRational() && base2.isRational()) && base1.isNumericFunction(true)
        && base2.isNumericFunction(true) && isRadicand(base1) && isRadicand(base2)) {
      final IExpr ratio = rationalRatio(base1, base2);
      if (ratio.isPresent()) {
        return F.Power(ratio, exponent1);
      }
      return exponent1.isNegative() ? F.Power(F.Divide(base2, base1), exponent2)
          : F.Power(F.Divide(base1, base2), exponent1);
    }
    return F.NIL;
  }

  /**
   * The rational number <code>sum1/sum2</code> for two sums, <code>2</code> for
   * <code>(2+2*Pi)/(1+Pi)</code>.
   */
  private static @AllowNIL IExpr rationalRatio(IExpr sum1, IExpr sum2) {
    if (!sum1.isPlus() || !sum2.isPlus() || sum1.argSize() != sum2.argSize()) {
      return F.NIL;
    }
    final EvalEngine engine = EvalEngine.get();
    final IExpr ratio = engine.evaluate(F.Divide(sum1.first(), sum2.first()));
    return ratio.isRational() && engine.evaluate(F.Expand(F.Times(ratio, sum2))).equals(sum1)
        ? ratio
        : F.NIL;
  }

  /**
   * <code>u^exponent * (c*u)^root</code> is <code>c^root * u^(exponent+root)</code> and
   * <code>u^exponent * (c/u)^root</code> is <code>c^root * u^(exponent-root)</code>.
   */
  private static @AllowNIL IExpr sharedConstant(IExpr u, IExpr exponent, IAST radicand,
      IFraction root) {
    if (u.isNumber() || u.isTimes() || exponent.isInexactNumber()) {
      return F.NIL;
    }
    for (int i = 1; i < radicand.size(); i++) {
      final IExpr factor = radicand.get(i);
      final boolean reciprocal = factor.isPower() && factor.exponent().isMinusOne();
      if ((reciprocal ? factor.base() : factor).equals(u)) {
        if (!radicand.isNumericFunction(true) || !isRadicand(radicand)) {
          return F.NIL;
        }
        return F.Times(F.Power(radicand.splice(i).oneIdentity1(), root),
            F.Power(u, F.Plus(exponent, reciprocal ? root.negate() : root)));
      }
    }
    return F.NIL;
  }

  /**
   * The normal form of <code>coefficient * (c*u)^root</code> with a rational <code>c</code>: the
   * primes of the coefficient and of <code>c</code> are collected as in
   * <code>coefficient*c^root</code>, so <code>Sqrt(2*Pi)/4</code> is <code>Sqrt(Pi/2)/2</code>.
   *
   * @return {@link F#NIL} if the product is in normal form or has none
   */
  static @AllowNIL IExpr times(IRational coefficient, IExpr radicand, IExpr root,
      EvalEngine engine) {
    if (coefficient.isZero() || !isRootExponent(root) || !radicand.isTimes()
        || !radicand.isNumericFunction(true)) {
      return F.NIL;
    }
    final IAST product = (IAST) radicand;
    if (!product.arg1().isRational() || (coefficient.isInteger() && product.arg1().isInteger()
        && root.isPositive()) || !isRadicand(product)) {
      return F.NIL;
    }
    final IRational c = (IRational) product.arg1();
    final IExpr collected = engine.evaluate(F.Times(coefficient, F.Power(c, root)));
    IRational newCoefficient = F.C1;
    IRational newC = F.C1;
    final IAST factors = collected.isTimes() ? (IAST) collected : F.unary(S.Times, collected);
    for (int i = 1; i < factors.size(); i++) {
      final IExpr factor = factors.get(i);
      if (factor.isRational()) {
        newCoefficient = newCoefficient.multiply((IRational) factor);
      } else if (factor.isPower() && isPositiveRational(factor.base())
          && factor.exponent().equals(root)) {
        newC = newC.multiply((IRational) factor.base());
      } else if (factor.isPower() && isPositiveRational(factor.base())
          && factor.exponent().equals(root.negate())) {
        newC = newC.divideBy((IRational) factor.base());
      } else {
        return F.NIL;
      }
    }
    if (newCoefficient.equals(coefficient) && newC.equals(c)) {
      return F.NIL;
    }
    return F.Times(newCoefficient, F.Power(F.Times(newC, product.rest().oneIdentity1()), root));
  }

  /**
   * The normal form of <code>coefficient * (c*u)^root</code> for a Gaussian rational: the one of its
   * rational content, so <code>-2*I*Sqrt(Pi/2)</code> is <code>-I*Sqrt(2*Pi)</code>.
   */
  static @AllowNIL IExpr times(IComplex coefficient, IExpr radicand, IExpr root,
      EvalEngine engine) {
    if (!isRootExponent(root) || !radicand.isTimes()) {
      return F.NIL;
    }
    final IRational re = coefficient.getRealPart();
    final IRational im = coefficient.getImaginaryPart();
    final IInteger gcd = re.numerator().gcd(im.numerator());
    final IInteger lcm = re.denominator().lcm(im.denominator());
    if (gcd.isOne() && lcm.isOne()) {
      return F.NIL;
    }
    final IRational content = lcm.isOne() ? gcd : F.QQ(gcd, lcm);
    final IExpr result = times(content, radicand, root, engine);
    return result.isPresent() ? F.Times(coefficient.divide(content), result) : F.NIL;
  }
}
