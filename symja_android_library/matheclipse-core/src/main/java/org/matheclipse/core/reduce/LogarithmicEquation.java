package org.matheclipse.core.reduce;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;

/**
 * The complex roots of an equation <code>n1*Log(p1)+n2*Log(p2)+...+c == 0</code> with at least two
 * logarithms of rational functions of the variable, rational numbers <code>n</code> and a constant
 * <code>c</code>, like <code>Log(x)-Log(5-x) == I*Pi</code>.
 *
 * <p>
 * The equation implies <code>p1^n1*p2^n2*... == E^(-c)</code>, a polynomial equation if the
 * <code>n</code> are multiplied by their common denominator. Its roots contain those of the
 * equation, and each one is tested in the equation itself with the principal values of the
 * logarithms: the sum may differ from <code>-c</code> by a multiple of <code>2*I*Pi</code>.
 */
public final class LogarithmicEquation {

  /** The largest absolute value of a multiplied number <code>n</code>. */
  private static final int MAX_EXPONENT = 12;

  private static final int MAX_DEGREE = 24;

  private static final long ROOTS_MILLIS = 3000L;

  /** The number of digits with which a root is tested at first, and the largest number. */
  private static final int DIGITS = 50;

  private static final int MAX_DIGITS = 800;

  /** The relative difference of two values which are the same number. */
  private static final IExpr EPSILON = F.Power(F.ZZ(10), F.ZZ(-30));

  /**
   * The bound for the sum of the logarithms: at a root of the polynomial it is a multiple of
   * <code>2*I*Pi/n</code> with a small <code>n</code>.
   */
  private static final IExpr SUM_EPSILON = F.Power(F.ZZ(10), F.ZZ(-10));

  private final IExpr x;
  private final EvalEngine engine;
  /** the numbers <code>n</code> */
  private final List<IRational> factors = new ArrayList<>();
  /** the arguments <code>p</code> of the logarithms */
  private final List<IExpr> arguments = new ArrayList<>();
  private final IASTAppendable constant = F.PlusAlloc(4);

  private LogarithmicEquation(IExpr x, EvalEngine engine) {
    this.x = x;
    this.engine = engine;
  }

  /**
   * All complex roots of <code>f</code>.
   *
   * @param polynomialRoots the list of the roots of a polynomial in <code>x</code>, or
   *        {@link F#NIL}
   * @return {@link F#NIL} if <code>f</code> isn't of this form or a root can't be tested
   */
  public static @AllowNIL IAST roots(IExpr f, IExpr x, UnaryOperator<IExpr> polynomialRoots,
      EvalEngine engine) {
    if (f.isFree(e -> e.isLog() && !e.isFree(x), true) || !f.isFree(IExpr::isInexactNumber, true)) {
      return F.NIL;
    }
    final LogarithmicEquation equation = new LogarithmicEquation(x, engine);
    return equation.collect(engine.evaluate(F.Expand(f))) ? equation.roots(polynomialRoots) : F.NIL;
  }

  /**
   * The argument <code>p</code> of an equation which holds wherever <code>p != 0</code>: all
   * arguments are positive multiples of <code>p</code> and the logarithms cancel, as in
   * <code>Log(x)-Log(3*x)+Log(3) == 0</code>.
   *
   * @return {@link F#NIL} for another equation
   */
  public static @AllowNIL IExpr identity(IExpr f, IExpr x, EvalEngine engine) {
    if (f.isFree(e -> e.isLog() && !e.isFree(x), true) || !f.isFree(IExpr::isInexactNumber, true)) {
      return F.NIL;
    }
    final LogarithmicEquation equation = new LogarithmicEquation(x, engine);
    if (!equation.collect(engine.evaluate(F.Expand(f)))) {
      return F.NIL;
    }
    final IExpr p = equation.arguments.get(0);
    final IASTAppendable factorSum = F.PlusAlloc(equation.factors.size());
    final IASTAppendable sum = F.PlusAlloc(equation.factors.size() + 1);
    for (int i = 0; i < equation.factors.size(); i++) {
      final IExpr c = engine.evaluate(F.Together(F.Divide(equation.arguments.get(i), p)));
      if (!c.isFree(x) || !c.isPositiveResult()) {
        return F.NIL;
      }
      factorSum.append(equation.factors.get(i));
      sum.append(F.Times(equation.factors.get(i), F.Log(c)));
    }
    sum.append(equation.constant);
    return engine.evaluate(factorSum).isZero() && engine.evalTrue(F.PossibleZeroQ(sum)) ? p : F.NIL;
  }

  private boolean collect(IExpr sum) {
    for (IExpr term : sum.isPlus() ? (IAST) sum : F.Plus(sum)) {
      if (term.isFree(x)) {
        constant.append(term);
        continue;
      }
      IRational factor = F.C1;
      IExpr logarithm = term;
      if (term.isTimes() && term.argSize() == 2 && term.first().isRational()) {
        factor = (IRational) term.first();
        logarithm = term.second();
      }
      if (!logarithm.isLog() || !isRationalFunction(logarithm.first())) {
        return false;
      }
      factors.add(factor);
      arguments.add(logarithm.first());
    }
    return factors.size() >= 2 && constant.isNumericFunction(true);
  }

  private boolean isRationalFunction(IExpr p) {
    final IExpr together = engine.evaluate(F.Together(p));
    return isNumericPolynomial(engine.evaluate(F.Numerator(together)))
        && isNumericPolynomial(engine.evaluate(F.Denominator(together)));
  }

  /** Whether <code>p</code> is a polynomial in the variable without another symbol. */
  private boolean isNumericPolynomial(IExpr p) {
    return p.isPolynomial(F.list(x)) && F.subst(p, x, F.C1).isNumericFunction(true);
  }

  private @AllowNIL IAST roots(UnaryOperator<IExpr> polynomialRoots) {
    IInteger multiple = F.C1;
    for (IRational factor : factors) {
      multiple = multiple.lcm(factor.denominator());
    }
    final IASTAppendable product = F.TimesAlloc(factors.size() + 1);
    for (int i = 0; i < factors.size(); i++) {
      final IRational n = factors.get(i).multiply(multiple);
      if (n.abs().isGT(F.ZZ(MAX_EXPONENT))) {
        return F.NIL;
      }
      product.append(F.Power(arguments.get(i), n));
    }
    final IExpr power = engine.evaluate(F.Exp(F.Expand(F.Times(F.CN1, multiple, constant))));
    final IExpr polynomial = TimeLimits.callOrNil(engine, () -> {
      final IExpr together = engine.evaluate(F.Together(F.Subtract(product, power)));
      return engine.evaluate(F.Expand(F.Numerator(together)));
    }, ROOTS_MILLIS);
    if (polynomial.isNIL() || polynomial.isZero() || !polynomial.isPolynomial(F.list(x))
        || engine.evaluate(F.Exponent(polynomial, x)).toIntDefault() > MAX_DEGREE) {
      return F.NIL;
    }
    if (polynomial.isFree(x)) {
      return F.CEmptyList;
    }
    final IExpr candidates =
        TimeLimits.callOrNil(engine, () -> polynomialRoots.apply(polynomial), ROOTS_MILLIS);
    if (!candidates.isList()) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(candidates.argSize());
    for (IExpr candidate : (IAST) candidates) {
      engine.checkTimeLimit();
      final IExpr test = test(candidate);
      if (test.isNIL()) {
        return F.NIL;
      }
      if (test.isTrue() && !result.contains(candidate)) {
        result.append(candidate);
      }
    }
    return result;
  }

  /**
   * Test a root in the equation with the principal values of the logarithms.
   *
   * @return <code>True</code>, <code>False</code> or {@link F#NIL} if there is no numeric value
   */
  private @AllowNIL IExpr test(IExpr candidate) {
    final IASTAppendable sum = F.PlusAlloc(factors.size() + 1);
    for (int i = 0; i < factors.size(); i++) {
      // an argument which is real has to be real here also: an imaginary part from rounding would
      // take the other side of the branch cut
      final IExpr argument = argument(arguments.get(i), candidate);
      if (argument.isNIL()) {
        return F.NIL;
      }
      if (argument.isZero() || !argument.isNumber()) {
        return S.False;
      }
      sum.append(F.Times(factors.get(i), F.Log(argument)));
    }
    sum.append(constant);
    final IExpr value = numeric(sum, DIGITS);
    return value.isNumber() ? F.booleSymbol(isSmall(value, F.C1, SUM_EPSILON)) : F.NIL;
  }

  /**
   * The value of an argument <code>p</code> at a root. The number of digits is doubled until the
   * value doesn't change any more, because <code>p</code> may be as small as <code>E^(-100)</code>
   * by a cancellation; a value which never settles is zero.
   *
   * @return a number without the real or imaginary part which comes from rounding, zero,
   *         <code>ComplexInfinity</code> at a pole, or {@link F#NIL} if there is no numeric value
   */
  private @AllowNIL IExpr argument(IExpr p, IExpr candidate) {
    IExpr last = F.NIL;
    for (int digits = DIGITS; digits <= MAX_DIGITS; digits *= 2) {
      engine.checkTimeLimit();
      final IExpr root = numeric(candidate, digits);
      if (!root.isNumber()) {
        return F.NIL;
      }
      final IExpr value = numeric(F.subst(p, x, root), digits);
      if (value.isDirectedInfinity() || value.isIndeterminate()) {
        return F.CComplexInfinity;
      }
      if (!value.isNumber()) {
        return F.NIL;
      }
      if (last.isPresent()
          && (value.isZero() || isSmall(F.Subtract(value, last), value, EPSILON))) {
        final IExpr re = engine.evaluate(F.Re(value));
        final IExpr im = engine.evaluate(F.Im(value));
        return isSmall(im, value, EPSILON) ? re
            : isSmall(re, value, EPSILON) ? engine.evaluate(F.Times(F.CI, im)) : value;
      }
      last = value;
    }
    return F.C0;
  }

  private IExpr numeric(IExpr expr, int digits) {
    return engine.evalQuiet(F.N(expr, F.ZZ(digits)));
  }

  /** Whether <code>Abs(e) &lt;= epsilon*Abs(size)</code>. */
  private boolean isSmall(IExpr e, IExpr size, IExpr epsilon) {
    return engine.evalQuiet(F.LessEqual(F.Abs(e), F.Times(epsilon, F.Abs(size)))).isTrue();
  }
}
