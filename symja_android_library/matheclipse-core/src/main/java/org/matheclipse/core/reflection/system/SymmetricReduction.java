package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.convert.JASIExpr;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.KernelVariables;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import edu.jas.arith.BigInteger;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.TermOrder;
import edu.jas.structure.RingElem;

/**
 * SymmetricReduction as JAS implementation. Syntax: 1. SymmetricReduction(poly, {x1, ..., xn}) 2.
 * SymmetricReduction(poly, {x1, ..., xn}, {s1, ..., sn})
 */
public class SymmetricReduction extends AbstractFunctionEvaluator {

  public SymmetricReduction() {}

  @Override
  public IExpr evaluate(final IAST ast, final EvalEngine engine) {

    IExpr polyExpr = ast.arg1();
    IExpr varsExpr = ast.arg2();
    IExpr symbolsExpr = (ast.size() == 4) ? ast.arg3().makeList() : F.NIL;

    IAST varsList = varsExpr.makeList();
    if (KernelVariables.hasKernel(varsList)) {
      return KernelVariables.evaluate(ast, varsList, engine);
    }
    if (varsList.isEmpty()) {
      // without variables the polynomial is a constant
      return F.List(polyExpr, F.C0);
    }
    if (varsList.exists(expr -> !expr.isVariable())) {
      // `1` is not list of variables.
      return Errors.printMessage(S.SymmetricReduction, "nvarl", F.List(varsList));
    }
    if (!polyExpr.isPolynomial(varsList)) {
      // `1` is not a polynomial.
      return Errors.printMessage(S.SymmetricReduction, "poly", F.List(polyExpr));
    }

    IAST symPolySymbols = F.NIL;
    if (symbolsExpr.isList()) {
      symPolySymbols = (IAST) symbolsExpr;
      if (symPolySymbols.size() != varsList.size()) {
        // Lists `1` and `2` have different lengths.
        return Errors.printMessage(S.SymmetricReduction, "neql", F.List(varsList, symPolySymbols));
      }
    }

    // force lexikographic order (x1 > x2 > ... > xn)
    final TermOrder termOrder = new TermOrder(TermOrder.LEX);
    try {
      try {
        JASConvert<BigInteger> jas = new JASConvert<>(varsList, BigInteger.ZERO, termOrder);
        GenPolynomial<BigInteger> poly = jas.expr2JAS(polyExpr, false);
        if (poly != null) {
          return reduce(poly, jas.getPolynomialRingFactory(), varsList, symPolySymbols,
              c -> F.ZZ(c.val), jas::integerPoly2Expr, engine);
        }
      } catch (JASConversionException jce) {
        // a coefficient isn't an integer
      }
      JASIExpr jas = new JASIExpr(varsList.asArgsList(), termOrder, false, false);
      GenPolynomial<IExpr> poly = jas.expr2IExprJAS(engine.evaluate(F.ExpandAll(polyExpr)));
      IExpr result = reduce(poly, jas.getPolynomialRingFactory(), varsList, symPolySymbols, c -> c,
          jas::exprPoly2Expr, engine);
      // `1` is not a polynomial.
      return result.isPresent() ? result
          : Errors.printMessage(S.SymmetricReduction, "poly", F.List(polyExpr));
    } catch (JASConversionException jce) {
      // `1` is not a polynomial.
      return Errors.printMessage(S.SymmetricReduction, "poly", F.List(polyExpr));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(S.SymmetricReduction, rex);
    }
  }

  /**
   * Write a polynomial as a polynomial of the elementary symmetric polynomials and a remainder.
   *
   * @param poly the polynomial over any ring of coefficients
   * @param ring the ring of <code>poly</code> with a lexicographic order
   * @param varsList the list of the variables
   * @param symPolySymbols the symbols for the elementary symmetric polynomials or
   *        {@link F#NIL}
   * @param coefficient converts a coefficient into an expression
   * @param toExpr converts a polynomial into an expression
   * @return the list of the symmetric part and the remainder, or {@link F#NIL} if a coefficient is
   *         or becomes an interval, an infinity or indeterminate
   */
  private static @AllowNIL <C extends RingElem<C>> IExpr reduce(GenPolynomial<C> poly,
      GenPolynomialRing<C> ring, IAST varsList, IAST symPolySymbols,
      Function<C, IExpr> coefficient, Function<GenPolynomial<C>, IExpr> toExpr, EvalEngine engine) {
    final int n = varsList.argSize();
    // Elementarsymmetric polynomial in JAS (e1, e2, ..., en)
    // e1 = x1 + ... + xn
    // e2 = x1x2 + x1x3 + ...
    List<GenPolynomial<C>> elementaryPolys = new ArrayList<>(n);
    for (int k = 1; k <= n; k++) {
      elementaryPolys.add(generateElementarySymmetricPoly(ring, k, n));
    }

    IExpr symmetricPart = F.C0;
    GenPolynomial<C> remainderJAS = ring.getZERO();
    GenPolynomial<C> pCurr = poly;

    // reduction -loop
    while (!pCurr.isZERO()) {
      engine.checkTimeLimit();
      ExpVector e = pCurr.leadingExpVector();
      C c = pCurr.leadingBaseCoefficient();
      if (!isRingElement(coefficient.apply(c))) {
        return F.NIL;
      }

      // Symja: {x, y, z} -> x is variable 1, y variable 2 ...
      // JAS ExpVector: index 0 is z, index 1 is y, index 2 is x (reverse order)

      boolean isSymmetricTerm = true;
      long[] d = new long[n];

      for (int k = 0; k < n - 1; k++) {
        int jasIndexCurrent = n - 1 - k;
        int jasIndexNext = n - 1 - (k + 1);

        long expCurrent = e.getVal(jasIndexCurrent);
        long expNext = e.getVal(jasIndexNext);

        // symmetry-check: a_k >= a_{k+1}
        if (expCurrent < expNext) {
          isSymmetricTerm = false;
          break;
        }
        d[k] = expCurrent - expNext;
      }

      if (isSymmetricTerm) {
        d[n - 1] = e.getVal(0);
        GenPolynomial<C> subtrahend = ring.getONE().multiply(c);

        IExpr resultTerm = coefficient.apply(c);

        for (int k = 0; k < n; k++) {
          if (d[k] > 0) {
            GenPolynomial<C> ek = elementaryPolys.get(k);
            subtrahend = subtrahend.multiply(ek.power(d[k]));

            IExpr symSymbol = symPolySymbols.isPresent() ? symPolySymbols.get(k + 1)
                : F.function(S.SymmetricPolynomial, F.ZZ(k + 1), varsList);
            resultTerm = F.Times(resultTerm, F.Power(symSymbol, F.ZZ(d[k])));
          }
        }

        pCurr = pCurr.subtract(subtrahend);
        if (!pCurr.isZERO() && pCurr.leadingExpVector().equals(e)) {
          // the leading term is gone, also if the difference of its coefficients isn't seen as zero
          pCurr = pCurr.reductum();
        }
        symmetricPart = symmetricPart.plus(resultTerm);

      } else {
        // move to the rest
        GenPolynomial<C> lt = ring.getZERO().sum(c, e);
        remainderJAS = remainderJAS.sum(lt);
        pCurr = pCurr.reductum();
      }
    }
    return F.List(symmetricPart, toExpr.apply(remainderJAS));
  }

  /** Whether <code>c - c</code> is zero: no interval, no infinity and not indeterminate. */
  private static boolean isRingElement(IExpr c) {
    return c.isFree(x -> x.isDirectedInfinity() || x.isIndeterminate() || x.isAST(S.Interval)
        || x.isAST(S.CenteredInterval) || x.isIntervalData()
        || (x.isInexactNumber() && !isFinite((INumber) x)), false);
  }

  private static boolean isFinite(INumber x) {
    if (!x.isMachineNumber()) {
      return true;
    }
    return Double.isFinite(x.reDoubleValue()) && Double.isFinite(x.imDoubleValue());
  }

  private static <C extends RingElem<C>> GenPolynomial<C> generateElementarySymmetricPoly(
      GenPolynomialRing<C> ring, int k, int n) {
    if (k == 0) {
      return ring.getONE();
    }
    if (k > n) {
      return ring.getZERO();
    }
    return elemSymRec(ring, 0, k, n);
  }

  /**
   * Generates the k-th elementary symmetric polynomial recursively.
   * 
   * @param ring
   * @param startIdx
   * @param depth
   * @param n
   * @return
   */
  private static <C extends RingElem<C>> GenPolynomial<C> elemSymRec(GenPolynomialRing<C> ring,
      int startIdx, int depth, int n) {
    if (depth == 0) {
      return ring.getONE();
    }

    GenPolynomial<C> sum = ring.getZERO();
    for (int i = startIdx; i <= n - depth; i++) {
      int jasIndex = n - 1 - i;
      GenPolynomial<C> xi = ring.univariate(jasIndex);
      GenPolynomial<C> rest = elemSymRec(ring, i + 1, depth - 1, n);

      sum = sum.sum(xi.multiply(rest));
    }
    return sum;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_3;
  }
}
