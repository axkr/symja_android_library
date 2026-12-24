package org.matheclipse.core.reflection.system;

import java.math.BigInteger;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISeqBase;
import org.matheclipse.core.sympy.series.Sequences;

public class FindGeneratingFunction extends AbstractFunctionEvaluator {

  /** Seconds for the Pade approximant fallback. */
  private static final int PADE_SECONDS = 2;

  /** The largest degree of the polynomials of a quadratic equation for the generating function. */
  private static final int MAX_ALGEBRAIC_DEGREE = 6;

  /**
   * The number of terms beyond those which determine the quadratic equation. Coefficients
   * <code>0</code> in the equation may replace them: one coefficient replaces one term, and three
   * replace two.
   */
  private static final int CONFIRMING_TERMS = 2;

  public FindGeneratingFunction() {}

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    if (ast.arg1().isList() && ast.arg2().isVariable()) {
      IAST coefficientsList = (IAST) ast.arg1();
      IExpr x = ast.arg2();
      IASTAppendable polynomial = F.PlusAlloc(coefficientsList.size() - 1);
      for (int i = 1; i < coefficientsList.size(); i++) {
        IExpr coefficient = coefficientsList.get(i);
        if (!coefficient.isZero()) {
          if (coefficient.isOne()) {
            if (i == 1) {
              polynomial.append(F.C1);
            } else {
              polynomial.append(F.Power(x, i - 1));
            }
          } else {
            if (i == 1) {
              polynomial.append(coefficient);
            } else {
              polynomial.append(F.Times(coefficient, F.Power(x, i - 1)));
            }
          }
        }
      }

      int n = coefficientsList.argSize();

      try {
        IExpr rational = rationalGeneratingFunction(coefficientsList, x, engine);
        if (rational.isPresent()
            && rationalGeneratingFunction(coefficientsList.removeFromEnd(n), x, engine)
                .isPresent()) {
          return rational;
        }

        // a rational function confirmed by a single term may be a coincidence: the first 10 Motzkin
        // numbers are the values of a polynomial of degree 8
        IExpr algebraic = algebraicGeneratingFunction(coefficientsList, x, engine);
        if (algebraic.isPresent()) {
          return algebraic;
        }
        if (rational.isPresent()) {
          return rational;
        }

        // a Pade approximant of the polynomial, fitted to all but the last coefficient, has to
        // reproduce the last one too; a long list makes the approximant expensive
        if (n >= 3) {
          int m = (n - 2) / 2;
          int k = n - 2 - m;
          IExpr approximant = engine.evaluate(F.TimeConstrained(
              F.PadeApproximant(polynomial, F.List(x, F.C0, F.List(m, k))), F.ZZ(PADE_SECONDS)));
          if (approximant != S.$Aborted && approximant.isNumericFunction(x)) {
            if (crossCheckPade2SeriesCoefficient(approximant, coefficientsList, x,
                coefficientsList.size(), engine)) {
              return approximant;
            }
          }
        }
      } catch (IllegalArgumentException e) {
        if (Config.SHOW_STACKTRACE) {
          e.printStackTrace();
        }
        //
      }
    }
    return F.NIL;
  }

  /**
   * A polynomial sequence of degree <code>d</code> has the generating function
   * <code>N(x)/(1-x)^(d+1)</code>; otherwise the one of the shortest linear recurrence, confirmed
   * by at least one term beyond the <code>2*order</code> fitted ones.
   */
  private static @AllowNIL IExpr rationalGeneratingFunction(IAST coefficientsList, IExpr x,
      EvalEngine engine) {
    IExpr rational = polynomialGeneratingFunction(coefficientsList, x, engine);
    return rational.isPresent() ? rational
        : linearRecurrenceGeneratingFunction(coefficientsList, x, engine);
  }

  /**
   * If the list are the values of a polynomial of degree <code>d</code> at <code>0, 1, ...</code>,
   * confirmed by at least one value beyond the <code>d+1</code> fitted ones, the generating function
   * <code>N(x)/(1-x)^(d+1)</code> where <code>N</code> is the product of the list's polynomial and
   * <code>(1-x)^(d+1)</code> truncated to degree <code>d</code>.
   */
  private static IExpr polynomialGeneratingFunction(IAST coefficientsList, IExpr x,
      EvalEngine engine) {
    int n = coefficientsList.argSize();
    if (n < 3 || !coefficientsList.forAll(c -> c.isRational())) {
      return F.NIL;
    }
    // repeated differences; degree d when the (d+1)-th differences vanish
    IExpr[] differences = new IExpr[n];
    for (int i = 0; i < n; i++) {
      differences[i] = coefficientsList.get(i + 1);
    }
    int degree = -1;
    for (int d = 0; d < n; d++) {
      // differences[0 .. n-1-d] hold the d-th differences
      boolean zero = true;
      for (int i = 0; i < n - d; i++) {
        if (!differences[i].isZero()) {
          zero = false;
          break;
        }
      }
      if (zero) {
        // degree d-1, confirmed by the n-d >= 1 vanishing values
        degree = d - 1;
        break;
      }
      for (int i = 0; i < n - d - 1; i++) {
        differences[i] = engine.evaluate(F.Subtract(differences[i + 1], differences[i]));
      }
    }
    if (degree < 0 || n < degree + 2) {
      return F.NIL;
    }
    // N(x) = ((1-x)^(d+1) * Sum(a(k)*x^k)) truncated to degree d
    IASTAppendable numerator = F.PlusAlloc(degree + 1);
    for (int j = 0; j <= degree; j++) {
      IASTAppendable c = F.PlusAlloc(j + 1);
      for (int i = 0; i <= j; i++) {
        c.append(F.Times(F.Power(F.CN1, F.ZZ(j - i)), F.Binomial(F.ZZ(degree + 1), F.ZZ(j - i)),
            coefficientsList.get(i + 1)));
      }
      numerator.append(F.Times(c, F.Power(x, F.ZZ(j))));
    }
    // (1-x)^(d+1) == (-1)^(d+1)*(-1+x)^(d+1)
    IExpr sign = (degree & 1) == 0 ? F.CN1 : F.C1;
    IExpr generatingFunction = engine.evaluate(F.Times(sign, F.Expand(numerator),
        F.Power(F.Plus(F.CN1, x), F.ZZ(-(degree + 1)))));
    if (!crossCheckPade2SeriesCoefficient(generatingFunction, coefficientsList, x,
        coefficientsList.size(), engine)) {
      return F.NIL;
    }
    return generatingFunction;
  }

  /**
   * The generating function <code>P(x)/Q(x)</code> with <code>Q(0) == 1</code> of the shortest
   * linear recurrence with constant coefficients of the list, or {@link F#NIL}.
   */
  private static IExpr linearRecurrenceGeneratingFunction(IAST coefficientsList, IExpr x,
      EvalEngine engine) {
    int n = coefficientsList.argSize();
    if (n < 3 || !coefficientsList.forAll(c -> c.isRational())) {
      return F.NIL;
    }
    ISeqBase seq = Sequences.sequence(coefficientsList);
    IAST result = seq.find_linear_recurrence(n, F.ZZ((n - 1) / 2), x);
    if (!result.isList2() || !result.arg1().isList() || result.arg1().isEmptyList()) {
      return F.NIL;
    }
    int order = result.arg1().argSize();
    if (2 * order >= n) {
      return F.NIL;
    }
    IExpr together = engine.evaluate(F.Together(result.arg2()));
    IExpr numerator = engine.evaluate(F.Expand(F.Numerator(together)));
    IExpr denominator = engine.evaluate(F.Expand(F.Denominator(together)));
    IExpr constant = engine.evaluate(F.subst(denominator, x, F.C0));
    if (constant.isZero()) {
      return F.NIL;
    }
    numerator = engine.evaluate(F.Expand(F.Divide(numerator, constant)));
    denominator = engine.evaluate(F.Expand(F.Divide(denominator, constant)));
    IExpr generatingFunction = F.Divide(numerator, denominator);
    if (!crossCheckPade2SeriesCoefficient(generatingFunction, coefficientsList, x,
        coefficientsList.size(), engine)) {
      return F.NIL;
    }
    return engine.evaluate(generatingFunction);
  }

  /**
   * The generating function <code>f(x)</code> which solves a quadratic equation
   * <code>q(x)*f(x)^2 + p(x)*f(x) + r(x) == 0</code> for polynomials of the smallest degree, like
   * <code>2/(1+Sqrt(1-4*x))</code> for the Catalan numbers. The equation has to be confirmed by at
   * least {@link #CONFIRMING_TERMS} terms beyond those which determine its coefficients, or by less
   * terms if some of its coefficients are <code>0</code>.
   */
  private static @AllowNIL IExpr algebraicGeneratingFunction(IAST coefficientsList, IExpr x,
      EvalEngine engine) {
    final int n = coefficientsList.argSize();
    if (!coefficientsList.forAll(c -> c.isRational())) {
      return F.NIL;
    }
    // the coefficients of f(x)^2
    IRational[] f = new IRational[n];
    IRational[] square = new IRational[n];
    IRational[] one = new IRational[n];
    for (int i = 0; i < n; i++) {
      f[i] = (IRational) coefficientsList.get(i + 1);
      square[i] = F.C0;
      one[i] = i == 0 ? F.C1 : F.C0;
      for (int j = 0; j <= i; j++) {
        square[i] = square[i].add(f[j].multiply(f[i - j]));
      }
    }
    for (int degree = 1; degree <= MAX_ALGEBRAIC_DEGREE; degree++) {
      // first without p(x), which needs less terms: f(x) is the root of a rational function
      for (int polynomials = 2; polynomials <= 3; polynomials++) {
        final int columns = polynomials * (degree + 1);
        final int confirming = n - (columns - 1);
        if (confirming < 0) {
          break;
        }
        engine.checkTimeLimit();
        final int d = degree;
        final IRational[][] series = polynomials == 2 ? new IRational[][] {square, one}
            : new IRational[][] {square, one, f};
        // row i: the coefficient of x^i in q*f^2 + r + p*f
        IAST matrix = F.matrix((i, j) -> {
          int shift = i - j % (d + 1);
          return shift < 0 ? F.C0 : series[j / (d + 1)][shift];
        }, n, columns);
        IExpr nullSpace = engine.evaluate(F.NullSpace(matrix));
        if (nullSpace.isList() && nullSpace.argSize() > 0) {
          IAST relation = primitive((IAST) nullSpace.first());
          if (relation.isNIL()) {
            continue;
          }
          if (confirming < CONFIRMING_TERMS) {
            // for f(0) == 0 the coefficient r(0) is always 0
            int zeros = f[0].isZero() ? 0 : relation.count(c -> c.isZero());
            if (zeros < (confirming == 0 ? 3 : 1) || nullSpace.argSize() > 1) {
              continue;
            }
          }
          IExpr generatingFunction = quadraticRoot(polynomial(relation, 0, d, x, engine),
              polynomials == 2 ? F.C0 : polynomial(relation, 2 * d + 2, d, x, engine),
              polynomial(relation, d + 1, d, x, engine), coefficientsList, x, engine);
          if (generatingFunction.isPresent()) {
            return generatingFunction;
          }
        }
      }
    }
    return F.NIL;
  }

  /** The multiple of a rational vector with integers without a common factor. */
  private static @AllowNIL IAST primitive(IAST vector) {
    if (!vector.forAll(c -> c.isRational())) {
      return F.NIL;
    }
    BigInteger lcm = BigInteger.ONE;
    BigInteger gcd = BigInteger.ZERO;
    for (IExpr c : vector) {
      BigInteger denominator = ((IRational) c).toBigDenominator();
      lcm = lcm.divide(lcm.gcd(denominator)).multiply(denominator);
      gcd = gcd.gcd(((IRational) c).toBigNumerator());
    }
    if (gcd.signum() == 0) {
      return F.NIL;
    }
    final IRational factor = F.QQ(lcm, gcd);
    return vector.map(c -> ((IRational) c).multiply(factor));
  }

  /** Is the coefficient of the smallest power of <code>x</code> negative? */
  private static boolean isLowestCoefficientNegative(IExpr poly, IExpr x, EvalEngine engine) {
    IExpr coefficients = engine.evaluate(F.CoefficientList(poly, x));
    if (coefficients.isList()) {
      for (IExpr c : (IAST) coefficients) {
        if (!c.isZero()) {
          return c.isNegative();
        }
      }
    }
    return false;
  }

  /** The polynomial with the ascending coefficients <code>offset, ..., offset+degree</code>. */
  private static IExpr polynomial(IAST coefficients, int offset, int degree, IExpr x,
      EvalEngine engine) {
    IASTAppendable result = F.PlusAlloc(degree + 1);
    for (int i = 0; i <= degree; i++) {
      result.append(F.Times(coefficients.get(offset + i + 1), F.Power(x, F.ZZ(i))));
    }
    return engine.evaluate(result);
  }

  /**
   * The solution <code>f</code> of <code>q*f^2 + p*f + r == 0</code> with the given series
   * coefficients, if it isn't a rational function.
   */
  private static @AllowNIL IExpr quadraticRoot(IExpr q, IExpr p, IExpr r, IAST coefficientsList,
      IExpr x, EvalEngine engine) {
    if (q.isZero()) {
      return F.NIL;
    }
    // p^2-4*q*r == outside^2*radicand
    IExpr factors = engine.evaluate(F.FactorSquareFreeList(
        F.Expand(F.Subtract(F.Sqr(p), F.Times(F.C4, q, r)))));
    if (!factors.isListOfLists()) {
      return F.NIL;
    }
    IASTAppendable outsideFactors = F.TimesAlloc(factors.argSize());
    IASTAppendable radicandFactors = F.TimesAlloc(factors.argSize());
    for (IExpr factor : (IAST) factors) {
      int multiplicity = factor.second().toIntDefault();
      if (multiplicity < 1) {
        return F.NIL;
      }
      outsideFactors.append(F.Power(factor.first(), F.ZZ(multiplicity / 2)));
      if ((multiplicity & 1) == 1) {
        radicandFactors.append(factor.first());
      }
    }
    IExpr radicand = engine.evaluate(F.Expand(radicandFactors.oneIdentity1()));
    if (radicand.isFree(x)) {
      return F.NIL;
    }
    IExpr content = engine.evaluate(F.Apply(S.GCD, F.CoefficientList(radicand, x)));
    IExpr contentRoot = engine.evaluate(F.Sqrt(content));
    if (contentRoot.isRational() && !contentRoot.isZero()) {
      radicand = engine.evaluate(F.Expand(F.Divide(radicand, content)));
      outsideFactors.append(contentRoot);
    }
    IExpr outside = outsideFactors.oneIdentity1();
    // 2*r/(-p-root) has no removable singularity, but 2*q may be simpler than 2*r and a sum of
    // more than two terms in the denominator
    final boolean reciprocal = p.isZero() ? !q.isFree(x) : p.isFree(x);
    IExpr divisor = engine.evaluate(F.Times(F.C2, reciprocal ? r : q));
    if (isLowestCoefficientNegative(divisor, x, engine)) {
      divisor = engine.evaluate(F.Expand(F.Negate(divisor)));
      p = engine.evaluate(F.Expand(F.Negate(p)));
    }
    IExpr gcd = engine.evaluate(F.PolynomialGCD(F.PolynomialGCD(p, F.Expand(outside)), divisor));
    IExpr rational = engine.evaluate(F.Cancel(F.Divide(F.Negate(p), gcd)));
    IExpr factor = engine.evaluate(F.Cancel(F.Divide(outside, gcd)));
    divisor = engine.evaluate(F.Cancel(F.Divide(divisor, gcd)));
    for (int sign = -1; sign <= 1; sign += 2) {
      IExpr numerator = F.Plus(rational, F.Times(F.ZZ(sign), factor, F.Sqrt(radicand)));
      IExpr root = engine.evaluate(
          reciprocal ? F.Divide(divisor, numerator) : F.Divide(numerator, divisor));
      if (crossCheckPade2SeriesCoefficient(root, coefficientsList, x, coefficientsList.size(),
          engine)) {
        return root;
      }
    }
    return F.NIL;
  }

  /**
   * Cross-checks if the approximant series coefficients matching the given list of coefficients.
   * 
   * @param approximantNumericFunction
   * @param sequenceCoefficients
   * @param x
   * @param maxNumbers the maximum number of series coefficients to check
   * @param engine
   * @return
   */
  private static boolean crossCheckPade2SeriesCoefficient(final IExpr approximantNumericFunction,
      IAST sequenceCoefficients, IExpr x, int maxNumbers, EvalEngine engine) {
    int length = Math.min(sequenceCoefficients.size(), maxNumbers);
    for (int i = 1; i < length; i++) {
      IExpr sequenceCoefficient = sequenceCoefficients.get(i);
      IExpr seriesCoefficient = S.SeriesCoefficient.of(engine, approximantNumericFunction,
          F.List(x, F.C0, F.ZZ(i - 1)));
      if (!sequenceCoefficient.equals(seriesCoefficient)) {
        return false;
      }
    }
    return true;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_2;
  }
}
