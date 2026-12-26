package org.matheclipse.core.polynomials;

import java.util.Map;
import java.util.TreeMap;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.BigIntegerLimitExceeded;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import edu.jas.arith.BigRational;
import edu.jas.poly.GenPolynomial;

/**
 * Operations on polynomials with a few terms of a very high degree, which may be beyond the range
 * of the exponent vectors of the polynomial rings.
 */
public final class SparsePolynomials {

  /** A degree from which on a division step by step takes longer than repeated squaring. */
  private static final int MIN_SPARSE_DEGREE = 2000;

  /** More terms of a high degree are divided step by step, if the rings can represent them. */
  private static final int MAX_SPARSE_TERMS = 50;

  /** The largest number of bits of a coefficient of a remainder. */
  private static final int MAX_COEFFICIENT_BITS = 1 << 24;

  private SparsePolynomials() {}

  /**
   * Test if <code>expr</code> has a power of one of the <code>variables</code> with an integer
   * exponent beyond the range of an <code>int</code>, which the polynomial rings can't represent.
   */
  public static boolean hasExponentOutOfRange(IExpr expr, IAST variables) {
    return expr.has(t -> t.isPower() && t.exponent().isInteger()
        && F.isNotPresent(t.exponent().toIntDefault())
        && variables.exists(v -> !t.base().isFree(v)), false);
  }

  /**
   * The exponent <code>q</code> of a term <code>c*x^q</code> with a rational <code>q</code>.
   *
   * @param coefficient the factors of <code>c</code> are appended to this product
   * @return <code>null</code> if <code>term</code> has another form
   */
  public static IRational monomialExponent(IExpr term, IExpr x, IASTAppendable coefficient) {
    IRational exponent = F.C0;
    for (IExpr factor : term.isTimes() ? (IAST) term : F.Times(term)) {
      if (factor.isFree(x)) {
        coefficient.append(factor);
      } else if (factor.equals(x)) {
        exponent = exponent.add(F.C1);
      } else if (factor.isPower() && factor.base().equals(x) && factor.exponent().isRational()) {
        exponent = exponent.add((IRational) factor.exponent());
      } else {
        return null;
      }
    }
    return exponent;
  }

  /**
   * The remainder of the expanded polynomial <code>p</code> divided by the polynomial
   * <code>d</code> with rational coefficients. Each power <code>x^e</code> of <code>p</code> is
   * reduced by repeated squaring modulo <code>d</code>, so <code>x^(10^20)</code> needs 67 steps.
   *
   * @return {@link F#NIL} if <code>p</code> has no term of a high degree or too many of them, or if
   *         the arguments have another form
   */
  public static @AllowNIL IExpr remainder(IExpr p, IExpr d, IExpr x, EvalEngine engine) {
    if (!x.isVariable() || !d.isPolynomial(F.list(x))) {
      return F.NIL;
    }
    // the coefficients of the powers of x
    final Map<IInteger, IASTAppendable> coefficients = new TreeMap<IInteger, IASTAppendable>();
    int highTerms = 0;
    boolean outOfRange = false;
    for (IExpr term : p.isPlus() ? (IAST) p : F.Plus(p)) {
      IASTAppendable coefficient = F.TimesAlloc(4);
      final IRational power = monomialExponent(term, x, coefficient);
      if (power == null || !power.isInteger() || power.isNegative()) {
        return F.NIL;
      }
      final IInteger exponent = power.numerator();
      if (exponent.isGT(F.ZZ(MIN_SPARSE_DEGREE))) {
        highTerms++;
        outOfRange |= F.isNotPresent(exponent.toIntDefault());
      }
      coefficients.computeIfAbsent(exponent, e -> F.PlusAlloc(2))
          .append(coefficient.oneIdentity1());
    }
    if (highTerms == 0 || (highTerms > MAX_SPARSE_TERMS && !outOfRange)) {
      return F.NIL;
    }
    try {
      final JASConvert<BigRational> jas =
          new JASConvert<BigRational>(F.list(x), BigRational.ZERO);
      final GenPolynomial<BigRational> divisor = jas.expr2JAS(d, false);
      final GenPolynomial<BigRational> variable = jas.expr2JAS(x, false);
      if (divisor == null || variable == null || divisor.isZERO()) {
        return F.NIL;
      }
      GenPolynomial<BigRational> rational = divisor.ring.getZERO();
      IASTAppendable symbolic = F.PlusAlloc(coefficients.size());
      for (Map.Entry<IInteger, IASTAppendable> entry : coefficients.entrySet()) {
        final GenPolynomial<BigRational> power =
            powerMod(variable, entry.getKey().toBigNumerator(), divisor, engine);
        final IExpr coefficient = engine.evaluate(entry.getValue().oneIdentity0());
        if (coefficient.isRational()) {
          rational = rational.sum(power.multiply(jas.expr2JAS(coefficient, false)));
        } else {
          symbolic.append(F.Times(coefficient, jas.rationalPoly2Expr(power, false)));
        }
      }
      final IExpr result = jas.rationalPoly2Expr(rational, false);
      if (symbolic.isEmpty()) {
        return result;
      }
      symbolic.append(result);
      return engine.evaluate(F.Collect(symbolic, x));
    } catch (JASConversionException jce) {
      // an inexact or symbolic divisor
      return F.NIL;
    }
  }

  /** <code>x^n</code> modulo <code>divisor</code> by repeated squaring. */
  private static GenPolynomial<BigRational> powerMod(GenPolynomial<BigRational> x,
      java.math.BigInteger n, GenPolynomial<BigRational> divisor, EvalEngine engine) {
    final int maxBits = Math.min(Config.MAX_BIT_LENGTH, MAX_COEFFICIENT_BITS);
    GenPolynomial<BigRational> result = divisor.ring.getONE().remainder(divisor);
    for (int i = n.bitLength() - 1; i >= 0; i--) {
      engine.checkTimeLimit();
      result = result.multiply(result);
      if (n.testBit(i)) {
        result = result.multiply(x);
      }
      result = result.remainder(divisor);
      for (BigRational c : result.getMap().values()) {
        if (Math.max(c.num.bitLength(), c.den.bitLength()) > maxBits) {
          BigIntegerLimitExceeded.throwIt(maxBits);
        }
      }
    }
    return result;
  }

  /**
   * Evaluate <code>ast</code>, which is <code>CoefficientRules</code> or <code>MonomialList</code>
   * in lexicographic order, for an <code>expanded</code> polynomial with exponents beyond the range
   * of the polynomial rings: the exponents of every variable are replaced by their ranks, which
   * keeps this order, and the result gets the exponents back.
   *
   * @param ast a call with the list of the <code>variables</code> as second argument
   * @return {@link F#NIL} if there is no such exponent or <code>expanded</code> is no polynomial
   */
  public static @AllowNIL IExpr evaluateWithExponentRanks(IAST ast, IExpr expanded, IAST variables,
      EvalEngine engine) {
    if (!hasExponentOutOfRange(expanded, variables)
        || !variables.forAll(x -> x.isVariable()) || !expanded.isPolynomial(variables)) {
      return F.NIL;
    }
    final int size = variables.argSize();
    final IInteger[][] exponents = new IInteger[size + 1][];
    IExpr ranked = expanded;
    for (int k = 1; k <= size; k++) {
      final IExpr x = variables.get(k);
      final TreeMap<IInteger, IInteger> ranks = new TreeMap<IInteger, IInteger>();
      // the variable itself has the rank 1
      ranks.put(F.C1, F.C1);
      expanded.has(t -> {
        if (t.isPower() && t.base().equals(x) && t.exponent().isInteger()) {
          ranks.put((IInteger) t.exponent(), F.C1);
        }
        return false;
      }, false);
      exponents[k] = new IInteger[ranks.size() + 1];
      exponents[k][0] = F.C0;
      int rank = 0;
      for (Map.Entry<IInteger, IInteger> entry : ranks.entrySet()) {
        exponents[k][++rank] = entry.getKey();
        entry.setValue(F.ZZ(rank));
      }
      ranked = F.subst(ranked, t -> t.isPower() && t.base().equals(x) && t.exponent().isInteger()
          ? F.Power(x, ranks.get(t.exponent()))
          : F.NIL);
    }
    if (hasExponentOutOfRange(ranked, variables)) {
      return F.NIL;
    }
    IASTAppendable call = ast.copyAppendable();
    call.set(1, ranked);
    final IExpr result = engine.evaluate(call);
    if (!result.isList()) {
      return F.NIL;
    }
    return engine.evaluate(((IAST) result)
        .map(entry -> entry.isRuleAST() ? withExponents((IAST) entry, exponents)
            : withExponents(entry, variables, exponents)));
  }

  /** The rule <code>{ranks} -> coefficient</code> with the exponents of the ranks. */
  private static IExpr withExponents(IAST rule, IInteger[][] exponents) {
    final IAST ranks = (IAST) rule.arg1();
    return F.Rule(F.mapRange(1, ranks.size(), k -> exponents[k][ranks.get(k).toIntDefault()]),
        rule.arg2());
  }

  /** The <code>monomial</code> with the exponents of the ranks. */
  private static IExpr withExponents(IExpr monomial, IAST variables, IInteger[][] exponents) {
    return F.subst(monomial, t -> {
      final int k = t.isPower() && t.exponent().isInteger() ? variables.indexOf(t.base()) : 0;
      return k > 0 ? F.Power(t.base(), exponents[k][t.exponent().toIntDefault()]) : F.NIL;
    });
  }
}
