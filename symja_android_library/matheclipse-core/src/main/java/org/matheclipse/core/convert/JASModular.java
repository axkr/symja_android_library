package org.matheclipse.core.convert;

import java.math.BigInteger;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;
import edu.jas.arith.ModIntegerRing;
import edu.jas.arith.ModLongRing;
import edu.jas.arith.Modular;
import edu.jas.arith.ModularRingFactory;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.Monomial;
import edu.jas.poly.PolyUtil;
import edu.jas.poly.TermOrder;
import edu.jas.poly.TermOrderByName;
import edu.jas.structure.GcdRingElem;
import edu.jas.structure.Power;
import edu.jas.ufd.FactorAbstract;
import edu.jas.ufd.FactorFactory;
import edu.jas.ufd.GCDFactory;
import edu.jas.ufd.GreatestCommonDivisorAbstract;

/**
 * Polynomials over the field <code>GF(p)</code> of a prime <code>p</code>, the coefficient domain
 * of the <code>Modulus -&gt; p</code> option: the conversion between Symja expressions and
 * <a href="http://krum.rz.uni-mannheim.de/jas/">JAS</a> polynomials, and the JAS engines which
 * factor them and compute their greatest common divisors.
 *
 * <p>
 * The coefficients are machine words where the prime allows it and big integers where it
 * doesn't. JAS's <code>ModLong</code> multiplies two residues in a <code>long</code>, which is
 * only right for a modulus up to {@link Integer#MAX_VALUE}; beyond that the product overflows
 * without a word. {@link #of(IInteger, IAST)} therefore chooses <code>ModInteger</code> for a
 * larger prime, and the code which uses this class is written once for both.
 *
 * @param <C> the type of the coefficients, <code>ModLong</code> or <code>ModInteger</code>
 */
public final class JASModular<C extends GcdRingElem<C> & Modular> {

  private final ModularRingFactory<C> fRingFactory;

  private final GenPolynomialRing<C> fPolyFactory;

  private final IAST fVariables;

  /** Whether an exponent of a variable may lie beyond the <code>int</code> range. */
  private boolean fLongExponents = false;

  /**
   * Accept exponents of variables up to the largest <code>long</code>; see
   * {@link JASConvert#longExponents()}.
   *
   * @return this converter
   */
  public JASModular<C> longExponents() {
    fLongExponents = true;
    return this;
  }

  private JASModular(IAST varList, ModularRingFactory<C> ringFactory, TermOrder termOrder) {
    this.fRingFactory = ringFactory;
    this.fVariables = varList;
    String[] vars = JASConvert.variableNames(varList);
    this.fPolyFactory = new GenPolynomialRing<C>(ringFactory, varList.argSize(), termOrder, vars);
  }

  /**
   * The polynomials in the variables <code>varList</code> over <code>GF(modulus)</code>.
   *
   * @param modulus a prime number; see {@link #isPrimeModulus(IExpr)}
   */
  public static JASModular<?> of(IInteger modulus, IAST varList) {
    return of(modulus, varList, TermOrderByName.Lexicographic);
  }

  public static JASModular<?> of(IInteger modulus, IAST varList, TermOrder termOrder) {
    return create(modulus, varList, termOrder, true);
  }

  /**
   * The polynomials in the variables <code>varList</code> over the ring of the integers modulo
   * <code>modulus</code>, which is a field only if the modulus is prime: for reducing the
   * coefficients of a polynomial, where any positive modulus has a meaning.
   */
  public static JASModular<?> ofRing(IInteger modulus, IAST varList) {
    return create(modulus, varList, TermOrderByName.Lexicographic, modulus.isProbablePrime());
  }

  private static JASModular<?> create(IInteger modulus, IAST varList, TermOrder termOrder,
      boolean isField) {
    // WMA: Modulus -> -5 is Modulus -> 5
    BigInteger m = modulus.toBigNumerator().abs();
    if (m.bitLength() < 32) {
      return new JASModular<>(varList, new ModLongRing(m.longValue(), isField), termOrder);
    }
    return new JASModular<>(varList, new ModIntegerRing(m, isField), termOrder);
  }

  /** The polynomial of the expression, with its coefficients reduced, as an expression again. */
  public IExpr reduce(IExpr exprPoly) throws JASConversionException {
    return poly2Expr(expr2JAS(exprPoly));
  }

  /**
   * Whether <code>option</code> is a prime number, the only modulus which gives a field. A
   * negative modulus stands for its absolute value, as in WMA.
   */
  public static boolean isPrimeModulus(IExpr option) {
    return option.isInteger() && ((IInteger) option).abs().isProbablePrime();
  }

  /**
   * Print the message
   * <code>The value of the option `1` should be a prime number or zero.</code> if the value of
   * the <code>Modulus</code> option is neither.
   *
   * @param symbol the function the message is printed for
   * @param option the value of the option
   * @return <code>true</code> if the message was printed, and the function has no result
   */
  public static boolean isModpMessage(IBuiltInSymbol symbol, IExpr option) {
    if (option.isZero() || isPrimeModulus(option)) {
      return false;
    }
    // The value of the option `1` should be a prime number or zero.
    Errors.printOptionValue(symbol, "modp", S.Modulus, option, EvalEngine.get());
    return true;
  }

  /**
   * The first fraction among the coefficients in <code>expr</code> whose denominator has no
   * inverse modulo <code>m</code>, or {@link F#NIL} if there is none. Such a coefficient has no
   * value in <code>Z/mZ</code>. Exponents are no coefficients and are not looked at.
   */
  @AllowNIL
  public static IExpr fractionWithoutInverse(IExpr expr, IInteger m) {
    return fractionWithoutInverseIn(F.evalExpandAll(expr), m);
  }

  @AllowNIL
  private static IExpr fractionWithoutInverseIn(IExpr expr, IInteger m) {
    if (expr.isFraction()) {
      return ((IFraction) expr).denominator().gcd(m).isOne() ? F.NIL : expr;
    }
    if (expr.isPower()) {
      return fractionWithoutInverseIn(expr.base(), m);
    }
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      for (int i = 1; i < ast.size(); i++) {
        IExpr found = fractionWithoutInverseIn(ast.get(i), m);
        if (found.isPresent()) {
          return found;
        }
      }
    }
    return F.NIL;
  }

  /**
   * Whether every nonzero polynomial has a leading coefficient with an inverse. The ring of a
   * composite modulus is created as a field, because the Groebner basis engines refuse any other,
   * and claims every nonzero residue as a unit: a constant like <code>2</code> modulo
   * <code>6</code> would be taken for one and the ideal for the whole ring. With invertible
   * leading coefficients of the generators every later one is checked by its inverse.
   */
  public boolean hasUnitLeadingCoefficients(java.util.List<GenPolynomial<C>> polynomials) {
    BigInteger m = fRingFactory.getIntegerModul().getVal();
    for (GenPolynomial<C> poly : polynomials) {
      if (poly.isZERO()) {
        continue;
      }
      BigInteger lc = poly.leadingBaseCoefficient().getInteger().getVal();
      if (!lc.gcd(m).equals(BigInteger.ONE)) {
        return false;
      }
    }
    return true;
  }

  public ModularRingFactory<C> getRingFactory() {
    return fRingFactory;
  }

  public GenPolynomialRing<C> getPolynomialRingFactory() {
    return fPolyFactory;
  }

  /** The engine which factors polynomials over this field. */
  @SuppressWarnings("unchecked")
  public FactorAbstract<C> factorization() {
    // the engines JAS chooses for the ring itself; the one it chooses for a ring it only knows
    // as a RingFactory is another one
    if (fRingFactory instanceof ModLongRing) {
      return (FactorAbstract<C>) (FactorAbstract<?>) FactorFactory.getImplementation((ModLongRing) fRingFactory);
    }
    return (FactorAbstract<C>) (FactorAbstract<?>) FactorFactory.getImplementation((ModIntegerRing) fRingFactory);
  }

  /**
   * The factors of a polynomial and their multiplicities; a leading coefficient other than 1 is
   * a factor of its own.
   *
   * <p>
   * JAS's own decomposition into square-free parts takes the characteristic as a
   * <code>long</code>. For a prime beyond that the decomposition is done here: such a prime is
   * larger than the degree of any polynomial, so a derivative vanishes for a constant only and the
   * decomposition is the one of characteristic 0.
   *
   * @param squareFreeOnly only split into the square-free parts
   * @throws UnsupportedOperationException for a polynomial in several variables over a prime
   *         which is no <code>long</code>
   */
  public SortedMap<GenPolynomial<C>, Long> factors(GenPolynomial<C> poly, boolean squareFreeOnly) {
    FactorAbstract<C> engine = factorization();
    if (fRingFactory.getIntegerModul().getVal().bitLength() < 64) {
      return squareFreeOnly ? byMultiplicity(engine.squarefreeFactors(poly))
          : engine.factors(poly);
    }
    if (fPolyFactory.nvar != 1) {
      throw new UnsupportedOperationException("multivariate polynomial over a large prime");
    }
    SortedMap<GenPolynomial<C>, Long> result = new TreeMap<GenPolynomial<C>, Long>();
    if (poly.isZERO() || poly.isConstant()) {
      result.put(poly, 1L);
      return result;
    }
    C leading = poly.leadingBaseCoefficient();
    if (!leading.isONE()) {
      result.put(fPolyFactory.getONE().multiply(leading), 1L);
      poly = poly.monic();
    }
    GreatestCommonDivisorAbstract<C> gcd = gcd();
    // Yun's algorithm: a(i) is the product of the factors of multiplicity i
    GenPolynomial<C> derivative = PolyUtil.<C>baseDerivative(poly);
    GenPolynomial<C> a = gcd.baseGcd(poly, derivative).monic();
    GenPolynomial<C> b = poly.divide(a);
    GenPolynomial<C> d = derivative.divide(a).subtract(PolyUtil.<C>baseDerivative(b));
    for (long multiplicity = 1L; !b.isConstant(); multiplicity++) {
      a = gcd.baseGcd(b, d).monic();
      b = b.divide(a);
      d = d.divide(a).subtract(PolyUtil.<C>baseDerivative(b));
      if (a.isConstant()) {
        continue;
      }
      if (squareFreeOnly) {
        result.put(a, multiplicity);
      } else {
        for (GenPolynomial<C> factor : engine.baseFactorsSquarefree(a)) {
          result.put(factor.monic(), multiplicity);
        }
      }
    }
    return result;
  }

  /**
   * The factors of a polynomial with the same multiplicity multiplied together. These are the
   * square-free parts; the engine for a small characteristic gives some of them split up.
   */
  private SortedMap<GenPolynomial<C>, Long> byMultiplicity(
      SortedMap<GenPolynomial<C>, Long> factors) {
    Map<Long, GenPolynomial<C>> parts = new TreeMap<Long, GenPolynomial<C>>();
    SortedMap<GenPolynomial<C>, Long> result = new TreeMap<GenPolynomial<C>, Long>();
    for (Map.Entry<GenPolynomial<C>, Long> entry : factors.entrySet()) {
      if (entry.getKey().isConstant()) {
        result.put(entry.getKey(), entry.getValue());
      } else {
        parts.merge(entry.getValue(), entry.getKey(), GenPolynomial::multiply);
      }
    }
    for (Map.Entry<Long, GenPolynomial<C>> entry : parts.entrySet()) {
      result.put(entry.getValue(), entry.getKey());
    }
    return result;
  }

  /** The engine which computes greatest common divisors over this field. */
  @SuppressWarnings("unchecked")
  public GreatestCommonDivisorAbstract<C> gcd() {
    if (fRingFactory instanceof ModLongRing) {
      return (GreatestCommonDivisorAbstract<C>) (GreatestCommonDivisorAbstract<?>) GCDFactory
          .getImplementation((ModLongRing) fRingFactory);
    }
    return (GreatestCommonDivisorAbstract<C>) (GreatestCommonDivisorAbstract<?>) GCDFactory
        .getImplementation((ModIntegerRing) fRingFactory);
  }

  /**
   * Convert the expression into a JAS polynomial.
   *
   * @throws JASConversionException if the expression is no polynomial in the variables with
   *         rational coefficients, or a denominator is a multiple of the modulus
   */
  public GenPolynomial<C> expr2JAS(final IExpr exprPoly) throws JASConversionException {
    return expr2JAS(exprPoly, null);
  }

  /**
   * Convert the expression into a JAS polynomial reduced modulo <code>divisor</code>. Sums,
   * products and powers are converted as they stand, without expanding the expression over the
   * integers first: every product is reduced at once and a power <code>b^k</code> is taken by
   * repeated squaring modulo <code>divisor</code>, so <code>(x^3+x+1)^2047</code> modulo a
   * polynomial of degree 23 never has a degree above 44. Without a divisor a power is still taken
   * over <code>GF(p)</code>, where its coefficients can't grow.
   *
   * @param divisor the polynomial to reduce with, or <code>null</code> for no reduction
   * @throws JASConversionException if the expression is no polynomial in the variables with
   *         rational coefficients, or a denominator is a multiple of the modulus
   */
  public GenPolynomial<C> expr2JAS(final IExpr exprPoly, GenPolynomial<C> divisor)
      throws JASConversionException {
    if (divisor != null && divisor.isZERO()) {
      divisor = null;
    }
    try {
      GenPolynomial<C> poly = expr2Poly(exprPoly, divisor);
      return divisor == null ? poly : poly.remainder(divisor);
    } catch (Exception ae) {
      if (Config.SHOW_STACKTRACE) {
        ae.printStackTrace();
      }
      Errors.rethrowsInterruptException(ae);
      throw JASConversionException.FAILED;
    }
  }

  private GenPolynomial<C> variable(int i, long exponent) {
    // JAS stores the variables in reverse order in the ExpVector: position 0 is the last variable
    // of the list. poly2Expr reverses the position back with varIndex().
    int jasIndex = fVariables.argSize() - 1 - i;
    return fPolyFactory.valueOf(ExpVector.create(fVariables.argSize(), jasIndex, exponent));
  }

  private GenPolynomial<C> expr2Poly(final IExpr exprPoly, GenPolynomial<C> divisor)
      throws ArithmeticException, ClassCastException {
    if (exprPoly instanceof IAST) {
      final IAST ast = (IAST) exprPoly;
      if (ast.isPlus()) {
        GenPolynomial<C> result = expr2Poly(ast.arg1(), divisor);
        for (int i = 2; i < ast.size(); i++) {
          result = result.sum(expr2Poly(ast.get(i), divisor));
        }
        return result;
      } else if (ast.isTimes()) {
        GenPolynomial<C> result = expr2Poly(ast.arg1(), divisor);
        for (int i = 2; i < ast.size(); i++) {
          result = result.multiply(expr2Poly(ast.get(i), divisor));
          if (divisor != null) {
            result = result.remainder(divisor);
          }
        }
        return result;
      } else if (ast.isPower()) {
        final IExpr base = ast.base();
        final IExpr exponent = ast.exponent();
        if (!exponent.isInteger() || exponent.isNegative()) {
          throw new ArithmeticException(
              "JASModular:expr2Poly - invalid exponent: " + exponent.toString());
        }
        for (int i = 0; i < fVariables.argSize(); i++) {
          if (fVariables.get(i + 1).equals(base)) {
            long n = fLongExponents ? exponent.toLongDefault() : exponent.toIntDefault();
            if (n >= 0 && (divisor == null || n < divisor.degree())) {
              return variable(i, n);
            }
          }
        }
        return power(expr2Poly(base, divisor), ((IInteger) exponent).toBigNumerator(), divisor);
      }
    } else if (exprPoly instanceof ISymbol) {
      for (int i = 0; i < fVariables.argSize(); i++) {
        if (fVariables.get(i + 1).equals(exprPoly)) {
          return variable(i, 1L);
        }
      }
    } else if (exprPoly instanceof IInteger) {
      return fPolyFactory.fromInteger(((IInteger) exprPoly).toBigNumerator());
    } else if (exprPoly instanceof IFraction) {
      // GF(p) is a field, so a rational coefficient has a value here as well: the numerator times
      // the inverse of the denominator
      IFraction fraction = (IFraction) exprPoly;
      C numerator = fRingFactory.fromInteger(fraction.toBigNumerator());
      C denominator = fRingFactory.fromInteger(fraction.toBigDenominator());
      if (denominator.isZERO()) {
        throw new ArithmeticException(
            "JASModular:expr2Poly - denominator is a multiple of the modulus: " + exprPoly);
      }
      return new GenPolynomial<C>(fPolyFactory, numerator.divide(denominator));
    }
    throw new ClassCastException(exprPoly.toString());
  }

  /**
   * <code>base^n</code> by repeated squaring, every square reduced modulo <code>divisor</code>
   * unless it is <code>null</code>.
   */
  private GenPolynomial<C> power(GenPolynomial<C> base, BigInteger n, GenPolynomial<C> divisor) {
    if (n.signum() == 0) {
      return fPolyFactory.getONE();
    }
    if (divisor != null) {
      return Power.modPositivePower(base, n, divisor);
    }
    long degree = base.degree();
    if (degree > 0
        && (n.bitLength() > 31 || degree * n.longValue() > Config.MAX_POLYNOMIAL_DEGREE)) {
      throw new ArithmeticException("JASModular:expr2Poly - degree too large");
    }
    return Power.positivePower(base, n);
  }

  /** Convert a JAS polynomial into an expression; the coefficients are <code>0 ... p-1</code>. */
  public IExpr poly2Expr(final GenPolynomial<C> poly) {
    if (poly.length() == 0) {
      return F.C0;
    }
    IASTAppendable result = F.PlusAlloc(poly.length());
    for (Monomial<C> monomial : poly) {
      result.append(monomial(monomial).oneIdentity1());
    }
    return result.oneIdentity0();
  }

  /** The monomials of the polynomial of the expression, each one as a product. */
  public IAST monomialList(IExpr exprPoly) throws JASConversionException {
    GenPolynomial<C> poly = expr2JAS(exprPoly);
    IASTAppendable list = F.ListAlloc(poly.length());
    for (Monomial<C> monomial : poly) {
      list.append(monomial(monomial));
    }
    return list;
  }

  private IASTAppendable monomial(Monomial<C> monomial) {
    IInteger coeff = F.ZZ(monomial.coefficient().getInteger().getVal());
    ExpVector exp = monomial.exponent();
    ExpVector leer = fPolyFactory.evzero;
    IASTAppendable monomTimes = F.TimesAlloc(exp.length() + 1);
    if (!coeff.isOne()) {
      monomTimes.append(coeff);
    }
    for (int i = 0; i < exp.length(); i++) {
      long lExp = exp.getVal(i);
      if (lExp != 0) {
        int ix = leer.varIndex(i);
        if (ix >= 0) {
          IExpr variable = fVariables.get(ix + 1);
          monomTimes.append(lExp == 1L ? variable : F.Power(variable, F.ZZ(lExp)));
        }
      }
    }
    return monomTimes;
  }
}
