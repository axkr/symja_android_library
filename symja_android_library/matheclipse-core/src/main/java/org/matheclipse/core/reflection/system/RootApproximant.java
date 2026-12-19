package org.matheclipse.core.reflection.system;

import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.ufd.FactorFactory;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numbertheory.LLL;
import org.matheclipse.parser.client.ParserConfig;

/**
 * RootApproximant(x) or RootApproximant(x, n)
 *
 * <p>
 * Convert the number <code>x</code> to one of the "nearby" algebraic numbers, of degree at most
 * <code>n</code>.
 *
 * <p>
 * The candidates of degree <code>1</code> are the convergents of the continued fraction of
 * <code>x</code>. Those of a degree <code>d</code> are found with lattice basis reduction: the rows
 * <code>(e_i | round(2^s * Re(x^i)) | round(2^s * Im(x^i)))</code>, <code>i = 0..d</code>, with
 * <code>s</code> derived from the precision of <code>x</code>, span a lattice whose short vectors
 * are the coefficient vectors of polynomials which nearly vanish at <code>x</code>.
 *
 * <p>
 * There are about <code>2^B</code> polynomials whose coefficients take <code>B</code> bits to write
 * down, so some of them have a root which agrees with any given number to <code>B</code> bits. A
 * candidate carries information about <code>x</code> only if it agrees with it to more bits than
 * that. The candidate with the largest excess is returned, whatever its degree, if the excess is
 * larger than the one which coincidence reaches; otherwise <code>x</code> is returned unchanged.
 */
public class RootApproximant extends AbstractFunctionEvaluator {

  private static final double LOG2_10 = 3.321928094887362;

  /** The bits of a machine number. */
  private static final double MACHINE_BITS = 53.0;

  /** The last bits in which a close rational number may differ. */
  private static final double CLOSE_BITS = 2.5;

  /** The highest degree which is searched. */
  private static final int MAX_DEGREE = 32;

  /**
   * The degrees which are searched. A lattice of degree <code>d</code> contains the multiples of
   * every polynomial of a smaller degree, so the larger degrees are no more than sampled.
   */
  private static final int[] DEGREES = {2, 3, 4, 5, 6, 7, 8, 10, 12, 16, 20, 24, 32};

  /** The fewest bits of the scaled columns of a lattice. */
  private static final double MIN_SCALE_BITS = 10.0;

  /** The coefficients of the powers of a number of a larger absolute value are weighted. */
  private static final double MAX_UNSCALED = 32.0;

  public RootApproximant() {}

  /** A number known to some bits, with the exact value of its representation. */
  private static final class Approximate {
    final BigDecimal re;
    final BigDecimal im;
    /** The binary logarithm of the absolute value. */
    final double log2Abs;
    /** The number of correct bits. */
    final double bits;
    /** Enough for the cancellation in the value of a polynomial close to one of its roots. */
    final MathContext mc;

    Approximate(BigDecimal re, BigDecimal im, double bits) {
      this.bits = bits;
      this.mc = new MathContext((int) Math.ceil(2.0 * bits / LOG2_10) + 30, RoundingMode.HALF_EVEN);
      this.re = re.round(mc);
      this.im = im.round(mc);
      this.log2Abs = log2Abs(re, im);
    }

    boolean isReal() {
      return im.signum() == 0;
    }

    /** The bits to which a candidate has to agree. */
    double requiredBits() {
      return bits - 4.0 - bits / 8.0;
    }
  }

  /** A convergent <code>p/q</code> of the continued fraction of a positive number. */
  private static final class Convergent {
    final BigInteger p;
    final BigInteger q;
    /** The bits to which it agrees with the number. */
    final double agreement;

    Convergent(BigInteger p, BigInteger q, double agreement) {
      this.p = p;
      this.q = q;
      this.agreement = agreement;
    }

    /** The coefficients of the polynomial with the root <code>sign(x)*p/q</code>. */
    BigInteger[] linear(BigDecimal x) {
      return new BigInteger[] {x.signum() < 0 ? p : p.negate(), q};
    }
  }

  /** An irreducible polynomial, its coefficients indexed by the exponent. */
  private static final class Candidate {
    final BigInteger[] coefficients;
    /** The excess of the agreement over the size of the polynomial and over coincidence. */
    final double score;

    Candidate(BigInteger[] coefficients, double score) {
      this.coefficients = coefficients;
      this.score = score;
    }
  }

  @Override
  public IExpr evaluate(final IAST ast, final EvalEngine engine) {
    IExpr arg1 = ast.arg1();

    // exact rational and Gaussian rational numbers are already algebraic numbers
    if (arg1.isRational() || arg1.isComplex()) {
      return arg1;
    }
    if (!arg1.isNumericFunction()) {
      if (!arg1.isList()) {
        // The value of the argument `1` in position `2` is not a number.
        return Errors.printPositionMessage(S.RootApproximant, "blnotn", ast, 1, engine);
      }
      return F.NIL;
    }

    int maxDegree = MAX_DEGREE;
    if (ast.isAST2()) {
      maxDegree = ast.arg2().toIntDefault();
      if (maxDegree <= 0) {
        // The degree `1` should be an integer between 1 and $MaxRootDegree.
        return Errors.printMessage(S.RootApproximant, "bdeg", F.list(ast.arg2()), engine);
      }
    }

    try {
      IExpr numericArg = engine.evalN(arg1);
      if (!numericArg.isNumber()) {
        return F.NIL;
      }
      INumber value = (INumber) numericArg;
      if (value.isZero()) {
        return F.C0;
      }
      IExpr result = algebraicNumber(value, maxDegree, ast.isAST2(), engine);
      if (result.isPresent()) {
        return result;
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(S.RootApproximant, rex);
    }

    // no algebraic number found; leave the input unchanged
    return arg1;
  }

  /**
   * @param bounded whether the degree bound was given. Then an approximation is wanted, even if it
   *        isn't significant.
   */
  private static @AllowNIL IExpr algebraicNumber(INumber value, int maxDegree, boolean bounded,
      EvalEngine engine) {
    final BigDecimal re = toBigDecimal(value.re());
    final BigDecimal im = toBigDecimal(value.im());
    if (re == null || im == null) {
      return F.NIL;
    }
    final double bits = precisionBits(value);
    final Approximate x = new Approximate(re, im, bits);
    if (!x.isReal()) {
      IExpr gaussian = gaussianRational(x, false);
      if (gaussian.isPresent()) {
        return gaussian;
      }
    }
    Candidate best = search(x, maxDegree, engine);
    final boolean machineReal = x.isReal() && bits <= MACHINE_BITS;
    BigDecimal decimal = null;
    if (machineReal) {
      // a machine number which was entered with fewer digits, like 1.41421356, is only known to
      // the digits of its shortest decimal representation
      decimal = new BigDecimal(Double.toString(re.doubleValue())).stripTrailingZeros();
      final double decimalBits = decimal.precision() * LOG2_10;
      if (decimalBits < bits && maxDegree > 1) {
        Candidate fewer =
            searchAlgebraic(new Approximate(re, im, decimalBits), maxDegree, engine);
        if (fewer != null && (best == null || fewer.score > best.score)) {
          best = fewer;
        }
      }
    }
    if (best != null) {
      return toExpr(best.coefficients, value, engine);
    }
    if (machineReal) {
      // a short decimal number with a large exponent, like 2.5*10^-200
      final double size = log2(decimal.unscaledValue().abs().add(BigInteger.ONE))
          + 2.0 * log2(BigInteger.valueOf(1L + Math.abs((long) decimal.scale())));
      if (bits - size - rationalThreshold(1) >= 0.0) {
        final BigInteger unscaled = decimal.unscaledValue();
        return decimal.scale() <= 0 ? F.ZZ(decimal.toBigIntegerExact())
            : F.QQ(F.ZZ(unscaled), F.ZZ(BigInteger.TEN.pow(decimal.scale())));
      }
      if (x.log2Abs >= MACHINE_BITS) {
        // the value of the machine number is an integer
        return F.ZZ(re.toBigIntegerExact());
      }
    }
    if (bounded) {
      if (x.isReal()) {
        return toExpr(closeRational(x.re, x.log2Abs, x.bits).coefficients, value, engine);
      }
      if (maxDegree > 1) {
        return gaussianRational(x, true);
      }
    }
    return F.NIL;
  }

  /** The most significant candidate, or <code>null</code> if none is significant. */
  private static Candidate search(Approximate x, int maxDegree, EvalEngine engine) {
    Candidate best = x.isReal() ? searchRational(x.re, x.log2Abs, x.bits) : null;
    if (maxDegree > 1) {
      if (best != null && best.score >= x.bits - 2.0 - threshold(2, true)) {
        // no polynomial of a higher degree can do better
        return best;
      }
      Candidate algebraic = searchAlgebraic(x, maxDegree, engine);
      if (algebraic != null && (best == null || algebraic.score > best.score)) {
        best = algebraic;
      }
    }
    return best;
  }

  /**
   * The most significant convergent of the continued fraction of <code>x</code>.
   *
   * @param log2Abs the binary logarithm of the absolute value to which the error is relative
   * @param bits the bits to which <code>x</code> is known relative to that value
   * @return <code>null</code> if no convergent is significant
   */
  private static Candidate searchRational(BigDecimal x, double log2Abs, double bits) {
    final double required = bits - 4.0 - bits / 8.0;
    int close = 0;
    double bestExcess = Double.NEGATIVE_INFINITY;
    Convergent best = null;
    for (Convergent c : convergents(x, log2Abs, bits)) {
      final double size = log2(c.p.add(BigInteger.ONE)) + log2(c.q.add(BigInteger.ONE));
      if (size > bits) {
        break;
      }
      if (c.agreement >= required) {
        close++;
        if (c.agreement - size > bestExcess) {
          bestExcess = c.agreement - size;
          best = c;
        }
      }
    }
    if (best == null) {
      return null;
    }
    final double score = bestExcess - rationalThreshold(close);
    return score >= 0.0 ? new Candidate(best.linear(x), score) : null;
  }

  /**
   * The first convergent of the continued fraction of <code>x</code> which agrees with
   * <code>x</code> except for the last few bits, whatever its size.
   */
  private static Candidate closeRational(BigDecimal x, double log2Abs, double bits) {
    final List<Convergent> convergents = convergents(x, log2Abs, bits);
    for (Convergent c : convergents) {
      if (c.agreement >= bits - CLOSE_BITS) {
        return new Candidate(c.linear(x), 0.0);
      }
    }
    // the last one is x itself
    return new Candidate(convergents.get(convergents.size() - 1).linear(x), 0.0);
  }

  /** The convergents <code>p/q</code> of the continued fraction of <code>abs(x)</code>. */
  private static List<Convergent> convergents(BigDecimal x, double log2Abs, double bits) {
    final BigInteger num = (x.scale() <= 0 ? x.toBigIntegerExact() : x.unscaledValue()).abs();
    final BigInteger den = BigInteger.TEN.pow(Math.max(0, x.scale()));
    final List<Convergent> result = new ArrayList<Convergent>();
    BigInteger a = num;
    BigInteger b = den;
    BigInteger p0 = BigInteger.ZERO;
    BigInteger p1 = BigInteger.ONE;
    BigInteger q0 = BigInteger.ONE;
    BigInteger q1 = BigInteger.ZERO;
    while (b.signum() != 0) {
      final BigInteger[] qr = a.divideAndRemainder(b);
      final BigInteger p = qr[0].multiply(p1).add(p0);
      final BigInteger q = qr[0].multiply(q1).add(q0);
      p0 = p1;
      p1 = p;
      q0 = q1;
      q1 = q;
      a = b;
      b = qr[1];
      // |p/q - num/den| == |p*den - q*num| / (q*den)
      final BigInteger error = p.multiply(den).subtract(q.multiply(num)).abs();
      result.add(new Convergent(p, q, error.signum() == 0 ? bits
          : Math.min(bits, log2Abs - log2(error) + log2(q) + log2(den))));
    }
    return result;
  }

  /**
   * The excess which the best of <code>close</code> convergents reaches by coincidence. The one of a
   * convergent is the binary logarithm of the next partial quotient, <code>1.5</code> on average.
   */
  private static double rationalThreshold(int close) {
    return 1.5 + Math.log(close) / Math.log(2.0) + 2.0 * Math.sqrt(2.0) + 4.0;
  }

  /**
   * The excess which the shortest vector of a lattice reaches by coincidence. It grows by about 2.5
   * bits per degree for a real and by 2.9 bits for a complex number. The last term is chosen so that
   * about one of 200 random machine numbers has a significant candidate.
   */
  private static double threshold(int degree, boolean real) {
    return (real ? 3.0 : 3.5) * degree + 2.0 * Math.sqrt(degree + 1.0) + 8.0;
  }

  /**
   * A Gaussian rational number.
   *
   * @param close take parts which are close to the ones of <code>x</code>, not only significant ones
   */
  private static @AllowNIL IExpr gaussianRational(Approximate x, boolean close) {
    final IExpr[] parts = new IExpr[2];
    for (int i = 0; i < 2; i++) {
      final BigDecimal part = i == 0 ? x.re : x.im;
      if (part.signum() == 0) {
        parts[i] = F.C0;
        continue;
      }
      Candidate candidate = close ? closeRational(part, x.log2Abs, x.bits)
          : searchRational(part, x.log2Abs, x.bits);
      if (candidate == null) {
        return F.NIL;
      }
      parts[i] = F.QQ(F.ZZ(candidate.coefficients[0].negate()), F.ZZ(candidate.coefficients[1]));
    }
    return F.Plus(parts[0], F.Times(F.CI, parts[1]));
  }

  /** The most significant candidate of a degree of at least 2, or <code>null</code>. */
  private static Candidate searchAlgebraic(Approximate x, int maxDegree, EvalEngine engine) {
    final boolean real = x.isReal();
    final double information = (real ? 1.0 : 2.0) * x.bits;
    // w == x or 1/x, so that |w| >= 1. The polynomial of 1/x has the coefficients of the one of x in
    // reverse order.
    final boolean inverse = x.log2Abs < 0.0;
    final double log2W = Math.abs(x.log2Abs);
    if (log2W > information) {
      // two terms of the polynomial are of the same size, so a coefficient is as large as w
      return null;
    }
    // w is about 2^shift: the coefficient of w^i is weighted with 2^(shift*i)
    final int shift = log2W >= Math.log(MAX_UNSCALED) / Math.log(2.0) ? (int) Math.floor(log2W) : 0;
    BigDecimal[] w = {x.re, x.im};
    if (inverse) {
      final BigDecimal norm = x.re.multiply(x.re).add(x.im.multiply(x.im));
      w = new BigDecimal[] {x.re.divide(norm, x.mc), x.im.negate().divide(norm, x.mc)};
    }
    final double growth = log2W - shift;

    final List<BigDecimal[]> powers = new ArrayList<BigDecimal[]>();
    powers.add(new BigDecimal[] {BigDecimal.ONE, BigDecimal.ZERO});
    // nothing of a higher degree is significant: the threshold grows by 3 bits per degree
    final int limit = Math.min(maxDegree, (int) Math.max(2.0, x.bits / (real ? 4.0 : 2.5)));
    Candidate best = null;
    int previous = 1;
    for (int k = 0; k < DEGREES.length && previous < limit; k++) {
      final int degree = Math.min(DEGREES[k], limit);
      previous = degree;
      if (information - 2.0 - threshold(degree, real) < (best == null ? 0.0 : best.score)) {
        break;
      }
      final double scale = x.bits - 2.0 - degree * growth;
      if (scale < MIN_SCALE_BITS) {
        break;
      }
      engine.checkTimeLimit();
      while (powers.size() <= degree) {
        powers.add(multiply(powers.get(powers.size() - 1), w, x.mc));
      }
      BigInteger[] relation = shortestRelation(powers, degree, (int) scale, shift, real);
      if (relation == null) {
        continue;
      }
      if (inverse) {
        java.util.Collections.reverse(java.util.Arrays.asList(relation));
      }
      for (BigInteger[] factor : irreducibleFactors(relation)) {
        final int factorDegree = factor.length - 1;
        if (factorDegree < 2) {
          continue;
        }
        final double agreement = agreement(factor, x);
        if (agreement >= x.requiredBits()) {
          double size = 0.0;
          for (BigInteger c : factor) {
            size += log2(c.abs().add(BigInteger.ONE));
          }
          final double score =
              (real ? 1.0 : 2.0) * agreement - size - threshold(factorDegree, real);
          if (score >= 0.0 && (best == null || score > best.score)) {
            best = new Candidate(factor, score);
          }
        }
      }
    }
    return best;
  }

  private static BigDecimal[] multiply(BigDecimal[] a, BigDecimal[] b, MathContext mc) {
    if (a[1].signum() == 0 && b[1].signum() == 0) {
      return new BigDecimal[] {a[0].multiply(b[0], mc), BigDecimal.ZERO};
    }
    return new BigDecimal[] {a[0].multiply(b[0]).subtract(a[1].multiply(b[1])).round(mc),
        a[0].multiply(b[1]).add(a[1].multiply(b[0])).round(mc)};
  }

  /**
   * Reduce the lattice spanned by the powers <code>1, w, ..., w^degree</code>, scaled by
   * <code>2^scale</code>, and return the coefficients of the shortest vector, with trailing zeros
   * removed. The coefficient <code>c_i</code> counts as <code>c_i*2^(shift*i)</code>.
   *
   * @return <code>null</code> if the vector is a constant
   */
  private static BigInteger[] shortestRelation(List<BigDecimal[]> powers, int degree, int scale,
      int shift, boolean real) {
    final int columns = degree + 1 + (real ? 1 : 2);
    final BigDecimal factor = new BigDecimal(BigInteger.ONE.shiftLeft(scale));
    BigInteger[][] lattice = new BigInteger[degree + 1][columns];
    for (int i = 0; i <= degree; i++) {
      for (int j = 0; j <= degree; j++) {
        lattice[i][j] = i == j ? BigInteger.ONE.shiftLeft(shift * i) : BigInteger.ZERO;
      }
      for (int j = degree + 1; j < columns; j++) {
        lattice[i][j] = powers.get(i)[j - degree - 1].multiply(factor)
            .setScale(0, RoundingMode.HALF_EVEN).toBigInteger();
      }
    }

    BigInteger[][] reduced = LLL.reduce(lattice);
    if (reduced.length == 0) {
      return null;
    }
    BigInteger[] shortest = reduced[0];
    BigInteger shortestNorm = LLL.normSquared(shortest);
    for (int i = 1; i < reduced.length; i++) {
      BigInteger norm = LLL.normSquared(reduced[i]);
      if (norm.compareTo(shortestNorm) < 0) {
        shortest = reduced[i];
        shortestNorm = norm;
      }
    }

    int actualDegree = degree;
    while (actualDegree >= 0 && shortest[actualDegree].signum() == 0) {
      actualDegree--;
    }
    if (actualDegree < 1) {
      return null;
    }
    final BigInteger[] result = new BigInteger[actualDegree + 1];
    for (int i = 0; i <= actualDegree; i++) {
      result[i] = shortest[i].shiftRight(shift * i);
    }
    return result;
  }

  /** The irreducible factors over the integers, with a positive leading coefficient. */
  private static List<BigInteger[]> irreducibleFactors(BigInteger[] c) {
    final GenPolynomialRing<edu.jas.arith.BigInteger> ring =
        new GenPolynomialRing<edu.jas.arith.BigInteger>(edu.jas.arith.BigInteger.ONE,
            new String[] {"x"});
    GenPolynomial<edu.jas.arith.BigInteger> polynomial = ring.getZERO();
    for (int i = 0; i < c.length; i++) {
      if (c[i].signum() != 0) {
        polynomial =
            polynomial.sum(ring.univariate(0, i).multiply(new edu.jas.arith.BigInteger(c[i])));
      }
    }
    final List<BigInteger[]> result = new ArrayList<BigInteger[]>();
    for (GenPolynomial<edu.jas.arith.BigInteger> factor : FactorFactory
        .getImplementation(edu.jas.arith.BigInteger.ONE).factors(polynomial).keySet()) {
      if (factor.isConstant()) {
        continue;
      }
      final boolean negate = factor.signum() < 0;
      final BigInteger[] coefficients = new BigInteger[(int) factor.degree(0) + 1];
      java.util.Arrays.fill(coefficients, BigInteger.ZERO);
      factor.getMap().forEach((exponent, coefficient) -> coefficients[(int) exponent.getVal(0)] =
          negate ? coefficient.val.negate() : coefficient.val);
      result.add(coefficients);
    }
    return result;
  }

  /**
   * The bits to which the root of the polynomial next to <code>x</code> agrees with <code>x</code>,
   * from one step of Newton's method.
   */
  private static double agreement(BigInteger[] c, Approximate x) {
    final BigDecimal[] z = {x.re, x.im};
    BigDecimal[] value = {BigDecimal.ZERO, BigDecimal.ZERO};
    BigDecimal[] derivative = {BigDecimal.ZERO, BigDecimal.ZERO};
    for (int i = c.length - 1; i >= 0; i--) {
      derivative = multiply(derivative, z, x.mc);
      derivative = new BigDecimal[] {derivative[0].add(value[0]), derivative[1].add(value[1])};
      value = multiply(value, z, x.mc);
      value[0] = value[0].add(new BigDecimal(c[i]));
    }
    final double log2Derivative = log2Abs(derivative[0], derivative[1]);
    if (log2Derivative == Double.NEGATIVE_INFINITY) {
      return 0.0;
    }
    return Math.min(x.bits, log2Derivative + x.log2Abs - log2Abs(value[0], value[1]));
  }

  /** The root of the polynomial which is next to <code>value</code>. */
  private static @AllowNIL IExpr toExpr(BigInteger[] coefficients, INumber value,
      EvalEngine engine) {
    if (coefficients.length == 2) {
      return F.QQ(F.ZZ(coefficients[0].negate()), F.ZZ(coefficients[1]));
    }
    final ISymbol x = F.Dummy("x");
    final IASTAppendable polynomial = F.PlusAlloc(coefficients.length);
    for (int i = 0; i < coefficients.length; i++) {
      if (coefficients[i].signum() != 0) {
        polynomial.append(F.Times(F.ZZ(coefficients[i]), F.Power(x, F.ZZ(i))));
      }
    }
    // the nearest root in machine numbers, however many digits the value has
    final double size = Math.hypot(value.re().evalf(), value.im().evalf());
    return RootReduce.nearestRootObject(engine.evaluate(polynomial), x, F.NIL, value, 1.0e-6 * size,
        engine);
  }

  /** The exact value of the representation of a real number. */
  private static BigDecimal toBigDecimal(IReal value) {
    if (value.isZero()) {
      return BigDecimal.ZERO;
    }
    if (value.isRational()) {
      final IRational rational = (IRational) value;
      return new BigDecimal(rational.toBigNumerator())
          .divide(new BigDecimal(rational.toBigDenominator()), MathContext.DECIMAL128);
    }
    if (value instanceof INum && ((INum) value).precision() <= ParserConfig.MACHINE_PRECISION) {
      final double d = value.doubleValue();
      return Double.isFinite(d) ? new BigDecimal(d) : null;
    }
    return new BigDecimal(value.apfloatValue().toString());
  }

  /** The binary logarithm of a positive integer. */
  private static double log2(BigInteger n) {
    final int shift = Math.max(0, n.bitLength() - 60);
    return Math.log(n.shiftRight(shift).doubleValue()) / Math.log(2.0) + shift;
  }

  private static double log2Abs(BigDecimal re, BigDecimal im) {
    if (im.signum() != 0) {
      return 0.5 * log2Abs(re.multiply(re).add(im.multiply(im)), BigDecimal.ZERO);
    }
    if (re.signum() == 0) {
      return Double.NEGATIVE_INFINITY;
    }
    return log2(re.unscaledValue().abs()) - re.scale() * LOG2_10;
  }

  /** The number of correct bits the given number carries. */
  private static double precisionBits(INumber value) {
    final IReal part = value.re().isZero() ? value.im() : value.re();
    if (part instanceof INum && !(part instanceof Num)) {
      final long precision = ((INum) part).precision();
      if (precision > 0 && precision < Integer.MAX_VALUE) {
        return precision * LOG2_10;
      }
    }
    return MACHINE_BITS;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.LISTABLE);
  }
}
