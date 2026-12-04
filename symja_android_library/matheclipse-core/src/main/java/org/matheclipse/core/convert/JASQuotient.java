package org.matheclipse.core.convert;

import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.polynomials.longexponent.ExprMonomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomial;
import edu.jas.arith.BigRational;
import edu.jas.arith.Modular;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.Monomial;
import edu.jas.poly.TermOrder;
import edu.jas.structure.GcdRingElem;
import edu.jas.ufd.Quotient;
import edu.jas.ufd.QuotientRing;

/**
 * Convert <code>IExpr</code> polynomials whose coefficients contain symbols other than the
 * variables into JAS polynomials over the field <code>K(parameters)</code> of rational functions in
 * those symbols, and back. <code>K</code> is the field of the rational numbers, or a prime field
 * <code>GF(p)</code>.
 *
 * <p>
 * The alternative is to compute with {@link IExpr} coefficients, where every coefficient operation
 * is a full evaluation and no intermediate coefficient is normalized: they grow as nested
 * unsimplified fractions, and a coefficient which cancels only over a common denominator is not
 * recognized as zero. A {@link Quotient} keeps every coefficient as a normalized
 * numerator/denominator pair over a real field, which makes the computation both faster and exact.
 *
 * @param <C> the coefficients of the polynomials in the parameters
 * @see JASConvert
 * @see JASIExpr
 */
public class JASQuotient<C extends GcdRingElem<C>> {

  /** The conversion of polynomials in the parameters, over <code>K</code>. */
  private interface ParameterConversion<C extends GcdRingElem<C>> {
    GenPolynomialRing<C> ring();

    /** @return <code>null</code> if the expression is not a polynomial in the parameters */
    GenPolynomial<C> toPolynomial(IExpr expr) throws JASConversionException;

    IExpr toExpr(GenPolynomial<C> polynomial);
  }

  private final IAST variables;

  /** Converts the coefficients, which are polynomials in the parameters. */
  private final ParameterConversion<C> parameterJAS;

  private final QuotientRing<C> coefficientRing;

  private final GenPolynomialRing<Quotient<C>> polyRing;

  private JASQuotient(IAST variables, ParameterConversion<C> parameterJAS, TermOrder termOrder) {
    this.variables = variables;
    this.parameterJAS = parameterJAS;
    this.coefficientRing = new QuotientRing<C>(parameterJAS.ring());
    String[] variableNames = JASConvert.variableNames(variables);
    this.polyRing = termOrder == null
        ? new GenPolynomialRing<Quotient<C>>(coefficientRing, variableNames.length, variableNames)
        : new GenPolynomialRing<Quotient<C>>(coefficientRing, variableNames.length, termOrder,
            variableNames);
  }

  /**
   * The polynomials over <code>Q(parameters)</code>.
   *
   * @param variables the variables of the polynomials
   * @param parameters the symbols the coefficients are rational functions of
   * @param termOrder the term order of the polynomial ring, or <code>null</code> for the default
   */
  public static JASQuotient<BigRational> rational(IAST variables, IAST parameters,
      TermOrder termOrder) {
    JASConvert<BigRational> jas = new JASConvert<BigRational>(parameters, BigRational.ZERO);
    return new JASQuotient<BigRational>(variables, new ParameterConversion<BigRational>() {
      @Override
      public GenPolynomialRing<BigRational> ring() {
        return jas.getPolynomialRingFactory();
      }

      @Override
      public GenPolynomial<BigRational> toPolynomial(IExpr expr) throws JASConversionException {
        return jas.expr2JAS(expr, false);
      }

      @Override
      public IExpr toExpr(GenPolynomial<BigRational> polynomial) {
        return jas.rationalPoly2Expr(polynomial, false);
      }
    }, termOrder);
  }

  /**
   * The polynomials over <code>GF(p)(parameters)</code>.
   *
   * @param modulus the prime <code>p</code>
   * @see #rational(IAST, IAST, TermOrder)
   */
  public static JASQuotient<?> modular(IAST variables, IAST parameters, TermOrder termOrder,
      IInteger modulus) {
    return modular(variables, JASModular.of(modulus, parameters), termOrder);
  }

  private static <M extends GcdRingElem<M> & Modular> JASQuotient<M> modular(IAST variables,
      JASModular<M> jas, TermOrder termOrder) {
    return new JASQuotient<M>(variables, new ParameterConversion<M>() {
      @Override
      public GenPolynomialRing<M> ring() {
        return jas.getPolynomialRingFactory();
      }

      @Override
      public GenPolynomial<M> toPolynomial(IExpr expr) throws JASConversionException {
        return jas.expr2JAS(expr);
      }

      @Override
      public IExpr toExpr(GenPolynomial<M> polynomial) {
        return jas.poly2Expr(polynomial);
      }
    }, termOrder);
  }

  /**
   * The symbols of <code>expression</code> which are not variables, in the order
   * {@link VariablesSet} lists them.
   */
  public static IAST parametersOf(IExpr expression, IAST variables) {
    IAST symbols = new VariablesSet(expression).getVarList();
    IASTAppendable parameters = F.ListAlloc(symbols.argSize());
    for (int i = 1; i <= symbols.argSize(); i++) {
      if (variables.indexOf(symbols.get(i)) <= 0) {
        parameters.append(symbols.get(i));
      }
    }
    return parameters;
  }

  public GenPolynomialRing<Quotient<C>> getPolynomialRing() {
    return polyRing;
  }

  public QuotientRing<C> getCoefficientRing() {
    return coefficientRing;
  }

  /**
   * Convert a polynomial with {@link IExpr} coefficients into one whose coefficients are rational
   * functions of the parameters.
   *
   * @return <code>null</code> if a coefficient is not a rational function of the parameters
   */
  public GenPolynomial<Quotient<C>> expr2JAS(ExprPolynomial polynomial) {
    GenPolynomial<Quotient<C>> result = polyRing.getZERO();
    for (ExprMonomial monomial : polynomial) {
      Quotient<C> coefficient = expr2Quotient(monomial.coefficient());
      if (coefficient == null) {
        return null;
      }
      result = result.sum(coefficient, ExpVector.create(monomial.exponent().getVal()));
    }
    return result;
  }

  /**
   * Convert a coefficient into a normalized quotient of polynomials in the parameters.
   *
   * @return <code>null</code> if it is not a rational function of them
   */
  public Quotient<C> expr2Quotient(IExpr coefficient) {
    EvalEngine engine = EvalEngine.get();
    IExpr together = engine.evaluate(F.Together(coefficient));
    try {
      GenPolynomial<C> numerator =
          parameterJAS.toPolynomial(engine.evaluate(F.Numerator(together)));
      GenPolynomial<C> denominator =
          parameterJAS.toPolynomial(engine.evaluate(F.Denominator(together)));
      if (numerator == null || denominator == null || denominator.isZERO()) {
        return null;
      }
      return new Quotient<C>(coefficientRing, numerator, denominator);
    } catch (JASConversionException jce) {
      return null;
    }
  }

  /** Convert a polynomial with rational function coefficients back into an {@link IExpr}. */
  public IExpr quotientPoly2Expr(GenPolynomial<Quotient<C>> polynomial) {
    if (polynomial.isZERO()) {
      return F.C0;
    }
    EvalEngine engine = EvalEngine.get();
    IASTAppendable sum = F.PlusAlloc(polynomial.length());
    for (Monomial<Quotient<C>> monomial : polynomial) {
      IASTAppendable term = F.TimesAlloc(variables.argSize() + 1);
      term.append(quotient2Expr(monomial.coefficient(), engine));
      ExpVector exponents = monomial.exponent();
      int length = exponents.length();
      for (int i = 1; i <= variables.argSize(); i++) {
        long exponent = exponents.getVal(length - i);
        if (exponent != 0L) {
          term.append(F.Power(variables.get(i), F.ZZ(exponent)));
        }
      }
      sum.append(term.oneIdentity1());
    }
    return engine.evaluate(sum.oneIdentity0());
  }

  /** A coefficient as the expression it came from. */
  private IExpr quotient2Expr(Quotient<C> coefficient, EvalEngine engine) {
    IExpr numerator = parameterJAS.toExpr(coefficient.num);
    if (coefficient.den.isONE()) {
      return numerator;
    }
    IExpr result = F.Divide(numerator, parameterJAS.toExpr(coefficient.den));
    if (coefficient.den.length() == 1) {
      // A single denominator term divides every summand of the numerator without combining them,
      // so expanding keeps the shape the IExpr coefficient division produced: `-1/a^2+b/a` instead
      // of `(-1+a*b)/a^2`. For a denominator with more than one term expanding would only
      // distribute the same denominator over all summands.
      return engine.evaluate(F.Expand(result));
    }
    return result;
  }
}
