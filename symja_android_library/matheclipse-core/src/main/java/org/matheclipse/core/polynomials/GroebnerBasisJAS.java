package org.matheclipse.core.polynomials;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.convert.JASIExpr;
import org.matheclipse.core.convert.JASModular;
import org.matheclipse.core.convert.JASQuotient;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing;
import org.matheclipse.core.polynomials.longexponent.ExprRingFactory;
import org.matheclipse.core.polynomials.longexponent.ExprTermOrder;
import edu.jas.arith.BigRational;
import edu.jas.arith.Modular;
import edu.jas.gb.EGroebnerBaseSeq;
import edu.jas.gb.GroebnerBaseAbstract;
import edu.jas.gbufd.GroebnerBasePartial;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.Monomial;
import edu.jas.poly.OptimizedPolynomialList;
import edu.jas.poly.OrderedPolynomialList;
import edu.jas.poly.TermOrder;
import edu.jas.poly.TermOrderByName;
import edu.jas.structure.GcdRingElem;
import edu.jas.ufd.Quotient;

/**
 * The Groebner basis computations behind the <code>GroebnerBasis</code> function, one for each
 * coefficient domain: the field of rational functions in the symbols which are not variables, a
 * finite field <code>GF(p)</code>, and the integers. The elimination ideal has its own entry
 * point.
 *
 * <p>
 * Each of them converts the expressions into JAS polynomials, runs a JAS Buchberger algorithm and
 * converts the basis back; none of them evaluates arguments or reads options. Over
 * <code>GF(p)</code> with a prime below <code>2^31</code> the basis comes from {@link F4Modular}
 * instead, and a zero-dimensional ideal gets its lexicographic basis from {@link FGLMConversion}.
 */
public class GroebnerBasisJAS {

  private GroebnerBasisJAS() {}

  /**
   * The Groebner basis over the field the coefficients live in: the rational functions of the
   * symbols which are not variables, or the rational numbers when there are none.
   *
   * @return <code>F.NIL</code> if no valid expression can be returned
   */
  public static IAST basis(IAST listOfPolynomials, IAST listOfVariables, TermOrder termOrder) {
    IAST parameters = JASQuotient.parametersOf(listOfPolynomials, listOfVariables);
    if (parameters.argSize() > 0) {
      IAST quotientBasis = quotientBasis(listOfPolynomials, listOfVariables, parameters, termOrder);
      if (quotientBasis.isPresent()) {
        return quotientBasis;
      }
    } else if (listOfVariables.argSize() > 1
        && termOrder.getEvord() == TermOrderByName.Lexicographic.getEvord()) {
      // a zero-dimensional ideal gets its lexicographic basis from the graded one
      IAST lexicographicBasis =
          FGLMConversion.lexicographicBasis(listOfPolynomials, listOfVariables);
      if (lexicographicBasis.isPresent()) {
        return lexicographicBasis;
      }
    }
    IAST rationalBasis = rationalBasis(listOfPolynomials, listOfVariables, termOrder);
    if (rationalBasis.isPresent()) {
      return rationalBasis;
    }
    return exprPolynomialBasis(listOfPolynomials, listOfVariables, termOrder);
  }

  /**
   * The basis of polynomials with rational coefficients, computed without fractions: each element
   * is an integer polynomial without content and with a positive leading coefficient.
   *
   * @return {@link F#NIL} if a coefficient isn't rational, like <code>Sqrt(2)</code>
   */
  @AllowNIL
  private static IAST rationalBasis(IAST listOfPolynomials, IAST listOfVariables,
      TermOrder termOrder) {
    if (variableNames(listOfVariables) == null) {
      return F.NIL;
    }
    EvalEngine engine = EvalEngine.get();
    try {
      JASConvert<BigRational> jas =
          new JASConvert<BigRational>(listOfVariables, BigRational.ZERO, termOrder)
              .longExponents();
      List<GenPolynomial<BigRational>> polyList =
          new ArrayList<GenPolynomial<BigRational>>(listOfPolynomials.argSize());
      for (int i = 1; i <= listOfPolynomials.argSize(); i++) {
        GenPolynomial<BigRational> poly =
            jas.expr2JAS(F.evalExpandAll(listOfPolynomials.get(i), engine), false);
        if (poly == null) {
          return F.NIL;
        }
        if (!poly.isZERO()) {
          polyList.add(poly);
        }
      }
      if (polyList.isEmpty()) {
        return F.NIL;
      }
      List<GenPolynomial<BigRational>> basis = OrderedPolynomialList
          .sort(TimeLimitedPseudoReduction.rationalGroebnerBase().GB(polyList));
      JASConvert<edu.jas.arith.BigInteger> integers = new JASConvert<edu.jas.arith.BigInteger>(
          listOfVariables, edu.jas.arith.BigInteger.ONE, termOrder);
      IASTAppendable resultList = F.ListAlloc(basis.size());
      for (GenPolynomial<BigRational> poly : basis) {
        if (poly.isZERO()) {
          return F.NIL;
        }
        // the basis is monic: the least common multiple of the denominators leaves no content
        GenPolynomial<edu.jas.arith.BigInteger> integer = edu.jas.poly.PolyUtil
            .integerFromRationalCoefficients(integers.getPolynomialRingFactory(), poly.monic());
        resultList.append(integers.integerPoly2Expr(integer));
      }
      return resultList;
    } catch (JASConversionException | ClassCastException | ArithmeticException ex) {
      return F.NIL;
    }
  }

  /**
   * The Groebner basis of polynomials whose coefficients are rational functions of
   * <code>parameters</code>, computed in the field those functions form, or {@link F#NIL} if they
   * are not rational functions of them.
   *
   * <p>
   * A parameter is not a number, and arithmetic on it as an expression does not always reach zero:
   * <code>GroebnerBasis({a*x^2 + 5*x - 1, 2*x + 3*x*y + y^2}, {x, y})</code> answered
   * <code>{1}</code>, the basis of the whole ring, because a coefficient which cancels only after
   * the fractions are put over a common denominator was taken for a nonzero leading term. In
   * <code>Q(a)[x, y]</code> the same computation is exact.
   */
  private static IAST quotientBasis(IAST listOfPolynomials, IAST listOfVariables, IAST parameters,
      TermOrder termOrder) {
    return quotientBasis(listOfPolynomials, listOfVariables,
        JASQuotient.rational(listOfVariables, parameters, termOrder), termOrder, null);
  }

  /**
   * The Groebner basis over <code>K(parameters)</code>, the field of coefficients of
   * <code>jas</code>, or {@link F#NIL} if a coefficient is not a rational function of them.
   *
   * @param modulus the prime <code>p</code> of <code>K == GF(p)</code>, or <code>null</code> for
   *        the rational numbers
   */
  @AllowNIL
  private static <C extends GcdRingElem<C>> IAST quotientBasis(IAST listOfPolynomials,
      IAST listOfVariables, JASQuotient<C> jas, TermOrder termOrder, IInteger modulus) {
    EvalEngine engine = EvalEngine.get();
    try {
      ExprPolynomialRing exprRing =
          new ExprPolynomialRing(listOfVariables, new ExprTermOrder(termOrder.getEvord()));

      List<GenPolynomial<Quotient<C>>> polyList =
          new ArrayList<GenPolynomial<Quotient<C>>>(listOfPolynomials.argSize());
      for (int i = 1; i <= listOfPolynomials.argSize(); i++) {
        IExpr expr = F.evalExpandAll(listOfPolynomials.get(i));
        GenPolynomial<Quotient<C>> poly = jas.expr2JAS(exprRing.create(expr, false, true, true));
        if (poly == null) {
          return F.NIL;
        }
        if (!poly.isZERO()) {
          polyList.add(poly);
        }
      }
      if (polyList.isEmpty()) {
        return F.NIL;
      }

      GroebnerBaseAbstract<Quotient<C>> gb = TimeLimitedReduction.<Quotient<C>>groebnerBase();
      // in the order of the leading terms, smallest first, as the other bases are
      List<GenPolynomial<Quotient<C>>> basis = OrderedPolynomialList.sort(gb.GB(polyList));
      IASTAppendable resultList = F.ListAlloc(basis.size());
      for (int i = 0; i < basis.size(); i++) {
        // the basis is written without denominators, as the rational one is
        IExpr poly = engine
            .evaluate(F.Expand(F.Numerator(F.Together(jas.quotientPoly2Expr(basis.get(i))))));
        if (modulus != null) {
          // clearing the denominators over Q leaves coefficients which are not reduced
          poly = engine.evaluate(F.PolynomialMod(poly, modulus));
        }
        if (poly.isZero()) {
          return F.NIL;
        }
        resultList.append(modulus != null ? poly : normalizeBasisElement(poly, engine));
      }
      return resultList;
    } catch (JASConversionException | ClassCastException | ArithmeticException ex) {
      return F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /** The element with its numeric factors dropped. */
  private static IExpr normalizeBasisElement(IExpr poly, EvalEngine engine) {
    IExpr result = engine.evaluate(F.Factor(poly));
    if (result.isTimes()) {
      IASTAppendable rest = F.TimesAlloc(result.argSize());
      for (int i = 1; i <= ((IAST) result).argSize(); i++) {
        IExpr factor = ((IAST) result).get(i);
        if (!factor.isNumber()) {
          rest.append(factor);
        }
      }
      if (rest.argSize() > 0) {
        result = engine.evaluate(F.Expand(rest.oneIdentity1()));
      }
    }
    return result;
  }

  /**
   * The names of the variables in <code>listOfVariables</code>.
   *
   * @return <code>null</code> if an element of <code>listOfVariables</code> is not a symbol
   */
  private static String[] variableNames(IAST listOfVariables) {
    return listOfVariables.forAll(x -> x.isSymbol()) ? JASConvert.variableNames(listOfVariables)
        : null;
  }

  /**
   * The generators as polynomials in the variables with expression coefficients, or
   * <code>null</code> if one is no polynomial: such a generator isn't an element of a basis either.
   */
  private static List<GenPolynomial<IExpr>> exprPolynomials(IAST listOfPolynomials,
      IAST variables, JASIExpr jas, TermOrder termOrder) {
    ExprPolynomialRing ring =
        new ExprPolynomialRing(variables, new ExprTermOrder(termOrder.getEvord()));
    List<GenPolynomial<IExpr>> polyList =
        new ArrayList<GenPolynomial<IExpr>>(listOfPolynomials.argSize());
    for (int i = 1; i <= listOfPolynomials.argSize(); i++) {
      IExpr expr = F.evalExpandAll(listOfPolynomials.get(i));
      try {
        GenPolynomial<IExpr> poly = jas.expr2IExprJAS(ring.create(expr, false, true, true));
        if (poly == null) {
          return null;
        }
        polyList.add(poly);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return null;
      }
    }
    return polyList;
  }

  /**
   * @param listOfPolynomials a list of polynomials
   * @param listOfVariables a list of variable symbols
   * @param termOrder the term order
   * @return <code>F.NIL</code> if no valid expression can be returned
   */
  private static IAST exprPolynomialBasis(IAST listOfPolynomials, IAST listOfVariables,
      TermOrder termOrder) {
    String[] pvars = variableNames(listOfVariables);
    if (pvars == null) {
      return F.NIL;
    }
    List<IExpr> varList = listOfVariables.asArgsList();

    JASIExpr jas =
        new JASIExpr(varList, ExprRingFactory.CONST_FIELD, termOrder, false).longExponents();
    List<GenPolynomial<IExpr>> polyList =
        exprPolynomials(listOfPolynomials, listOfVariables, jas, termOrder);
    if (polyList == null || polyList.size() == 0) {
      return F.NIL;
    }

    GroebnerBasePartial<IExpr> gbp =
        new GroebnerBasePartial<IExpr>(TimeLimitedReduction.<IExpr>groebnerBase(), null);
    OptimizedPolynomialList<IExpr> opl = gbp.partialGB(polyList, pvars);
    List<GenPolynomial<IExpr>> list = OrderedPolynomialList.sort(opl.list);

    IASTAppendable resultList = F.ListAlloc(list.size());

    for (int i = 0; i < list.size(); i++) {
      GenPolynomial<IExpr> p = list.get(i);

      java.math.BigInteger lcm = java.math.BigInteger.ONE;
      boolean allRationals = true;

      // 1. Find the LCM of all denominators to clear fractions
      for (Monomial<IExpr> monomial : p) {
        IExpr coeff = monomial.coefficient();
        if (coeff instanceof IFraction) {
          java.math.BigInteger denom = ((IFraction) coeff).toBigDenominator();
          java.math.BigInteger gcdVal = lcm.gcd(denom);
          lcm = lcm.multiply(denom.divide(gcdVal));
        } else if (!(coeff instanceof IInteger)) {
          allRationals = false;
          break;
        }
      }

      // 2. Perform normalization ONLY if all coefficients are standard rationals/integers
      if (allRationals) {
        // Clear fractional denominators
        if (!lcm.equals(java.math.BigInteger.ONE)) {
          p = p.multiply(F.ZZ(lcm));
        }

        // Find GCD to make the integer polynomial primitive
        java.math.BigInteger gcd = java.math.BigInteger.ZERO;
        for (Monomial<IExpr> monomial : p) {
          IExpr coeff = monomial.coefficient();
          if (coeff instanceof IInteger) {
            gcd = gcd.gcd(((IInteger) coeff).toBigNumerator());
          } else if (coeff instanceof IFraction) {
            gcd = gcd.gcd(((IFraction) coeff).toBigNumerator());
          }
        }

        // Divide by the GCD
        if (!gcd.equals(java.math.BigInteger.ONE) && !gcd.equals(java.math.BigInteger.ZERO)) {
          p = p.multiply(F.fraction(java.math.BigInteger.ONE, gcd));
        }

        // Ensure the leading coefficient is strictly positive
        if (p.leadingBaseCoefficient().signum() < 0) {
          p = p.multiply(F.CN1);
        }
      }

      // Convert the normalized Groebner Basis back to IExpr format
      resultList.append(jas.exprPoly2Expr(p));
    }
    return resultList;
  }

  /**
   * Compute the Groebner basis over the finite field <code>GF(p)</code> instead of over the
   * rational numbers.
   *
   * <p>
   * Reducing a rational Groebner basis modulo <code>p</code> afterwards would not do: over
   * <code>GF(2)</code> the ideal generated by <code>{x^2+y^2-1, x-y}</code> is the whole ring
   * (basis <code>{1}</code>) although it is a proper ideal over the rationals, so the basis has
   * to be computed in <code>GF(p)[variables]</code> from the start.
   *
   * @param listOfPolynomials a list of polynomials
   * @param listOfVariables a list of variable symbols
   * @param termOrder the term order
   * @param modulus the prime <code>p</code> of the coefficient field <code>GF(p)</code>
   * @return <code>F.NIL</code> if no valid expression can be returned
   */
  public static IAST modularBasis(IAST listOfPolynomials, IAST listOfVariables,
      TermOrder termOrder, IInteger modulus) {
    IAST parameters = JASQuotient.parametersOf(listOfPolynomials, listOfVariables);
    if (parameters.argSize() > 0) {
      if (!modulus.isProbablePrime()) {
        // the rational functions over Z/nZ of a composite n have no greatest common divisors
        return F.NIL;
      }
      // the coefficients are rational functions of the parameters over GF(p); a symbol which is
      // not a variable must not be passed through as if the expression were no polynomial
      return quotientBasis(listOfPolynomials, listOfVariables,
          JASQuotient.modular(listOfVariables, parameters, termOrder, modulus), termOrder,
          modulus.abs());
    }
    if (listOfVariables.argSize() > 1
        && termOrder.getEvord() == TermOrderByName.Lexicographic.getEvord()) {
      // a zero-dimensional ideal gets its lexicographic basis from the graded one, as over Q
      IAST lexicographicBasis =
          FGLMConversion.lexicographicBasisModular(listOfPolynomials, listOfVariables, modulus);
      if (lexicographicBasis.isPresent()) {
        return lexicographicBasis;
      }
    }
    return modularBasis(listOfPolynomials, listOfVariables,
        JASModular.of(modulus, listOfVariables, termOrder).longExponents());
  }

  /**
   * {@link #eliminationBasis} over <code>GF(p)</code>: the elements of the basis in all variables,
   * <code>eliminatedVariables</code> greatest, which are free of the eliminated variables.
   *
   * @return {@link F#NIL} if a generator is no polynomial in the variables
   */
  @AllowNIL
  public static IAST modularEliminationBasis(IAST listOfPolynomials, IAST listOfVariables,
      IAST eliminatedVariables, TermOrder termOrder, IInteger modulus) {
    IASTAppendable allVariables =
        F.ListAlloc(listOfVariables.argSize() + eliminatedVariables.argSize());
    allVariables.appendArgs(listOfVariables);
    allVariables.appendArgs(eliminatedVariables);
    IAST parameters = JASQuotient.parametersOf(listOfPolynomials, allVariables);
    if (parameters.argSize() > 0) {
      if (!modulus.isProbablePrime()) {
        // the rational functions over Z/nZ of a composite n have no greatest common divisors
        return F.NIL;
      }
      // over GF(p)(parameters) in the lexicographic order with the eliminated variables
      // greatest, which is an elimination order: the elements free of them are the basis of the
      // elimination ideal
      IASTAppendable eliminatedFirst = F.ListAlloc(allVariables.argSize());
      eliminatedFirst.appendArgs(eliminatedVariables);
      eliminatedFirst.appendArgs(listOfVariables);
      IAST basis = quotientBasis(listOfPolynomials, eliminatedFirst,
          JASQuotient.modular(eliminatedFirst, parameters, TermOrderByName.Lexicographic,
              modulus),
          TermOrderByName.Lexicographic, modulus);
      if (basis.isNIL()) {
        return F.NIL;
      }
      return basis.select(poly -> poly.isFree(x -> eliminatedVariables.indexOf(x) > 0, true));
    }
    return modularEliminationBasis(listOfPolynomials, listOfVariables.argSize(),
        eliminatedVariables, JASModular.of(modulus, allVariables, termOrder).longExponents());
  }

  @AllowNIL
  private static <C extends GcdRingElem<C> & Modular> IAST modularEliminationBasis(
      IAST listOfPolynomials, int kept, IAST eliminatedVariables, JASModular<C> jas) {
    String[] names = jas.getPolynomialRingFactory().getVars();
    String[] pvars = java.util.Arrays.copyOfRange(names, 0, kept);
    String[] evars = java.util.Arrays.copyOfRange(names, kept, names.length);
    List<GenPolynomial<C>> polyList = new ArrayList<GenPolynomial<C>>(listOfPolynomials.argSize());
    try {
      for (int i = 1; i <= listOfPolynomials.argSize(); i++) {
        polyList.add(jas.expr2JAS(F.evalExpandAll(listOfPolynomials.get(i))));
      }
      if (!jas.hasUnitLeadingCoefficients(polyList)) {
        return F.NIL;
      }
      GroebnerBasePartial<C> gbp =
          new GroebnerBasePartial<C>(TimeLimitedReduction.<C>groebnerBase(), null);
      List<GenPolynomial<C>> list =
          OrderedPolynomialList.sort(gbp.elimPartialGB(polyList, evars, pvars).list);
      IASTAppendable resultList = F.ListAlloc(list.size());
      for (GenPolynomial<C> p : list) {
        if (p.isZERO()) {
          continue;
        }
        IExpr poly = jas.poly2Expr(p.monic());
        if (poly.isFree(x -> eliminatedVariables.indexOf(x) > 0, true)) {
          resultList.append(poly);
        }
      }
      return resultList;
    } catch (JASConversionException jce) {
      return F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  @AllowNIL
  private static <C extends GcdRingElem<C> & Modular> IAST modularBasis(IAST listOfPolynomials,
      IAST listOfVariables, JASModular<C> jas) {
    String[] pvars = variableNames(listOfVariables);
    if (pvars == null) {
      return F.NIL;
    }

    List<GenPolynomial<C>> polyList =
        new ArrayList<GenPolynomial<C>>(listOfPolynomials.argSize());
    for (int i = 1; i < listOfPolynomials.size(); i++) {
      IExpr expr = F.evalExpandAll(listOfPolynomials.get(i));
      try {
        GenPolynomial<C> poly = jas.expr2JAS(expr);
        if (poly == null) {
          return F.NIL;
        }
        polyList.add(poly);
      } catch (JASConversionException e) {
        // a generator which is no polynomial isn't an element of a basis either
        return F.NIL;
      }
    }
    if (!jas.hasUnitLeadingCoefficients(polyList)) {
      // modulo a composite number: a zero divisor would be taken for a unit
      return F.NIL;
    }

    if (polyList.size() == 0) {
      // nothing was a polynomial in the given variables: stay unevaluated
      return F.NIL;
    }

    List<GenPolynomial<C>> list;
    try {
      // F4 for a prime below 2^31, the algorithm of Buchberger otherwise
      List<GenPolynomial<C>> f4 = F4Modular.groebnerBasis(polyList,
          jas.getPolynomialRingFactory(), FGLMConversion.jasIndices(jas::expr2JAS,
              listOfVariables, listOfVariables.argSize()),
          EvalEngine.get());
      if (f4 != null) {
        list = OrderedPolynomialList.sort(f4);
      } else {
        GroebnerBasePartial<C> gbp =
            new GroebnerBasePartial<C>(TimeLimitedReduction.<C>groebnerBase(), null);
        OptimizedPolynomialList<C> opl = gbp.partialGB(polyList, pvars);
        list = OrderedPolynomialList.sort(opl.list);
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }

    IASTAppendable resultList = F.ListAlloc(list.size());
    for (int i = 0; i < list.size(); i++) {
      GenPolynomial<C> p = list.get(i);
      if (p.isZERO()) {
        // a generator which vanishes modulo p contributes nothing to the ideal
        continue;
      }
      C lc = p.leadingBaseCoefficient();
      if (!lc.isONE()) {
        // the leading coefficients are units, so every basis element can be made monic
        p = p.multiply(lc.inverse());
      }
      resultList.append(jas.poly2Expr(p));
    }
    return resultList;
  }

  /**
   * The Groebner basis of the ideal <code>listOfPolynomials</code> generates, with the variables
   * of <code>eliminatedVariables</code> eliminated: only the basis elements free of them are
   * returned, which is the basis of the elimination ideal in the other variables.
   */
  public static IAST eliminationBasis(IAST listOfPolynomials, IAST listOfVariables,
      IAST eliminatedVariables, TermOrder termOrder) {
    IASTAppendable allVariables = F.ListAlloc(listOfVariables.argSize()
        + eliminatedVariables.argSize());
    allVariables.appendArgs(listOfVariables);
    allVariables.appendArgs(eliminatedVariables);
    String[] names = JASConvert.variableNames(allVariables);
    String[] pvars = java.util.Arrays.copyOfRange(names, 0, listOfVariables.argSize());
    String[] evars = java.util.Arrays.copyOfRange(names, listOfVariables.argSize(), names.length);

    JASIExpr jas =
        new JASIExpr(allVariables.asArgsList(), ExprRingFactory.CONST_FIELD, termOrder, false)
            .longExponents();
    List<GenPolynomial<IExpr>> polyList =
        exprPolynomials(listOfPolynomials, allVariables, jas, termOrder);
    if (polyList == null) {
      return F.NIL;
    }

    GroebnerBasePartial<IExpr> gbp =
        new GroebnerBasePartial<IExpr>(TimeLimitedReduction.<IExpr>groebnerBase(), null);
    OptimizedPolynomialList<IExpr> opl;
    try {
      opl = gbp.elimPartialGB(polyList, evars, pvars);
    } catch (ArithmeticException aex) {
      // an exponent of the basis beyond the largest long
      return F.NIL;
    }
    List<GenPolynomial<IExpr>> list = OrderedPolynomialList.sort(opl.list);
    IASTAppendable resultList = F.ListAlloc(list.size());
    for (int i = 0; i < list.size(); i++) {
      IExpr poly = jas.exprPoly2Expr(list.get(i));
      if (poly.isFree(x -> eliminatedVariables.indexOf(x) > 0, true)) {
        resultList.append(F.evalExpandAll(poly));
      }
    }
    return resultList;
  }

  /**
   * The strong Groebner basis over the integers, or {@link F#NIL} if a coefficient is not one.
   */
  public static IAST integerBasis(IAST listOfPolynomials, IAST listOfVariables,
      TermOrder termOrder) {
    JASConvert<edu.jas.arith.BigInteger> jas = new JASConvert<edu.jas.arith.BigInteger>(
        listOfVariables, edu.jas.arith.BigInteger.ONE, termOrder).longExponents();
    List<GenPolynomial<edu.jas.arith.BigInteger>> polyList =
        new ArrayList<GenPolynomial<edu.jas.arith.BigInteger>>(listOfPolynomials.argSize());
    for (int i = 1; i <= listOfPolynomials.argSize(); i++) {
      IExpr expr = F.evalExpandAll(listOfPolynomials.get(i));
      try {
        GenPolynomial<edu.jas.arith.BigInteger> poly = jas.expr2JAS(expr, false);
        if (poly == null) {
          return F.NIL;
        }
        polyList.add(poly);
      } catch (JASConversionException jce) {
        return F.NIL;
      }
    }
    EGroebnerBaseSeq<edu.jas.arith.BigInteger> gb =
        new EGroebnerBaseSeq<edu.jas.arith.BigInteger>();
    List<GenPolynomial<edu.jas.arith.BigInteger>> basis;
    try {
      basis = gb.GB(polyList);
    } catch (ArithmeticException aex) {
      // an exponent of the basis beyond the largest long
      return F.NIL;
    }
    basis = OrderedPolynomialList.sort(basis);
    IASTAppendable resultList = F.ListAlloc(basis.size());
    for (int i = 0; i < basis.size(); i++) {
      GenPolynomial<edu.jas.arith.BigInteger> poly = basis.get(i);
      if (poly.isZERO()) {
        continue;
      }
      if (poly.leadingBaseCoefficient().signum() < 0) {
        poly = poly.negate();
      }
      resultList.append(jas.integerPoly2Expr(poly));
    }
    return resultList;
  }

  /**
   * The JAS term order a <code>MonomialOrder</code> option asks for: one of the named orders, as
   * a symbol or as the string of the same name, or a matrix of weight vectors. <code>null</code>
   * if it is none of them.
   */
  public static TermOrder termOrder(IExpr orderSpec, TermOrder defaultOrder) {
    if (orderSpec.isString()) {
      return JASIExpr.monomialOrder(F.symbol(orderSpec.toString()), null);
    }
    if (orderSpec.isListOfLists()) {
      // A matrix of weight vectors is an order for reading a polynomial off, but not one
      // Buchberger's algorithm terminates under here, so it is declined rather than hung on.
      return null;
    }
    return orderSpec.isSymbol() ? JASIExpr.monomialOrder(orderSpec, null) : defaultOrder;
  }
}
