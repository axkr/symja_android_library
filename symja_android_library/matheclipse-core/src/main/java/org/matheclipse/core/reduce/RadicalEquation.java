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
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The roots of an equation with rational coefficients which contains radicals of the variable, like
 * <code>Sqrt(x+3)+x == 3</code> or <code>Sqrt(2*x+1)-Sqrt(x) == 1</code>.
 *
 * <p>
 * Every radical <code>u^(1/q)</code> is an unknown <code>t</code> with <code>t^q == u</code>. The
 * unknowns are eliminated by resultants, which gives a polynomial whose roots contain those of the
 * equation. Each root is then tested in the equation itself with the principal values of the
 * radicals.
 *
 * <p>
 * Over the reals the coefficients may be any real constants if the variable occurs in one radical
 * only and the equation is linear or quadratic in it, like
 * <code>(x+2)^(1/5)+Sqrt(5)*(x+2)^(1/10)+2^(1/5) == 0</code>.
 */
public final class RadicalEquation {

  /** The product of the root indices: the degree of the resultant grows with it. */
  private static final int MAX_INDEX_PRODUCT = 16;

  private static final int MAX_DEGREE = 24;

  private static final long ELIMINATION_MILLIS = 3000L;

  /** The result of {@link #sign} if the sign isn't known. */
  private static final int UNKNOWN = Integer.MIN_VALUE;

  /** The number of digits with which a root is tested, and the bound for a value which is zero. */
  private static final int DIGITS = 50;

  private static final IExpr EPSILON = F.Power(F.ZZ(10), F.ZZ(-30));

  /** <code>symbol == radicand^(1/index)</code>, the radicand may contain earlier symbols. */
  private static final class Radical {
    final ISymbol symbol;
    final IExpr radicand;
    final int index;

    Radical(ISymbol symbol, IExpr radicand, int index) {
      this.symbol = symbol;
      this.radicand = radicand;
      this.index = index;
    }
  }

  private final EvalEngine engine;
  private final IExpr x;
  private final boolean reals;
  private final List<Radical> radicals = new ArrayList<>();
  private int indexProduct = 1;

  private RadicalEquation(IExpr x, boolean reals, EvalEngine engine) {
    this.x = x;
    this.reals = reals;
    this.engine = engine;
  }

  /**
   * All roots of <code>f</code>.
   *
   * @param reals if <code>true</code> only the real roots for which every radical is real
   * @param polynomialRoots the list of the roots of a polynomial in <code>x</code>, or
   *        {@link F#NIL}
   * @return {@link F#NIL} if <code>f</code> contains no radical of <code>x</code>, isn't of this
   *         form, vanishes identically on a branch of its radicals, or a root can't be tested
   */
  public static @AllowNIL IAST roots(IExpr f, IExpr x, boolean reals,
      UnaryOperator<IExpr> polynomialRoots, EvalEngine engine) {
    final RadicalEquation equation = new RadicalEquation(x, reals, engine);
    final IExpr rational = equation.withoutRadicals(engine.evaluate(f));
    if (rational.isNIL() && reals) {
      return equation.realRootsOfQuadratic(engine.evaluate(F.Expand(f)));
    }
    if (rational.isNIL() || equation.radicals.isEmpty()
        || equation.radicals.stream().allMatch(r -> r.radicand.isNumericFunction(true))) {
      return F.NIL;
    }
    return equation.testedRoots(rational, polynomialRoots);
  }

  /**
   * The real roots of a sum <code>c2*t^2+c1*t+c0</code> with <code>t == (a*x+b)^r</code>, a positive
   * fraction <code>r</code> and real constants. There <code>t</code> is real for
   * <code>a*x+b &gt;= 0</code> only, and not negative.
   *
   * @return {@link F#NIL} if <code>f</code> has another form or the sign of a constant isn't known
   */
  private @AllowNIL IAST realRootsOfQuadratic(IExpr f) {
    if (!f.isPlus()) {
      return F.NIL;
    }
    IExpr radicand = F.NIL;
    IRational low = F.C0;
    IRational high = F.C0;
    final IASTAppendable[] parts = {F.PlusAlloc(2), F.PlusAlloc(2), F.PlusAlloc(2)};
    for (IExpr term : (IAST) f) {
      if (term.isFree(x, true)) {
        parts[0].append(term);
        continue;
      }
      final IAST[] factors =
          (term.isTimes() ? (IAST) term : F.Times(term)).filter(y -> y.isFree(x, true));
      final IExpr power = factors[1].oneIdentity1();
      if (!power.isPower() || !power.exponent().isFraction() || !power.exponent().isPositive()
          || radicand.isPresent() && !radicand.equals(power.base())) {
        return F.NIL;
      }
      radicand = power.base();
      final IRational exponent = (IRational) power.exponent();
      if (low.isZero() || exponent.equals(low)) {
        low = exponent;
        parts[1].append(factors[0].oneIdentity1());
      } else if (high.isZero() || exponent.equals(high)) {
        high = exponent;
        parts[2].append(factors[0].oneIdentity1());
      } else {
        return F.NIL;
      }
    }
    if (radicand.isNIL()) {
      return F.NIL;
    }
    if (!high.isZero() && high.isLT(low)) {
      final IRational exponent = low;
      low = high;
      high = exponent;
      final IASTAppendable part = parts[1];
      parts[1] = parts[2];
      parts[2] = part;
    }
    if (!high.isZero() && !high.equals(low.multiply(F.C2))) {
      return F.NIL;
    }
    final IExpr[] line = radicand.isPolynomial(x) ? radicand.linear(x) : null;
    if (line == null || sign(line[1]) == UNKNOWN || line[1].isZero()) {
      return F.NIL;
    }
    final IExpr c0 = engine.evaluate(parts[0].oneIdentity0());
    final IExpr c1 = engine.evaluate(parts[1].oneIdentity0());
    final IExpr c2 = engine.evaluate(parts[2].oneIdentity0());
    final IAST values = high.isZero() || c2.isZero() //
        ? c1.isZero() ? F.NIL : F.List(engine.evaluate(F.Divide(F.Negate(c0), c1)))
        : quadraticRoots(c0, c1, c2);
    if (values.isNIL()) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(values.argSize());
    for (IExpr value : values) {
      final int sign = sign(value);
      if (sign == UNKNOWN) {
        return F.NIL;
      }
      if (sign >= 0) {
        result.append(engine.evaluate(
            F.Divide(F.Subtract(F.Power(value, low.inverse()), line[0]), line[1])));
      }
    }
    return result;
  }

  /** The real roots of <code>c2*t^2+c1*t+c0</code> or {@link F#NIL} if a sign isn't known. */
  private @AllowNIL IAST quadraticRoots(IExpr c0, IExpr c1, IExpr c2) {
    final IExpr discriminant =
        engine.evaluate(F.Expand(F.Subtract(F.Sqr(c1), F.Times(F.C4, c0, c2))));
    final int sign = sign(discriminant);
    if (sign == UNKNOWN || sign(c1) == UNKNOWN || sign(c2) == UNKNOWN) {
      return F.NIL;
    }
    if (sign < 0) {
      return F.CEmptyList;
    }
    final IExpr center = F.Divide(F.Negate(c1), F.Times(F.C2, c2));
    if (sign == 0) {
      return F.List(engine.evaluate(center));
    }
    final IExpr distance = F.Divide(F.Sqrt(discriminant), F.Times(F.C2, c2));
    return F.List(engine.evaluate(F.Subtract(center, distance)),
        engine.evaluate(F.Plus(center, distance)));
  }

  /** The sign of an exact real constant, or {@link #UNKNOWN}. */
  private int sign(IExpr constant) {
    if (!constant.isNumericFunction(true) || !constant.isFree(y -> y.isInexactNumber(), true)) {
      return UNKNOWN;
    }
    if (constant.isZero()) {
      return 0;
    }
    if (constant.isPositiveResult()) {
      return 1;
    }
    if (constant.isNegativeResult()) {
      return -1;
    }
    return engine.evalTrue(F.PossibleZeroQ(constant)) ? 0 : UNKNOWN;
  }

  private @AllowNIL IAST testedRoots(IExpr rational,
      UnaryOperator<IExpr> polynomialRoots) {
    final IExpr polynomial =
        TimeLimits.callOrNil(engine, () -> eliminated(rational), ELIMINATION_MILLIS);
    if (polynomial.isNIL() || polynomial.isZero()) {
      return F.NIL;
    }
    if (polynomial.isFree(x)) {
      return F.CEmptyList;
    }
    final IAST candidates = TimeLimits.callOrNil(engine,
        () -> polynomialRoots.apply(polynomial), ELIMINATION_MILLIS) instanceof IAST list ? list
            : F.NIL;
    if (!candidates.isList()) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc(candidates.argSize());
    for (IExpr candidate : candidates) {
      engine.checkTimeLimit();
      final IExpr test = test(rational, candidate);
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
   * Replace every radical by its symbol.
   *
   * @return {@link F#NIL} if another function of the variable or another symbol occurs
   */
  private @AllowNIL IExpr withoutRadicals(IExpr expr) {
    if (expr.equals(x) || expr.isRational()) {
      return expr;
    }
    if (expr.isPower()) {
      final IExpr base = withoutRadicals(expr.base());
      if (base.isNIL()) {
        return F.NIL;
      }
      if (expr.exponent().isInteger()) {
        return F.Power(base, expr.exponent());
      }
      if (!expr.exponent().isFraction()) {
        return F.NIL;
      }
      final IFraction exponent = (IFraction) expr.exponent();
      final int index = exponent.denominator().toIntDefault();
      final ISymbol symbol = index < 2 ? null : symbolOf(engine.evaluate(base), index);
      return symbol == null ? F.NIL : F.Power(symbol, exponent.numerator());
    }
    if (expr.isPlus() || expr.isTimes()) {
      final IAST ast = (IAST) expr;
      final IASTAppendable result = ast.copyHead(ast.argSize());
      for (IExpr arg : ast) {
        final IExpr replaced = withoutRadicals(arg);
        if (replaced.isNIL()) {
          return F.NIL;
        }
        result.append(replaced);
      }
      return result;
    }
    return F.NIL;
  }

  /** @return <code>null</code> if there are too many radicals */
  private ISymbol symbolOf(IExpr radicand, int index) {
    for (Radical radical : radicals) {
      if (radical.index == index && radical.radicand.equals(radicand)) {
        return radical.symbol;
      }
    }
    if (index > MAX_INDEX_PRODUCT / indexProduct) {
      return null;
    }
    indexProduct *= index;
    final ISymbol symbol = F.Dummy("t" + radicals.size());
    radicals.add(new Radical(symbol, radicand, index));
    return symbol;
  }

  /** A polynomial in the variable which vanishes at every root of the equation. */
  private @AllowNIL IExpr eliminated(IExpr rational) {
    IExpr polynomial = engine.evaluate(F.Numerator(F.Together(rational)));
    // the radicand contains earlier symbols only
    for (int i = radicals.size() - 1; i >= 0; i--) {
      final Radical radical = radicals.get(i);
      final IExpr relation = engine.evaluate(F.Numerator(
          F.Together(F.Subtract(F.Power(radical.symbol, F.ZZ(radical.index)), radical.radicand))));
      polynomial = engine.evaluate(F.Expand(polynomial));
      if (polynomial.isFree(radical.symbol)) {
        continue;
      }
      polynomial = engine.evaluate(F.Resultant(polynomial, relation, radical.symbol));
      if (!polynomial.isFree(S.Resultant)) {
        return F.NIL;
      }
    }
    polynomial = engine.evaluate(F.Expand(polynomial));
    if (!polynomial.isPolynomial(x)
        || engine.evaluate(F.Exponent(polynomial, x)).toIntDefault(0) > MAX_DEGREE) {
      return F.NIL;
    }
    return polynomial;
  }

  /**
   * Test a root in the equation with the principal values of the radicals.
   *
   * @return <code>True</code>, <code>False</code> or {@link F#NIL} if there is no numeric value
   */
  private @AllowNIL IExpr test(IExpr rational, IExpr candidate) {
    final IASTAppendable values = F.ListAlloc(radicals.size() + 1);
    final IExpr root = numeric(candidate);
    if (root.isNIL()) {
      return F.NIL;
    }
    if (reals && !root.isReal()) {
      return S.False;
    }
    values.append(F.Rule(x, root));
    for (Radical radical : radicals) {
      // a radicand which is real has to be real here also: an imaginary part from rounding would
      // take the other side of the branch cut
      final IExpr radicand = numeric(F.subst(radical.radicand, values));
      if (radicand.isNIL()) {
        // a pole
        return S.False;
      }
      if (reals && (!radicand.isReal() || radicand.isNegative())) {
        return S.False;
      }
      final IExpr value = radicand.isZero() ? F.C0
          : numeric(F.Power(radicand, F.QQ(1, radical.index)));
      if (value.isNIL()) {
        return F.NIL;
      }
      values.append(F.Rule(radical.symbol, value));
    }
    final IExpr denominator =
        numeric(F.subst(engine.evaluate(F.Denominator(F.Together(rational))), values));
    if (denominator.isNIL() || denominator.isZero()) {
      return S.False;
    }
    final IExpr value = numeric(F.subst(rational, values));
    return value.isNIL() ? F.NIL : F.booleSymbol(value.isZero());
  }

  /** The value with real and imaginary parts below <code>10^(-30)</code> replaced by zero. */
  private @AllowNIL IExpr numeric(IExpr expr) {
    final IExpr value =
        engine.evalQuiet(F.binaryAST2(S.Chop, F.N(expr, F.ZZ(DIGITS)), EPSILON));
    return value.isNumber() ? value : F.NIL;
  }
}
