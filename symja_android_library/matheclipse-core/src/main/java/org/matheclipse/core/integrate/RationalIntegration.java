package org.matheclipse.core.integrate;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Supplier;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.eval.steps.StepLevel;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import edu.jas.arith.BigRational;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.Monomial;
import edu.jas.poly.PolyUtil;
import edu.jas.ufd.FactorAbstract;
import edu.jas.ufd.FactorFactory;
import edu.jas.ufd.GCDFactory;
import edu.jas.ufd.GreatestCommonDivisor;

/**
 * Native integration of rational functions <code>P(x)/Q(x)</code> with rational number
 * coefficients.
 *
 * <p>
 * The algorithm performs:
 * <ol>
 * <li>polynomial division for the polynomial part,</li>
 * <li>Horowitz-Ostrogradsky reduction for the rational part of the antiderivative (avoiding any
 * polynomial factorization),</li>
 * <li>a Trager-style logarithmic part on the remaining square-free denominator: full partial
 * fractions over the irreducible factors of the denominator, with closed real
 * <code>Log/ArcTan/ArcTanh</code> forms for linear and quadratic factors and a <code>RootSum</code>
 * antiderivative for irreducible factors of degree &gt;= 3.</li>
 * </ol>
 *
 * <p>
 * Integrands with symbolic (non-rational) coefficients are rejected, so that the caller can fall
 * back to the Rubi rules.
 */
public class RationalIntegration {

  /** Maximum degree of the denominator polynomial. */
  static final int MAX_DEGREE = 60;

  private RationalIntegration() {}

  /**
   * Controls whether the logarithmic part may emit a {@link F#RootSum} antiderivative for an
   * irreducible denominator factor of degree &gt;= 5.
   */
  public enum RootSumMode {
    /**
     * Irreducible factors of degree &gt;= 5 return {@link F#NIL} (defer to the Rubi rules), exactly
     * like the degree 3/4 factors already do.
     */
    DEFER,
    /** Irreducible factors of degree &gt;= 5 produce a {@link F#RootSum} antiderivative. */
    EMIT
  }

  /**
   * Integrate a rational function in <code>x</code>, emitting a {@link F#RootSum} antiderivative
   * for irreducible denominator factors of degree &gt;= 5 (i.e. {@link RootSumMode#EMIT}).
   *
   * @param integrand the integrand
   * @param x the integration variable
   * @param engine the evaluation engine
   * @return the antiderivative or {@link F#NIL}
   */
  public static IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine) {
    return integrate(integrand, x, engine, RootSumMode.EMIT);
  }

  /**
   * Integrate a rational function in <code>x</code>.
   *
   * <p>
   * In {@link RootSumMode#DEFER} mode, when the computed antiderivative is <em>essentially a bare
   * {@link F#RootSum}</em> (a single top-level term containing a {@code RootSum}, with no
   * additional closed-form {@code Log}/{@code ArcTan}/rational/polynomial terms), this returns
   * {@link F#NIL} so the caller can hand the integrand to the Rubi rules first — those often have a
   * far simpler closed form. A mixed antiderivative (e.g. {@code Log(x-1) + RootSum[...]}) is a
   * {@code Plus} and is <em>not</em> deferred: it is a correct-by-construction closed form and
   * deferring it would route the integrand into a fragile Rubi recursion. The RootSum is re-emitted
   * by a post-Rubi fallback that calls this method with {@link RootSumMode#EMIT}.
   *
   * @param integrand the integrand
   * @param x the integration variable
   * @param engine the evaluation engine
   * @param mode whether an antiderivative that is essentially a bare {@link F#RootSum} is emitted
   *        ({@link RootSumMode#EMIT}) or deferred to the Rubi rules ({@link RootSumMode#DEFER})
   * @return the antiderivative or {@link F#NIL}
   */
  public static IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine, RootSumMode mode) {
    // A RootSum over a solvable cubic or quartic (only possible in EMIT mode) is expanded into
    // explicit radicals and FullSimplified, which can take tens of seconds. Bound that work: an
    // expansion that does not finish in time is dropped so the integral falls through rather than
    // grinding. DEFER never emits a degree 3/4 RootSum, so it needs no budget.
    long budgetMillis = mode == RootSumMode.EMIT
        ? MachineProfile.millis(Config.INTEGRATE_RATIONAL_TIMELIMIT_MILLIS)
        : 0;
    // set when a RootSum over a factor of degree >= 5 is part of the answer
    boolean[] highDegreeRootSum = new boolean[1];
    IExpr result = IntegrateTimeBudget.runWithin(
        () -> integrateRationalFunction(integrand, x, engine, mode, highDegreeRootSum),
        budgetMillis);
    if (mode == RootSumMode.DEFER && result.isPresent() && !result.isPlus()
        && highDegreeRootSum[0]) {
      // Antiderivative is essentially a bare RootSum of degree >= 5: defer to the Rubi rules. A
      // RootSum over a cubic or quartic is only built when the rules have nothing better than
      // nested Cardano radicals, see isRadicalFriendly().
      return F.NIL;
    }
    return result;
  }

  /**
   * Say what this stage of the integration did.
   *
   * <p>
   * The algorithm answers a whole integral in one go, so without this a derivation of a rational
   * function is a single line saying only which method was used. These are the stages a textbook
   * would name: write the integrand as one fraction, divide out the polynomial part, split the
   * denominator into its repeated and its square-free half, take the rational part of the answer
   * off by Horowitz-Ostrogradsky, factor what is left, and read a logarithm off each factor.
   *
   * <p>
   * Everything a step is made of is built inside a {@link Supplier}, because turning the internal
   * polynomials back into expressions is real work and no derivation is usually being collected.
   *
   * @param ruleKey names the sentence which explains the stage, in <code>i18n/en.json</code>
   * @param from what the stage started from
   * @param to what it produced
   * @param hints the further parts of the sentence
   */
  private static void step(EvalEngine engine, String ruleKey, Supplier<IExpr> from,
      Supplier<IExpr> to, Supplier<IExpr[]> hints) {
    if (!engine.isTraceLevel(StepLevel.RULE)) {
      return;
    }
    IExpr[] extra = hints.get();
    IASTAppendable listOfHints = F.ast(S.List, extra.length + 2);
    listOfHints.append(S.Integrate);
    listOfHints.append(F.$str(ruleKey));
    listOfHints.appendAll(extra, 0, extra.length);
    engine.addTraceStep(StepLevel.RULE, from.get(), to.get(), listOfHints);
  }

  /** No further parts to the sentence. */
  private static final Supplier<IExpr[]> NO_HINTS = () -> new IExpr[0];

  /**
   * Test for <code>c*p^n</code> with a sum <code>p</code>, an integer <code>n</code> with
   * <code>|n| >= 2</code> and a number <code>c</code> or none.
   */
  private static boolean isSinglePolynomialPower(IExpr integrand) {
    IExpr power = integrand;
    if (integrand.isTimes() && integrand.argSize() == 2 && integrand.first().isNumber()) {
      power = integrand.second();
    }
    if (!power.isPower() || !power.base().isPlus()) {
      return false;
    }
    int n = power.exponent().toIntDefault();
    return n != Integer.MIN_VALUE && Math.abs(n) >= 2;
  }

  /**
   * Whether the base of the power <code>c*p^n</code> splits into factors of degree 1 and 2 and
   * binomials over the rationals, or has coefficients which aren't rational.
   */
  private static boolean hasLowDegreeFactorsOnly(IExpr integrand, IExpr x, EvalEngine engine) {
    IExpr power = integrand.isTimes() ? integrand.second() : integrand;
    try {
      JASConvert<BigRational> jas = new JASConvert<BigRational>(F.list(x), BigRational.ZERO);
      GenPolynomial<BigRational> base = jas.expr2JAS(power.base(), false);
      if (base == null || base.degree() <= 2) {
        return true;
      }
      FactorAbstract<BigRational> factorAbstract = FactorFactory.getImplementation(BigRational.ZERO);
      for (GenPolynomial<BigRational> factor : factorAbstract.baseFactors(base).keySet()) {
        if (factor.degree() > 2 && factor.length() > 2) {
          // a binomial like x^5+2 has roots in radicals, which the rules write out
          return false;
        }
      }
    } catch (JASConversionException jce) {
      // coefficients which aren't rational
    }
    return true;
  }

  /**
   * The polynomial as a product of its irreducible factors: the repeated part of a denominator is
   * read more easily as <code>(2-x)^2</code> than as <code>4-4*x+x^2</code>.
   */
  private static IExpr factoredPolyToExpr(GenPolynomial<BigRational> polynomial, IExpr x,
      EvalEngine engine) {
    IExpr expr = polyToExpr(polynomial, x);
    return engine.evalQuiet(F.Factor(expr));
  }

  /**
   * Compute the antiderivative of a rational function. Irreducible denominator factors of degree
   * &gt;= 5 always yield a {@link F#RootSum}; so do cubic and quartic factors which need nested
   * radicals. A cubic or quartic solved by a single root extraction yields one only in
   * {@link RootSumMode#EMIT} (in {@link RootSumMode#DEFER} the whole integral is left to the Rubi
   * rules, which have prettier radical forms for those).
   */
  private static IExpr integrateRationalFunction(IExpr integrand, IExpr x, EvalEngine engine,
      RootSumMode mode, boolean[] highDegreeRootSum) {
    if (!Config.INTEGRATE_ALGORITHM_RATIONAL) {
      return F.NIL;
    }
    if (!isRationalFunction(integrand, x)) {
      return F.NIL;
    }
    if (isSinglePolynomialPower(integrand) && hasLowDegreeFactorsOnly(integrand, x, engine)) {
      // a single power of a polynomial is left to the rules, which write the antiderivative in
      // powers of the same polynomial: (1+x)^4/4 for (1+x)^3, 1/(2*(2-x)^2) for (2-x)^(-3). A
      // power of an irreducible factor of degree 3 or more like (1+x+x^3)^(-2) has no such form:
      // the rules search for one until their time is up.
      return F.NIL;
    }
    try {
      IExpr together = integrand.isAST() //
          ? engine.evaluate(AlgebraUtil.togetherExpr(integrand, engine)) //
          : integrand;
      IExpr numerExpr = engine.evaluate(F.Numerator(together));
      IExpr denomExpr = engine.evaluate(F.Denominator(together));
      if (!together.equals(integrand)) {
        final IExpr in = integrand;
        step(engine, "SingleFraction", () -> F.Integrate(in, x),
            () -> F.Integrate(together, x), NO_HINTS);
      }

      JASConvert<BigRational> jas = new JASConvert<BigRational>(F.list(x), BigRational.ZERO);
      GenPolynomial<BigRational> numer = jas.expr2JAS(numerExpr, false);
      GenPolynomial<BigRational> denom = jas.expr2JAS(denomExpr, false);
      if (denom.isZERO() || denom.degree() > MAX_DEGREE) {
        return F.NIL;
      }
      if (denom.isConstant()) {
        // pure polynomial - integrate directly
        GenPolynomial<BigRational> p = numer.multiply(denom.leadingBaseCoefficient().inverse());
        // the answer, not the shape it is first written in: `x^(2+1)/(2+1)` is not a step
        IExpr polynomial = engine.evaluate(integratePolynomial(p, x));
        final GenPolynomial<BigRational> poly = p;
        step(engine, "PolynomialTermByTerm", () -> F.Integrate(polyToExpr(poly, x), x),
            () -> polynomial, NO_HINTS);
        return polynomial;
      }

      GenPolynomialRing<BigRational> ring = denom.ring;
      GreatestCommonDivisor<BigRational> ufd = GCDFactory.getImplementation(BigRational.ZERO);

      // cancel common factors
      GenPolynomial<BigRational> g = ufd.gcd(numer, denom);
      if (!g.isConstant()) {
        g = g.monic();
        numer = PolyUtil.<BigRational>basePseudoDivide(numer, g);
        denom = PolyUtil.<BigRational>basePseudoDivide(denom, g);
      }
      // normalize: make the denominator monic
      BigRational lc = denom.leadingBaseCoefficient();
      if (!lc.isONE()) {
        denom = denom.monic();
        numer = numer.multiply(lc.inverse());
      }

      IASTAppendable result = F.PlusAlloc(8);

      // polynomial part
      GenPolynomial<BigRational>[] qr =
          PolyUtil.<BigRational>basePseudoQuotientRemainder(numer, denom);
      GenPolynomial<BigRational> quotient = qr[0];
      GenPolynomial<BigRational> remainder = qr[1];
      if (!quotient.isZERO()) {
        final GenPolynomial<BigRational> q = quotient;
        final GenPolynomial<BigRational> r = remainder;
        final GenPolynomial<BigRational> d = denom;
        final GenPolynomial<BigRational> n = numer;
        step(engine, "PolynomialDivision",
            () -> F.Integrate(F.Divide(polyToExpr(n, x), polyToExpr(d, x)), x),
            () -> F.Plus(F.Integrate(polyToExpr(q, x), x),
                F.Integrate(F.Divide(polyToExpr(r, x), polyToExpr(d, x)), x)),
            () -> new IExpr[] {polyToExpr(q, x)});
        result.append(integratePolynomial(quotient, x));
      }
      if (remainder.isZERO()) {
        return engine.evaluate(result.oneIdentity0());
      }

      // Horowitz-Ostrogradsky reduction
      GenPolynomial<BigRational> dDeriv = PolyUtil.<BigRational>baseDerivative(denom);
      GenPolynomial<BigRational> dMinus = ufd.gcd(denom, dDeriv).monic();
      GenPolynomial<BigRational> a2; // numerator of the logarithmic part
      GenPolynomial<BigRational> d2; // square-free denominator of the logarithmic part
      if (dMinus.degree() > 0) {
        GenPolynomial<BigRational> dStar = PolyUtil.<BigRational>basePseudoDivide(denom, dMinus);
        GenPolynomial<BigRational>[] horowitz =
            horowitzOstrogradsky(remainder, denom, dMinus, dStar, ring);
        if (horowitz == null) {
          return F.NIL;
        }
        GenPolynomial<BigRational> aMinus = horowitz[0];
        a2 = horowitz[1];
        d2 = dStar;
        final GenPolynomial<BigRational> dm = dMinus;
        final GenPolynomial<BigRational> ds = dStar;
        final GenPolynomial<BigRational> d = denom;
        step(engine, "DenominatorSplit", () -> polyToExpr(d, x),
            () -> F.Times(polyToExpr(dm, x), polyToExpr(ds, x)),
            () -> new IExpr[] {polyToExpr(dm, x), polyToExpr(ds, x)});
        if (!aMinus.isZERO()) {
          // rational part Aminus/Dminus
          final GenPolynomial<BigRational> am = aMinus;
          final GenPolynomial<BigRational> a = a2;
          final GenPolynomial<BigRational> r = remainder;
          step(engine, "RationalPart",
              () -> F.Integrate(F.Divide(polyToExpr(r, x), polyToExpr(d, x)), x),
              () -> F.Plus(F.Divide(polyToExpr(am, x), polyToExpr(dm, x)),
                  F.Integrate(F.Divide(polyToExpr(a, x), polyToExpr(ds, x)), x)),
              () -> new IExpr[] {F.Divide(polyToExpr(am, x), polyToExpr(dm, x))});
          result.append(F.Divide(polyToExpr(aMinus, x), factoredPolyToExpr(dMinus, x, engine)));
        }
      } else {
        a2 = remainder;
        d2 = denom;
      }

      // logarithmic part with square-free denominator d2
      if (!a2.isZERO() && d2.degree() > 0) {
        IExpr logPart = logarithmicPart(a2, d2, x, ring, ufd, mode, highDegreeRootSum, engine);
        if (logPart.isNIL()) {
          return F.NIL;
        }
        result.append(logPart);
      }
      return engine.evaluate(result.oneIdentity0());
    } catch (JASConversionException jce) {
      // symbolic coefficients - fall through to Rubi
      return F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * Quick structural test whether <code>expr</code> is a rational function in <code>x</code> with
   * rational number coefficients.
   */
  public static boolean isRationalFunction(IExpr expr, IExpr x) {
    if (expr.isFree(x, true)) {
      return expr.isRational();
    }
    if (expr.equals(x)) {
      return true;
    }
    if (expr.isPlus() || expr.isTimes()) {
      IAST ast = (IAST) expr;
      for (int i = 1; i < ast.size(); i++) {
        if (!isRationalFunction(ast.get(i), x)) {
          return false;
        }
      }
      return true;
    }
    if (expr.isPower()) {
      IExpr exponent = expr.exponent();
      return exponent.isInteger() && isRationalFunction(expr.base(), x);
    }
    return false;
  }

  /**
   * Solve the Horowitz-Ostrogradsky linear system:
   *
   * <pre>
   * A = Aminus' * Dstar - Aminus * H + Astar * Dminus
   * </pre>
   *
   * with <code>H = (Dminus' * Dstar) / Dminus</code> (exact division), <code>deg(Aminus) &lt;
   * deg(Dminus)</code> and <code>deg(Astar) &lt; deg(Dstar)</code>.
   *
   * @return <code>[Aminus, Astar]</code> or <code>null</code> if the system could not be solved
   */
  private static GenPolynomial<BigRational>[] horowitzOstrogradsky(GenPolynomial<BigRational> a,
      GenPolynomial<BigRational> d, GenPolynomial<BigRational> dMinus,
      GenPolynomial<BigRational> dStar, GenPolynomialRing<BigRational> ring) {
    int m = (int) dMinus.degree();
    int s = (int) dStar.degree();
    int n = m + s; // == deg(d)
    if (n != (int) d.degree()) {
      return null;
    }
    GenPolynomial<BigRational> dMinusDeriv = PolyUtil.<BigRational>baseDerivative(dMinus);
    // H = (Dminus' * Dstar) / Dminus - exact division
    GenPolynomial<BigRational> hNumer = dMinusDeriv.multiply(dStar);
    GenPolynomial<BigRational>[] hqr =
        PolyUtil.<BigRational>basePseudoQuotientRemainder(hNumer, dMinus);
    if (!hqr[1].isZERO()) {
      return null;
    }
    GenPolynomial<BigRational> h = hqr[0];

    // build the linear system column by column
    BigRational[][] matrix = new BigRational[n][n + 1];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j <= n; j++) {
        matrix[i][j] = BigRational.ZERO;
      }
    }
    // columns 0..m-1 : coefficients a_j of Aminus
    for (int j = 0; j < m; j++) {
      GenPolynomial<BigRational> col = ring.getZERO();
      if (j > 0) {
        // j * x^(j-1) * Dstar
        col = dStar.multiply(ring.univariate(0, j - 1)).multiply(new BigRational(j));
      }
      // - x^j * H
      col = col.subtract(h.multiply(ring.univariate(0, j)));
      fillColumn(matrix, col, j, n);
    }
    // columns m..m+s-1 : coefficients b_j of Astar
    for (int j = 0; j < s; j++) {
      GenPolynomial<BigRational> col = dMinus.multiply(ring.univariate(0, j));
      fillColumn(matrix, col, m + j, n);
    }
    // right hand side: coefficients of A
    for (Monomial<BigRational> monomial : a) {
      int e = (int) monomial.exponent().getVal(0);
      if (e >= n) {
        return null;
      }
      matrix[e][n] = monomial.coefficient();
    }

    BigRational[] solution = solveLinearSystem(matrix, n);
    if (solution == null) {
      return null;
    }
    GenPolynomial<BigRational> aMinus = ring.getZERO();
    for (int j = 0; j < m; j++) {
      if (!solution[j].isZERO()) {
        aMinus = aMinus.sum(ring.univariate(0, j).multiply(solution[j]));
      }
    }
    GenPolynomial<BigRational> aStar = ring.getZERO();
    for (int j = 0; j < s; j++) {
      if (!solution[m + j].isZERO()) {
        aStar = aStar.sum(ring.univariate(0, j).multiply(solution[m + j]));
      }
    }
    @SuppressWarnings("unchecked")
    GenPolynomial<BigRational>[] result = new GenPolynomial[] {aMinus, aStar};
    return result;
  }

  private static void fillColumn(BigRational[][] matrix, GenPolynomial<BigRational> col, int column,
      int n) {
    for (Monomial<BigRational> monomial : col) {
      int e = (int) monomial.exponent().getVal(0);
      if (e < n) {
        matrix[e][column] = matrix[e][column].sum(monomial.coefficient());
      }
    }
  }

  /**
   * Gaussian elimination for an <code>n x (n+1)</code> augmented matrix over the rationals.
   *
   * @return the solution vector or <code>null</code> if the matrix is singular
   */
  private static BigRational[] solveLinearSystem(BigRational[][] matrix, int n) {
    for (int col = 0; col < n; col++) {
      // find pivot
      int pivot = -1;
      for (int row = col; row < n; row++) {
        if (!matrix[row][col].isZERO()) {
          pivot = row;
          break;
        }
      }
      if (pivot < 0) {
        return null;
      }
      if (pivot != col) {
        BigRational[] tmp = matrix[pivot];
        matrix[pivot] = matrix[col];
        matrix[col] = tmp;
      }
      BigRational inv = matrix[col][col].inverse();
      for (int j = col; j <= n; j++) {
        matrix[col][j] = matrix[col][j].multiply(inv);
      }
      for (int row = 0; row < n; row++) {
        if (row != col && !matrix[row][col].isZERO()) {
          BigRational factor = matrix[row][col];
          for (int j = col; j <= n; j++) {
            matrix[row][j] = matrix[row][j].subtract(factor.multiply(matrix[col][j]));
          }
        }
      }
    }
    BigRational[] solution = new BigRational[n];
    for (int i = 0; i < n; i++) {
      solution[i] = matrix[i][n];
    }
    return solution;
  }

  /**
   * Compute the logarithmic part <code>Integrate(a2/d2, x)</code> where <code>d2</code> is
   * square-free and <code>deg(a2) &lt; deg(d2)</code>.
   */
  private static IExpr logarithmicPart(GenPolynomial<BigRational> a2, GenPolynomial<BigRational> d2,
      IExpr x, GenPolynomialRing<BigRational> ring, GreatestCommonDivisor<BigRational> ufd,
      RootSumMode mode, boolean[] highDegreeRootSum, EvalEngine engine) {
    // make monic
    BigRational lc = d2.leadingBaseCoefficient();
    if (!lc.isONE()) {
      d2 = d2.monic();
      a2 = a2.multiply(lc.inverse());
    }
    FactorAbstract<BigRational> factorAbstract = FactorFactory.getImplementation(BigRational.ZERO);
    SortedMap<GenPolynomial<BigRational>, Long> factorMap = factorAbstract.baseFactors(d2);
    List<GenPolynomial<BigRational>> factors = new ArrayList<>();
    for (SortedMap.Entry<GenPolynomial<BigRational>, Long> entry : factorMap.entrySet()) {
      GenPolynomial<BigRational> factor = entry.getKey();
      if (factor.isConstant()) {
        continue;
      }
      if (entry.getValue() != 1L) {
        // d2 should be square-free
        return F.NIL;
      }
      factors.add(factor.monic());
    }
    if (factors.isEmpty()) {
      return F.NIL;
    }
    if (factors.size() > 1) {
      final GenPolynomial<BigRational> d = d2;
      final List<GenPolynomial<BigRational>> fs = factors;
      final IExpr var = x;
      step(engine, "FactorDenominator", () -> polyToExpr(d, var), () -> {
        IASTAppendable product = F.TimesAlloc(fs.size());
        for (GenPolynomial<BigRational> f : fs) {
          product.append(polyToExpr(f, var));
        }
        return product;
      }, NO_HINTS);
    }
    IASTAppendable plus = F.PlusAlloc(factors.size() * 2);
    // collect `coeff * Log(poly)` terms; terms with equal coefficients are combined into
    // `coeff * Log(poly1*poly2*...)`, e.g. Log(1+x)/3+Log(1-x+x^2)/3 -> Log(1+x^3)/3
    Map<BigRational, GenPolynomial<BigRational>> logTerms = new TreeMap<>();
    for (GenPolynomial<BigRational> fi : factors) {
      // Gi = d2 / fi
      GenPolynomial<BigRational> gi = PolyUtil.<BigRational>basePseudoDivide(d2, fi);
      GenPolynomial<BigRational> ai = a2.remainder(fi);

      if (ai.isZERO()) {
        continue;
      }

      int degF = (int) fi.degree();

      if (degF == 1 || degF == 2) {
        // Explicit solutions need the fully evaluated Ni polynomial
        GenPolynomial<BigRational> giInverse = modInverse(gi.remainder(fi), fi);
        if (giInverse == null) {
          return F.NIL;
        }
        GenPolynomial<BigRational> ni = ai.multiply(giInverse).remainder(fi);

        if (ni.isZERO()) {
          continue;
        }

        if (degF == 1) {
          // fi = x + c0, Ni constant
          BigRational c = coefficient(ni, 0);
          logTerms.merge(c, fi, GenPolynomial::multiply);
        } else {
          // fi = x^2 + p*x + q ; Ni = B*x + C
          BigRational p = coefficient(fi, 1);
          BigRational q = coefficient(fi, 0);
          BigRational bCoeff = coefficient(ni, 1);
          BigRational cCoeff = coefficient(ni, 0);
          if (!bCoeff.isZERO()) {
            // (B/2)*Log(fi)
            logTerms.merge(bCoeff.divide(new BigRational(2)), fi, GenPolynomial::multiply);
          }
          // rem = C - B*p/2
          BigRational rem = cCoeff.subtract(bCoeff.multiply(p).divide(new BigRational(2)));
          if (!rem.isZERO()) {
            // d = q - p^2/4
            BigRational d = q.subtract(p.multiply(p).divide(new BigRational(4)));
            IExpr argument = arcTanArgument(fi, x);
            final IExpr term;
            if (d.signum() > 0) {
              // rem * 1/Sqrt(d) * ArcTan((x+p/2) / Sqrt(d))
              IExpr sqrt = F.Sqrt(toFraction(d));
              term = F.Times(toFraction(rem), F.Power(sqrt, F.CN1), F.ArcTan(argument));
            } else {
              // d < 0 -> rem * (-1)/Sqrt(-d) * ArcTanh((x+p/2) / Sqrt(-d))
              IExpr sqrt = F.Sqrt(toFraction(d.negate()));
              term = F.Times(toFraction(rem), F.CN1, F.Power(sqrt, F.CN1), F.ArcTanh(argument));
            }
            plus.append(term);
            final GenPolynomial<BigRational> f = fi;
            final GenPolynomial<BigRational> nn = ni;
            final IExpr var = x;
            step(engine, d.signum() > 0 ? "ArcTanTerm" : "ArcTanhTerm",
                () -> F.Integrate(F.Divide(polyToExpr(nn, var), polyToExpr(f, var)), var),
                () -> term, () -> new IExpr[] {polyToExpr(f, var)});
          }
        }
      } else if (degF >= 5 || mode == RootSumMode.EMIT || !isRadicalFriendly(fi)) {
        // RootSum for irreducible factors of degree >= 3.
        // Degree 3 and 4 factors are irreducible over the rationals but solvable in radicals. When
        // a single root extraction solves them (x^3+2, x^4+1, x^4+x^2+3) the Rubi rules render
        // them far more nicely - so in DEFER mode (the pre-Rubi call) those fall through to the
        // `else` below. Any other cubic or quartic needs nested Cardano/Ferrari radicals, where
        // the RootSum is the far smaller answer. In EMIT mode (the post-Rubi fallback, reached only
        // once the rules have failed or been cut off by their time budget) the RootSum is the
        // correct-by-construction answer we can still give.
        GenPolynomial<BigRational> residue = residue(ai, gi, fi);
        if (residue != null) {
          if (residue.isZERO()) {
            continue;
          }
          if (residue.isConstant()) {
            // every root has the same residue c: the sum is c*Log(fi)
            logTerms.merge(coefficient(residue, 0), fi, GenPolynomial::multiply);
            continue;
          }
        }
        if (degF >= 5) {
          highDegreeRootSum[0] = true;
        }
        if (residue != null) {
          // ai(r)/gi(r) as a polynomial in the root r of degree < deg(fi): the summand becomes
          // (residue*fi' mod fi)(r)/fi'(r)
          GenPolynomial<BigRational> numerator =
              residue.multiply(PolyUtil.<BigRational>baseDerivative(fi)).remainder(fi);
          plus.append(rootSumTerm(numerator, fi.ring.getONE(), fi, x));
        } else {
          plus.append(rootSumTerm(ai, gi, fi, x));
        }
      } else {
        // degF == 3 || degF == 4 in DEFER mode: defer to the Rubi rules' radical closed forms.
        return F.NIL;
      }
    }
    // a lone logarithm of a linear polynomial with a positive coefficient keeps the positive
    // leading coefficient: Log(-1+2*x)/2 for 1/(2*x-1). Higher degrees keep the positive constant
    // term, which Exp(Integrate(..)) in DSolve turns into the real Sqrt(1-x^2) on (-1,1).
    boolean singlePositiveLog = logTerms.size() == 1 && plus.isEmpty()
        && logTerms.keySet().iterator().next().signum() > 0
        && logTerms.values().iterator().next().degree() == 1;
    for (Map.Entry<BigRational, GenPolynomial<BigRational>> entry : logTerms.entrySet()) {
      GenPolynomial<BigRational> p = primitiveIntegerPart(entry.getValue());
      if (!singlePositiveLog) {
        p = normalizeLogArgument(p);
      }
      final IExpr term = F.Times(toFraction(entry.getKey()), F.Log(polyToExpr(p, x)));
      plus.append(term);
      final GenPolynomial<BigRational> arg = p;
      final IExpr var = x;
      step(engine, "LogarithmTerm", () -> polyToExpr(arg, var), () -> term,
          () -> new IExpr[] {polyToExpr(arg, var)});
    }
    return plus.oneIdentity0();
  }

  /**
   * The argument <code>(x+p/2)/Sqrt(|d|)</code> of the <code>ArcTan</code> or <code>ArcTanh</code>
   * term for the irreducible monic quadratic <code>x^2+p*x+q</code>, with <code>d=q-p^2/4</code>.
   * It is written with the primitive integer linear factor of <code>2*a*x+b</code>, where
   * <code>a*x^2+b*x+c</code> is the quadratic with coprime integer coefficients:
   * <code>(1+3*x)/Sqrt(11)</code> for <code>3*x^2+2*x+4</code>, not
   * <code>3*(1/3+x)/Sqrt(11)</code>.
   */
  private static IExpr arcTanArgument(GenPolynomial<BigRational> quadratic, IExpr x) {
    GenPolynomial<BigRational> abc = primitiveIntegerPart(quadratic);
    BigInteger a = coefficient(abc, 2).numerator();
    BigInteger b = coefficient(abc, 1).numerator();
    BigInteger c = coefficient(abc, 0).numerator();
    // 2*a*x+b = g*(u1*x+u0) with coprime u1, u0
    BigInteger twoA = a.shiftLeft(1);
    BigInteger g = twoA.gcd(b);
    IExpr linear = F.Plus(F.ZZ(b.divide(g)), F.Times(F.ZZ(twoA.divide(g)), x));
    // |4*a*c-b^2| == 4*a^2*|d|
    BigInteger discriminant = a.multiply(c).shiftLeft(2).subtract(b.multiply(b)).abs();
    return F.Times(linear, F.ZZ(g), F.Power(F.Sqrt(F.ZZ(discriminant)), F.CN1));
  }

  /**
   * Test whether the monic irreducible cubic or quartic is solved by a single root extraction in
   * its own variable: the binomial <code>x^3+r</code> or the biquadratic <code>x^4+u*x^2+r</code>.
   * The rules write those integrals with plain radicals, while any other cubic or quartic, also a
   * shifted one like <code>(x+s)^3+r</code>, gets a <code>RootSum</code>.
   */
  private static boolean isRadicalFriendly(GenPolynomial<BigRational> monic) {
    int degree = (int) monic.degree();
    BigRational a = coefficient(monic, degree - 1);
    BigRational b = coefficient(monic, degree - 2);
    BigRational c = coefficient(monic, degree - 3);
    if (degree == 3) {
      return a.isZERO() && b.isZERO();
    }
    if (degree == 4) {
      return a.isZERO() && c.isZERO();
    }
    return false;
  }

  /**
   * The <code>RootSum</code> term <code>Sum(ai(r)/(gi(r)*fi'(r))*Log(x-r))</code> over the roots
   * <code>r</code> of the irreducible factor <code>fi</code>. The polynomials are written with
   * coprime integer coefficients, in their evaluated order, the numerator is expanded over the
   * logarithm and a constant factor of the summand is taken in front of the <code>RootSum</code>:
   * <code>-1/2*RootSum(2+#1^2+#1^3&amp;, Log(x-#1)/(2*#1+3*#1^2)&amp;)</code>.
   */
  private static IExpr rootSumTerm(GenPolynomial<BigRational> ai, GenPolynomial<BigRational> gi,
      GenPolynomial<BigRational> fi, IExpr x) {
    GenPolynomial<BigRational> f = primitiveIntegerPart(fi);
    GenPolynomial<BigRational> fiDeriv = PolyUtil.<BigRational>baseDerivative(fi);
    GenPolynomial<BigRational> fDeriv = primitiveIntegerPart(fiDeriv);
    GenPolynomial<BigRational> g = primitiveIntegerPart(gi);
    GenPolynomial<BigRational> numerator = primitiveIntegerPart(ai);
    if (numerator.leadingBaseCoefficient().signum() < 0) {
      numerator = numerator.negate();
    }
    // ai/(gi*fi') == factor*numerator/(g*fDeriv), each polynomial a rational multiple of the other
    BigRational factor = ratio(ai, numerator).divide(ratio(gi, g)).divide(ratio(fiDeriv, fDeriv));
    IExpr denominator = g.isONE() ? polyToExpr(fDeriv, F.Slot1)
        : F.Times(polyToExpr(g, F.Slot1), polyToExpr(fDeriv, F.Slot1));
    EvalEngine engine = EvalEngine.get();
    // the numerator is expanded over the logarithm: (4*Log(x-#1)+Log(x-#1)*#1)/(3*#1^2-8*#1)
    IExpr logNumerator = engine.evaluate(
        F.Expand(F.Times(polyToExpr(numerator, F.Slot1), F.Log(F.Subtract(x, F.Slot1)))));
    IExpr body = F.Times(logNumerator, F.Power(denominator, F.CN1));
    IExpr rootSum = F.RootSum(F.Function(engine.evaluate(polyToExpr(f, F.Slot1))),
        F.Function(engine.evaluate(body)));
    return factor.isONE() ? rootSum : F.Times(toFraction(factor), rootSum);
  }

  /**
   * Numerator and denominator of a rational function over the rational numbers without a common
   * factor. Unlike <code>Together</code> this factors nothing, so that a caller can look at the
   * degree of the denominator first.
   *
   * @return <code>null</code> if <code>expr</code> isn't a rational function over the rational
   *         numbers
   */
  static GenPolynomial<BigRational>[] quotient(IExpr expr, IExpr x, EvalEngine engine) {
    JASConvert<BigRational> jas = new JASConvert<BigRational>(F.list(x), BigRational.ZERO);
    GenPolynomial<BigRational>[] quotient =
        quotient(expr, x, jas.getPolynomialRingFactory(), engine);
    if (quotient == null || quotient[0].isZERO()) {
      return quotient;
    }
    GenPolynomial<BigRational> gcd =
        GCDFactory.getImplementation(BigRational.ZERO).gcd(quotient[0], quotient[1]);
    if (!gcd.isConstant()) {
      quotient[0] = quotient[0].divide(gcd);
      quotient[1] = quotient[1].divide(gcd);
    }
    return quotient;
  }

  private static GenPolynomial<BigRational>[] quotient(IExpr expr, IExpr x,
      GenPolynomialRing<BigRational> ring, EvalEngine engine) {
    engine.checkTimeLimit();
    if (expr.equals(x)) {
      return pair(ring.univariate(0), ring.getONE());
    }
    if (expr.isRational()) {
      IRational value = (IRational) expr;
      return pair(ring.getONE().multiply(
          new BigRational(new edu.jas.arith.BigInteger(value.toBigNumerator()),
              new edu.jas.arith.BigInteger(value.toBigDenominator()))),
          ring.getONE());
    }
    if (expr.isPower() && expr.exponent().isInteger()) {
      GenPolynomial<BigRational>[] base = quotient(expr.base(), x, ring, engine);
      int exponent = expr.exponent().toIntDefault();
      if (base == null || F.isNotPresent(exponent) || (exponent < 0 && base[0].isZERO())) {
        return null;
      }
      int n = Math.abs(exponent);
      if (Math.max(base[0].degree(), base[1].degree()) * n > MAX_QUOTIENT_DEGREE) {
        return null;
      }
      GenPolynomial<BigRational> numerator = base[0].power(n);
      GenPolynomial<BigRational> denominator = base[1].power(n);
      return exponent < 0 ? pair(denominator, numerator) : pair(numerator, denominator);
    }
    if (expr.isPlus() || expr.isTimes()) {
      GenPolynomial<BigRational>[] result = null;
      for (IExpr arg : (IAST) expr) {
        GenPolynomial<BigRational>[] next = quotient(arg, x, ring, engine);
        if (next == null) {
          return null;
        }
        if (result == null) {
          result = next;
        } else if (expr.isTimes()) {
          result = pair(result[0].multiply(next[0]), result[1].multiply(next[1]));
        } else if (result[1].equals(next[1])) {
          result = pair(result[0].sum(next[0]), result[1]);
        } else {
          result = pair(result[0].multiply(next[1]).sum(next[0].multiply(result[1])),
              result[1].multiply(next[1]));
        }
        if (Math.max(result[0].degree(), result[1].degree()) > MAX_QUOTIENT_DEGREE) {
          return null;
        }
      }
      return result;
    }
    return null;
  }

  @SuppressWarnings("unchecked")
  private static GenPolynomial<BigRational>[] pair(GenPolynomial<BigRational> numerator,
      GenPolynomial<BigRational> denominator) {
    return new GenPolynomial[] {numerator, denominator};
  }

  /** The quotient of two polynomials as an expression in <code>x</code>. */
  static IExpr toExpr(GenPolynomial<BigRational>[] quotient, IExpr x) {
    return F.Divide(polyToExpr(quotient[0], x), polyToExpr(quotient[1], x));
  }

  /** Largest degree which {@link #quotient} expands to. */
  private static final int MAX_QUOTIENT_DEGREE = 10000;

  /** Largest degree which {@link #integrateOverBinomial} accepts. */
  private static final int MAX_BINOMIAL_DEGREE = 2000;

  /**
   * Integrate a rational function whose denominator is <code>x^e*(x^m-c)</code> up to a constant
   * factor, with one <code>RootSum</code> over all poles of the binomial:
   *
   * <pre>
   * Integrate(x^j/(x^m-c), x) == RootSum(#^m-c&amp;, Log(x-#)/#^(m-1-j)&amp;)/m
   * </pre>
   *
   * The irreducible factors of <code>x^24-1</code> have 24 roots together as well, but their real
   * logarithms and arctangents take hundreds of terms.
   *
   * @param quotient numerator and denominator without a common factor, see {@link #quotient}
   * @param minDegree the smallest degree <code>m</code> this is done for
   * @return {@link F#NIL} if the integrand doesn't have this form
   */
  static @AllowNIL IExpr integrateOverBinomial(GenPolynomial<BigRational>[] quotient, IExpr x,
      int minDegree, EvalEngine engine) {
    GenPolynomial<BigRational> numerator = quotient[0];
    final GenPolynomial<BigRational> denominator = quotient[1];
    if (denominator.length() != 2) {
      return F.NIL;
    }
    final int e = (int) denominator.trailingExpVector().getVal(0);
    final int m = (int) denominator.degree() - e;
    if (m < minDegree || denominator.degree() > MAX_BINOMIAL_DEGREE
        || numerator.degree() > MAX_BINOMIAL_DEGREE) {
      return F.NIL;
    }
    final BigRational leading = denominator.leadingBaseCoefficient();
    final BigRational c =
        denominator.coefficient(denominator.trailingExpVector()).divide(leading).negate();
    numerator = numerator.divide(leading);
    // the residues belong to x^(j-e) for the terms x^j of the numerator, reduced with x^m == c
    final BigRational[] reduced = new BigRational[m];
    Arrays.fill(reduced, BigRational.ZERO);
    // numerator/(x^e*(x^m-c)) minus the proper part is a sum of powers of x
    final IASTAppendable sum = F.PlusAlloc(16);
    for (Map.Entry<ExpVector, BigRational> term : numerator.getMap().entrySet()) {
      int exponent = (int) term.getKey().getVal(0) - e;
      BigRational coefficient = term.getValue();
      while (exponent >= m) {
        // x^k/(x^m-c) == x^(k-m) + c*x^(k-m)/(x^m-c)
        exponent -= m;
        sum.append(powerIntegral(coefficient, exponent, x));
        coefficient = coefficient.multiply(c);
      }
      while (exponent < 0) {
        // x^k/(x^m-c) == -x^k/c + x^(k+m)/(c*(x^m-c))
        coefficient = coefficient.divide(c);
        sum.append(powerIntegral(coefficient.negate(), exponent, x));
        exponent += m;
      }
      reduced[exponent] = reduced[exponent].sum(coefficient);
    }
    IASTAppendable body = F.PlusAlloc(m);
    int terms = 0;
    for (int j = 0; j < m; j++) {
      if (!reduced[j].isZERO()) {
        terms++;
      }
    }
    if (terms == 0) {
      return engine.evaluate(sum);
    }
    BigRational factor = new BigRational(1, m);
    for (int j = 0; j < m; j++) {
      if (reduced[j].isZERO()) {
        continue;
      }
      if (terms == 1) {
        factor = factor.multiply(reduced[j]);
        body.append(F.Power(F.Slot1, F.ZZ(j + 1 - m)));
      } else {
        body.append(F.Times(toFraction(reduced[j]), F.Power(F.Slot1, F.ZZ(j + 1 - m))));
      }
    }
    GenPolynomial<BigRational> binomial =
        denominator.ring.univariate(0, m).subtract(denominator.ring.getONE().multiply(c));
    IExpr summand = engine.evaluate(F.Times(body, F.Log(F.Subtract(x, F.Slot1))));
    sum.append(F.Times(toFraction(factor),
        F.RootSum(F.Function(engine.evaluate(polyToExpr(primitiveIntegerPart(binomial), F.Slot1))),
            F.Function(summand))));
    return engine.evaluate(sum);
  }

  /** The integral of <code>coefficient*x^exponent</code>. */
  private static IExpr powerIntegral(BigRational coefficient, int exponent, IExpr x) {
    if (exponent == -1) {
      return F.Times(toFraction(coefficient), F.Log(x));
    }
    return F.Times(toFraction(coefficient), F.QQ(1, exponent + 1L), F.Power(x, exponent + 1L));
  }

  /**
   * The residue <code>ai(r)/(gi(r)*fi'(r))</code> of the summand at the roots <code>r</code> of
   * <code>fi</code> as a polynomial in <code>r</code> of degree &lt; deg(fi). A constant is the
   * same residue for all roots: <code>(1+3*x^2)/(1+x+x^3)</code> has the residue <code>1</code>.
   *
   * @return <code>null</code> if <code>gi*fi'</code> has no inverse modulo <code>fi</code>
   */
  private static GenPolynomial<BigRational> residue(GenPolynomial<BigRational> ai,
      GenPolynomial<BigRational> gi, GenPolynomial<BigRational> fi) {
    GenPolynomial<BigRational> denominator =
        gi.multiply(PolyUtil.<BigRational>baseDerivative(fi)).remainder(fi);
    GenPolynomial<BigRational> inverse = modInverse(denominator, fi);
    if (inverse == null) {
      return null;
    }
    return ai.multiply(inverse).remainder(fi);
  }

  /** The number <code>c</code> with <code>p == c*q</code>, for proportional polynomials. */
  private static BigRational ratio(GenPolynomial<BigRational> p, GenPolynomial<BigRational> q) {
    return p.leadingBaseCoefficient().divide(q.leadingBaseCoefficient());
  }

  /**
   * The polynomial multiplied by a positive rational number so that its coefficients are coprime
   * integers.
   */
  private static GenPolynomial<BigRational> primitiveIntegerPart(GenPolynomial<BigRational> p) {
    BigInteger lcm = BigInteger.ONE;
    BigInteger gcd = BigInteger.ZERO;
    for (BigRational coefficient : p.getMap().values()) {
      BigInteger denominator = coefficient.denominator();
      lcm = lcm.divide(lcm.gcd(denominator)).multiply(denominator);
      gcd = gcd.gcd(coefficient.numerator());
    }
    if (gcd.signum() == 0) {
      return p;
    }
    return p.multiply(new BigRational(lcm).divide(new BigRational(gcd)));
  }

  /**
   * Negate the polynomial if its trailing (lowest degree) coefficient is negative, so that
   * arguments of <code>Log</code> are normalized like <code>Log(3-x)</code> instead of
   * <code>Log(-3+x)</code>. The two antiderivative forms differ only by an integration constant
   * <code>Log(-1)</code>.
   */
  private static GenPolynomial<BigRational> normalizeLogArgument(GenPolynomial<BigRational> p) {
    BigRational trailing = p.trailingBaseCoefficient();
    return trailing.signum() < 0 ? p.negate() : p;
  }

  /**
   * Compute the inverse of <code>u</code> modulo <code>f</code> via the extended Euclidean
   * algorithm.
   *
   * @return the inverse or <code>null</code> if <code>u</code> is not invertible
   */
  private static GenPolynomial<BigRational> modInverse(GenPolynomial<BigRational> u,
      GenPolynomial<BigRational> f) {
    if (u.isZERO()) {
      return null;
    }
    GenPolynomial<BigRational>[] egcd = u.egcd(f);
    GenPolynomial<BigRational> g = egcd[0];
    if (!g.isConstant() || g.isZERO()) {
      return null;
    }
    // s*u + t*f = g => (s/g)*u == 1 (mod f)
    return egcd[1].multiply(g.leadingBaseCoefficient().inverse());
  }

  /** Coefficient of <code>x^exponent</code> in the univariate polynomial <code>p</code>. */
  private static BigRational coefficient(GenPolynomial<BigRational> p, int exponent) {
    for (Monomial<BigRational> monomial : p) {
      if ((int) monomial.exponent().getVal(0) == exponent) {
        return monomial.coefficient();
      }
    }
    return BigRational.ZERO;
  }

  /** Integrate a polynomial monomial-wise. */
  private static IExpr integratePolynomial(GenPolynomial<BigRational> p, IExpr x) {
    if (p.isZERO()) {
      return F.C0;
    }
    IASTAppendable plus = F.PlusAlloc(p.length());
    for (Monomial<BigRational> monomial : p) {
      int e = (int) monomial.exponent().getVal(0);
      BigRational coeff = monomial.coefficient().divide(new BigRational(e + 1));
      plus.append(F.Times(toFraction(coeff), F.Power(x, F.ZZ(e + 1))));
    }
    return plus.oneIdentity0();
  }

  /** Convert a univariate JAS polynomial to a Symja expression in the variable <code>var</code>. */
  private static IExpr polyToExpr(GenPolynomial<BigRational> p, IExpr var) {
    if (p.isZERO()) {
      return F.C0;
    }
    IASTAppendable plus = F.PlusAlloc(p.length());
    for (Monomial<BigRational> monomial : p) {
      BigRational coeff = monomial.coefficient();
      ExpVector exp = monomial.exponent();
      int e = (int) exp.getVal(0);
      if (e == 0) {
        plus.append(toFraction(coeff));
      } else if (e == 1) {
        if (toFraction(coeff).isOne()) {
          plus.append(var);
        } else {
          plus.append(F.Times(toFraction(coeff), var));
        }
      } else {
        if (toFraction(coeff).isOne()) {
          plus.append(F.Power(var, F.ZZ(e)));
        } else {
          plus.append(F.Times(toFraction(coeff), F.Power(var, F.ZZ(e))));
        }
      }
    }
    return plus.oneIdentity0();
  }

  private static IExpr toFraction(BigRational rational) {
    return F.QQ(rational.numerator(), rational.denominator());
  }
}
