package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The joint limit <code>Limit(f, {x, y, ...} -> {a, b, ...})</code> of real variables.
 *
 * <p>
 * The point is moved to the origin; a variable which tends to infinity is the reciprocal of one
 * which tends to <code>0</code> from above. A value is only given with a proof:
 * <ul>
 * <li>the function is built from parts which have limits,
 * <li>it depends on one polynomial in the variables only, so that it is a limit in one variable,
 * <li>the difference to the value is bounded by powers of a denominator without a sign change.
 * </ul>
 * The limit is <code>Indeterminate</code> if two curves into the origin give different limits or a
 * denominator changes its sign next to the origin. Otherwise there is no result.
 */
final class JointLimit {
  /** The time for one limit in one variable. */
  private static final long SINGLE_LIMIT_MILLIS = 2000L;
  /** The time for the joint limit. */
  private static final long JOINT_LIMIT_MILLIS = 20000L;
  /** How often an expression is taken apart or rewritten. */
  private static final int MAX_DEPTH = 6;
  /** The largest degree of a denominator up to which its numerator is expanded. */
  private static final int MAX_DEGREE = 8;
  /** The largest degree of a curve on which a quotient is compared with other curves. */
  private static final int MAX_CURVE_DEGREE = 40;
  /** A logarithm grows slower than any power with a negative exponent, like this one. */
  private static final double LOGARITHM_WEIGHT = 1.0e-6;
  /** Up to this number of variables the sign of a polynomial is sampled. */
  private static final int MAX_SAMPLED_VARIABLES = 5;

  private static final IExpr ABOVE = F.Rule(S.Direction, F.CN1);
  private static final IExpr BELOW = F.Rule(S.Direction, F.C1);

  /** <code>coefficient * |x1|^exponents[0] * |x2|^exponents[1] * ...</code> up to the sign. */
  private static final class Monomial {
    IExpr coefficient = F.C1;
    final double[] exponents;
    /** The part with the variables is not negative. */
    boolean even = true;
    /** The part with the variables is a product of powers of the variables with integer exponents. */
    boolean polynomial = true;

    Monomial(int size) {
      exponents = new double[size];
    }

    double degree() {
      return Arrays.stream(exponents).sum();
    }
  }

  private final EvalEngine engine;
  private final ISymbol[] variables;
  /** Whether a variable tends to <code>0</code> from above. */
  private final boolean[] positive;
  private final Map<IExpr, IExpr> known = new HashMap<>();

  private JointLimit(ISymbol[] variables, boolean[] positive, EvalEngine engine) {
    this.variables = variables;
    this.positive = positive;
    this.engine = engine;
  }

  /**
   * The joint limit of <code>function</code>.
   *
   * @param variables a list of different symbols
   * @param points a list of the same size with the values the variables tend to
   * @param side <code>1</code> from above, <code>-1</code> from below or <code>0</code>
   * @return {@link F#NIL} if the limit isn't found
   */
  static @AllowNIL IExpr limit(IExpr function, IAST variables, IAST points, int side,
      EvalEngine engine) {
    final int size = variables.argSize();
    ISymbol[] symbols = new ISymbol[size];
    boolean[] positive = new boolean[size];
    IExpr shifted = function;
    for (int i = 0; i < size; i++) {
      IExpr point = points.get(i + 1);
      if (!point.isFree(x -> variables.contains(x), true)) {
        return F.NIL;
      }
      ISymbol symbol = F.Dummy("x" + (i + 1));
      symbols[i] = symbol;
      IExpr moved;
      if (point.isInfinity() || point.isNegativeInfinity()) {
        moved = F.Power(symbol, F.CN1);
        moved = point.isInfinity() ? moved : F.Negate(moved);
        positive[i] = true;
      } else if (point.isDirectedInfinity() || point.isIndeterminate()) {
        return F.NIL;
      } else {
        moved = side < 0 ? F.Subtract(point, symbol) : F.Plus(point, symbol);
        positive[i] = side != 0;
      }
      shifted = F.subst(shifted, variables.get(i + 1), moved);
    }
    final IExpr atOrigin = shifted;
    return TimeLimits.callOrNil(engine,
        () -> new JointLimit(symbols, positive, engine).limitOrNil(engine.evalQuiet(atOrigin)),
        JOINT_LIMIT_MILLIS);
  }

  private @AllowNIL IExpr limitOrNil(IExpr expr) {
    IExpr result = limit(expr, 0);
    return result == null ? F.NIL : result;
  }

  private IExpr eval(IExpr expr) {
    return engine.evalQuiet(expr);
  }

  private boolean isVariable(IExpr expr) {
    return index(expr) >= 0;
  }

  private int index(IExpr expr) {
    for (int i = 0; i < variables.length; i++) {
      if (variables[i].equals(expr)) {
        return i;
      }
    }
    return -1;
  }

  /** <code>expr</code> contains none of the variables. */
  private boolean isConstant(IExpr expr) {
    return expr.isFree(this::isVariable, true);
  }

  private static boolean isFinite(IExpr value) {
    return value.isFree(x -> x.isDirectedInfinity() || x.isIndeterminate(), true);
  }

  private static boolean isRealInfinity(IExpr value) {
    return value.isInfinity() || value.isNegativeInfinity();
  }

  /** A finite value or a signed infinity without variables. */
  private boolean isValue(IExpr value) {
    return isConstant(value) && (isFinite(value) || isRealInfinity(value))
        && value.isFree(x -> x == S.Limit || x == S.ConditionalExpression || x == S.Interval
            || x == S.Undefined || x == S.Derivative, true);
  }

  private static boolean isSame(IExpr a, IExpr b) {
    if (a.equals(b)) {
      return true;
    }
    return isFinite(a) && isFinite(b) && a.subtract(b).isPossibleZero(false);
  }

  /** <code>{base, exponent}</code>; <code>Csc(x)</code> is <code>{Sin(x), -1}</code>. */
  private static IExpr[] powerParts(IExpr factor) {
    if (factor.isPower() && factor.exponent().isInteger() || factor.isAST1()) {
      final IExpr base = factor.isPower() ? factor.base() : factor;
      final IExpr reciprocal = base.isFunctionID(ID.Csc) ? F.Sin(base.first())
          : base.isFunctionID(ID.Csch) ? F.Sinh(base.first())
              : base.isFunctionID(ID.Cot) ? F.Tan(base.first())
                  : base.isFunctionID(ID.Coth) ? F.Tanh(base.first()) : F.NIL;
      if (reciprocal.isPresent()) {
        return new IExpr[] {reciprocal,
            factor.isPower() ? factor.exponent().negate() : F.CN1};
      }
    }
    return factor.isPower() ? new IExpr[] {factor.base(), factor.exponent()}
        : new IExpr[] {factor, F.C1};
  }

  private static IAST terms(IExpr expr) {
    return expr.isPlus() ? (IAST) expr : F.unaryAST1(S.Plus, expr);
  }

  /**
   * The factors <code>{base, exponent}</code> of <code>expr</code>. An integer power of a product
   * is taken apart.
   */
  private static List<IExpr[]> factors(IExpr expr) {
    List<IExpr[]> result = new ArrayList<>();
    IAST product = expr.isTimes() ? (IAST) expr : F.unaryAST1(S.Times, expr);
    for (IExpr factor : product) {
      IExpr[] parts = powerParts(factor);
      if (parts[1].isInteger() && parts[0].isTimes()) {
        for (IExpr inner : (IAST) parts[0]) {
          IExpr[] innerParts = powerParts(inner);
          result.add(new IExpr[] {innerParts[0], innerParts[1].times(parts[1])});
        }
      } else {
        result.add(parts);
      }
    }
    return result;
  }

  private IExpr atOrigin(IExpr expr) {
    IExpr value = expr;
    for (ISymbol variable : variables) {
      value = F.subst(value, variable, F.C0);
    }
    return eval(value);
  }

  /**
   * <code>expr</code> as a sum of products of positive powers of the variables and of their absolute
   * values; or <code>null</code>.
   */
  private List<Monomial> monomials(IExpr expr) {
    if (!expr.isFree(x -> x.isAST() && !x.isPlus() && !x.isTimes() && !x.isPower() && !x.isAbs()
        && !isConstant(x), false)) {
      return null;
    }
    List<Monomial> result = new ArrayList<>();
    for (IExpr term : terms(eval(F.Expand(expr)))) {
      Monomial monomial = monomial(term);
      if (monomial == null) {
        return null;
      }
      result.add(monomial);
    }
    return result;
  }

  private Monomial monomial(IExpr term) {
    Monomial result = new Monomial(variables.length);
    IASTAppendable coefficient = F.TimesAlloc(4);
    for (IExpr factor : term.isTimes() ? (IAST) term : F.unaryAST1(S.Times, term)) {
      if (isConstant(factor)) {
        coefficient.append(factor);
        continue;
      }
      IExpr[] parts = powerParts(factor);
      if (!parts[1].isRational() || !parts[1].isPositive()) {
        return null;
      }
      final double k = parts[1].evalf();
      final boolean absolute = parts[0].isAbs();
      IExpr inner = absolute ? parts[0].first() : parts[0];
      for (IExpr part : inner.isTimes() ? (IAST) inner : F.unaryAST1(S.Times, inner)) {
        if (isConstant(part)) {
          coefficient.append(F.Power(absolute ? F.Abs(part) : part, parts[1]));
          continue;
        }
        IExpr[] innerParts = powerParts(part);
        final int i = index(innerParts[0]);
        if (i < 0 || !innerParts[1].isRational() || !innerParts[1].isPositive()) {
          return null;
        }
        final double exponent = innerParts[1].evalf() * k;
        result.exponents[i] += exponent;
        final boolean integer = exponent == Math.rint(exponent);
        if (!absolute && !positive[i] && !(integer && exponent % 2.0 == 0.0)) {
          result.even = false;
        }
        result.polynomial &= !absolute && innerParts[1].isInteger() && parts[1].isInteger();
      }
    }
    result.coefficient = eval(coefficient.oneIdentity1());
    return result;
  }

  private static double realValue(IExpr expr) {
    return expr.isNumericFunction(true) ? expr.evalfNaN() : Double.NaN;
  }

  /**
   * <code>1</code> (<code>-1</code>) if <code>expr</code> has no negative (positive) values next to
   * the origin, <code>0</code> if that isn't known.
   */
  private int definiteSign(IExpr expr) {
    if (expr.isAbs()) {
      return 1;
    }
    List<Monomial> monomials = monomials(expr);
    if (monomials == null) {
      return 0;
    }
    int sign = 0;
    boolean sameSign = true;
    for (Monomial monomial : monomials) {
      double c = realValue(monomial.coefficient);
      int s = monomial.even && c != 0.0 && !Double.isNaN(c) ? (c > 0.0 ? 1 : -1) : 0;
      sameSign &= s != 0 && (sign == 0 || sign == s);
      sign = s;
    }
    return sameSign ? sign : definiteFormSign(monomials);
  }

  /**
   * The sign of a form in all variables without real zeros except the origin: a definite quadratic
   * form, or a form in two variables.
   *
   * @return <code>0</code> if <code>monomials</code> is no such form
   */
  private int definiteFormSign(List<Monomial> monomials) {
    final int n = variables.length;
    final double degree = monomials.get(0).degree();
    if (degree < 2.0 || degree % 2.0 != 0.0) {
      return 0;
    }
    for (Monomial monomial : monomials) {
      if (!monomial.polynomial || monomial.degree() != degree
          || Double.isNaN(realValue(monomial.coefficient))) {
        return 0;
      }
    }
    if (degree == 2.0) {
      double[][] form = new double[n][n];
      for (Monomial monomial : monomials) {
        double c = realValue(monomial.coefficient);
        for (int i = 0; i < n; i++) {
          for (int j = i; j < n; j++) {
            boolean square = i == j && monomial.exponents[i] == 2.0;
            boolean mixed = i != j && monomial.exponents[i] == 1.0 && monomial.exponents[j] == 1.0;
            if (square) {
              form[i][i] = c;
            } else if (mixed) {
              form[i][j] = c / 2.0;
              form[j][i] = c / 2.0;
            }
          }
        }
      }
      final int sign = form[0][0] > 0.0 ? 1 : -1;
      return isPositiveDefinite(form, sign) ? sign : 0;
    }
    if (n != 2 || degree > MAX_DEGREE) {
      return 0;
    }
    // f(x, y) == y^degree*f(x/y, 1)
    ISymbol t = F.Dummy("t");
    IASTAppendable polynomial = F.PlusAlloc(monomials.size());
    double leading = 0.0;
    for (Monomial monomial : monomials) {
      polynomial.append(
          F.Times(monomial.coefficient, F.Power(t, F.ZZ((long) monomial.exponents[0]))));
      if (monomial.exponents[0] == degree) {
        leading = realValue(monomial.coefficient);
      }
    }
    return leading != 0.0 && eval(F.binaryAST2(S.CountRoots, polynomial, t)).isZero() ? (leading > 0.0 ? 1 : -1)
        : 0;
  }

  /** Whether <code>sign*form</code> is positive definite, by its elimination without exchanges. */
  private static boolean isPositiveDefinite(double[][] form, int sign) {
    final int n = form.length;
    for (int k = 0; k < n; k++) {
      final double pivot = form[k][k];
      if (!(sign * pivot > 1.0e-9)) {
        return false;
      }
      for (int i = k + 1; i < n; i++) {
        final double factor = form[i][k] / pivot;
        for (int j = k; j < n; j++) {
          form[i][j] -= factor * form[k][j];
        }
      }
    }
    return true;
  }

  /**
   * The exponents <code>d1, d2, ...</code> with
   * <code>|expr| >= c*(|x1|^d1 + |x2|^d2 + ...)</code> for a positive <code>c</code>; infinite for a
   * variable without such a bound.
   *
   * @return <code>null</code> if there is no bound
   */
  private double[] lowerBound(IExpr expr) {
    if (definiteSign(expr) == 0) {
      return null;
    }
    List<Monomial> monomials = monomials(expr.isAbs() ? expr.first() : expr);
    if (monomials == null) {
      return null;
    }
    double[] bound = new double[variables.length];
    if (definiteFormSign(monomials) != 0) {
      Arrays.fill(bound, monomials.get(0).degree());
      return bound;
    }
    if (expr.isAbs() && definiteSign(expr.first()) == 0 && monomials.size() > 1) {
      return null;
    }
    Arrays.fill(bound, Double.POSITIVE_INFINITY);
    for (Monomial monomial : monomials) {
      int single = -1;
      int count = 0;
      for (int i = 0; i < bound.length; i++) {
        if (monomial.exponents[i] > 0.0) {
          single = i;
          count++;
        }
      }
      if (count == 1) {
        bound[single] = Math.min(bound[single], monomial.exponents[single]);
      }
    }
    return bound;
  }

  /** Whether <code>expr</code>, zero at the origin, has both signs next to the origin. */
  private boolean changesSign(IExpr expr) {
    List<Monomial> monomials = monomials(expr);
    if (monomials == null) {
      return false;
    }
    double lowest = Double.POSITIVE_INFINITY;
    for (Monomial monomial : monomials) {
      final double degree = monomial.degree();
      if (degree == 0.0 || Double.isNaN(realValue(monomial.coefficient))) {
        return false;
      }
      lowest = Math.min(lowest, degree);
    }
    if (variables.length > MAX_SAMPLED_VARIABLES) {
      return false;
    }
    // the part of the lowest degree decides the sign in every direction where it isn't zero
    List<Monomial> form = new ArrayList<>();
    for (Monomial monomial : monomials) {
      if (monomial.degree() == lowest) {
        form.add(monomial);
      }
    }
    final double[] samples = {1.0, -1.0, 0.0, 3.0, -0.4};
    int count = 1;
    for (int i = 0; i < variables.length; i++) {
      count *= samples.length;
    }
    boolean above = false;
    boolean below = false;
    double[] direction = new double[variables.length];
    for (int k = 0; k < count; k++) {
      boolean allowed = true;
      for (int i = 0, rest = k; i < direction.length; i++, rest /= samples.length) {
        direction[i] = samples[rest % samples.length];
        allowed &= !positive[i] || direction[i] > 0.0;
      }
      if (!allowed) {
        continue;
      }
      double sum = 0.0;
      double magnitude = 0.0;
      for (Monomial monomial : form) {
        double product = realValue(monomial.coefficient);
        for (int i = 0; i < direction.length; i++) {
          final double exponent = monomial.exponents[i];
          if (exponent > 0.0) {
            if (direction[i] < 0.0 && !monomial.even && exponent != Math.rint(exponent)) {
              return false;
            }
            product *= monomial.even ? Math.pow(Math.abs(direction[i]), exponent)
                : Math.pow(direction[i], exponent);
          }
        }
        if (!monomial.even && !monomial.polynomial) {
          // x*Abs(y)
          return false;
        }
        sum += product;
        magnitude += Math.abs(product);
      }
      above |= sum > 1.0e-9 * magnitude;
      below |= sum < -1.0e-9 * magnitude;
      if (above && below) {
        return true;
      }
    }
    return false;
  }

  /** The limit of <code>expr</code> at the origin or <code>null</code>. */
  private IExpr limit(IExpr expr, int depth) {
    engine.checkTimeLimit();
    if (depth > MAX_DEPTH) {
      return null;
    }
    if (known.containsKey(expr)) {
      return known.get(expr);
    }
    // an expression which appears again on the way has no result there
    known.put(expr, null);
    IExpr result = limitByParts(expr, depth);
    if (result == null) {
      result = limitInOneVariable(expr);
    }
    if (result == null) {
      result = limitOfComposition(expr);
    }
    if (result == null) {
      result = limitOfQuotient(expr, depth);
    }
    if (result == null) {
      result = limitOfExpandedNumerator(expr, depth);
    }
    known.put(expr, result);
    return result;
  }

  /** The limit by the limits of the parts of <code>expr</code>. */
  private IExpr limitByParts(IExpr expr, int depth) {
    if (isConstant(expr)) {
      return expr.isIndeterminate() || isValue(expr) ? expr : null;
    }
    if (isVariable(expr)) {
      return F.C0;
    }
    if (depth > MAX_DEPTH) {
      return null;
    }
    if (expr.isList()) {
      IASTAppendable result = F.ListAlloc(expr.argSize());
      for (IExpr element : (IAST) expr) {
        IExpr value = limit(element, depth + 1);
        if (value == null) {
          return null;
        }
        result.append(value);
      }
      return result;
    }
    if (expr.isPlus()) {
      return limitOfSum((IAST) expr, depth);
    }
    List<IExpr[]> factors = factors(expr);
    if (factors.size() > 1) {
      return limitOfProduct(factors, depth);
    }
    if (expr.isPower()) {
      return limitOfPower(expr.base(), expr.exponent(), depth);
    }
    if (!expr.isAST() || !expr.head().isSymbol()
        || !((ISymbol) expr.head()).hasNumericFunctionAttribute()) {
      return null;
    }
    if (expr.argSize() == 1) {
      return limitThrough(expr.first(), depth, u -> F.unaryAST1(expr.head(), u));
    }
    if (expr.isFunctionID(ID.Max, ID.Min)) {
      IASTAppendable result = F.ast(expr.head(), expr.argSize());
      for (IExpr argument : (IAST) expr) {
        IExpr value = limit(argument, depth + 1);
        if (value == null || !isFinite(value)) {
          return null;
        }
        result.append(value);
      }
      return eval(result);
    }
    return null;
  }

  private IExpr limitOfSum(IAST sum, int depth) {
    IASTAppendable limits = F.PlusAlloc(sum.argSize());
    int indeterminate = 0;
    boolean above = false;
    boolean below = false;
    for (IExpr term : sum) {
      IExpr value = limit(term, depth + 1);
      if (value == null) {
        return null;
      }
      if (value.isIndeterminate()) {
        indeterminate++;
      } else {
        above |= value.isInfinity();
        below |= value.isNegativeInfinity();
        limits.append(value);
      }
    }
    if (indeterminate > 0) {
      // one term without a limit next to terms with finite limits
      return indeterminate == 1 && !above && !below ? S.Indeterminate : null;
    }
    if (above && below) {
      return null;
    }
    return above ? F.CInfinity : below ? F.CNInfinity : eval(limits);
  }

  private IExpr limitOfProduct(List<IExpr[]> factors, int depth) {
    IASTAppendable limits = F.TimesAlloc(factors.size());
    boolean bounded = false;
    for (IExpr[] parts : factors) {
      IExpr factor = eval(F.Power(parts[0], parts[1]));
      IExpr value = limitByParts(factor, depth + 1);
      if (value != null && !value.isIndeterminate()) {
        limits.append(value);
      } else if (isBounded(parts[0], parts[1])) {
        bounded = true;
      } else {
        return null;
      }
    }
    IExpr product = eval(limits);
    if (bounded) {
      return product.isZero() ? product : null;
    }
    return isValue(product) ? product : null;
  }

  /** A positive power of <code>Sin(...)</code>, <code>ArcTan(...)</code> of a real argument. */
  private boolean isBounded(IExpr base, IExpr exponent) {
    return exponent.isRational() && exponent.isPositive() && base.isAST1()
        && base.isFunctionID(ID.Sin, ID.Cos, ID.ArcTan, ID.ArcCot, ID.Tanh, ID.Sech, ID.Sign,
            ID.UnitStep, ID.Erf, ID.FractionalPart)
        && base.isFree(x -> x.isComplex() || x.isComplexNumeric() || x == S.I, true);
  }

  private IExpr limitOfPower(IExpr base, IExpr exponent, int depth) {
    if (isConstant(exponent)) {
      return limitThrough(base, depth, u -> F.Power(u, exponent));
    }
    if (isConstant(base)) {
      return limitThrough(exponent, depth, u -> F.Power(base, u));
    }
    IExpr b = limit(base, depth + 1);
    IExpr e = b == null ? null : limit(exponent, depth + 1);
    if (e == null || !isFinite(b) || !isFinite(e)) {
      return null;
    }
    if (b.isZero()) {
      if (!e.isZero()) {
        return null;
      }
      if (vanishes(eval(F.Times(exponent, F.Log(base))))) {
        return F.C1;
      }
      // a base and an exponent with different variables reach every value
      for (ISymbol variable : variables) {
        if (!base.isFree(variable, true) && !exponent.isFree(variable, true)) {
          return null;
        }
      }
      return S.Indeterminate;
    }
    double value = realValue(b);
    return value > 0.0 || Double.isNaN(value) ? eval(F.Power(b, e)) : null;
  }

  /** The limit of <code>outer(inner)</code>: that of <code>outer</code> at the limit of inner. */
  private IExpr limitThrough(IExpr inner, int depth, UnaryOperator<IExpr> outer) {
    IExpr point = limit(inner, depth + 1);
    if (point == null || point.isIndeterminate()) {
      return null;
    }
    ISymbol u = F.Dummy("u");
    IExpr function = outer.apply(u);
    if (isRealInfinity(point)) {
      return oneSidedLimit(function, u, point, F.NIL);
    }
    IExpr offset = eval(F.Subtract(inner, point));
    return limitFromSides(function, u, point, offset);
  }

  /**
   * The limit of <code>function</code> for <code>u -> point</code>, where <code>u-point</code> takes
   * the values of <code>offset</code> next to the origin.
   */
  private IExpr limitFromSides(IExpr function, ISymbol u, IExpr point, IExpr offset) {
    final int sign = definiteSign(offset);
    if (sign != 0) {
      return oneSidedLimit(function, u, point, sign > 0 ? ABOVE : BELOW);
    }
    IExpr above = oneSidedLimit(function, u, point, ABOVE);
    if (above == null) {
      return null;
    }
    IExpr below = oneSidedLimit(function, u, point, BELOW);
    if (below == null) {
      return null;
    }
    if (above.isIndeterminate() || below.isIndeterminate() || !isSame(above, below)) {
      return changesSign(offset) ? S.Indeterminate : null;
    }
    return above;
  }

  /** A value, {@link S#Indeterminate} or <code>null</code>. */
  private IExpr oneSidedLimit(IExpr function, ISymbol u, IExpr point, IExpr direction) {
    IExpr limit = direction.isPresent() ? F.Limit(function, F.Rule(u, point), direction)
        : F.Limit(function, F.Rule(u, point));
    IExpr value =
        TimeLimits.callOrNil(engine, () -> engine.evalQuiet(limit), SINGLE_LIMIT_MILLIS);
    if (value.isNIL()) {
      return null;
    }
    if (value.isIndeterminate() || value.isAST(S.Interval) || value.isIntervalData()) {
      return S.Indeterminate;
    }
    return isValue(value) && value.isFree(u, true) ? value : null;
  }

  private IExpr limitInOneVariable(IExpr expr) {
    int single = -1;
    for (int i = 0; i < variables.length; i++) {
      if (!expr.isFree(variables[i], true)) {
        if (single >= 0) {
          return null;
        }
        single = i;
      }
    }
    return single < 0 ? null
        : limitFromSides(expr, variables[single], F.C0, variables[single]);
  }

  /**
   * The limit of a function of one polynomial <code>g</code> in the variables, like
   * <code>E^(-1/g)/g</code> with <code>g = x^2+y^2</code>.
   */
  private IExpr limitOfComposition(IExpr expr) {
    List<IExpr> polynomials = new ArrayList<>();
    collectPolynomials(expr, polynomials);
    ISymbol u = F.Dummy("u");
    for (IExpr g : polynomials) {
      IExpr function = inTermsOf(expr, g, u);
      if (function != null) {
        IExpr result = limitFromSides(eval(function), u, F.C0, g);
        if (result != null) {
          return result;
        }
      }
    }
    return null;
  }

  /** The largest polynomials in <code>expr</code> without their values at the origin. */
  private void collectPolynomials(IExpr expr, List<IExpr> result) {
    if (isConstant(expr)) {
      return;
    }
    if (monomials(expr) != null) {
      IExpr g = eval(F.Expand(F.Subtract(expr, atOrigin(expr))));
      if (!result.contains(g)) {
        result.add(g);
      }
      return;
    }
    if (expr.isAST()) {
      for (IExpr argument : (IAST) expr) {
        collectPolynomials(argument, result);
      }
    }
  }

  /**
   * <code>expr</code> with every polynomial written as <code>c+k*u^m</code>, where <code>u</code>
   * stands for <code>g</code>; or <code>null</code>.
   */
  private IExpr inTermsOf(IExpr expr, IExpr g, ISymbol u) {
    if (isConstant(expr)) {
      return expr;
    }
    if (monomials(expr) != null) {
      IExpr start = atOrigin(expr);
      IExpr offset = eval(F.Expand(F.Subtract(expr, start)));
      for (int m = 1; m <= 4; m++) {
        IExpr factor = eval(F.Cancel(F.Divide(offset, F.Power(g, F.ZZ(m)))));
        if (isConstant(factor)) {
          return F.Plus(start, F.Times(factor, F.Power(u, F.ZZ(m))));
        }
      }
      return null;
    }
    if (!expr.isAST()) {
      return null;
    }
    IASTAppendable result = F.ast(expr.head(), expr.argSize());
    IASTAppendable numerator = F.TimesAlloc(2);
    IASTAppendable denominator = F.TimesAlloc(2);
    for (IExpr argument : (IAST) expr) {
      if (expr.isTimes() && !isConstant(argument)) {
        if (monomials(argument) != null) {
          numerator.append(argument);
          continue;
        }
        if (argument.isPower() && argument.exponent().isInteger()
            && monomials(argument.base()) != null) {
          denominator.append(F.Power(argument.base(), argument.exponent().negate()));
          continue;
        }
      }
      IExpr replaced = inTermsOf(argument, g, u);
      if (replaced == null) {
        return null;
      }
      result.append(replaced);
    }
    for (IASTAppendable product : new IASTAppendable[] {numerator, denominator}) {
      if (product.argSize() > 0) {
        IExpr replaced = inTermsOf(eval(product), g, u);
        if (replaced == null) {
          return null;
        }
        result.append(product == numerator ? replaced : F.Power(replaced, F.CN1));
      }
    }
    return result;
  }

  /**
   * A quotient: factors with a finite limit are taken out, a factor which vanishes is replaced by
   * its leading term; then the quotient is bounded or compared on curves.
   */
  private IExpr limitOfQuotient(IExpr expr, int depth) {
    IExpr together = eval(F.Together(expr));
    IASTAppendable constant = F.TimesAlloc(4);
    IASTAppendable rest = F.TimesAlloc(4);
    boolean rewritten = false;
    for (IExpr[] parts : factors(together)) {
      IExpr factor = eval(F.Power(parts[0], parts[1]));
      if (!isConstant(parts[0]) && monomials(parts[0]) != null) {
        rest.append(factor);
        continue;
      }
      IExpr value = limitByParts(factor, depth + 1);
      if (value != null && isFinite(value) && !value.isPossibleZero(false)) {
        constant.append(value);
        rewritten |= !isConstant(factor);
        continue;
      }
      IExpr leading = isConstant(parts[1]) ? leadingTerm(parts[0]) : null;
      if (leading != null) {
        rest.append(F.Power(leading, parts[1]));
        rewritten = true;
        continue;
      }
      rest.append(factor);
    }
    IExpr quotient = eval(F.Cancel(rest));
    if (rewritten || !quotient.equals(expr)) {
      IExpr value = rewritten ? limit(quotient, depth + 1) : limitByParts(quotient, depth + 1);
      if (value != null) {
        return scaled(constant, value);
      }
      if (rewritten) {
        return null;
      }
    }
    if (vanishes(quotient)) {
      return F.C0;
    }
    if (isUnboundedWithBothSigns(quotient)) {
      return S.Indeterminate;
    }
    IExpr candidate = limitOnCurves(quotient);
    if (candidate == null || candidate.isIndeterminate()) {
      return candidate;
    }
    if (isRealInfinity(candidate)) {
      return hasDefiniteFactors(quotient) && vanishes(eval(F.Power(quotient, F.CN1)))
          ? scaled(constant, candidate)
          : null;
    }
    return vanishes(eval(F.Subtract(quotient, candidate))) ? scaled(constant, candidate) : null;
  }

  private IExpr scaled(IASTAppendable constant, IExpr value) {
    if (value.isIndeterminate()) {
      return value;
    }
    IExpr result = eval(F.Times(constant, value));
    return isValue(result) ? result : null;
  }

  private boolean hasDefiniteFactors(IExpr product) {
    for (IExpr[] parts : factors(product)) {
      if (!isConstant(parts[0]) && !isEvenInteger(parts[1]) && definiteSign(parts[0]) == 0) {
        return false;
      }
    }
    return true;
  }

  private static boolean isEvenInteger(IExpr exponent) {
    return exponent.isInteger() && ((IInteger) exponent).isEven();
  }

  /**
   * A reduced quotient of polynomials, whose denominator has a factor with both signs next to the
   * origin: the numerator doesn't vanish on all zeros of the factor. An even power of a factor
   * doesn't change the sign of the quotient.
   */
  private boolean isUnboundedWithBothSigns(IExpr quotient) {
    final int count = countSignChangingPoles(quotient);
    // factors with a common zero may make an even power: x*(x+x^3)
    return count == 1 || count > 1 && countSignChangingPoles(eval(F.Factor(quotient))) > 0;
  }

  /** The number of such factors, 0 if the expression isn't a quotient of polynomials. */
  private int countSignChangingPoles(IExpr quotient) {
    int count = 0;
    for (IExpr[] parts : factors(quotient)) {
      if (isConstant(parts[0]) && isConstant(parts[1])) {
        continue;
      }
      List<Monomial> monomials = monomials(parts[0]);
      if (monomials == null || !parts[1].isInteger()
          || !monomials.stream().allMatch(m -> m.polynomial)) {
        return 0;
      }
      if (parts[1].isNegative() && !isEvenInteger(parts[1]) && changesSign(parts[0])) {
        count++;
      }
    }
    return count;
  }

  /**
   * The leading term <code>c*g^k</code> of an analytic function of one polynomial <code>g</code>
   * with the value <code>0</code> at the origin: <code>g^2/2</code> for <code>1-Cos(g)</code>; or
   * <code>null</code>.
   */
  private IExpr leadingTerm(IExpr expr) {
    ISymbol u = F.Dummy("u");
    IExpr[] offset = new IExpr[1];
    IExpr function = withOffset(expr, u, offset);
    if (function == null || offset[0] == null) {
      return null;
    }
    IExpr derivative = function;
    for (int k = 0; k <= MAX_DEPTH; k++) {
      if (k > 0) {
        derivative = eval(F.D(derivative, u));
      }
      IExpr value = eval(F.subst(derivative, u, F.C0));
      if (!isValue(value) || !isFinite(value)) {
        return null;
      }
      if (!value.isPossibleZero(false)) {
        return eval(F.Times(value, F.Power(F.Factorial(F.ZZ(k)), F.CN1),
            F.Power(offset[0], F.ZZ(k))));
      }
    }
    return null;
  }

  /**
   * <code>expr</code> with every polynomial argument written as <code>c+u</code>, where
   * <code>u</code> stands for the same <code>offset[0]</code>; or <code>null</code>.
   */
  private IExpr withOffset(IExpr expr, ISymbol u, IExpr[] offset) {
    if (isConstant(expr)) {
      return expr;
    }
    if (monomials(expr) != null) {
      IExpr start = atOrigin(expr);
      IExpr own = eval(F.Expand(F.Subtract(expr, start)));
      if (offset[0] == null) {
        offset[0] = own;
      }
      return offset[0].equals(own) ? F.Plus(start, u) : null;
    }
    if (!expr.isPlus() && !expr.isTimes() && !expr.isPower()
        && !(expr.isAST1() && expr.head().isSymbol()
            && ((ISymbol) expr.head()).hasNumericFunctionAttribute())) {
      return null;
    }
    IASTAppendable result = F.ast(expr.head(), expr.argSize());
    for (IExpr argument : (IAST) expr) {
      IExpr replaced = withOffset(argument, u, offset);
      if (replaced == null) {
        return null;
      }
      result.append(replaced);
    }
    return result;
  }

  /**
   * An entire numerator is replaced by its Taylor polynomial up to the degree of the denominator, if
   * the denominator is bounded from below by the powers of all variables.
   */
  private IExpr limitOfExpandedNumerator(IExpr expr, int depth) {
    IASTAppendable numerator = F.TimesAlloc(4);
    IASTAppendable denominator = F.TimesAlloc(4);
    double degree = 0.0;
    for (IExpr[] parts : factors(eval(F.Together(expr)))) {
      if (!isConstant(parts[0]) && parts[1].isRational() && parts[1].isNegative()) {
        double[] bound = lowerBound(parts[0]);
        if (bound == null) {
          return null;
        }
        degree += Arrays.stream(bound).max().getAsDouble() * -parts[1].evalf();
        denominator.append(F.Power(parts[0], parts[1]));
      } else {
        numerator.append(F.Power(parts[0], parts[1]));
      }
    }
    IExpr function = eval(numerator);
    if (!(degree > 0.0 && degree <= MAX_DEGREE) || monomials(function) != null
        || !isEntire(function)) {
      return null;
    }
    ISymbol t = F.Dummy("t");
    IExpr derivative = function;
    for (ISymbol variable : variables) {
      derivative = F.subst(derivative, variable, F.Times(t, variable));
    }
    IASTAppendable polynomial = F.PlusAlloc(MAX_DEGREE + 1);
    for (int k = 0; k <= Math.ceil(degree); k++) {
      if (k > 0) {
        derivative = eval(F.D(derivative, t));
      }
      IExpr value = eval(F.subst(derivative, t, F.C0));
      if (!isFinite(value)) {
        return null;
      }
      polynomial.append(F.Times(F.Power(F.Factorial(F.ZZ(k)), F.CN1), value));
    }
    IExpr taylor = eval(F.Expand(polynomial));
    if (monomials(taylor) == null) {
      return null;
    }
    return limit(eval(F.Cancel(F.Times(taylor, denominator))), depth + 1);
  }

  /** Sums, products, powers, exponentials, circular and hyperbolic functions without poles. */
  private boolean isEntire(IExpr expr) {
    if (isConstant(expr) || isVariable(expr)) {
      return true;
    }
    if (expr.isPower()) {
      return expr.exponent().isInteger() && expr.exponent().isPositive() && isEntire(expr.base())
          || expr.base().isE() && isEntire(expr.exponent());
    }
    return (expr.isPlus() || expr.isTimes()
        || expr.isAST1() && expr.isFunctionID(ID.Sin, ID.Cos, ID.Sinh, ID.Cosh))
        && ((IAST) expr).forAll(this::isEntire);
  }

  /**
   * Whether <code>expr</code> tends to <code>0</code>, as every term of the numerator is smaller
   * than the powers which bound the denominator.
   */
  private boolean vanishes(IExpr expr) {
    IExpr together = eval(F.Together(expr));
    if (together.isZero()) {
      return true;
    }
    IASTAppendable numerator = F.TimesAlloc(4);
    List<double[]> bounds = new ArrayList<>();
    List<Double> weights = new ArrayList<>();
    for (IExpr[] parts : factors(together)) {
      if (isConstant(parts[0]) && isConstant(parts[1])) {
        continue;
      }
      IExpr base = parts[0];
      final double k = parts[1].isRational() ? parts[1].evalf() : Double.NaN;
      if (k > 0.0 && isBounded(base, parts[1])) {
        continue;
      }
      final boolean polynomial = monomials(base) != null;
      if (polynomial && k > 0.0) {
        if (k == Math.rint(k)) {
          numerator.append(F.Power(base, parts[1]));
        }
        continue;
      }
      final boolean logarithm = base.isLog() && k > 0.0;
      if (polynomial && k < 0.0 || logarithm) {
        IExpr positiveBase = logarithm ? base.first() : base;
        IExpr value = monomials(positiveBase) == null ? F.C0 : atOrigin(positiveBase);
        if (isFinite(value) && !value.isPossibleZero(false)) {
          // bounded from below by a constant
          continue;
        }
        double[] bound = lowerBound(positiveBase);
        if (bound == null) {
          return false;
        }
        bounds.add(bound);
        weights.add(logarithm ? LOGARITHM_WEIGHT * k : -k);
        continue;
      }
      IExpr value = limitByParts(eval(F.Power(base, parts[1])), MAX_DEPTH);
      if (value == null || !isFinite(value) || value.isIndeterminate()) {
        return false;
      }
    }
    List<Monomial> monomials = monomials(eval(numerator));
    if (monomials == null) {
      return false;
    }
    for (Monomial monomial : monomials) {
      double[] left = monomial.exponents.clone();
      for (int k = 0; k < bounds.size(); k++) {
        double[] bound = bounds.get(k);
        // |xi|^e <= c*D^(e/d)
        double needed = weights.get(k);
        for (int i = 0; i < left.length; i++) {
          if (Double.isFinite(bound[i])) {
            final double used = Math.min(needed * bound[i], left[i]);
            left[i] -= used;
            needed -= used / bound[i];
          }
        }
        if (needed > 1.0e-12) {
          return false;
        }
      }
      if (!(Arrays.stream(left).sum() > 1.0e-9)) {
        return false;
      }
    }
    return true;
  }

  /**
   * The common limit on some curves into the origin, {@link S#Indeterminate} if two of them have
   * different limits, or <code>null</code>.
   */
  private IExpr limitOnCurves(IExpr expr) {
    List<int[]> ratios = new ArrayList<>(List.of(new int[] {1, 1}, new int[] {1, 2}, new int[] {2, 1}));
    for (IExpr[] parts : factors(expr)) {
      double[] bound = isConstant(parts[0]) ? null : lowerBound(parts[0]);
      if (bound != null) {
        for (int i = 0; i < bound.length; i++) {
          for (int j = i + 1; j < bound.length; j++) {
            if (bound[i] <= MAX_CURVE_DEGREE && bound[j] <= MAX_CURVE_DEGREE && bound[i] == Math.rint(bound[i])
                && bound[j] == Math.rint(bound[j])) {
              final int gcd = java.math.BigInteger.valueOf((long) bound[i])
                  .gcd(java.math.BigInteger.valueOf((long) bound[j])).intValue();
              int[] ratio = {(int) bound[j] / gcd, (int) bound[i] / gcd};
              if (ratios.stream().noneMatch(r -> Arrays.equals(r, ratio))) {
                ratios.add(ratio);
              }
            }
          }
        }
      }
    }
    ISymbol t = F.Dummy("t");
    IExpr first = null;
    for (IExpr[] curve : curves(ratios, t, expr)) {
      engine.checkTimeLimit();
      IExpr onCurve = expr;
      for (int i = 0; i < variables.length; i++) {
        onCurve = F.subst(onCurve, variables[i], curve[i]);
      }
      onCurve = eval(onCurve);
      if (!isFinite(onCurve)) {
        // the function isn't defined on the curve
        continue;
      }
      IExpr value = onCurve.isFree(t, true) ? onCurve : oneSidedLimit(onCurve, t, F.C0, ABOVE);
      if (value == null || value.isIndeterminate() || !isValue(value)) {
        continue;
      }
      if (first == null) {
        first = value;
      } else if (!isSame(first, value)) {
        return S.Indeterminate;
      }
    }
    return first;
  }

  /** The points <code>(c1*t^p1, c2*t^p2, ...)</code> of curves into the origin. */
  private List<IExpr[]> curves(List<int[]> ratios, ISymbol t, IExpr expr) {
    final int n = variables.length;
    List<IExpr[]> result = new ArrayList<>();
    if (!expr.isFree(x -> x.isPower() && !isConstant(x.exponent()), false)) {
      // next to an exponential a variable may be exponentially small
      for (int i = 0; i < n; i++) {
        IExpr[] curve = new IExpr[n];
        Arrays.fill(curve, t);
        curve[i] = F.Exp(F.Negate(F.Power(t, F.CN1)));
        result.add(curve);
      }
    }
    for (int i = 0; i < n; i++) {
      for (int sign = 1; sign >= -1; sign -= 2) {
        int[] coefficients = new int[n];
        coefficients[i] = sign;
        addCurve(result, coefficients, i, 1, i, 1, t);
      }
    }
    final int[][] directions = {{1, 1}, {1, -1}, {-1, 1}, {1, 2}, {3, 1}};
    for (int i = 0; i < n; i++) {
      for (int j = i + 1; j < n; j++) {
        for (int[] ratio : ratios) {
          for (int[] direction : directions) {
            for (int others = 0; others <= (n > 2 ? 1 : 0); others++) {
              int[] coefficients = new int[n];
              Arrays.fill(coefficients, others);
              coefficients[i] = direction[0];
              coefficients[j] = direction[1];
              addCurve(result, coefficients, i, ratio[0], j, ratio[1], t);
            }
          }
        }
      }
    }
    return result;
  }

  private void addCurve(List<IExpr[]> curves, int[] coefficients, int i, int p, int j, int q,
      ISymbol t) {
    IExpr[] curve = new IExpr[coefficients.length];
    for (int k = 0; k < curve.length; k++) {
      if (positive[k] && coefficients[k] <= 0) {
        return;
      }
      final int power = k == i ? p : k == j ? q : 1;
      curve[k] = F.Times(F.ZZ(coefficients[k]), F.Power(t, F.ZZ(power)));
    }
    curves.add(curve);
  }
}
