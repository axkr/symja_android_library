package org.matheclipse.core.reduce;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;

/**
 * One equation in one variable with infinitely many solutions, together with conditions which leave
 * finitely many of them.
 *
 * <ul>
 * <li>The solutions of <code>E^(I*x)==1</code> or <code>E^x==1</code> are families
 * <code>a+b*C(1)</code>. The conditions about <code>x, Re(x), Im(x)</code> and <code>Abs(x)</code>
 * bound the integer, and the members in this range are tested.
 * <li>In <code>Sin(x^2)==0&amp;&amp;0&lt;=x&lt;=5</code> the circular functions have the common
 * argument <code>u=x^2</code>. The equation is solved for the values of <code>u</code> in its range
 * <code>0&lt;=u&lt;=25</code>, and <code>x^2==u</code> for each of them.
 * <li>For a real <code>x</code>, <code>E^(I*x^2)==1</code> has the common argument
 * <code>u=x^2</code> too.
 * <li>With infinitely many solutions, as in <code>Sin(x)==0&amp;&amp;x&gt;4</code> or
 * <code>Cos(x^2)==0</code>, the integers of a family are bounded on one side:
 * <code>C(1)&gt;=1&amp;&amp;x==2*Pi*C(1)</code>.
 * </ul>
 */
public final class PeriodicRegion {

  /** The most integers which are tested for one family. */
  private static final int MAX_MEMBERS = 10000;

  private static final long EQUATION_MILLIS = 5000L;

  private final IExpr x;
  private final EvalEngine engine;
  private IExpr equation = F.NIL;
  /** The conditions besides the equation, without chains of relations. */
  private final List<IExpr> conditions = new ArrayList<IExpr>();
  /** One of the conditions says that the variable is real. */
  private boolean real;
  /** the conditions with another symbol, which is a parameter */
  private final List<IExpr> parametric = new ArrayList<IExpr>();
  /** The solutions of an infinite family by the condition on its integer. */
  private final Map<IExpr, List<IExpr>> unbounded = new LinkedHashMap<IExpr, List<IExpr>>();

  private PeriodicRegion(IExpr x, boolean real, EvalEngine engine) {
    this.x = x;
    this.real = real;
    this.engine = engine;
  }

  /**
   * Reduce the statement to <code>x==a||x==b||...</code>.
   *
   * @param statement a conjunction or a list of an equation and conditions
   * @param real <code>true</code> for the domain <code>Reals</code>
   * @return {@link F#NIL} if the statement has another form
   */
  public static @AllowNIL IExpr reduce(IExpr statement, IExpr x, boolean real, EvalEngine engine) {
    final PeriodicRegion region = of(statement, x, real, engine);
    if (region == null) {
      return F.NIL;
    }
    final IExpr result = region.composite();
    if (result.isPresent()) {
      return result;
    }
    // without conditions there is nothing to select in the families
    return region.conditions.isEmpty() ? F.NIL : region.families();
  }

  /**
   * As {@link #reduce} for conditions with parameters: <code>E^x==1&amp;&amp;Im(x)&gt;a</code> is
   * <code>x==2*I*Pi*C(1)</code> with <code>C(1)&gt;a/(2*Pi)</code>.
   *
   * @return {@link F#NIL} if the statement has another form, or if a parameter is determined by an
   *         equation
   */
  public static @AllowNIL IExpr reduceWithParameters(IExpr statement, IExpr x, boolean real,
      EvalEngine engine) {
    if (!x.isSymbol() || !(statement.isAnd() || statement.isList())
        || !statement.isFree(IExpr::isInexactNumber, true)) {
      return F.NIL;
    }
    final PeriodicRegion region = new PeriodicRegion(x, real, engine);
    if (!region.collect(statement) || region.equation.isNIL()
        || !region.isPeriodic(region.equation)
        || !new VariablesSet(region.equation).getVarList().equals(F.list(x))) {
      return F.NIL;
    }
    region.conditions.removeIf(condition -> {
      final boolean hasParameter = !new VariablesSet(condition).getVarList().equals(F.list(x));
      if (hasParameter) {
        region.parametric.add(condition);
      }
      return hasParameter;
    });
    return region.parametric.isEmpty() || region.parametric.stream().anyMatch(IExpr::isEqual)
        ? F.NIL
        : region.families();
  }

  /** <code>null</code> if the statement isn't an equation with conditions in one variable. */
  private static PeriodicRegion of(IExpr statement, IExpr x, boolean real, EvalEngine engine) {
    if (!x.isSymbol() || !(statement.isAnd() || statement.isList() || (real && statement.isEqual()))
        || !statement.isFree(IExpr::isInexactNumber, true)) {
      return null;
    }
    final PeriodicRegion region = new PeriodicRegion(x, real, engine);
    if (!region.collect(statement.isEqual() ? F.And(statement) : statement)
        || region.equation.isNIL()
        || !new VariablesSet(statement).getVarList().equals(F.list(x))) {
      return null;
    }
    return region;
  }

  /**
   * As {@link #reduce} for a statement with conditions.
   *
   * @return {@link F#NIL} if the statement has another form
   */
  public static @AllowNIL IExpr reduceWithConditions(IExpr statement, IExpr x, boolean real,
      EvalEngine engine) {
    final PeriodicRegion region = of(statement, x, real, engine);
    if (region == null || region.conditions.isEmpty()) {
      return F.NIL;
    }
    final IExpr result = region.families();
    return result.isPresent() ? result : region.composite();
  }

  /** The list <code>{a, b, ...}</code> for <code>x==a||x==b||...</code>, or {@link F#NIL}. */
  public static @AllowNIL IAST pointsOf(IExpr reduced, IExpr x) {
    if (reduced.isFalse()) {
      return F.CEmptyList;
    }
    if (reduced.isNIL()) {
      return F.NIL;
    }
    final IAST points = reduced.isOr() ? (IAST) reduced : F.Or(reduced);
    if (!points.forAll(p -> p.isEqual() && p.argSize() == 2 && p.first().equals(x)
        && p.second().isFree(x) && p.second().isNumericFunction(true))) {
      return F.NIL;
    }
    return F.mapList(points, p -> p.second());
  }

  private boolean collect(IExpr statement) {
    for (IExpr part : (IAST) statement) {
      if (part.isAnd() || part.isList()) {
        if (!collect(part)) {
          return false;
        }
      } else if (part.isEqual()) {
        if (part.argSize() != 2 || part.isFree(x)) {
          return false;
        }
        if (isPartEquation(part)) {
          real |= part.first().isAST(S.Im, 2) && part.second().isZero();
          conditions.add(part);
        } else if (equation.isNIL()) {
          equation = part;
        } else if (isPeriodic(part) && !isPeriodic(equation)) {
          conditions.add(equation);
          equation = part;
        } else {
          conditions.add(part);
        }
      } else if (part.isAST(S.Element, 3) && part.first().equals(x) && part.second() == S.Reals) {
        real = true;
      } else if (part.isAST(S.Inequality) && part.argSize() >= 3 && (part.argSize() & 1) == 1) {
        final IAST chain = (IAST) part;
        for (int i = 1; i + 2 < chain.size(); i += 2) {
          addCondition(F.binaryAST2(chain.get(i + 1), chain.get(i), chain.get(i + 2)));
        }
      } else if (isOrder(part.head())) {
        final IAST chain = (IAST) part;
        for (int i = 1; i + 1 < chain.size(); i++) {
          addCondition(F.binaryAST2(chain.head(), chain.get(i), chain.get(i + 1)));
        }
      } else if (part.isAST(S.Unequal, 3)) {
        conditions.add(part);
      } else {
        return false;
      }
    }
    return true;
  }

  /** Whether the equation is <code>Re(x)==c</code> or <code>Im(x)==c</code>. */
  private boolean isPartEquation(IExpr e) {
    return e.isEqual() && (e.first().isAST(S.Re, 2) || e.first().isAST(S.Im, 2))
        && e.first().first().equals(x) && e.second().isFree(x);
  }

  private boolean isPeriodic(IExpr e) {
    return isExponential(e) || isCircularEquation(e);
  }

  private boolean isExponential(IExpr e) {
    return !e.isFree(p -> p.isPower() && p.base().isFree(x) && !p.exponent().isFree(x), false);
  }

  private boolean isCircularEquation(IExpr e) {
    return !e.isFree(f -> f.isAST1() && !f.isFree(x)
        && (isCircular(f) || f.isAST(S.Sinh, 2) || f.isAST(S.Cosh, 2) || f.isAST(S.Tanh, 2)
            || f.isAST(S.Coth, 2) || f.isAST(S.Sech, 2) || f.isAST(S.Csch, 2)),
        false);
  }

  private void addCondition(IExpr relation) {
    conditions.add(relation);
    // what is compared is real
    real |= isOrder(relation.head()) && (relation.first().equals(x) || relation.second().equals(x));
  }

  private static boolean isOrder(IExpr head) {
    return head == S.Less || head == S.LessEqual || head == S.Greater || head == S.GreaterEqual;
  }

  private static boolean isCircular(IExpr e) {
    return e.isAST1() && (e.isSin() || e.isCos() || e.isTan() || e.isAST(S.Cot, 2)
        || e.isAST(S.Sec, 2) || e.isAST(S.Csc, 2));
  }

  private static IExpr or(List<IExpr> alternatives) {
    if (alternatives.isEmpty()) {
      return S.False;
    }
    if (alternatives.size() == 1) {
      return alternatives.get(0);
    }
    final IASTAppendable or = F.ast(S.Or, alternatives.size());
    or.appendAll(alternatives);
    return or;
  }

  // ---- circular functions of an argument which isn't linear

  private @AllowNIL IExpr composite() {
    if (!real) {
      return F.NIL;
    }
    final IExpr[] argument = new IExpr[] {F.NIL};
    final boolean single = equation.isFree(e -> {
      final IExpr u = argumentOf(e);
      if (u.isPresent()) {
        if (argument[0].isNIL()) {
          argument[0] = u;
        }
        return !argument[0].equals(u);
      }
      return false;
    }, false);
    if (!single || argument[0].isNIL() || argument[0].linear(x) != null
        || !argument[0].isFree(e -> isCircular(e) || e.isComplex(), false)) {
      return F.NIL;
    }
    final IExpr members = compositeMembers(argument[0]);
    return members.isPresent() ? members : compositeFamilies(argument[0]);
  }

  /**
   * The argument <code>u</code> of a circular function or of <code>E^(I*u)</code>, or
   * {@link F#NIL}.
   */
  private @AllowNIL IExpr argumentOf(IExpr e) {
    if (e.isFree(x)) {
      return F.NIL;
    }
    if (isCircular(e)) {
      return e.first();
    }
    if (e.isExp() && !e.exponent().isFree(z -> z.isComplex(), false)) {
      return engine.evaluate(F.Expand(F.Times(F.CNI, e.exponent())));
    }
    return F.NIL;
  }

  /** The equation for the common argument <code>u</code> of its circular functions. */
  private @AllowNIL IExpr equationOfArgument(IExpr u) {
    final IExpr inArgument = F.subst(equation, e -> argumentOf(e).isNIL() ? F.NIL
        : isCircular(e) ? F.unaryAST1(e.head(), u) : F.Exp(F.Times(F.CI, u)));
    return inArgument.isFree(x) ? inArgument : F.NIL;
  }

  private IExpr withConditions(IExpr first) {
    final IASTAppendable statement = F.ast(S.And, conditions.size() + 1);
    statement.append(first);
    statement.appendAll(conditions);
    return statement.oneIdentity1();
  }

  /** The solutions if the argument has a bounded range. */
  private @AllowNIL IExpr compositeMembers(IExpr argument) {
    final IExpr interval = interval();
    if (interval.isNIL()) {
      return F.NIL;
    }
    final IExpr range = engine.evalQuiet(F.subst(argument, x, interval));
    if (!range.isInterval() || range.argSize() != 1 || !range.first().isList2()
        || !range.first().first().isRealResult() || !range.first().second().isRealResult()) {
      return F.NIL;
    }
    final IExpr u = F.Dummy(EvalEngine.uniqueName("u$"));
    final IExpr inArgument = equationOfArgument(u);
    if (inArgument.isNIL()) {
      return F.NIL;
    }
    final IExpr arguments = reduceArgument(F.And(inArgument,
        F.LessEqual(range.first().first(), u), F.LessEqual(u, range.first().second())), u);
    final IAST values = pointsOf(arguments, u);
    if (values.isNIL() || values.argSize() > MAX_MEMBERS) {
      return F.NIL;
    }
    final List<IExpr> points = new ArrayList<IExpr>();
    for (IExpr value : values) {
      TimeLimits.check();
      final IAST roots =
          pointsOf(quietReduce(withConditions(F.Equal(argument, value)), x), x);
      if (roots.isNIL()) {
        return F.NIL;
      }
      roots.forEach(root -> {
        if (!points.contains(root)) {
          points.add(root);
        }
      });
    }
    return sorted(points);
  }

  /**
   * Infinitely many solutions: <code>argument==u</code> is solved for a parameter <code>u</code>,
   * and the conditions on <code>u</code> bound the integers of the families
   * <code>u==a+b*C(1)</code>.
   */
  private @AllowNIL IExpr compositeFamilies(IExpr argument) {
    final IExpr u = F.Dummy(EvalEngine.uniqueName("u$"));
    final IExpr inArgument = equationOfArgument(u);
    if (inArgument.isNIL()) {
      return F.NIL;
    }
    final List<IExpr[]> values =
        solutionsOf(reduceArgument(inArgument, u), u);
    if (values == null) {
      return F.NIL;
    }
    if (values.isEmpty()) {
      return S.False;
    }
    IExpr function = argument;
    if (argument.isTimes()) {
      // 2*Pi*E^x==a+b*C(1) is solved as E^x==(a+b*C(1))/(2*Pi)
      final IExpr factor = ((IAST) argument).filter(e -> e.isFree(x))[0].oneIdentity1();
      if (!factor.isOne() && factor.isRealResult()) {
        function = engine.evaluate(F.Divide(argument, factor));
        for (IExpr[] value : values) {
          value[0] = engine.evaluate(F.Expand(F.Divide(value[0], factor)));
        }
      }
    }
    final IExpr inverse =
        alternatives(quietReduce(withConditions(F.Equal(function, u)), x));
    if (inverse.isNIL()) {
      return F.NIL;
    }
    final List<IExpr> points = new ArrayList<IExpr>();
    for (IExpr alternative : inverse.isOr() ? (IAST) inverse : F.Or(inverse)) {
      final List<IExpr> limits = new ArrayList<IExpr>();
      final IASTAppendable ofVariable = F.ast(S.And, 2);
      IExpr roots = F.NIL;
      for (IExpr part : alternative.isAnd() ? (IAST) alternative : F.And(alternative)) {
        if (isSolved(part) && roots.isNIL()) {
          roots = part;
        } else if (part.isFree(u)) {
          ofVariable.append(part);
        } else if (!addLimits(part, u, limits)) {
          return F.NIL;
        }
      }
      if (roots.isNIL()) {
        return F.NIL;
      }
      final IAST equations = roots.isOr() ? (IAST) roots : F.Or(roots);
      if (ofVariable.isAST0()) {
        if (!addFamilies(values, u, limits, equations, points)) {
          return F.NIL;
        }
        continue;
      }
      for (IExpr root : equations) {
        // the condition x>0 with x==Log(u) is u>1
        final IASTAppendable statement = F.ast(S.And, limits.size() + 1);
        statement.appendAll(limits);
        statement.append(F.subst(ofVariable, x, root.second()));
        final IExpr ofArgument = quietReduce(statement.oneIdentity1(), u);
        if (ofArgument.isNIL()) {
          return F.NIL;
        }
        if (ofArgument.isFalse()) {
          continue;
        }
        final List<IExpr> rootLimits = new ArrayList<IExpr>();
        for (IExpr part : ofArgument.isAnd() ? (IAST) ofArgument : F.And(ofArgument)) {
          if (!addLimits(part, u, rootLimits)) {
            return F.NIL;
          }
        }
        if (!addFamilies(values, u, rootLimits, F.Or(root), points)) {
          return F.NIL;
        }
      }
    }
    return result(points);
  }

  /** Whether the expression is <code>x==a</code> or <code>x==a||x==b||...</code>. */
  private boolean isSolved(IExpr e) {
    return (e.isOr() ? (IAST) e : F.Or(e)).forAll(p -> p.isEqual() && p.argSize() == 2
        && p.first().equals(x) && p.second().isFree(x));
  }

  /** Distribute a condition over the alternatives inside of a conjunction. */
  private @AllowNIL IExpr alternatives(IExpr reduced) {
    if (reduced.isPresent() && (reduced.isOr() ? (IAST) reduced : F.Or(reduced)).exists(
        a -> a.isAnd() && ((IAST) a).exists(part -> part.isOr() && !isSolved(part)))) {
      return engine.evalQuiet(F.unaryAST1(S.LogicalExpand, reduced));
    }
    return reduced;
  }

  private boolean addFamilies(List<IExpr[]> values, IExpr u, List<IExpr> limits, IAST roots,
      List<IExpr> points) {
    for (IExpr[] value : values) {
      if (!addFamily(value[0], value[1], u, limits, roots, points)) {
        return false;
      }
    }
    return true;
  }

  /** Split a condition of the parameter <code>u</code> into relations of two sides. */
  private static boolean addLimits(IExpr condition, IExpr u, List<IExpr> limits) {
    if (condition.isTrue()) {
      return true;
    }
    if (condition.isAST(S.Inequality) && (condition.argSize() & 1) == 1) {
      final IAST chain = (IAST) condition;
      for (int i = 1; i + 2 < chain.size(); i += 2) {
        if (!addLimits(F.binaryAST2(chain.get(i + 1), chain.get(i), chain.get(i + 2)), u,
            limits)) {
          return false;
        }
      }
      return true;
    }
    if (!isOrder(condition.head()) && !condition.isEqual() && !condition.isAST(S.Unequal, 3)) {
      return false;
    }
    final IAST chain = (IAST) condition;
    for (int i = 1; i + 1 < chain.size(); i++) {
      final IExpr left = chain.get(i);
      final IExpr right = chain.get(i + 1);
      if (!(left.equals(u) && right.isRealResult()) && !(right.equals(u) && left.isRealResult())) {
        return false;
      }
      limits.add(F.binaryAST2(chain.head(), left, right));
    }
    return true;
  }

  /**
   * Add the solutions <code>x==f(u)</code> of <code>roots</code> for the members of the family
   * <code>u==value</code> which satisfy the <code>limits</code>.
   */
  private boolean addFamily(IExpr value, IExpr k, IExpr u, List<IExpr> limits, IAST roots,
      List<IExpr> points) {
    if (k.isNIL() || value.isFree(k)) {
      return addPoints(value, u, limits, roots, points);
    }
    final IExpr[] linear = engine.evaluate(F.Expand(value)).linear(k);
    if (linear == null || !linear[0].isRealResult() || !linear[1].isRealResult()) {
      return false;
    }
    final double a = linear[0].evalf();
    final double b = linear[1].evalf();
    if (!Double.isFinite(a) || !Double.isFinite(b) || Math.abs(b) < 1.0e-100) {
      return false;
    }
    // the smallest and the largest integer
    long from = Long.MIN_VALUE;
    long to = Long.MAX_VALUE;
    final List<Long> excluded = new ArrayList<Long>();
    for (IExpr limit : limits) {
      final boolean onRight = limit.second().equals(u);
      final double c = (onRight ? limit.first() : limit.second()).evalf();
      final double quotient = (c - a) / b;
      if (!(Math.abs(quotient) < 1.0e9)) {
        return false;
      }
      final long nearest = Math.round(quotient);
      if (limit.isEqual() || limit.isAST(S.Unequal, 3)) {
        final Boolean isEqual = Math.abs(quotient - nearest) > 1.0e-6 ? Boolean.FALSE
            : decided(F.Equal(limit.first(), limit.second()), u, member(value, k, nearest));
        if (isEqual == null) {
          return false;
        }
        if (limit.isEqual()) {
          if (!isEqual) {
            return true;
          }
          from = Math.max(from, nearest);
          to = Math.min(to, nearest);
        } else if (isEqual) {
          excluded.add(nearest);
        }
        continue;
      }
      final boolean isUpper = onRight != (limit.head() == S.Less || limit.head() == S.LessEqual);
      final boolean increasing = isUpper != b > 0;
      // the first integer in this direction which satisfies the limit
      long first = increasing ? nearest - 2 : nearest + 2;
      for (int i = 0;; i++) {
        final Boolean satisfied = decided(limit, u, member(value, k, first));
        if (satisfied == null || i == 5) {
          return false;
        }
        if (satisfied) {
          break;
        }
        first += increasing ? 1 : -1;
      }
      if (increasing) {
        from = Math.max(from, first);
      } else {
        to = Math.min(to, first);
      }
    }
    while (excluded.contains(from)) {
      from++;
    }
    while (excluded.contains(to)) {
      to--;
    }
    if (from > to) {
      return true;
    }
    final boolean hasFirst = from != Long.MIN_VALUE;
    final boolean hasLast = to != Long.MAX_VALUE;
    if (hasFirst && hasLast && to - from <= MAX_MEMBERS) {
      for (long i = from; i <= to; i++) {
        TimeLimits.check();
        if (!excluded.contains(i)
            && !addPoints(member(value, k, i), u, new ArrayList<IExpr>(), roots, points)) {
          return false;
        }
      }
      return true;
    }
    final IASTAppendable condition = F.ast(S.And, 4);
    condition.append(F.Element(k, S.Integers));
    if (hasFirst) {
      condition.append(F.GreaterEqual(k, F.ZZ(from)));
    }
    if (hasLast) {
      condition.append(F.LessEqual(k, F.ZZ(to)));
    }
    for (long i : excluded) {
      if (i > from && i < to) {
        condition.append(F.Unequal(k, F.ZZ(i)));
      }
    }
    for (IExpr root : roots) {
      addUnbounded(condition, engine.evalQuiet(F.subst(root.second(), u, value)));
    }
    return true;
  }

  /** Add the solutions for one value of <code>u</code> if it satisfies the <code>limits</code>. */
  private boolean addPoints(IExpr value, IExpr u, List<IExpr> limits, IAST roots,
      List<IExpr> points) {
    for (IExpr limit : limits) {
      final Boolean satisfied = decided(limit, u, value);
      if (satisfied == null) {
        return false;
      }
      if (!satisfied) {
        return true;
      }
    }
    for (IExpr root : roots) {
      final IExpr point = engine.evalQuiet(F.subst(root.second(), u, value));
      if (!point.isNumericFunction(true)) {
        return false;
      }
      if (!points.contains(point)) {
        points.add(point);
      }
    }
    return true;
  }

  private IExpr member(IExpr value, IExpr k, long i) {
    return engine.evalQuiet(F.subst(value, k, F.ZZ(i)));
  }

  /** Whether the relation holds for the value, or <code>null</code> if that isn't decided. */
  private Boolean decided(IExpr relation, IExpr variable, IExpr value) {
    final IExpr decided = engine.evalQuiet(F.subst(relation, variable, value));
    return decided.isTrue() ? Boolean.TRUE : decided.isFalse() ? Boolean.FALSE : null;
  }

  private void addUnbounded(IExpr condition, IExpr value) {
    final List<IExpr> values =
        unbounded.computeIfAbsent(condition, c -> new ArrayList<IExpr>());
    if (!values.contains(value)) {
      values.add(value);
    }
  }

  /** The single solutions and the infinite families. */
  private @AllowNIL IExpr result(List<IExpr> points) {
    if (!parametric.isEmpty()) {
      return parametricResult(points);
    }
    final IExpr single = sorted(points);
    if (unbounded.isEmpty()) {
      return single;
    }
    final List<IExpr> alternatives = new ArrayList<IExpr>();
    if (!single.isFalse()) {
      alternatives.add(single);
    }
    unbounded.forEach((condition, values) -> {
      final List<IExpr> equations = new ArrayList<IExpr>(values.size());
      values.forEach(value -> equations.add(F.Equal(x, value)));
      final IASTAppendable family = ((IAST) condition).copyAppendable(1);
      family.append(or(equations));
      alternatives.add(family);
    });
    return or(alternatives);
  }

  /** Each value with the conditions of the parameters for it. */
  private @AllowNIL IExpr parametricResult(List<IExpr> points) {
    final List<IExpr> alternatives = new ArrayList<IExpr>();
    for (IExpr point : points) {
      final IExpr alternative = withParameters(F.headAST0(S.And), point);
      if (alternative.isNIL()) {
        return F.NIL;
      }
      alternatives.add(alternative);
    }
    for (Map.Entry<IExpr, List<IExpr>> family : unbounded.entrySet()) {
      for (IExpr value : family.getValue()) {
        final IExpr alternative = withParameters((IAST) family.getKey(), value);
        if (alternative.isNIL()) {
          return F.NIL;
        }
        alternatives.add(alternative);
      }
    }
    alternatives.removeIf(IExpr::isFalse);
    return or(alternatives);
  }

  private @AllowNIL IExpr withParameters(IAST family, IExpr value) {
    final IASTAppendable conjunction = F.ast(S.And, family.argSize() + parametric.size() + 1);
    conjunction.appendArgs(family);
    final IExpr k = family.argSize() > 0 ? family.first().first() : F.NIL;
    final IExpr real = partOfFamily(value, k, S.Re);
    final IExpr imaginary = partOfFamily(value, k, S.Im);
    for (IExpr condition : parametric) {
      final IExpr parts = F.subst(condition,
          f -> f.equals(F.Re(x)) ? real
              : f.equals(F.Im(x)) ? imaginary
                  : f.equals(F.Abs(x)) ? absoluteValue(real, imaginary) : F.NIL);
      IExpr relation = engine.evalQuiet(F.subst(parts, x, value));
      if (relation.argSize() == 2 && relation.first().isNumericFunction(true)
          && !relation.second().isNumericFunction(true)
          && isOrder(relation.head())) {
        // 0<a is a>0
        relation =
            F.binaryAST2(reversed(relation.head()), relation.second(), relation.first());
      }
      if (relation.isFalse()) {
        return S.False;
      }
      if (!relation.isFree(f -> f.isAST(S.Re, 2) || f.isAST(S.Im, 2)
          || f.isAST(S.Abs, 2) && !(k.isPresent() && f.first().equals(k)) || f.isAST(S.Arg, 2),
          true)) {
        return F.NIL;
      }
      conjunction.append(k.isPresent() ? solvedForInteger(relation, k) : relation);
    }
    conjunction.append(F.Equal(x, value));
    return engine.evaluate(conjunction);
  }

  private static IExpr absoluteValue(IExpr real, IExpr imaginary) {
    return imaginary.isZero() ? F.Abs(real)
        : real.isZero() ? F.Abs(imaginary) : F.Sqrt(F.Plus(F.Sqr(real), F.Sqr(imaginary)));
  }

  /** <code>Re</code> or <code>Im</code> of <code>a+b*k</code> for an integer <code>k</code>. */
  private IExpr partOfFamily(IExpr value, IExpr k, IExpr part) {
    final IExpr[] linear =
        k.isPresent() ? engine.evaluate(F.Expand(value)).linear(k) : null;
    return engine.evaluate(linear == null ? F.unaryAST1(part, value)
        : F.Plus(F.unaryAST1(part, linear[0]), F.Times(F.unaryAST1(part, linear[1]), k)));
  }

  /** <code>k&gt;a/(2*Pi)</code> for <code>2*Pi*k&gt;a</code>. */
  private IExpr solvedForInteger(IExpr relation, IExpr k) {
    if (relation.argSize() != 2 || !isOrder(relation.head())) {
      return relation;
    }
    final IExpr difference = engine.evaluate(F.Expand(F.Subtract(relation.first(), relation.second())));
    final IExpr[] linear = difference.linear(k);
    if (linear == null || !linear[1].isRealResult() || linear[1].isZero()) {
      return relation;
    }
    final IExpr head = relation.head();
    final boolean flipped = linear[1].isNegativeResult();
    return engine.evaluate(F.binaryAST2(flipped ? reversed(head) : head, k,
        F.Together(F.Divide(F.Negate(linear[0]), linear[1]))));
  }

  /** The order relation with exchanged sides. */
  private static IExpr reversed(IExpr head) {
    return head == S.Less ? S.Greater
        : head == S.Greater ? S.Less : head == S.LessEqual ? S.GreaterEqual : S.LessEqual;
  }

  private IExpr quietReduce(IExpr statement, IExpr variable) {
    return TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.ternaryAST3(S.Reduce, statement, variable, S.Reals)),
        EQUATION_MILLIS);
  }

  /**
   * Reduce a statement about the argument <code>u</code>. It is solved for the variable itself:
   * the roots of a polynomial in a new symbol would be numeric.
   */
  private IExpr reduceArgument(IExpr statement, IExpr u) {
    final IExpr inVariable = F.subst(statement, u, x);
    return F.subst(statement.isFree(z -> z.isComplex(), false) || !statement.isEqual()
        ? quietReduce(inVariable, x)
        : reduceComplex(inVariable, x), x, u);
  }

  private IExpr reduceComplex(IExpr statement, IExpr variable) {
    return TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.binaryAST2(S.Reduce, statement, variable)), EQUATION_MILLIS);
  }

  /** The closed interval of the variable, or {@link F#NIL} without any bound. */
  private @AllowNIL IExpr interval() {
    IExpr lower = F.CNInfinity;
    IExpr upper = F.CInfinity;
    for (IExpr condition : conditions) {
      if (!isOrder(condition.head())) {
        continue;
      }
      final boolean onRight = condition.second().equals(x);
      final IExpr bound = onRight ? condition.first() : condition.second();
      if (!(onRight || condition.first().equals(x)) || !bound.isRealResult()) {
        continue;
      }
      final boolean isLower =
          onRight == (condition.head() == S.Less || condition.head() == S.LessEqual);
      if (isLower) {
        lower = engine.evaluate(F.Max(lower, bound));
      } else {
        upper = engine.evaluate(F.Min(upper, bound));
      }
    }
    return lower.isNegativeInfinity() && upper.isInfinity() ? F.NIL
        : F.unaryAST1(S.Interval, F.List(lower, upper));
  }

  // ---- families of a linear function of an integer

  private @AllowNIL IExpr families() {
    final boolean exponential = isExponential(equation);
    final boolean circular = isCircularEquation(equation);
    final boolean parts = conditions.stream().anyMatch(c -> !c.isFree(
        e -> e.isAST(S.Re, 2) || e.isAST(S.Im, 2) || e.isAST(S.Abs, 2), false));
    final boolean complexExponent = !equation.isFree(
        e -> e.isPower() && e.base().isFree(x) && !e.exponent().isFree(x)
            && !e.exponent().isFree(z -> z.isComplex(), false),
        false);
    if (!(exponential || circular)) {
      return F.NIL;
    }
    // the values of E^(x/2) at the solutions of E^x==1 repeat
    final boolean periodicConditions =
        !conditions.isEmpty() && conditions.stream().allMatch(c -> isPeriodic(c));
    final boolean complex =
        parts || complexExponent || !real && (periodicConditions || !parametric.isEmpty());
    if (!complex) {
      final IExpr interval = interval();
      final boolean product = equation.first().isTimes() && equation.second().isZero();
      if (!real || interval.isNIL() || !product && conditions.stream().noneMatch(c -> c.isEqual())
          && !interval.first().first().isNegativeInfinity()
          && !interval.first().second().isInfinity()) {
        // the real solutions are found without the families
        return F.NIL;
      }
    }
    final List<IExpr[]> values = solutionsOf(complex //
        ? reduceComplex(equation, x)
        : quietReduce(equation, x), x);
    if (values == null) {
      return F.NIL;
    }
    final List<IExpr> points = new ArrayList<IExpr>();
    for (IExpr[] value : values) {
      if (!addMembers(value[0], value[1], points)) {
        return F.NIL;
      }
    }
    return result(points);
  }

  /**
   * The solutions of a reduced equation.
   *
   * @return pairs of the value and its integer <code>C(1)</code>, which is {@link F#NIL} for a
   *         single value; <code>null</code> if the reduced equation has another form
   */
  private static List<IExpr[]> solutionsOf(IExpr reduced, IExpr variable) {
    if (reduced.isNIL()) {
      return null;
    }
    final List<IExpr[]> values = new ArrayList<IExpr[]>();
    if (reduced.isFalse()) {
      return values;
    }
    for (IExpr alternative : reduced.isOr() ? (IAST) reduced : F.Or(reduced)) {
      final IAST conjunction =
          alternative.isAnd() ? (IAST) alternative : F.unaryAST1(S.And, alternative);
      IExpr k = F.NIL;
      IExpr solutions = F.NIL;
      for (IExpr part : conjunction) {
        if (part.isAST(S.Element, 3) && part.second() == S.Integers && k.isNIL()) {
          k = part.first();
        } else if ((part.isEqual() || part.isOr()) && solutions.isNIL()) {
          solutions = part;
        } else {
          return null;
        }
      }
      if (solutions.isNIL()) {
        return null;
      }
      for (IExpr solution : solutions.isOr() ? (IAST) solutions : F.Or(solutions)) {
        if (!solution.isEqual() || !solution.first().equals(variable)
            || !solution.second().isFree(variable)) {
          return null;
        }
        values.add(new IExpr[] {solution.second(), k});
      }
    }
    return values;
  }

  /** Add the members of the family <code>value</code> which satisfy the conditions. */
  private boolean addMembers(IExpr value, IExpr k, List<IExpr> points) {
    if (k.isNIL() || value.isFree(k)) {
      final Boolean member = isMember(value);
      if (member != null && member && !points.contains(value)) {
        points.add(value);
      }
      return member != null;
    }
    final IExpr[] linear = engine.evaluate(F.Expand(value)).linear(k);
    if (linear == null || !linear[0].isNumericFunction(true) || !linear[1].isNumericFunction(true)) {
      return false;
    }
    final Complex a = linear[0].evalfc();
    final Complex b = linear[1].evalfc();
    if (!a.isFinite() || !b.isFinite() || b.norm() < 1.0e-100) {
      return false;
    }
    // the range of the integer
    final double[] range = {Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY};
    if (real) {
      if (Math.abs(b.getImaginary()) > 1.0e-14 * b.norm()) {
        final double root = -a.getImaginary() / b.getImaginary();
        range[0] = root;
        range[1] = root;
      } else if (Math.abs(a.getImaginary()) > 1.0e-10 * Math.max(1.0, a.norm())) {
        return true;
      }
    }
    final List<IExpr> others = new ArrayList<IExpr>();
    for (IExpr condition : conditions) {
      if (!bound(condition, a, b, range)) {
        others.add(condition);
      }
    }
    if (range[0] > range[1] + 2.0) {
      return true;
    }
    final double from = Math.floor(range[0]) - 1.0;
    final double to = Math.ceil(range[1]) + 1.0;
    if (Double.isInfinite(from) && Double.isInfinite(to)) {
      return addResidues(value, linear[1], k, others, 0, 0.0);
    }
    if (Double.isInfinite(from) || Double.isInfinite(to)) {
      return Double.isInfinite(to) //
          ? addResidues(value, linear[1], k, others, 1, from)
          : addResidues(value, linear[1], k, others, -1, to);
    }
    if (to - from > MAX_MEMBERS || Math.abs(from) > 1.0e9 || Math.abs(to) > 1.0e9) {
      return false;
    }
    for (long i = (long) from; i <= (long) to; i++) {
      TimeLimits.check();
      final IExpr point = engine.evalQuiet(F.subst(value, k, F.ZZ(i)));
      final Boolean member = isMember(point);
      if (member == null) {
        return false;
      }
      if (member && !points.contains(point)) {
        points.add(point);
      }
    }
    return true;
  }

  /** The largest number of residue classes of the integer. */
  private static final int MAX_RESIDUES = 24;

  /**
   * The members for which the conditions hold, if the conditions depend only on the residue of the
   * integer: <code>E^(x/2)&gt;0</code> holds for <code>x==2*I*Pi*k</code> with an even
   * <code>k</code>.
   *
   * @param step the coefficient of the integer in <code>value</code>
   * @param periodic the conditions which aren't bounds of the integer
   * @param direction <code>1</code> if the integer has the lower bound <code>start</code>,
   *        <code>-1</code> for the upper bound and <code>0</code> without a bound
   */
  private boolean addResidues(IExpr value, IExpr step, IExpr k, List<IExpr> periodic,
      int direction, double start) {
    IInteger period = F.C1;
    for (IExpr condition : periodic) {
      final IInteger p = period(condition, step);
      if (p == null) {
        return false;
      }
      period = period.lcm(p);
      if (period.isGT(F.ZZ(MAX_RESIDUES))) {
        return false;
      }
    }
    final int classes = period.toIntDefault();
    final List<Integer> residues = new ArrayList<Integer>();
    for (int i = 0; i < classes; i++) {
      final Boolean member = isMember(member(value, k, i), periodic);
      if (member == null) {
        return false;
      }
      if (member) {
        residues.add(i);
      }
    }
    if (residues.size() == classes) {
      return addFamily(value, k, direction, start);
    }
    for (int residue : residues) {
      final IExpr family =
          engine.evaluate(F.subst(value, k, F.Plus(F.Times(period, k), F.ZZ(residue))));
      if (!addFamily(family, k, direction, (start - residue) / classes)) {
        return false;
      }
    }
    return true;
  }

  private boolean addFamily(IExpr value, IExpr k, int direction, double start) {
    if (direction != 0) {
      return addHalfFamily(value, k, direction > 0, Math.rint(start) - direction);
    }
    addUnbounded(F.unaryAST1(S.And, F.Element(k, S.Integers)), value);
    return true;
  }

  /**
   * The number of steps after which the values of all functions of the variable repeat, or
   * <code>null</code>.
   */
  private IInteger period(IExpr e, IExpr step) {
    if (e.isFree(x)) {
      return F.C1;
    }
    final IExpr argument;
    if (e.isPower() && e.base().isFree(x) && e.base().isPositiveResult()) {
      argument = F.Times(F.CNI, F.Log(e.base()), e.exponent());
    } else if (isCircular(e)) {
      argument = e.first();
    } else if (e.isAST1() && isCircularEquation(e)) {
      argument = F.Times(F.CI, e.first());
    } else {
      if (!e.isAST() || !e.isFunctionID(ID.Plus, ID.Times, ID.Power, ID.Equal, ID.Unequal, ID.Less,
          ID.LessEqual, ID.Greater, ID.GreaterEqual, ID.Re, ID.Im, ID.Abs)) {
        return null;
      }
      IInteger period = F.C1;
      for (IExpr arg : (IAST) e) {
        final IInteger p = period(arg, step);
        if (p == null) {
          return null;
        }
        period = period.lcm(p);
      }
      return period;
    }
    final IExpr[] linear = engine.evaluate(F.Expand(argument)).linear(x);
    if (linear == null) {
      return null;
    }
    final IExpr turns =
        engine.evaluate(F.Together(F.Divide(F.Times(linear[1], step), F.Times(F.C2, S.Pi))));
    return turns.isRational() ? ((IRational) turns).denominator() : null;
  }

  /** The members from the first one on, or up to the last one, which satisfies the conditions. */
  private boolean addHalfFamily(IExpr value, IExpr k, boolean increasing, double start) {
    if (Math.abs(start) > 1.0e9) {
      return false;
    }
    final int step = increasing ? 1 : -1;
    for (int i = 0; i <= 4; i++) {
      final IExpr first = F.ZZ((long) start + (long) i * step);
      final Boolean member = isMember(engine.evalQuiet(F.subst(value, k, first)));
      if (member == null) {
        return false;
      }
      if (member) {
        addUnbounded(F.And(F.Element(k, S.Integers),
            increasing ? F.GreaterEqual(k, first) : F.LessEqual(k, first)), value);
        return true;
      }
    }
    return false;
  }

  /**
   * Narrow the range of the integer <code>k</code> in <code>a+b*k</code>.
   *
   * @return <code>false</code> if the condition isn't one bound of <code>x, Re(x)</code> or
   *         <code>Im(x)</code>
   */
  private boolean bound(IExpr condition, Complex a, Complex b, double[] range) {
    if (isPartEquation(condition)) {
      final boolean isReal = condition.first().isAST(S.Re, 2);
      final double offset = isReal ? a.getReal() : a.getImaginary();
      final double slope = isReal ? b.getReal() : b.getImaginary();
      if (condition.second().isRealResult() && Math.abs(slope) > 1.0e-14 * b.norm()) {
        final double root = (condition.second().evalf() - offset) / slope;
        range[0] = Math.max(range[0], root);
        range[1] = Math.min(range[1], root);
      }
      return false;
    }
    if (!isOrder(condition.head())) {
      return false;
    }
    final boolean onRight = !condition.second().isFree(x);
    final IExpr quantity = onRight ? condition.second() : condition.first();
    final IExpr other = onRight ? condition.first() : condition.second();
    if (!other.isFree(x) || !other.isRealResult()) {
      return false;
    }
    final double c = other.evalf();
    final boolean isUpper =
        onRight != (condition.head() == S.Less || condition.head() == S.LessEqual);
    final double offset;
    final double slope;
    if (quantity.equals(x) || (quantity.isAST(S.Re, 2) && quantity.first().equals(x))) {
      offset = a.getReal();
      slope = b.getReal();
    } else if (quantity.isAST(S.Im, 2) && quantity.first().equals(x)) {
      offset = a.getImaginary();
      slope = b.getImaginary();
    } else {
      if (isUpper && quantity.isAST(S.Abs, 2)) {
        final IExpr z = quantity.first();
        final double size = z.equals(x) ? b.norm()
            : z.isAST(S.Re, 2) && z.first().equals(x) ? Math.abs(b.getReal())
                : z.isAST(S.Im, 2) && z.first().equals(x) ? Math.abs(b.getImaginary()) : 0.0;
        if (size > 1.0e-14 * b.norm()) {
          final double radius = (Math.abs(c) + a.norm()) / size;
          range[0] = Math.max(range[0], -radius);
          range[1] = Math.min(range[1], radius);
        }
      }
      return false;
    }
    if (Math.abs(slope) <= 1.0e-14 * b.norm()) {
      return false;
    }
    final double k = (c - offset) / slope;
    if (isUpper == slope > 0) {
      range[1] = Math.min(range[1], k);
    } else {
      range[0] = Math.max(range[0], k);
    }
    return true;
  }

  /** Whether the number satisfies all conditions, or <code>null</code> if that isn't decided. */
  private Boolean isMember(IExpr value) {
    return isMember(value, conditions);
  }

  private Boolean isMember(IExpr value, List<IExpr> conditions) {
    if (!value.isNumericFunction(true)) {
      return null;
    }
    if (real && !value.isRealResult()) {
      final IExpr imaginary = engine.evalQuiet(F.Im(value));
      if (!imaginary.isZero() && !engine.evalQuiet(F.PossibleZeroQ(imaginary)).isTrue()) {
        return Boolean.FALSE;
      }
    }
    for (IExpr condition : conditions) {
      final IExpr decided = engine.evalQuiet(F.subst(condition, x, value));
      if (decided.isFalse()) {
        return Boolean.FALSE;
      }
      if (!decided.isTrue()) {
        return null;
      }
    }
    return Boolean.TRUE;
  }

  private IExpr sorted(List<IExpr> points) {
    points.sort((p, q) -> {
      final Complex a = p.evalfc();
      final Complex b = q.evalfc();
      final double difference = a.getReal() - b.getReal();
      return Math.abs(difference) > 1.0e-12 * Math.max(1.0, Math.abs(a.getReal()))
          ? Double.compare(difference, 0.0)
          : Double.compare(a.getImaginary(), b.getImaginary());
    });
    final List<IExpr> equations = new ArrayList<IExpr>(points.size());
    points.forEach(p -> equations.add(F.Equal(x, p)));
    return or(equations);
  }
}
