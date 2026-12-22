package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.convert.JASIExpr;
import org.matheclipse.core.convert.JASModular;
import org.matheclipse.core.convert.JASQuotient;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing;
import org.matheclipse.core.polynomials.longexponent.ExprRingFactory;
import org.matheclipse.core.polynomials.longexponent.ExprTermOrder;
import edu.jas.arith.BigInteger;
import edu.jas.arith.BigRational;
import edu.jas.arith.Modular;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.TermOrder;
import edu.jas.poly.TermOrderByName;
import edu.jas.structure.GcdRingElem;
import edu.jas.ufd.Quotient;

/**
 * Implementation of PolynomialReduce using JAS. Syntax: PolynomialReduce(poly, {divisors}, {vars})
 */
public class PolynomialReduce extends AbstractFunctionOptionEvaluator {

  /**
   * How many reduction steps {@link #multivariateDivision} may take before it gives up. Generous
   * for a real polynomial, where each step removes a leading term.
   */
  private static final int MAX_DIVISION_STEPS = 10000;

  public PolynomialReduce() {}

  @Override
  public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    if (ast.arg1().isList()) {
      return ast.arg1().mapThread(originalAST, 1);
    }
    IExpr polynomialExpr = ast.arg1();
    IExpr divisorsListExpr = ast.arg2().makeList();
    IAST variablesListExpr = (argSize == 3) ? ast.arg3().makeList() : F.CEmptyList;
    if (variablesListExpr.forAll(IExpr::isEmptyList)) {
      // a list of empty variable lists is no variable list either
      variablesListExpr = F.CEmptyList;
    }
    for (int i = 1; i < variablesListExpr.size(); i++) {
      IExpr variable = variablesListExpr.get(i);
      if (!variable.isVariable()) {
        // `1` is not a valid variable.
        return Errors.printMessage(S.PolynomialReduce, "ivar", F.List(variable), engine);
      }
    }

    IAST divisorsAST = (IAST) divisorsListExpr;
    if (variablesListExpr.argSize() == 0) {
      // no or an empty variable list: the variables of the polynomial and the divisors, so that
      // the quotients are polynomials and not quotients of polynomials
      IAST all = F.list(polynomialExpr, divisorsAST);
      IAST kernels = VariablesSet.getAlgebraicVariables(all);
      Map<IAST, IInteger> exponentials = new LinkedHashMap<IAST, IInteger>();
      collectExponentials(all, exponentials);
      if (!exponentials.isEmpty() || kernels.exists(k -> !k.isVariable())) {
        return reduceInKernels(polynomialExpr, divisorsAST, kernels, exponentials, options,
            engine, originalAST);
      }
      variablesListExpr = kernels;
    }

    try {
      TermOrder termOrder = TermOrderByName.LEX;
      termOrder = JASIExpr.monomialOrder(options[0], termOrder);

      IExpr modulus = options[2];
      if (!modulus.isZero()) {
        if (!modulus.isInteger() || ((IInteger) modulus).abs().isOne()) {
          // The value of the option `1` should be a prime number or zero.
          return Errors.printOptionValue(S.PolynomialReduce, "modp", S.Modulus, modulus, engine);
        }
        // a negative modulus stands for its absolute value; modulo a composite number the
        // division goes through as long as every leading coefficient it divides by is a unit
        IInteger m = ((IInteger) modulus).abs();
        IAST all = F.list(polynomialExpr, divisorsAST);
        IExpr noInverse = JASModular.fractionWithoutInverse(all, m);
        if (noInverse.isPresent()) {
          // `1` is not valid modulo `2`.
          return Errors.printMessage(S.PolynomialReduce, "nmod", F.list(noInverse, m), engine);
        }
        IAST variables = variablesListExpr.argSize() > 0 ? variablesListExpr
            : new VariablesSet(all).getVarList();
        IAST parameters = JASQuotient.parametersOf(all, variables);
        if (parameters.argSize() > 0) {
          if (!m.isProbablePrime()) {
            return F.NIL;
          }
          // the coefficients are rational functions of the parameters over GF(p)
          return polynomialReduceQuotient(polynomialExpr, divisorsAST, variables,
              JASQuotient.modular(variables, parameters, termOrder, m), termOrder, m, engine);
        }
        return polynomialReduceModular(polynomialExpr, divisorsAST,
            JASModular.of(m, variables, termOrder));
      }

      IExpr coefficientDomain = options[1];
      if (coefficientDomain == S.RationalFunctions) {
        IExpr result =
            polynomialReduceRationals(polynomialExpr, divisorsAST, variablesListExpr, termOrder);
        // Fallback to symbolic expression reduction if BigRational conversion fails[cite: 7]
        if (result.isNIL()) {
          result = polynomialReduceExpr(polynomialExpr, divisorsAST, variablesListExpr, termOrder);
        }
        return result;
      }
      if (coefficientDomain == S.Integers) {
        return polynomialReduceIntegers(polynomialExpr, divisorsAST, variablesListExpr, termOrder);
      }
    } catch (RuntimeException rex) {
      return Errors.printMessage(S.PolynomialReduce, rex);
    }
    return F.NIL;
  }

  /**
   * Reduce in the default variables, of which some are kernels like <code>Sin(u)</code> or
   * <code>E^u</code>: each such kernel is a new symbol during the reduction.
   *
   * @param kernels the algebraic variables, symbols and kernels like <code>Sin(u)</code>
   * @param exponentials the powers <code>b^(c*r)</code> with a rational <code>c</code> by
   *        <code>{b, r}</code>, with the least common denominator of their <code>c</code>
   */
  @AllowNIL
  private IExpr reduceInKernels(IExpr polynomialExpr, IAST divisorsAST, IAST kernels,
      Map<IAST, IInteger> exponentials, IExpr[] options, EvalEngine engine, IAST originalAST) {
    Map<IExpr, ISymbol> toSymbols = new HashMap<IExpr, ISymbol>();
    Map<IAST, ISymbol> exponentialSymbols = new HashMap<IAST, ISymbol>();
    IASTAppendable toKernels = F.ListAlloc(kernels.argSize() + exponentials.size());
    IASTAppendable variables = F.ListAlloc(kernels.argSize() + exponentials.size());
    int counter = 1;
    for (int i = 1; i < kernels.size(); i++) {
      IExpr kernel = kernels.get(i);
      if (kernel.isVariable()) {
        variables.append(kernel);
      } else {
        ISymbol symbol = F.Dummy("kernel" + counter++);
        toSymbols.put(kernel, symbol);
        toKernels.append(F.Rule(symbol, kernel));
        variables.append(symbol);
      }
    }
    for (Map.Entry<IAST, IInteger> entry : exponentials.entrySet()) {
      // b^(c*r) is k^(c*d) with k = b^(r/d), d the least common denominator of the c
      IAST baseAndRest = entry.getKey();
      ISymbol symbol = F.Dummy("kernel" + counter++);
      exponentialSymbols.put(baseAndRest, symbol);
      toKernels.append(F.Rule(symbol, F.Power(baseAndRest.arg1(),
          F.Times(F.fraction(F.C1, entry.getValue()), baseAndRest.arg2()))));
      variables.append(symbol);
    }
    java.util.function.Function<IExpr, IExpr> substitute = x -> {
      ISymbol symbol = toSymbols.get(x);
      if (symbol != null) {
        return symbol;
      }
      IAST baseAndRest = exponentialKey(x);
      if (baseAndRest.isPresent()) {
        symbol = exponentialSymbols.get(baseAndRest);
        if (symbol != null) {
          IExpr exponent = x.exponent();
          IRational c = exponent.isTimes() && exponent.first().isRational()
              ? (IRational) exponent.first()
              : F.C1;
          return F.Power(symbol, c.multiply(exponentials.get(baseAndRest)));
        }
      }
      return F.NIL;
    };
    IExpr polynomial = engine.evaluate(polynomialExpr.replaceAll(substitute).orElse(polynomialExpr));
    IExpr divisors = engine.evaluate(divisorsAST.replaceAll(substitute).orElse(divisorsAST));
    if (!divisors.isList() || !polynomial.isPolynomial(variables)
        || !((IAST) divisors).forAll(d -> d.isPolynomial(variables))) {
      return F.NIL;
    }
    IExpr reduced = evaluate(F.ternaryAST3(S.PolynomialReduce, polynomial, divisors, variables), 3,
        options, engine, originalAST);
    return reduced.isPresent() ? engine.evaluate(F.ReplaceAll(reduced, toKernels)) : F.NIL;
  }

  /**
   * Collect the powers <code>b^(c*r)</code> with a symbolic exponent and a rational
   * <code>c</code>, by <code>{b, r}</code>, with the least common denominator of their
   * <code>c</code>.
   */
  private static void collectExponentials(IExpr expr, Map<IAST, IInteger> exponentials) {
    IAST key = exponentialKey(expr);
    if (key.isPresent()) {
      IExpr exponent = expr.exponent();
      IInteger denominator = exponent.isTimes() && exponent.first().isRational()
          ? ((IRational) exponent.first()).denominator()
          : F.C1;
      IInteger known = exponentials.get(key);
      exponentials.put(key, known == null ? denominator : known.lcm(denominator));
      return;
    }
    if (expr.isAST()) {
      for (IExpr arg : (IAST) expr) {
        collectExponentials(arg, exponentials);
      }
    }
  }

  /**
   * <code>{b, r}</code> for a power <code>b^(c*r)</code> with a symbolic exponent and a rational
   * <code>c</code>, else <code>F.NIL</code>.
   */
  private static IAST exponentialKey(IExpr expr) {
    if (!expr.isPower() || expr.exponent().isNumber() || !expr.base().isFree(x -> x.isVariable(),
        true)) {
      return F.NIL;
    }
    IExpr exponent = expr.exponent();
    IExpr rest = exponent.isTimes() && exponent.first().isRational()
        ? ((IAST) exponent).rest().oneIdentity1()
        : exponent;
    return F.list(expr.base(), rest);
  }

  private static IExpr polynomialReduceExpr(IExpr polynomialExpr, IAST divisorsAST,
      IAST variablesListExpr, TermOrder termOrder) {

    List<IExpr> varList = variablesListExpr.asArgsList();

    // Initialize JASIExpr using the field-configured ExprRingFactory[cite: 3, 6]
    JASIExpr jas = new JASIExpr(varList, ExprRingFactory.CONST_FIELD, termOrder, false);
    ExprPolynomialRing exprRing =
        new ExprPolynomialRing(variablesListExpr, new ExprTermOrder(termOrder.getEvord()));
    GenPolynomialRing<IExpr> ring = jas.getPolynomialRingFactory();

    try {
      ExprPolynomial exprPoly = exprRing.create(polynomialExpr, false, true, true);
      GenPolynomial<IExpr> poly = jas.expr2IExprJAS(exprPoly);
      if (poly == null) {
        return F.NIL;
      }

      List<GenPolynomial<IExpr>> divisors = new ArrayList<>();
      for (int i = 1; i < divisorsAST.size(); i++) {
        ExprPolynomial divExprPoly = exprRing.create(divisorsAST.get(i), false, true, true);
        GenPolynomial<IExpr> divPoly = jas.expr2IExprJAS(divExprPoly);
        if (divPoly == null) {
          return F.NIL;
        }
        divisors.add(divPoly);
      }

      if (hasListCoefficient(poly)) {
        return F.NIL;
      }
      for (GenPolynomial<IExpr> divisor : divisors) {
        if (hasListCoefficient(divisor)) {
          return F.NIL;
        }
      }

      ReductionResult<IExpr> result = multivariateDivision(poly, divisors, ring);
      if (result == null) {
        return F.NIL;
      }

      IASTAppendable quotientsList = F.ListAlloc(divisors.size());
      for (GenPolynomial<IExpr> q : result.quotients) {
        quotientsList.append(jas.exprPoly2Expr(q));
      }

      IExpr remainderExpr = jas.exprPoly2Expr(result.remainder);

      // Evaluate the generated expressions to ensure F.Divide fractions are fully simplified
      EvalEngine engine = EvalEngine.get();
      return F.List(engine.evaluate(quotientsList), engine.evaluate(remainderExpr));

    } catch (RuntimeException rex) {
      return F.NIL;
    }
  }

  private static IExpr polynomialReduceRationals(IExpr polynomialExpr, IAST divisorsAST,
      IAST variablesListExpr, TermOrder termOrder) {
    JASConvert<BigRational> jas = new JASConvert<>(variablesListExpr, BigRational.ZERO, termOrder);

    GenPolynomialRing<BigRational> ring = jas.getPolynomialRingFactory();
    GenPolynomial<BigRational> poly = jas.expr2JAS(polynomialExpr, false);
    if (poly == null)
      return F.NIL; // Guard against conversion failure

    List<GenPolynomial<BigRational>> divisors = new ArrayList<>();
    for (int i = 1; i < divisorsAST.size(); i++) {
      GenPolynomial<BigRational> divPoly = jas.expr2JAS(divisorsAST.get(i), false);
      if (divPoly == null)
        return F.NIL;
      divisors.add(divPoly);
    }

    ReductionResult<BigRational> result = multivariateDivision(poly, divisors, ring);
    if (result == null) {
      return F.NIL;
    }

    IASTAppendable quotientsList = F.ListAlloc(divisors.size());
    for (GenPolynomial<BigRational> q : result.quotients) {
      quotientsList.append(jas.rationalPoly2Expr(q, false));
    }

    IExpr remainderExpr = jas.rationalPoly2Expr(result.remainder, false);
    return F.List(quotientsList, remainderExpr);
  }

  /**
   * The reduction over <code>GF(p)</code>, the coefficient field of <code>jas</code>, in its term
   * order.
   *
   * @return {@link F#NIL} if an argument is no polynomial in the variables over that field, as one
   *         with another symbol in it
   */
  @AllowNIL
  private static <C extends GcdRingElem<C> & Modular> IExpr polynomialReduceModular(
      IExpr polynomialExpr, IAST divisorsAST, JASModular<C> jas) {
    try {
      GenPolynomial<C> poly = jas.expr2JAS(F.evalExpandAll(polynomialExpr));
      List<GenPolynomial<C>> divisors = new ArrayList<>();
      for (int i = 1; i < divisorsAST.size(); i++) {
        divisors.add(jas.expr2JAS(F.evalExpandAll(divisorsAST.get(i))));
      }
      if (!jas.hasUnitLeadingCoefficients(divisors)) {
        // modulo a composite number: the quotient of a division by a zero divisor isn't unique
        return F.NIL;
      }
      ReductionResult<C> result =
          multivariateDivision(poly, divisors, jas.getPolynomialRingFactory());
      if (result == null) {
        return F.NIL;
      }
      IASTAppendable quotientsList = F.ListAlloc(divisors.size());
      for (GenPolynomial<C> q : result.quotients) {
        quotientsList.append(jas.poly2Expr(q));
      }
      return F.List(quotientsList, jas.poly2Expr(result.remainder));
    } catch (JASConversionException jce) {
      return F.NIL;
    } catch (RuntimeException rex) {
      // a coefficient without an inverse on the way
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * The reduction over <code>GF(p)(parameters)</code>, the coefficient field of <code>jas</code>,
   * with the coefficients of the result reduced modulo <code>p</code>.
   *
   * @return {@link F#NIL} if an argument is no polynomial in the variables over that field
   */
  @AllowNIL
  private static <C extends GcdRingElem<C>> IExpr polynomialReduceQuotient(IExpr polynomialExpr,
      IAST divisorsAST, IAST variables, JASQuotient<C> jas, TermOrder termOrder, IInteger prime,
      EvalEngine engine) {
    try {
      ExprPolynomialRing exprRing =
          new ExprPolynomialRing(variables, new ExprTermOrder(termOrder.getEvord()));
      GenPolynomial<Quotient<C>> poly =
          jas.expr2JAS(exprRing.create(F.evalExpandAll(polynomialExpr), false, true, true));
      if (poly == null) {
        return F.NIL;
      }
      List<GenPolynomial<Quotient<C>>> divisors = new ArrayList<>();
      for (int i = 1; i < divisorsAST.size(); i++) {
        GenPolynomial<Quotient<C>> divisor =
            jas.expr2JAS(exprRing.create(F.evalExpandAll(divisorsAST.get(i)), false, true, true));
        if (divisor == null) {
          return F.NIL;
        }
        divisors.add(divisor);
      }
      ReductionResult<Quotient<C>> result =
          multivariateDivision(poly, divisors, jas.getPolynomialRing());
      if (result == null) {
        return F.NIL;
      }
      IASTAppendable quotientsList = F.ListAlloc(divisors.size());
      for (GenPolynomial<Quotient<C>> q : result.quotients) {
        quotientsList.append(reducedModulo(jas.quotientPoly2Expr(q), prime, engine));
      }
      return F.List(quotientsList,
          reducedModulo(jas.quotientPoly2Expr(result.remainder), prime, engine));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * A rational function of the parameters with its coefficients reduced modulo the prime: a
   * numeric denominator is replaced by its inverse.
   */
  private static IExpr reducedModulo(IExpr expr, IInteger prime, EvalEngine engine) {
    IExpr together = engine.evaluate(F.Together(expr));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (denominator.isInteger()) {
      IExpr inverse = engine.evaluate(F.PowerMod(denominator, F.CN1, prime));
      return engine.evaluate(F.PolynomialMod(F.Expand(F.Times(inverse, numerator)), prime));
    }
    return engine.evaluate(F.Divide(F.PolynomialMod(numerator, prime),
        F.PolynomialMod(denominator, prime)));
  }

  private static IExpr polynomialReduceIntegers(IExpr polynomialExpr, IAST divisorsAST,
      IAST variablesListExpr, TermOrder termOrder) {
    JASConvert<BigInteger> jas = new JASConvert<>(variablesListExpr, BigInteger.ZERO, termOrder);

    // Create ring and polynomials
    GenPolynomialRing<BigInteger> ring = jas.getPolynomialRingFactory();
    GenPolynomial<BigInteger> poly = jas.expr2JAS(polynomialExpr, false);

    List<GenPolynomial<BigInteger>> divisors = new ArrayList<>();
    for (int i = 1; i < divisorsAST.size(); i++) {
      divisors.add(jas.expr2JAS(divisorsAST.get(i), false));
    }

    ReductionResult<BigInteger> result = multivariateDivision(poly, divisors, ring);
    if (result == null) {
      return F.NIL;
    }

    // Return format: {{q1, q2, ...}, remainder}
    IASTAppendable quotientsList = F.ListAlloc(divisors.size());
    for (GenPolynomial<BigInteger> q : result.quotients) {
      quotientsList.append(jas.integerPoly2Expr(q));
    }

    IExpr remainderExpr = jas.integerPoly2Expr(result.remainder);

    // Final list {{...}, r}
    return F.List(quotientsList, remainderExpr);
  }

  private static class ReductionResult<C extends edu.jas.structure.RingElem<C>> {
    List<GenPolynomial<C>> quotients;
    GenPolynomial<C> remainder;

    public ReductionResult(List<GenPolynomial<C>> quotients, GenPolynomial<C> remainder) {
      this.quotients = quotients;
      this.remainder = remainder;
    }
  }

  /**
   * Computes the symmetric quotient for BigIntegers: rounds to nearest, halves round to even.
   */
  private static BigInteger getIntegerQuotient(BigInteger c, BigInteger cDiv) {
    java.math.BigInteger jC = c.getVal();
    java.math.BigInteger jCDiv = cDiv.getVal();

    java.math.BigInteger[] qr = jC.divideAndRemainder(jCDiv);
    java.math.BigInteger q = qr[0];
    java.math.BigInteger r = qr[1];

    java.math.BigInteger absR = r.abs();
    java.math.BigInteger absDiv = jCDiv.abs();
    java.math.BigInteger[] halfRem = absDiv.divideAndRemainder(java.math.BigInteger.valueOf(2));
    java.math.BigInteger half = halfRem[0];
    boolean isTie = halfRem[1].equals(java.math.BigInteger.ZERO) && absR.equals(half);

    int cmp = absR.compareTo(half);
    if (cmp > 0 || (isTie && q.testBit(0))) {
      if (r.signum() == jCDiv.signum()) {
        q = q.add(java.math.BigInteger.ONE);
      } else {
        q = q.subtract(java.math.BigInteger.ONE);
      }
    }
    return new BigInteger(q);
  }

  /**
   * Algorithm: Multivariate Division P = q1*d1 + ... + qk*dk + r
   */
  @SuppressWarnings("unchecked")
  /**
   * Whether any coefficient of {@code poly} is itself a list.
   *
   * <p>
   * An argument like <code>{1,1,1}</code> is not a polynomial, but it converts into one all the
   * same, as a constant whose coefficient is the list. Reducing that cannot terminate: the
   * coefficient arithmetic threads a list against one of a different length, which answers a
   * Thread::tdlen message and an unevaluated product rather than a number, so nothing ever cancels
   * and each pass builds a larger expression than the last. One such call printed 524220 messages
   * - 95 distinct ones, repeated - and 40 MB of output before the step limit stopped it.
   *
   * @param poly the converted polynomial
   * @return {@code true} if it holds a coefficient no reduction can cancel
   */
  private static boolean hasListCoefficient(GenPolynomial<IExpr> poly) {
    for (IExpr coefficient : poly.getMap().values()) {
      if (coefficient.isList()) {
        return true;
      }
    }
    return false;
  }

  private static <C extends edu.jas.structure.RingElem<C>> ReductionResult<C> multivariateDivision(
      GenPolynomial<C> P, List<GenPolynomial<C>> divisors, GenPolynomialRing<C> ring) {

    // Initialize quotients with 0
    List<GenPolynomial<C>> quotients = new ArrayList<>(divisors.size());
    for (int i = 0; i < divisors.size(); i++) {
      quotients.add(ring.getZERO());
    }

    GenPolynomial<C> remainder = ring.getZERO();
    GenPolynomial<C> pCurr = P;

    ExpVector lastExp = null;
    int stagnationCount = 0;

    // As long as the polynomial is not 0
    int steps = 0;
    while (!pCurr.isZERO()) {
      if (++steps > MAX_DIVISION_STEPS) {
        // A genuine reduction lowers the leading term in a well order, so this loop is finite for
        // anything that really is a polynomial. It is not for an argument that merely passes for
        // one: a coefficient which is itself a list divides and multiplies without ever
        // cancelling, so every pass yields a different polynomial rather than a smaller one, and
        // the stagnation guard below never sees the same leading term twice. Giving up is the
        // caller's cue to answer an unevaluated PolynomialReduce rather than a half-reduced one.
        return null;
      }
      boolean divisionOccurred = false;
      ExpVector e = pCurr.leadingExpVector();
      C c = pCurr.leadingBaseCoefficient();

      if (lastExp != null && lastExp.equals(e)) {
        stagnationCount++;
        if (stagnationCount > divisors.size()) {
          // Force moving the term to the remainder if we are stuck
          divisionOccurred = false;
        }
      } else {
        lastExp = e;
        stagnationCount = 0;
      }

      if (stagnationCount <= divisors.size()) {
        // Try to divide by each divisor
        for (int i = 0; i < divisors.size(); i++) {
          GenPolynomial<C> div = divisors.get(i);
          if (div.isZERO())
            continue;

          ExpVector eDiv = div.leadingExpVector();

          // Check if term is divisible (exponent difference not negative)
          if (e.multipleOf(eDiv)) {
            C cDiv = div.leadingBaseCoefficient();
            C factorCoeff;

            // Compute pseudo-quotient for Integers, exact division for Fields[cite: 7]
            if (c instanceof BigInteger) {
              factorCoeff = (C) getIntegerQuotient((BigInteger) c, (BigInteger) cDiv);
            } else {
              factorCoeff = c.divide(cDiv);
            }

            if (!factorCoeff.isZERO()) {
              boolean valid = true;

              // Only strictly validate equality if it is not an Integer (pseudo-division)
              // and not an IExpr (structural equality mismatch)
              if (!(c instanceof BigInteger) && !(c instanceof IExpr)) {
                valid = factorCoeff.multiply(cDiv).equals(c);
              }

              if (valid) {
                ExpVector factorExp = e.subtract(eDiv);

                // Term S = (LT(p)/LT(div))
                GenPolynomial<C> S = ring.getONE().multiply(factorCoeff, factorExp);

                // Update quotient i: qi = qi + S
                quotients.set(i, quotients.get(i).sum(S));

                // Update polynomial: p = p - S * div
                GenPolynomial<C> reduced = pCurr.subtract(S.multiply(div));
                if (reduced.equals(pCurr)) {
                  // The subtraction cancelled nothing, so this is not progress. It happens with
                  // IExpr coefficients, whose quotient is accepted above without checking that
                  // factorCoeff * cDiv is back to c - there is no reliable structural equality to
                  // check it with. Counting it as a division would reset the stagnation guard
                  // below on every pass and the loop would never end. Leave the term to the next
                  // divisor, or to the remainder.
                  continue;
                }
                pCurr = reduced;

                divisionOccurred = true;
                lastExp = null;
                stagnationCount = 0;
                break; // Restart the loop with the new pCurr
              }
            }
          }
        }
      }

      if (!divisionOccurred) {
        // LT(p) is not divisible by any divisor -> move to remainder
        GenPolynomial<C> lt = ring.getONE().multiply(c, e);
        remainder = remainder.sum(lt);

        // Remove term from pCurr
        pCurr = pCurr.subtract(lt);

        // After moving to remainder, the leading term is gone,
        // so reset stagnation detection.
        lastExp = null;
        stagnationCount = 0;
      }
    }

    return new ReductionResult<>(quotients, remainder);
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_3;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    super.setUp(newSymbol);
    IBuiltInSymbol[] optionKeys =
        new IBuiltInSymbol[] {S.MonomialOrder, S.CoefficientDomain, S.Modulus};
    IExpr[] optionValues = new IExpr[] {S.Lexicographic, S.RationalFunctions, F.C0};
    setOptions(newSymbol, optionKeys, optionValues);
  }

}
