package org.matheclipse.core.expression;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.function.Function;
import org.hipparchus.fraction.BigFraction;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.exception.BigIntegerLimitExceeded;
import org.matheclipse.core.eval.util.SourceCodeProperties;
import org.matheclipse.core.form.output.OutputFormFactory;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.parser.client.ParserConfig;
import edu.jas.arith.BigRational;

/**
 * IFraction implementation which uses methods of the Apache {@link BigFraction} methods.
 *
 * @see IFraction
 * @see FractionSym
 */
public class BigFractionSym extends AbstractFractionSym {
  /** The digits of a quotient which {@link #doubleValue()} rounds to a double. */
  private static final MathContext QUOTIENT_DIGITS = new MathContext(40);


  /** */
  private static final long serialVersionUID = -553051997353641162L;

  transient int fHashValue;

  /** The numerator, which carries the sign. */
  BigInteger fNumerator;

  /** The positive denominator, coprime to the numerator. */
  BigInteger fDenominator;

  /** The fraction as a {@link BigFraction}, created when it is asked for. */
  transient BigFraction fFraction;

  BigFractionSym(BigFraction fraction) {
    fNumerator = fraction.getNumerator();
    fDenominator = fraction.getDenominator();
    fFraction = fraction;
    checkBitLength();
  }

  /**
   * A fraction from a numerator and a positive denominator which are known to be coprime: no
   * greatest common divisor is computed, which costs time quadratic in the length of the numbers.
   */
  private BigFractionSym(BigInteger reducedNumerator, BigInteger positiveDenominator,
      boolean reduced) {
    fNumerator = reducedNumerator;
    fDenominator = positiveDenominator;
    checkBitLength();
  }

  /**
   * The rational <code>numerator / denominator</code> for a numerator and a positive denominator
   * which are coprime.
   */
  static IFraction ofReduced(BigInteger numerator, BigInteger denominator) {
    if (NumberUtil.hasIntValue(numerator) && NumberUtil.hasIntValue(denominator)) {
      return AbstractFractionSym.valueOf(numerator.intValue(), denominator.intValue());
    }
    return new BigFractionSym(numerator, denominator, true);
  }

  // public void checkBitLength( ) {
  // BigInteger temp = fFraction.getNumerator();
  // if (Config.MAX_BIT_LENGTH < temp.bitLength()) {
  // BigIntegerLimitExceeded.throwIt(temp.bitLength());
  // }
  // temp = fFraction.getDenominator();
  // if (Config.MAX_BIT_LENGTH < temp.bitLength()) {
  // BigIntegerLimitExceeded.throwIt(temp.bitLength());
  // }
  // }

  /**
   * Construct a rational from two BigIntegers. <b>Note:</b> the constructor is package private and
   * does not normalize. Use the static constructor valueOf instead.
   *
   * @param nom Numerator
   * @param denom Denominator
   */
  BigFractionSym(BigInteger nom, BigInteger denom) {
    int bitLength = nom.bitLength();
    if (Config.MAX_BIT_LENGTH < bitLength) {
      BigIntegerLimitExceeded.throwIt(bitLength);
    }
    bitLength = denom.bitLength();
    if (Config.MAX_BIT_LENGTH < bitLength) {
      BigIntegerLimitExceeded.throwIt(bitLength);
    }
    final BigInteger gcd = gcd(nom, denom);
    final BigInteger divisor = denom.signum() < 0 ? gcd.negate() : gcd;
    final boolean reduced = divisor.equals(BigInteger.ONE);
    fNumerator = reduced ? nom : nom.divide(divisor);
    fDenominator = reduced ? denom : denom.divide(divisor);
  }

  @Override
  public IFraction abs() {
    if (isNegative()) {
      return ofReduced(fNumerator.negate(), fDenominator);
    }
    return this;
  }

  /**
   * Return a new rational representing <code>this + other</code>.
   *
   * @param other Rational to add.
   * @return Sum of <code>this</code> and <code>other</code>.
   */
  @Override
  public IFraction add(IFraction other) {
    if (other.isZero()) {
      return this;
    }
    if (this.isZero()) {
      return other;
    }

    BigInteger tdenom = toBigDenominator();
    BigInteger odenom = other.toBigDenominator();
    if (tdenom.equals(odenom)) {
      return valueOf(toBigNumerator().add(other.toBigNumerator()), tdenom);
    }
    // a common divisor of the new numerator and denominator divides the gcd of the denominators
    BigInteger gcd = gcd(tdenom, odenom);
    BigInteger tdenomgcd = tdenom.divide(gcd);
    BigInteger odenomgcd = odenom.divide(gcd);
    BigInteger newnum =
        toBigNumerator().multiply(odenomgcd).add(other.toBigNumerator().multiply(tdenomgcd));
    if (newnum.signum() == 0) {
      return FractionSym.ZERO;
    }
    BigInteger rest = gcd(newnum, gcd);
    return rest.equals(BigInteger.ONE) ? ofReduced(newnum, tdenom.multiply(odenomgcd))
        : ofReduced(newnum.divide(rest), tdenomgcd.multiply(odenom.divide(rest)));
  }

  @Override
  public IRational add(IRational parm1) {
    if (parm1.isZero()) {
      return this;
    }
    if (parm1 instanceof IFraction) {
      return add((IFraction) parm1).normalize();
    }
    IInteger p1 = (IInteger) parm1;
    BigInteger newnum = toBigNumerator().add(toBigDenominator().multiply(p1.toBigNumerator()));
    return ofReduced(newnum, toBigDenominator()).normalize();
  }

  @Override
  public IInteger ceil() {
    if (isIntegral()) {
      return AbstractIntegerSym.valueOf(toBigNumerator());
    }
    BigInteger div = toBigNumerator().divide(toBigDenominator());
    if (toBigNumerator().signum() > 0)
      div = div.add(BigInteger.ONE);
    return AbstractIntegerSym.valueOf(div);
  }

  /**
   * Return a new rational representing the smallest integral rational not smaller than <code>this
   * </code>.
   *
   * @return Next bigger integer of <code>this</code>.
   */
  @Override
  public IInteger ceilFraction() {
    if (isIntegral()) {
      return AbstractIntegerSym.valueOf(toBigNumerator());
    }
    BigInteger div = toBigNumerator().divide(toBigDenominator());
    if (toBigNumerator().signum() > 0) {
      div = div.add(BigInteger.ONE);
    }
    return AbstractIntegerSym.valueOf(div);
  }

  @Override
  public int compareAbsValueToOne() {
    return fNumerator.abs().compareTo(fDenominator);
  }

  @Override
  public int compareInt(final int value) {
    BigInteger dOn = toBigDenominator().multiply(BigInteger.valueOf(value));
    return toBigNumerator().compareTo(dOn);
  }

  @Override
  public int compareTo(IExpr expr) {
    if (expr instanceof IRational) {
      if (expr instanceof IFraction) {
        BigInteger valthis = toBigNumerator().multiply(((IFraction) expr).toBigDenominator());
        BigInteger valo = ((IFraction) expr).toBigNumerator().multiply(toBigDenominator());
        return valthis.compareTo(valo);
      }
      if (expr instanceof IInteger) {
        return fNumerator.compareTo(fDenominator.multiply(((IInteger) expr).toBigNumerator()));
      }
    }
    if (expr.isReal()) {
      return RealNumberComparison.order(this, (IReal) expr);
    }
    // if (expr.isNumber()) {
    // int c = this.compareTo(((INumber) expr).re());
    // if (c != 0) {
    // return c;
    // }
    // if (expr.isReal()) {
    // return 1;
    // }
    // return F.C0.compareTo(((INumber) expr).im());
    // }
    return super.compareTo(expr);
  }

  @Override
  public ComplexNum complexNumValue() {
    // double precision complex number
    // double nr = toBigNumerator().doubleValue();
    // double dr = toBigDenominator().doubleValue();
    double real = this.doubleValue();
    return ComplexNum.valueOf(real);
  }

  /** {@inheritDoc} */
  @Override
  public int complexSign() {
    return fNumerator.signum();
  }

  /** {@inheritDoc} */
  @Override
  public IRational dec() {
    return add(F.CN1);
  }

  @Override
  public long determinePrecision(boolean postParserProcessing) {
    if (postParserProcessing) {
      return -1;
    }
    long numeratorDigitCount = -1;
    IInteger numerator = this.numerator();
    if (numerator.compareTo(F.MIN_SAFE_INT) < 0 || numerator.compareTo(F.MAX_SAVE_INT) > 0) {
      numeratorDigitCount = NumberUtil.calculateApproximatelyDigitCount(toBigNumerator());
    }
    long denominatorDigitCount = -1;
    IInteger denominator = this.denominator();
    if (denominator.compareTo(F.MIN_SAFE_INT) < 0 || denominator.compareTo(F.MAX_SAVE_INT) > 0) {
      denominatorDigitCount = NumberUtil.calculateApproximatelyDigitCount(toBigDenominator());
    }
    long max = Math.max(numeratorDigitCount, denominatorDigitCount);
    if (max > ParserConfig.MACHINE_PRECISION) {
      return max;
    }
    return -1;
  }

  /**
   * Return a new rational representing <code>this / other</code>.
   *
   * @param other Rational to divide.
   * @return Quotient of <code>this</code> and <code>other</code>.
   */
  @Override
  public IFraction div(IFraction other) {
    if (other.isOne()) {
      return this;
    }
    if (other.isMinusOne()) {
      return this.negate();
    }
    if (other.toBigNumerator().signum() != 0) {
      // (a/b) / (c/d) is (a/g1 * d/g2) / (b/g2 * c/g1) with g1 = gcd(a, c), g2 = gcd(b, d)
      BigInteger c = other.toBigNumerator();
      BigInteger d = other.toBigDenominator();
      if (c.signum() < 0) {
        c = c.negate();
        d = d.negate();
      }
      BigInteger g1 = gcd(fNumerator, c);
      BigInteger g2 = gcd(fDenominator, d.abs());
      return ofReduced(fNumerator.divide(g1).multiply(d.divide(g2)),
          fDenominator.divide(g2).multiply(c.divide(g1)));
    }
    BigInteger denom = toBigDenominator().multiply(other.toBigNumerator());
    BigInteger nom = toBigNumerator().multiply(other.toBigDenominator());
    // +-inf : -c = -+inf
    if (denom.signum() == 0 && other.toBigNumerator().signum() == -1)
      nom = nom.negate();
    return valueOf(nom, denom);
  }

  @Override
  public IInteger[] divideAndRemainder() {
    IInteger[] result = new IInteger[2];
    BigInteger[] intResult = toBigNumerator().divideAndRemainder(toBigDenominator());
    result[0] = AbstractIntegerSym.valueOf(intResult[0]);
    result[1] = AbstractIntegerSym.valueOf(intResult[1]);
    return result;
  }

  @Override
  public double doubleValue() {
    return quotient(toBigNumerator(), toBigDenominator());
  }

  /**
   * The double nearest to <code>numerator / denominator</code>. Numerator and denominator of at
   * most 53 bits are doubles without rounding, so that their quotient is rounded once. Larger ones
   * are rounded twice as doubles: <code>1/10^30</code> became <code>9.999999999999999*10^-31</code>
   * - or leave the double range, though their quotient need not: <code>1/7^365</code> is
   * <code>3.46*10^-309</code>. Their quotient is taken with far more digits than a double has,
   * so that the conversion to the nearest double is the only rounding which counts.
   */
  static double quotient(BigInteger numerator, BigInteger denominator) {
    if (numerator.bitLength() <= 53 && denominator.bitLength() <= 53) {
      return numerator.doubleValue() / denominator.doubleValue();
    }
    return new BigDecimal(numerator).divide(new BigDecimal(denominator), QUOTIENT_DIGITS)
        .doubleValue();
  }

  @Override
  public boolean equals(Object o) {
    if (o instanceof BigFractionSym) {
      BigFractionSym r = (BigFractionSym) o;
      return fNumerator.equals(r.fNumerator) && fDenominator.equals(r.fDenominator);
    }
    // EQ_CHECK_FOR_OPERAND_NOT_COMPATIBLE_WITH_THIS
    // if (o instanceof FractionSym) {
    // final FractionSym r = (FractionSym) o;
    // return equalsFraction(r.fNumerator, r.fDenominator);
    // }
    return false;
  }

  @Override
  public final boolean equalsFraction(final int numerator, final int denominator) {
    BigInteger num = fNumerator;
    BigInteger den = fDenominator;
    return num.intValue() == numerator && den.intValue() == denominator && num.bitLength() <= 31
        && den.bitLength() <= 31;
  }

  @Override
  public boolean equalsInt(final int numerator) {
    BigInteger num = fNumerator;
    return num.intValue() == numerator && fDenominator.equals(BigInteger.ONE)
        && num.bitLength() <= 31;
  }

  @Override
  public IInteger floor() {
    if (isIntegral()) {
      return AbstractIntegerSym.valueOf(toBigNumerator());
    }
    BigInteger div = toBigNumerator().divide(toBigDenominator());
    if (toBigNumerator().signum() < 0) {
      div = div.subtract(BigInteger.ONE);
    }
    return AbstractIntegerSym.valueOf(div);
  }

  /**
   * Return a new rational representing the biggest integral rational not bigger than <code>this
   * </code>.
   *
   * @return Next smaller integer of <code>this</code>.
   */
  @Override
  public IInteger floorFraction() {
    if (isIntegral()) {
      return AbstractIntegerSym.valueOf(toBigNumerator());
    }
    BigInteger div = toBigNumerator().divide(toBigDenominator());
    if (toBigNumerator().signum() < 0) {
      div = div.subtract(BigInteger.ONE);
    }
    return AbstractIntegerSym.valueOf(div);
  }

  /**
   * Returns the fractional part of the rational
   *
   * @return Next smaller integer of <code>this</code>.
   */
  @Override
  public IFraction fractionalPart() {
    if (isIntegral()) {
      return FractionSym.ZERO;
    }
    BigInteger den = fDenominator;
    // the remainder keeps the sign of the numerator, like the truncation towards 0
    return ofReduced(fNumerator.remainder(den), den);
  }

  @Override
  public String fullFormString() {
    StringBuilder buf = new StringBuilder("Rational");
    if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
      buf.append('(');
    } else {
      buf.append('[');
    }
    buf.append(fNumerator.toString());
    buf.append(',');
    buf.append(fDenominator.toString());
    if (ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS) {
      buf.append(')');
    } else {
      buf.append(']');
    }
    return buf.toString();
  }

  @Override
  public IExpr gcd(IExpr that) {
    if (that instanceof IFraction) {
      IFraction arg2 = (IFraction) that;
      return valueOf(fNumerator.gcd(arg2.toBigNumerator()),
          AbstractIntegerSym.lcm(fDenominator, arg2.toBigDenominator()));
    }
    return super.gcd(that);
  }

  /**
   * Compute the gcd of two rationals (this and other). The gcd is the rational number, such that
   * dividing this and other with the gcd will yield two co-prime integers.
   *
   * @param that the second rational argument.
   * @return the gcd of this and other.
   */
  @Override
  public IFraction gcd(IFraction that) {
    if (that.isZero()) {
      // the greatest common divisor is never negative
      return this.abs();
    }
    BigInteger p = toBigNumerator().gcd(that.toBigNumerator());
    BigInteger q = AbstractIntegerSym.lcm(fDenominator, that.toBigDenominator());
    return AbstractFractionSym.valueOf(p, q);
  }

  @Override
  public int hashCode() {
    if (fHashValue == 0 && fNumerator != null) {
      // the hash code of the equal BigFraction
      fHashValue = 37 * (37 * 17 + fNumerator.hashCode()) + fDenominator.hashCode();
    }
    return fHashValue;
  }

  /**
   * Return a new rational representing <code>this / other</code>.
   *
   * @param other Rational to divide.
   * @return Quotient of <code>this</code> and <code>other</code>.
   */
  public IFraction idiv(IFraction other) {
    BigInteger num = toBigDenominator().multiply(other.toBigNumerator());
    BigInteger denom = toBigNumerator().multiply(other.toBigDenominator());

    if (denom.signum() == 0 && toBigNumerator().signum() == -1) {
      num = num.negate();
    }
    return valueOf(num, denom);
  }

  /** {@inheritDoc} */
  @Override
  public IRational inc() {
    return add(F.C1);
  }

  @Override
  public CharSequence internalJavaString(SourceCodeProperties properties, int depth,
      Function<ISymbol, ? extends CharSequence> variables) {
    String prefix = SourceCodeProperties.getPrefixF(properties);
    BigInteger numerator = fNumerator;
    BigInteger denominator = fDenominator;
    if (NumberUtil.hasIntValue(numerator) && NumberUtil.hasIntValue(denominator)) {
      String name = JavaConstantNames.fraction(numerator.longValue(), denominator.longValue());
      if (name != null) {
        return prefix + name;
      }
    }
    if (NumberUtil.hasLongValue(numerator) && NumberUtil.hasLongValue(denominator)) {
      return prefix + "QQ(" + numerator.toString() + "L," + denominator.toString() + "L)";
    } else {
      CharSequence numCode = new BigIntegerSym(numerator).internalJavaString(properties, 0, null);
      CharSequence denCode = new BigIntegerSym(denominator).internalJavaString(properties, 0, null);
      return prefix + "QQ(" + numCode + "," + denCode + ")";
    }
  }

  /**
   * Returns a new rational representing the inverse of <code>this</code>.
   *
   * @return Inverse of <code>this</code>.
   */
  @Override
  public IRational inverse() {
    IFraction result = inverseFraction();
    if (result.denominator().isOne()) {
      return result.numerator();
    }
    return result;
  }

  @Override
  public IFraction inverseFraction() {
    if (fNumerator.signum() == 0) {
      return valueOf(toBigFraction().reciprocal());
    }
    return fNumerator.signum() < 0 ? ofReduced(fDenominator.negate(), fNumerator.negate())
        : ofReduced(fDenominator, fNumerator);
  }

  /**
   * Check whether this rational represents an integral value (i.e. the denominator equals 1).
   *
   * @return <code>true</code> iff value is integral.
   */
  @Override
  public boolean isIntegral() {
    return fDenominator.equals(BigInteger.ONE);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isMinusOne() {
    return fDenominator.equals(BigInteger.ONE) && fNumerator.equals(BigInteger.ONE.negate());
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNegative() {
    return fNumerator.signum() < 0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isNonNegative() {
    return fNumerator.signum() >= 0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isOne() {
    return fDenominator.equals(BigInteger.ONE) && fNumerator.equals(BigInteger.ONE);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isPositive() {
    return fNumerator.signum() > 0;
  }

  /** {@inheritDoc} */
  @Override
  public boolean isZero() {
    return fNumerator.signum() == 0;
  }

  @Override
  public IExpr lcm(IExpr that) {
    if (that instanceof IFraction) {
      IFraction arg2 = (IFraction) that;
      return valueOf(AbstractIntegerSym.lcm(fNumerator, arg2.toBigNumerator()),
          fDenominator.gcd(arg2.toBigDenominator()));
    }
    return super.lcm(that);
  }

  /**
   * Return a new rational representing <code>this * other</code>.
   *
   * @param other big integer to multiply.
   * @return Product of <code>this</code> and <code>other</code>.
   */
  public IFraction mul(BigInteger other) {
    if (other.bitLength() < 2) {
      int oint = other.intValue();
      if (oint == 1) {
        return this;
      }
      if (oint == -1) {
        return this.negate();
      }
      if (oint == 0) {
        return FractionSym.ZERO;
      }
    }
    if (other.signum() == 0) {
      return FractionSym.ZERO;
    }
    // (a/b) * c is (a * c/g) / (b/g) with g = gcd(b, c)
    BigInteger g = gcd(fDenominator, other);
    return ofReduced(fNumerator.multiply(other.divide(g)), fDenominator.divide(g));
  }

  /**
   * Return a new rational representing <code>this * other</code>. The factors are cancelled
   * crosswise, so that no greatest common divisor of the large products is needed.
   *
   * @param other Rational to multiply.
   * @return Product of <code>this</code> and <code>other</code>.
   */
  @Override
  public IFraction mul(IFraction other) {
    if (other.isOne()) {
      return this;
    }
    if (other.isZero()) {
      return other;
    }
    if (other.isMinusOne()) {
      return this.negate();
    }
    // (a/b) * (c/d) is (a/g1 * c/g2) / (b/g2 * d/g1) with g1 = gcd(a, d), g2 = gcd(b, c)
    BigInteger c = other.toBigNumerator();
    BigInteger d = other.toBigDenominator();
    BigInteger g1 = gcd(fNumerator, d);
    BigInteger g2 = gcd(fDenominator, c);
    return ofReduced(fNumerator.divide(g1).multiply(c.divide(g2)),
        fDenominator.divide(g2).multiply(d.divide(g1)));
  }

  @Override
  public IRational multiply(int n) {
    if (n == 1) {
      return this;
    }
    if (n == 0) {
      return FractionSym.ZERO;
    }
    if (n == -1) {
      return this.negate();
    }
    return mul(BigInteger.valueOf(n)).normalize();
  }

  @Override
  public IRational multiply(IRational parm1) {
    if (parm1.isOne()) {
      return this;
    }
    if (parm1.isZero()) {
      return parm1;
    }
    if (parm1.isMinusOne()) {
      return this.negate();
    }
    if (parm1 instanceof IFraction) {
      return mul((IFraction) parm1).normalize();
    }
    return mul(((IInteger) parm1).toBigNumerator()).normalize();
  }

  /**
   * Returns a new rational equal to <code>-this</code>.
   *
   * @return <code>-this</code>
   */
  @Override
  public IFraction negate() {
    return ofReduced(fNumerator.negate(), fDenominator);
  }

  @Override
  public IRational normalize() {
    if (toBigDenominator().equals(BigInteger.ONE)) {
      return AbstractIntegerSym.valueOf(toBigNumerator());
    }
    if (toBigNumerator().signum() == 0) {
      return F.C0;
    }
    return this;
  }

  /** {@inheritDoc} */
  @Override
  public IInteger roundExpr() {
    return AbstractIntegerSym.valueOf(NumberUtil.round(toBigFraction(), RoundingMode.HALF_EVEN));
  }

  @Override
  public BigInteger toBigDenominator() {
    return fDenominator;
  }

  /** {@inheritDoc} */
  @Override
  public BigFraction toBigFraction() {
    BigFraction fraction = fFraction;
    if (fraction == null) {
      fraction = new BigFraction(fNumerator, fDenominator);
      fFraction = fraction;
    }
    return fraction;
  }

  @Override
  public BigInteger toBigNumerator() {
    return fNumerator;
  }

  @Override
  public BigRational toBigRational() {
    return new BigRational(new edu.jas.arith.BigInteger(toBigNumerator()),
        new edu.jas.arith.BigInteger(toBigDenominator()));
  }

  /** {@inheritDoc} */
  @Override
  public int toInt() throws ArithmeticException {
    if (toBigDenominator().equals(BigInteger.ONE)) {
      return NumberUtil.intValueExact(toBigNumerator());
      // int val = NumberUtil.toIntDefault(toBigNumerator());
      // if (F.isPresent(val)) {
      // return val;
      // }
    } else if (toBigNumerator().signum() == 0) {
      return 0;
    }
    throw new ArithmeticException("toInt: denominator != 1");
  }

  /** {@inheritDoc} */
  @Override
  public int toIntDefault(int defaultValue) {
    if (toBigDenominator().equals(BigInteger.ONE)) {
      try {
        return NumberUtil.intValueExact(toBigNumerator());
      } catch (java.lang.ArithmeticException aex) {
        return defaultValue;
      }
    }
    return fNumerator.signum() == 0 ? 0 : defaultValue;
  }

  /** {@inheritDoc} */
  @Override
  public long toLong() throws ArithmeticException {
    if (toBigDenominator().equals(BigInteger.ONE)) {
      if (NumberUtil.hasLongValue(toBigNumerator())) {
        // Android doesn't know method longValueExact
        return toBigNumerator().longValue();
      }
    } else if (toBigNumerator().signum() == 0) {
      return 0L;
    }
    throw new ArithmeticException("toLong: denominator != 1");
  }

  /** {@inheritDoc} */
  @Override
  public long toLongDefault(long defaultValue) {
    if (toBigDenominator().equals(BigInteger.ONE)) {
      try {
        BigInteger numerator = toBigNumerator();
        if (NumberUtil.hasLongValue(numerator)) {
          // Android doesn't know method longValueExact
          return numerator.longValue();
        }
      } catch (java.lang.ArithmeticException aex) {
        //
      }
      return defaultValue;
    }
    return fNumerator.signum() == 0 ? 0 : defaultValue;
  }

  @Override
  public String toString() {
    try {
      StringBuilder sb = new StringBuilder();
      OutputFormFactory.get().convertFraction(sb, this, Integer.MIN_VALUE,
          OutputFormFactory.NO_PLUS_CALL);
      return sb.toString();
    } catch (Exception e1) {
      Errors.rethrowsInterruptException(e1);
      // fall back to simple output format
      return fNumerator.toString() + "/" + fDenominator.toString();
    }
  }
}
