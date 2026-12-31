package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.hipparchus.fraction.BigFraction;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.builtin.LinearAlgebra;
import org.matheclipse.core.builtin.MinMaxFunctions;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.RationalSimplex;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.util.DataPrecision;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.optimization.ILinearOptimizer;
import org.matheclipse.core.optimization.LinearExtremum;
import org.matheclipse.core.optimization.OptimizationMethod;
import org.matheclipse.core.optimization.OptimizationVariables;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing;
import org.matheclipse.core.polynomials.longexponent.ExprRingFactory;

/**
 *
 *
 * <pre>
 * <code>Maximize(unary-function, variable)
 * </code>
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * returns the maximum of the unary function for the given <code>variable</code>.
 *
 * </p>
 *
 * <p>
 * See
 *
 * <ul>
 * <li><a href="https://en.wikipedia.org/wiki/Derivative_test">Wikipedia - Derivative test</a>
 * </ul>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * <code>&gt;&gt; Maximize(-x^4-7*x^3+2*x^2 - 42,x)
 * {-42-7*(-21/8-Sqrt(505)/8)^3+2*(21/8+Sqrt(505)/8)^2-(21/8+Sqrt(505)/8)^4,{x-&gt;-21/8-Sqrt(505)/8}}
 * </code>
 * </pre>
 *
 * <p>
 * Print a message if no maximum can be found
 *
 * <pre>
 * <code>&gt;&gt; Maximize(x^4+7*x^3-2*x^2 + 42, x)
 * {Infinity,{x-&gt;-Infinity}}
 * </code>
 * </pre>
 *
 * <h3>Related terms</h3>
 *
 * <p>
 * <a href="Minimize.md">Minimize</a>
 */
public class Maximize extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    return optimum(ast, true, S.NMaximize, problem -> evaluateExact(problem, engine), engine);
  }

  /**
   * The evaluation which <code>Maximize</code> and <code>Minimize</code> have in common.
   *
   * @param numeric the function for a numerical search, if there is no exact solution
   * @param exact the exact method
   */
  static @AllowNIL IExpr optimum(final IAST ast, final boolean isMax, final ISymbol numeric,
      final Function<IAST, IExpr> exact, final EvalEngine engine) {
    if (ast.isAST2() && ast.arg2().isAST(S.Element, 3)) {
      return optimum(inRegion(ast), isMax, numeric, exact, engine);
    }
    if (OptimizationVariables.isInvalid(ast.topHead(), ast.arg2(), false, engine)
        || ast.arg1().isEmptyList()) {
      return F.NIL;
    }
    final IExpr optimum = OptimizationVariables.optimizeWithSymbols(ast,
        problem -> optimum(problem, isMax, numeric, exact, engine));
    if (optimum.isPresent()) {
      return optimum == ast ? F.NIL : optimum;
    }
    final IAST plain = withoutMethod(ast, isMax, engine);
    if (plain.isPresent()) {
      return plain.isList() ? plain : optimum(plain, isMax, numeric, exact, engine);
    }
    return withNumericFallback(ast, numeric, engine, () -> exact.apply(ast));
  }

  /**
   * The problem <code>{f, cons}</code> with the variables given as
   * <code>Element(vars, region)</code>: the variables are <code>vars</code> and the
   * <code>region</code> is one more constraint.
   */
  private static IAST inRegion(final IAST ast) {
    final IExpr element = ast.arg2();
    final IExpr variables = element.first();
    final IExpr region = element.second();
    final IExpr condition = region == S.Integers || region == S.Reals ? element
        : F.binaryAST2(S.RegionMember, region, variables.makeList());
    final IASTAppendable problem = F.ListAlloc(4);
    if (ast.arg1().isList()) {
      problem.appendArgs((IAST) ast.arg1());
    } else {
      problem.append(ast.arg1());
    }
    problem.append(EvalEngine.get().evaluate(condition));
    return F.binaryAST2(ast.head(), problem, variables);
  }

  /**
   * <code>Maximize(f, vars, [dom], Method -&gt; m)</code> and the same for <code>Minimize</code>:
   * the OR-Tools solution of a linear problem if <code>m</code> is <code>"ORTools"</code>.
   *
   * @return {@link F#NIL} if there is no trailing <code>Method</code> rule; the result list if
   *         OR-Tools solved the problem; else the call without the rule, which the caller
   *         evaluates with its own methods
   */
  static IAST withoutMethod(IAST ast, boolean isMax, EvalEngine engine) {
    IExpr method = OptimizationMethod.trailingMethod(ast, 2);
    if (method.isNIL()) {
      return F.NIL;
    }
    IAST plain = ast.removeAtClone(ast.argSize());
    if (OptimizationMethod.useORTools(ast.topHead(), method, ILinearOptimizer.isAvailable(),
        engine)) {
      IExpr result = orToolsExtremum(plain, isMax, engine);
      if (result.isList()) {
        return (IAST) result;
      }
    }
    return plain;
  }

  /** The extremum of a linear problem <code>Maximize({f, cons...}, vars, [dom])</code>. */
  private static IExpr orToolsExtremum(IAST ast, boolean isMax, EvalEngine engine) {
    boolean allInteger = ast.isAST3() && ast.arg3() == S.Integers;
    if (ast.isAST3() && !allInteger && ast.arg3() != S.Reals) {
      return F.NIL;
    }
    IExpr function = ast.arg1();
    IExpr objective = function;
    IExpr constraints = S.True;
    if (function.isList()) {
      if (function.argSize() < 1) {
        return F.NIL;
      }
      objective = function.first();
      constraints = ((IAST) function).rest();
    }
    return LinearExtremum.extremum(ast.topHead(), objective, constraints, ast.arg2().makeList(),
        allInteger, isMax, false, engine);
  }

  private IExpr evaluateExact(final IAST ast, EvalEngine engine) {
    IExpr integerLinear = integerLinearExtremum(ast.topHead(), ast, true, engine);
    if (integerLinear.isPresent()) {
      return integerLinear;
    }
    IExpr plain = plainForm(ast, true, engine);
    if (plain.isPresent()) {
      return plain;
    }
    IExpr function = ast.arg1();
    IExpr x = ast.arg2();
    ISymbol head = ast.topHead();
    if (ast.isAST3()) {
      IExpr domain = ast.arg3();
      if (domain == S.Integers) {
        return integerExtremum(head, function, x, true, engine);
      }
      if (domain != S.Reals) {
        // only the Reals and Integers domains are supported
        return F.NIL;
      }
      // domain == Reals: continue with the real-valued logic below
    }
    if (x.isList()) {
      if (x.isList1()) {
        x = x.first();
      } else {
        IExpr result = multivariateExtremum(head, function, (IAST) x, true, engine);
        if (result.isPresent()) {
          return result;
        }
        // `1` currently not supported in `2`.
        return Errors.printMessage(S.Maximize, "unsupported",
            F.List("Multiple variables", "Maximize"), engine);
      }
    }
    if (x.isSymbol() || (x.isAST() && !x.isList())) {
      IExpr quadratic = parametricQuadraticExtremum(function, x, true, engine);
      if (quadratic.isPresent()) {
        return quadratic;
      }
      if (function.isList2()) {
        // single variable with a constraint: optimize over the feasible real interval
        IExpr result = univariateConstrainedExtremum(head, function.first(), function.second(), x,
            true, engine);
        // a constrained problem which isn't decided stays unevaluated; the unconstrained method
        // cannot read the {objective, constraint} list
        return result;
      }
      return maximize(head, function, x, engine);
    }

    return F.NIL;
  }

  /**
   * The extremum of a quadratic in <code>x</code> with parameters in its coefficients:
   * <code>a*x^2+b*x+c</code> has its extremum <code>c-b^2/(4*a)</code> at <code>x==-b/(2*a)</code>,
   * if <code>a</code> has the sign which bounds the quadratic. Without a constraint that sign must
   * be known from the number <code>a</code>. A constraint on the parameters must imply it, and the
   * result then holds under the constraint only: the value and the point are {@link S#Piecewise}
   * expressions which give the unbounded value and {@link S#Indeterminate} everywhere else.
   *
   * @param function the objective or <code>{objective, constraint}</code>
   * @param x the variable
   * @param isMax <code>true</code> for a maximum, <code>false</code> for a minimum
   * @return <code>{value, {x -> point}}</code> or {@link F#NIL} if the problem isn't of this kind
   */
  static IExpr parametricQuadraticExtremum(IExpr function, IExpr x, boolean isMax,
      EvalEngine engine) {
    if ((function.isList() && !function.isList2()) || engine.getOptimizeExpressionDepth() != 0) {
      // an optimizer which runs inside of a decision procedure keeps to its case distinction
      return F.NIL;
    }
    final IExpr objective = function.isList2() ? function.first() : function;
    final IExpr constraint = function.isList2() ? function.second() : S.True;
    if (!x.isSymbol() || !constraint.isFree(x) || objective.isFree(x)
        || !objective.isPolynomial(F.list(x)) || objective.has(v -> v.isInexactNumber(), false)
        || !objective.has(v -> v.isSymbol() && !v.equals(x) && !v.isConstantAttribute(), false)) {
      return F.NIL;
    }
    IExpr coefficients = engine.evalQuiet(F.CoefficientList(objective, x));
    if (!coefficients.isList() || coefficients.argSize() != 3) {
      return F.NIL;
    }
    final IExpr c = coefficients.first();
    final IExpr b = coefficients.second();
    final IExpr a = ((IAST) coefficients).arg3();
    IExpr bounding = isMax ? F.Less(a, F.C0) : F.Greater(a, F.C0);
    if (!engine.evalTrue(constraint.isTrue() ? bounding : F.Simplify(bounding, constraint))) {
      return F.NIL;
    }
    IExpr value =
        engine.evaluate(F.Together(F.Subtract(c, F.Divide(F.Sqr(b), F.Times(F.C4, a)))));
    IExpr point = engine.evaluate(F.Together(F.Divide(F.Negate(b), F.Times(F.C2, a))));
    if (constraint.isTrue()) {
      return F.list(value, F.list(F.Rule(x, point)));
    }
    return F.list(
        F.Piecewise(F.list(F.list(value, constraint)), isMax ? F.CNInfinity : F.CInfinity),
        F.list(F.Rule(x, F.Piecewise(F.list(F.list(point, constraint)), S.Indeterminate))));
  }

  /**
   * An even power of the absolute value of a real expression of the variables is that power of the
   * expression itself: <code>EuclideanDistance</code> gives <code>Abs(x-1)^2</code>.
   */
  private static IExpr withoutAbsOfEvenPowers(IExpr function, IAST varList, EvalEngine engine) {
    return F.subst(function, t -> {
      if (t.isPower() && t.base().isAbs() && t.exponent().isEven()
          && t.base().first().isPolynomial(varList) && t.base().first().isFree(
              v -> v.isComplex() || v.isSymbol() && !varList.contains(v) && !v.isConstantAttribute(),
              false)) {
        return engine.evaluate(F.Power(t.base().first(), t.exponent()));
      }
      return F.NIL;
    });
  }

  /**
   * The minimum of the square root of a quadratic with a definite Hessian is the root of the
   * minimum of the quadratic, at the same point, if that minimum isn't negative.
   *
   * @return {@link F#NIL} if the objective isn't such a root
   */
  private static IExpr radicandExtremum(ISymbol head, IExpr function, IAST varList,
      EvalEngine engine) {
    if (!function.isSqrt()) {
      return F.NIL;
    }
    IExpr minimum = quadraticExtremum(head, function.base(), varList, false, engine);
    if (minimum.isList2() && minimum.first().isReal() && !minimum.first().isNegative()) {
      return F.list(engine.evaluate(F.Sqrt(minimum.first())), minimum.second());
    }
    return F.NIL;
  }

  /**
   * A problem with roots <code>g^(p/q)</code> of expressions in the variables: each root gets a
   * variable <code>u</code> with <code>u^q == g</code>, <code>u &gt;= 0</code> and
   * <code>g &gt;= 0</code>, which is where the real root is defined, and the problem in the
   * variables and the <code>u</code> is one of polynomials.
   *
   * @return {@link F#NIL} if there is no such root or the polynomial problem is not solved
   */
  private static IExpr radicalExtremum(ISymbol head, IExpr objective, IExpr constraint,
      IAST varList, boolean isMax, EvalEngine engine) {
    List<IExpr> radicands = new ArrayList<>();
    List<IExpr> roots = new ArrayList<>();
    List<IExpr> denominators = new ArrayList<>();
    IExpr[] problem = {objective, constraint};
    for (int round = 0; round < 8; round++) {
      // innermost roots first
      IExpr[] found = {F.NIL};
      for (IExpr part : problem) {
        if (found[0].isNIL()) {
          found[0] = innermostRoot(part, varList);
        }
      }
      if (found[0].isNIL()) {
        break;
      }
      final IExpr base = found[0].base();
      final IExpr q = ((org.matheclipse.core.interfaces.IRational) found[0].exponent())
          .denominator();
      final ISymbol u = F.Dummy("u" + radicands.size());
      radicands.add(base);
      roots.add(u);
      denominators.add(q);
      for (int i = 0; i < problem.length; i++) {
        problem[i] = engine.evaluate(F.subst(problem[i], t -> {
          if (t.isPower() && t.base().equals(base) && t.exponent().isFraction()
              && ((org.matheclipse.core.interfaces.IRational) t.exponent()).denominator()
                  .equals(q)) {
            return F.Power(u,
                ((org.matheclipse.core.interfaces.IRational) t.exponent()).numerator());
          }
          return F.NIL;
        }));
      }
    }
    if (radicands.isEmpty() || innermostRoot(problem[0], varList).isPresent()
        || innermostRoot(problem[1], varList).isPresent()) {
      return F.NIL;
    }
    IASTAppendable extendedVars = varList.copyAppendable();
    IASTAppendable extended = F.ast(S.And);
    List<IExpr> conjuncts = new ArrayList<>();
    flattenConstraints(problem[1], conjuncts);
    extended.appendAll(conjuncts);
    for (int i = 0; i < roots.size(); i++) {
      extendedVars.append(roots.get(i));
      extended.append(F.Equal(F.Power(roots.get(i), denominators.get(i)), radicands.get(i)));
      extended.append(F.GreaterEqual(roots.get(i), F.C0));
      if (!radicands.get(i).isSymbol() || !roots.contains(radicands.get(i))) {
        extended.append(F.GreaterEqual(radicands.get(i), F.C0));
      }
    }
    IExpr result = lagrangeExtremum(head, problem[0], extended, extendedVars, isMax, engine);
    if (!result.isList2() || !result.second().isList()) {
      return F.NIL;
    }
    IASTAppendable rules = F.ListAlloc(varList.argSize());
    for (IExpr rule : (IAST) result.second()) {
      if (rule.isRule() && !roots.contains(rule.first())) {
        rules.append(rule);
      }
    }
    return rules.argSize() == varList.argSize() ? F.list(result.first(), rules) : F.NIL;
  }

  /** A power with a fractional exponent of a base which has a variable and no such power. */
  private static IExpr innermostRoot(IExpr expr, IAST varList) {
    if (!expr.isAST()) {
      return F.NIL;
    }
    for (IExpr arg : (IAST) expr) {
      IExpr inner = innermostRoot(arg, varList);
      if (inner.isPresent()) {
        return inner;
      }
    }
    if (expr.isPower() && expr.exponent().isFraction() && !expr.base().isFree(v -> {
      for (IExpr variable : varList) {
        if (variable.equals(v)) {
          return true;
        }
      }
      return false;
    }, true)) {
      return expr;
    }
    return F.NIL;
  }

  /** The extremum over the integer points: one variable, or a bounded region of several. */
  static IExpr integerExtremum(ISymbol head, IExpr function, IExpr x, boolean isMax,
      EvalEngine engine) {
    IExpr var = x.isList1() ? x.first() : x;
    if (var.isSymbol()) {
      return univariateIntegerExtremum(head, function, var, isMax, engine);
    }
    if (x.isList() && function.isList2()) {
      return boundedIntegerExtremum(function.first(), function.second(), (IAST) x, isMax, engine);
    }
    return F.NIL;
  }

  /**
   * The extremum over the integer points of a bounded region: every variable is bounded by its
   * real minimum and maximum on the region of the polynomial conjuncts of the constraint, and the
   * integer points of that box are tested one by one. Of several points with the best value the
   * first in the order of the coordinates is returned. If the box holds no point of the region,
   * the problem is infeasible.
   *
   * @return {@link F#NIL} if a bound is not found or the box is too large
   */
  private static IExpr boundedIntegerExtremum(IExpr objective, IExpr constraint, IAST varList,
      boolean isMax, EvalEngine engine) {
    try {
      final int n = varList.argSize();
      final long deadline = deadline();
      // the bounds of a larger region are bounds of the region too
      IExpr boundConstraint = polynomialRelaxation(constraint, varList);
      if (boundConstraint.isTrue()) {
        return F.NIL;
      }
      boolean levelAdded = false;
      IInteger[] from = new IInteger[n];
      IInteger[] to = new IInteger[n];
      long points = 1;
      for (int i = 0; i < n; i++) {
        IExpr v = varList.get(i + 1);
        if (!v.isSymbol()) {
          return F.NIL;
        }
        IExpr min = realBound(v, boundConstraint, varList, false, deadline, engine);
        IExpr max = min.isNIL() ? F.NIL
            : realBound(v, boundConstraint, varList, true, deadline, engine);
        if ((min.isNIL() || max.isNIL()) && !levelAdded) {
          // an objective which grows in every direction: the points which are not worse than
          // one integer point of the region are a bounded set
          IExpr level = integerLevel(objective, constraint, varList, isMax, engine);
          if (level.isNIL()) {
            return F.NIL;
          }
          List<IExpr> conjuncts = new ArrayList<>();
          flattenConstraints(boundConstraint, conjuncts);
          IASTAppendable bounded = F.ast(S.And, conjuncts.size() + 1);
          bounded.appendAll(conjuncts);
          bounded.append(isMax ? F.GreaterEqual(objective, level) : F.LessEqual(objective, level));
          boundConstraint = bounded;
          levelAdded = true;
          min = realBound(v, boundConstraint, varList, false, deadline, engine);
          max = realBound(v, boundConstraint, varList, true, deadline, engine);
        }
        if (min.isNIL() || max.isNIL()) {
          return F.NIL;
        }
        IExpr lo = engine.evaluate(F.Ceiling(min));
        IExpr hi = engine.evaluate(F.Floor(max));
        if (!lo.isInteger() || !hi.isInteger()) {
          return F.NIL;
        }
        from[i] = (IInteger) lo;
        to[i] = (IInteger) hi;
        if (from[i].isGT(to[i])) {
          // no integer point; with an objective level the region has the point of the level
          return levelAdded ? F.NIL
              : infeasible(isMax ? S.Maximize : S.Minimize, objective, constraint, varList, isMax,
                  engine);
        }
        long width = to[i].subtract(from[i]).toLongDefault(Long.MAX_VALUE);
        if (width >= INTEGER_ENUMERATION_LIMIT) {
          return F.NIL;
        }
        points *= width + 1;
        if (points > INTEGER_ENUMERATION_LIMIT) {
          return F.NIL;
        }
      }
      IInteger[] point = from.clone();
      IExpr bestValue = F.NIL;
      IAST bestRules = F.NIL;
      while (true) {
        IASTAppendable rules = F.ListAlloc(n);
        for (int i = 0; i < n; i++) {
          rules.append(F.Rule(varList.get(i + 1), point[i]));
        }
        IExpr feasible = engine.evalQuiet(F.ReplaceAll(constraint, rules));
        if (feasible.isAST(S.List)) {
          feasible = engine.evalQuiet(((IAST) feasible).apply(S.And));
        }
        if (feasible.isTrue()) {
          IExpr value = engine.evaluate(F.ReplaceAll(objective, rules));
          int order = bestValue.isNIL() ? (isMax ? 1 : -1) : compareValues(value, bestValue, engine);
          if (order == Integer.MIN_VALUE) {
            return F.NIL;
          }
          // the points are visited in the order of their coordinates: the first best one stays
          if (isMax ? order > 0 : order < 0) {
            bestValue = value;
            bestRules = rules;
          }
        } else if (!feasible.isFalse()) {
          return F.NIL;
        }
        int i = n - 1;
        while (i >= 0 && point[i].equals(to[i])) {
          point[i] = from[i];
          i--;
        }
        if (i < 0) {
          break;
        }
        point[i] = point[i].inc();
      }
      if (bestRules.isNIL()) {
        return levelAdded ? F.NIL
            : infeasible(isMax ? S.Maximize : S.Minimize, objective, constraint, varList, isMax,
                engine);
      }
      return F.list(bestValue, bestRules);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * The value of the objective at an integer point of the region, for a polynomial objective
   * which grows in every direction. The point is looked for in the cubes around the origin.
   */
  private static IExpr integerLevel(IExpr objective, IExpr constraint, IAST varList,
      boolean isMax, EvalEngine engine) {
    final int n = varList.argSize();
    IExpr[] vars = new IExpr[n];
    for (int i = 0; i < n; i++) {
      vars[i] = varList.get(i + 1);
    }
    if (!objective.isPolynomial(varList) || !isCoercive(objective, vars, isMax, engine)) {
      return F.NIL;
    }
    for (int reach = 1; reach <= 6; reach++) {
      final int width = 2 * reach + 1;
      long count = 1;
      for (int i = 0; i < n; i++) {
        count *= width;
      }
      if (count > 20_000) {
        return F.NIL;
      }
      for (long code = 0; code < count; code++) {
        long rest = code;
        IASTAppendable rules = F.ListAlloc(n);
        for (int i = 0; i < n; i++) {
          rules.append(F.Rule(vars[i], F.ZZ(rest % width - reach)));
          rest /= width;
        }
        IExpr feasible = engine.evalQuiet(F.ReplaceAll(constraint, rules));
        if (feasible.isList()) {
          feasible = engine.evalQuiet(((IAST) feasible).apply(S.And));
        }
        if (feasible.isTrue()) {
          return engine.evaluate(F.ReplaceAll(objective, rules));
        }
      }
    }
    return F.NIL;
  }

  /** The real minimum or maximum of one variable on the region, or {@link F#NIL}. */
  /**
   * The result of a problem without a feasible point, after the message: the minimum over no
   * points is <code>Infinity</code>, the maximum <code>-Infinity</code>.
   */
  private static IExpr infeasible(ISymbol head, IExpr objective, IExpr constraint, IAST varList,
      boolean isMax, EvalEngine engine) {
    Errors.printMessage(head, "infeas", F.List(varList, constraint, objective), engine);
    return F.list(isMax ? F.CNInfinity : F.CInfinity,
        varList.mapThread(v -> F.Rule(v, S.Indeterminate)));
  }

  /**
   * The conjunction of those conjuncts of <code>constraint</code> which are relations between
   * polynomials in the variables, <code>True</code> if there is none. Its region contains the
   * region of <code>constraint</code>.
   */
  private static IExpr polynomialRelaxation(IExpr constraint, IAST varList) {
    List<IExpr> conjuncts = new ArrayList<>();
    flattenConstraints(constraint, conjuncts);
    IASTAppendable result = F.ast(S.And, conjuncts.size());
    for (IExpr c : conjuncts) {
      if (isPolynomialRelation(c, varList)) {
        result.append(c);
      }
    }
    if (result.argSize() == conjuncts.size()) {
      return constraint;
    }
    return result.argSize() == 0 ? S.True : result.oneIdentity1();
  }

  /** Whether <code>c</code> is a relation with polynomial sides in the variables. */
  private static boolean isPolynomialRelation(IExpr c, IAST varList) {
    if (c.isAST(S.Less) || c.isAST(S.LessEqual) || c.isAST(S.Greater)
        || c.isAST(S.GreaterEqual) || c.isAST(S.Equal) || c.isAST(S.Unequal)) {
      return ((IAST) c).forAll(side -> side.isPolynomial(varList));
    }
    return c.isFalse();
  }

  private static IExpr realBound(IExpr v, IExpr constraint, IAST varList, boolean isMax,
      long deadline, EvalEngine engine) {
    IExpr result = lagrangeExtremum(isMax ? S.Maximize : S.Minimize, v, constraint, varList,
        isMax, MODE_BOUND, deadline, engine);
    if (result.isList2() && isRealValue(result.first(), engine)) {
      return result.first();
    }
    return F.NIL;
  }

  /**
   * Dispatch the supported multivariate symbolic cases:
   *
   * <ul>
   * <li>a linear objective over an axis-aligned ellipsoid / n-sphere constraint
   * <code>{a.v + c0, Sum(k_i*v_i^2) &lt;= R^2}</code></li>
   * <li>an unconstrained multivariate quadratic <code>v^T.Q.v + b.v + c0</code> with definite
   * Hessian</li>
   * </ul>
   *
   * @param head the calling symbol ({@code Maximize} or {@code Minimize}) used for messages
   * @param function the objective (or <code>{objective, constraint}</code>)
   * @param varList the list of variables
   * @param isMax <code>true</code> for a maximum, <code>false</code> for a minimum
   * @param engine the evaluation engine
   * @return the result <code>{value, {v_i -> p_i}}</code> or {@link F#NIL} if no case matches
   */
  public static IExpr multivariateExtremum(ISymbol head, IExpr function, IAST varList,
      boolean isMax, EvalEngine engine) {
    if (!varList.forAll(v -> v.isSymbol())) {
      return withSymbolVariables(head, function, varList, isMax, engine);
    }
    final boolean report = head == S.Minimize || head == S.Maximize;
    function = withoutAbsOfEvenPowers(function, varList, engine);
    if (function.isList2()) {
      final IExpr objective = function.first();
      if (varList.forAll(v -> objective.isFree(v))) {
        // constant: any point of the region
        final IExpr points =
            engine.evalQuiet(F.ternaryAST3(S.FindInstance, function.second(), varList, S.Reals));
        if (points.isEmptyList()) {
          return infeasible(head, objective, function.second(), varList, isMax, engine);
        }
        return points.isList1() && points.first().isListOfRules()
            ? F.list(objective, points.first())
            : F.NIL;
      }
      if (report) {
        IExpr eliminated = eliminatedExtremum(head, function.first(), function.second(), varList,
            engine);
        if (eliminated.isPresent()) {
          return eliminated;
        }
      }
      // linear objective with a single ellipsoid/sphere constraint
      IExpr result = linearEllipsoidExtremum(head, function.first(), function.second(), varList,
          isMax, engine);
      if (result.isPresent()) {
        return result;
      }
      // exact (rational) linear programming: linear objective with linear constraints
      result = linearProgrammingExtremum(head, function.first(), function.second(), varList, isMax,
          engine);
      if (result.isPresent()) {
        return result;
      }
      // general single-constraint Lagrange / KKT case
      if (innermostRoot(function.first(), varList).isPresent()
          || innermostRoot(function.second(), varList).isPresent()) {
        // the stationary points of the form with the roots miss the points where a root is 0
        return radicalExtremum(head, function.first(), function.second(), varList, isMax, engine);
      }
      result = piecewiseLinearExtremum(head, function.first(), function.second(), varList, isMax,
          engine);
      if (result.isNIL() && report) {
        result = splitExtremum(head, function.first(), function.second(), varList, isMax, engine);
      }
      if (result.isPresent()) {
        return result;
      }
      result = lagrangeExtremum(head, function.first(), function.second(), varList, isMax, engine);
      if (result.isPresent() || !report) {
        return result;
      }
      result = unprovedRegionExtremum(head, function.first(), function.second(), varList, isMax,
          engine);
      if (result.isNIL()) {
        result = linearlyEliminatedExtremum(head, function.first(), function.second(), varList,
            isMax, engine);
      }
      return result.isPresent() ? result
          : quotientEliminatedExtremum(head, function.first(), function.second(), varList, isMax,
              engine);
    }
    if (!function.isList()) {
      // unconstrained multivariate quadratic
      IExpr result = quadraticExtremum(head, function, varList, isMax, engine);
      if (result.isPresent()) {
        return result;
      }
      if (!isMax) {
        result = radicandExtremum(head, function, varList, engine);
        if (result.isPresent()) {
          return result;
        }
      }
      result = piecewiseLinearExtremum(head, function, S.True, varList, isMax, engine);
      if (result.isNIL() && report) {
        result = splitExtremum(head, function, S.True, varList, isMax, engine);
      }
      return result.isPresent() ? result
          : unconstrainedExtremum(head, function, varList, isMax, engine);
    }
    return F.NIL;
  }

  /**
   * The extremum with a linear equation solved for one of its variables:
   * <code>x^3+y</code> with <code>x+y==1</code> is <code>x^3+1-x</code>.
   *
   * @return {@link F#NIL} if there is no such equation or the reduced problem is not decided
   */
  private static @AllowNIL IExpr linearlyEliminatedExtremum(ISymbol head, IExpr objective,
      IExpr constraint, IAST varList, boolean isMax, EvalEngine engine) {
    List<IExpr> conjuncts = new ArrayList<>();
    flattenConstraints(constraint, conjuncts);
    IASTAppendable solved = F.ast(S.And, conjuncts.size());
    boolean found = false;
    for (IExpr c : conjuncts) {
      if (!found && c.isAST(S.Equal, 3)) {
        final IExpr equation = solvedLinearEquation(c, varList, engine);
        found = equation != c;
        solved.append(equation);
      } else {
        solved.append(c);
      }
    }
    if (!found) {
      return F.NIL;
    }
    final IExpr result =
        eliminatedExtremum(head, objective, solved.oneIdentity1(), varList, engine);
    if (result.isList2() && result.first().isDirectedInfinity()) {
      // the minimum over no points is Infinity
      return (isMax ? result.first().isNegativeInfinity() : result.first().isInfinity())
          ? infeasible(head, objective, constraint, varList, isMax, engine)
          : unboundedResult(head, varList, isMax, engine);
    }
    return result;
  }

  /**
   * The extremum in two variables with an equation <code>a*y==b</code> for a polynomial
   * <code>a</code> of the other variable and a number <code>b</code> which is not <code>0</code>:
   * <code>a</code> has no zero in the region, and <code>y</code> is <code>b/a</code>.
   *
   * @return {@link F#NIL} if there is no such equation or the reduced problem is not decided
   */
  private static @AllowNIL IExpr quotientEliminatedExtremum(ISymbol head, IExpr objective,
      IExpr constraint, IAST varList, boolean isMax, EvalEngine engine) {
    if (varList.argSize() != 2) {
      return F.NIL;
    }
    final List<IExpr> conjuncts = new ArrayList<>();
    flattenConstraints(constraint, conjuncts);
    for (int k = 0; k < conjuncts.size(); k++) {
      final IExpr c = conjuncts.get(k);
      if (!c.isAST(S.Equal, 3)) {
        continue;
      }
      final IExpr difference = engine.evaluate(F.Expand(F.Subtract(c.first(), c.second())));
      for (int i = 2; i >= 1; i--) {
        final IExpr y = varList.get(i);
        final IExpr x = varList.get(3 - i);
        final IExpr a = engine.evaluate(F.D(difference, y));
        final IExpr b = engine.evaluate(F.Negate(F.xreplace(difference, y, F.C0)));
        if (!a.isFree(y) || !a.isPolynomial(x) || a.isFree(x) || !b.isReal() || b.isZero()) {
          continue;
        }
        final IExpr quotient = F.Divide(b, a);
        final IASTAppendable rest = F.ast(S.And, conjuncts.size());
        rest.append(F.Unequal(a, F.C0));
        for (int j = 0; j < conjuncts.size(); j++) {
          if (j != k) {
            rest.append(F.xreplace(conjuncts.get(j), y, quotient));
          }
        }
        final IExpr region = engine.evalQuiet(F.Reduce(rest, x, S.Reals));
        if (region.isFalse() || !region.isFree(S.Reduce)) {
          return F.NIL;
        }
        final IExpr reduced = engine.evaluate(F.xreplace(objective, y, quotient));
        final IExpr result =
            engine.evalQuiet(F.binaryAST2(head, F.List(reduced, region), F.list(x)));
        if (!result.isList2() || !result.second().isList1()) {
          return F.NIL;
        }
        if (result.first().isDirectedInfinity()) {
          return unboundedResult(head, varList, isMax, engine);
        }
        final IExpr at = result.second().first().second();
        if (!at.isRealResult() || !engine.evalTrue(F.xreplace(region, x, at))) {
          // the limit at an end of the region
          return F.NIL;
        }
        final IExpr value = engine.evaluate(F.xreplace(quotient, x, at));
        return F.list(result.first(),
            i == 2 ? F.list(F.Rule(x, at), F.Rule(y, value))
                : F.list(F.Rule(y, value), F.Rule(x, at)));
      }
    }
    return F.NIL;
  }

  /**
   * An objective with <code>Abs</code>, <code>Max</code> and <code>Min</code> of linear expressions
   * under linear constraints as a linear program: with a new variable <code>u</code> for each of
   * them, the minimum of <code>Abs(x)+Max(x,y)</code> is the one of <code>u1+u2</code> for
   * <code>x&lt;=u1&amp;&amp;-x&lt;=u1&amp;&amp;x&lt;=u2&amp;&amp;y&lt;=u2</code>.
   *
   * @return {@link F#NIL} if the objective isn't of this kind, or the coefficient of such a function
   *         has the sign for which the linear program is another problem
   */
  private static @AllowNIL IExpr piecewiseLinearExtremum(ISymbol head, IExpr objective,
      IExpr constraint, IAST varList, boolean isMax, EvalEngine engine) {
    if (varList.forAll(v -> !hasKinkFunction(objective, v))) {
      return F.NIL;
    }
    final List<IExpr> functions = new ArrayList<>();
    final IASTAppendable allVars = varList.copyAppendable();
    final IExpr linear = engine.evaluate(F.Expand(F.subst(objective, t -> {
      if (t.isAbs() || t.isAST(S.Max) || t.isAST(S.Min)) {
        int index = functions.indexOf(t);
        if (index < 0) {
          index = functions.size();
          functions.add(t);
          allVars.append(F.Dummy("u" + index));
        }
        return allVars.get(varList.size() + index);
      }
      return F.NIL;
    })));
    if (functions.size() > 6 || !linear.isPolynomial(allVars)) {
      return F.NIL;
    }
    final IASTAppendable conditions = F.ast(S.And);
    flattenInto(constraint, conditions);
    for (int i = 0; i < functions.size(); i++) {
      final IExpr u = allVars.get(varList.size() + i);
      final IExpr coefficient = engine.evaluate(F.D(linear, u));
      if (!coefficient.isReal() || coefficient.isZero()) {
        return F.NIL;
      }
      final boolean above = coefficient.isPositive() != isMax;
      if (!addBounds(functions.get(i), u, above, conditions)) {
        return F.NIL;
      }
    }
    final IExpr allConditions = engine.evaluate(conditions.oneIdentity1());
    final int relations = binaryRelations(allConditions).size();
    // the vertices are the solutions of as many equations as there are variables
    final long vertices = binomial(relations, allVars.argSize());
    IExpr result = F.NIL;
    if (vertices > MAX_VERTICES) {
      result = simplexExtremum(head, linear, allConditions, allVars, varList.argSize(), isMax,
          engine);
    }
    if (result.isNIL() && vertices <= 20L * MAX_VERTICES) {
      result = TimeLimits.callOrNil(engine, () -> linearProgrammingExtremum(head, linear,
          allConditions, allVars, isMax, engine), VERTICES_MILLIS);
    }
    if (result.isNIL() && vertices <= MAX_VERTICES) {
      // a region without a vertex, like the one of Abs(s-t)
      result = simplexExtremum(head, linear, allConditions, allVars, varList.argSize(), isMax,
          engine);
    }
    if (!result.isList2() || !result.second().isList()) {
      return F.NIL;
    }
    return F.list(result.first(),
        ((IAST) result.second()).select(rule -> varList.contains(rule.first())));
  }

  /** The most functions <code>Abs</code>, <code>Max</code> and <code>Min</code> which are split. */
  private static final int MAX_SPLITS = 6;

  /**
   * The best of the extrema in which a function <code>Abs</code>, <code>Max</code> or
   * <code>Min</code> is replaced by one of its branches: the maximum of <code>Abs(s)+t</code> is the
   * larger one of the maxima of <code>s+t</code> and <code>-s+t</code> over the same region. An
   * <code>Abs(s)</code> inside of another such function is <code>s</code> for <code>s&gt;=0</code>
   * and <code>-s</code> for <code>s&lt;=0</code>.
   *
   * @return {@link F#NIL} if there is nothing to split or one of the extrema is not decided
   */
  private static @AllowNIL IExpr splitExtremum(ISymbol head, IExpr objective, IExpr constraint,
      IAST varList, boolean isMax, EvalEngine engine) {
    if (varList.forAll(v -> !hasKinkFunction(objective, v))) {
      return F.NIL;
    }
    final List<IExpr> functions = new ArrayList<>();
    final List<IExpr> inner = new ArrayList<>();
    F.subst(objective, t -> {
      if (t.isAbs() || t.isAST(S.Max) || t.isAST(S.Min)) {
        if (!functions.contains(t)) {
          functions.add(t);
          t.isFree(u -> {
            if (u != t && u.isAbs() && !hasKinkFunction(u.first()) && !inner.contains(u)) {
              inner.add(u);
            }
            return false;
          }, false);
        }
        return S.True;
      }
      return F.NIL;
    });
    if (functions.size() + inner.size() > MAX_SPLITS) {
      return F.NIL;
    }
    final List<IExpr> problems = new ArrayList<>();
    if (inner.size() > 0) {
      final IExpr abs = inner.get(0);
      final IExpr negated = F.Negate(abs.first());
      problems.add(F.List(F.subst(objective, abs, abs.first()),
          F.And(constraint, F.GreaterEqual(abs.first(), F.C0))));
      problems.add(
          F.List(F.subst(objective, abs, negated), F.And(constraint, F.LessEqual(abs.first(), F.C0))));
    } else {
      for (IExpr function : functions) {
        final IExpr u = F.Dummy("u");
        final IExpr linear = engine.evaluate(F.Expand(F.subst(objective, function, u)));
        final IExpr coefficient = engine.evaluate(F.D(linear, u));
        if (!coefficient.isReal() || coefficient.isZero()) {
          return F.NIL;
        }
        final boolean larger = coefficient.isPositive() == isMax;
        if (larger ? !function.isAST(S.Min) : function.isAST(S.Min)) {
          final IAST branches =
              function.isAbs() ? F.List(function.first(), F.Negate(function.first()))
                  : (IAST) function;
          for (IExpr branch : branches) {
            final IExpr replaced = F.subst(linear, u, branch);
            problems.add(constraint.isTrue() ? replaced : F.List(replaced, constraint));
          }
          break;
        }
      }
    }
    if (problems.isEmpty()) {
      return F.NIL;
    }
    final IExpr best = TimeLimits.callOrNil(engine,
        () -> bestOf(head, problems, varList, isMax, engine), VERTICES_MILLIS);
    return best.isList2() && best.first().isDirectedInfinity()
        && (isMax ? best.first().isNegativeInfinity() : best.first().isInfinity())
            ? infeasible(head, objective, constraint, varList, isMax, engine)
            : best;
  }

  /**
   * The best of the extrema of the problems, of equal ones the one with the smallest point.
   *
   * @return {@link F#NIL} if one of them is not decided
   */
  private static @AllowNIL IExpr bestOf(ISymbol head, List<IExpr> problems, IAST varList,
      boolean isMax, EvalEngine engine) {
    IExpr best = F.NIL;
    for (IExpr problem : problems) {
      engine.checkTimeLimit();
      final IExpr result = engine.evalQuiet(F.binaryAST2(head, problem, varList));
      if (!result.isList2() || !result.second().isListOfRules()
          || result.second().argSize() != varList.argSize()) {
        return F.NIL;
      }
      final IExpr value = result.first();
      if (isMax ? value.isInfinity() : value.isNegativeInfinity()) {
        return unboundedResult(head, varList, isMax, engine);
      }
      if (value.isDirectedInfinity()) {
        // no feasible point
        if (best.isNIL()) {
          best = result;
        }
        continue;
      }
      if (best.isNIL() || best.first().isDirectedInfinity()
          || isBetter(value, best.first(), isMax, engine)
          || (!isBetter(best.first(), value, isMax, engine)
              && isLexSmaller((IAST) result.second(), (IAST) best.second()))) {
        best = result;
      }
    }
    return best;
  }

  /** The largest number of candidates for a vertex which are solved one by one. */
  private static final long MAX_VERTICES = 500L;

  private static final long VERTICES_MILLIS = 5_000L;

  /** <code>Binomial(m, k)</code>, or <code>Long.MAX_VALUE</code> for a value above 10^9. */
  private static long binomial(int m, int k) {
    if (k < 0 || k > m) {
      return 0L;
    }
    long result = 1L;
    for (int i = 1; i <= Math.min(k, m - k); i++) {
      result = result * (m - i + 1) / i;
      if (result > 1_000_000_000L) {
        return Long.MAX_VALUE;
      }
    }
    return result;
  }

  /**
   * A linear program with rational coefficients by the simplex method. Of several optimal points
   * the one with the smallest value of the first variable, then of the second one, ... is
   * returned.
   *
   * @param count the number of leading variables whose values make the points different
   * @return {@link F#NIL} if a coefficient is not rational or there is no point which satisfies the
   *         constraints
   */
  private static @AllowNIL IExpr simplexExtremum(ISymbol head, IExpr objective, IExpr constraint,
      IAST varList, int count, boolean isMax, EvalEngine engine) {
    final int n = varList.argSize();
    final IExpr[] vars = new IExpr[n];
    for (int i = 0; i < n; i++) {
      vars[i] = varList.get(i + 1);
    }
    final BigFraction[] c = rationalRow(linearCoefficients(objective, vars, engine), n + 1);
    if (c == null) {
      return F.NIL;
    }
    final List<BigFraction[]> rows = new ArrayList<>();
    final List<Integer> relations = new ArrayList<>();
    final List<BigFraction> bounds = new ArrayList<>();
    final List<Integer> strict = new ArrayList<>();
    for (IExpr r : binaryRelations(constraint)) {
      final IExpr difference;
      if (r.isAST(S.LessEqual, 3) || r.isAST(S.Less, 3) || r.isAST(S.Equal, 3)) {
        difference = F.Subtract(r.first(), r.second());
      } else if (r.isAST(S.GreaterEqual, 3) || r.isAST(S.Greater, 3)) {
        difference = F.Subtract(r.second(), r.first());
      } else {
        return F.NIL;
      }
      final BigFraction[] row =
          rationalRow(linearCoefficients(engine.evaluate(difference), vars, engine), n + 1);
      if (row == null) {
        return F.NIL;
      }
      if (r.isAST(S.Less) || r.isAST(S.Greater)) {
        strict.add(rows.size());
      }
      rows.add(java.util.Arrays.copyOf(row, n));
      relations.add(r.isAST(S.Equal) ? RationalSimplex.EQ : RationalSimplex.LEQ);
      bounds.add(row[n].negate());
    }
    final BigFraction[] cost = java.util.Arrays.copyOf(c, n);
    if (isMax) {
      for (int j = 0; j < n; j++) {
        cost[j] = cost[j].negate();
      }
    }
    RationalSimplex.Result result = minimize(cost, rows, relations, bounds);
    if (result.status == RationalSimplex.Status.UNBOUNDED) {
      return F.list(isMax ? F.CInfinity : F.CNInfinity,
          varList.map(v -> F.Rule(v, S.Indeterminate), 1));
    }
    if (result.status != RationalSimplex.Status.OPTIMAL) {
      return F.NIL;
    }
    final BigFraction optimum = result.value;
    rows.add(cost);
    relations.add(RationalSimplex.EQ);
    bounds.add(optimum);
    for (int j = 0; j < count; j++) {
      engine.checkTimeLimit();
      final BigFraction[] unit = new BigFraction[n];
      java.util.Arrays.fill(unit, BigFraction.ZERO);
      unit[j] = BigFraction.ONE;
      final RationalSimplex.Result smallest = minimize(unit, rows, relations, bounds);
      if (smallest.status == RationalSimplex.Status.OPTIMAL) {
        result = smallest;
      }
      rows.add(unit);
      relations.add(RationalSimplex.EQ);
      bounds.add(result.point[j]);
    }
    for (int k : strict) {
      BigFraction value = bounds.get(k).negate();
      for (int j = 0; j < n; j++) {
        value = value.add(rows.get(k)[j].multiply(result.point[j]));
      }
      if (value.signum() == 0) {
        // the point lies on the boundary of a strict inequality: it is returned anyway
        Errors.printMessage(head, "wksol", F.List(isMax ? "maximum" : "minimum"), engine);
        break;
      }
    }
    final IASTAppendable rules = F.ListAlloc(n);
    for (int j = 0; j < n; j++) {
      rules.append(F.Rule(vars[j], rational(result.point[j])));
    }
    return F.list(rational((isMax ? optimum.negate() : optimum).add(c[n])), rules);
  }

  private static RationalSimplex.Result minimize(BigFraction[] cost, List<BigFraction[]> rows,
      List<Integer> relations, List<BigFraction> bounds) {
    return RationalSimplex.minimize(cost, rows.toArray(new BigFraction[0][]),
        relations.stream().mapToInt(Integer::intValue).toArray(),
        bounds.toArray(new BigFraction[0]));
  }

  private static void flattenInto(IExpr constraint, IASTAppendable conditions) {
    if (!constraint.isTrue()) {
      final List<IExpr> conjuncts = new ArrayList<>();
      flattenConstraints(constraint, conjuncts);
      conjuncts.forEach(conditions::append);
    }
  }

  /**
   * Append the conditions for <code>u&gt;=function</code> if <code>above</code> is set, else those
   * for <code>u&lt;=function</code>.
   *
   * @return <code>false</code> if this is no conjunction of linear conditions
   */
  private static boolean addBounds(IExpr function, IExpr u, boolean above,
      IASTAppendable conditions) {
    if (function.isAbs()) {
      if (!above || hasKinkFunction(function.first())) {
        return false;
      }
      conditions.append(F.LessEqual(function.first(), u));
      conditions.append(F.LessEqual(F.Negate(function.first()), u));
      return true;
    }
    if (function.isAST(above ? S.Max : S.Min)) {
      for (IExpr arg : (IAST) function) {
        if (!addBounds(arg, u, above, conditions)) {
          return false;
        }
      }
      return true;
    }
    if (hasKinkFunction(function)) {
      return false;
    }
    conditions.append(above ? F.LessEqual(function, u) : F.LessEqual(u, function));
    return true;
  }

  private static boolean hasKinkFunction(IExpr expr) {
    return !expr.isFree(e -> e.isAbs() || e.isAST(S.Max) || e.isAST(S.Min), false);
  }

  /**
   * The extremum in indexed variables such as <code>y(1)</code>: each one is replaced by a new
   * symbol for the calculation, and the symbol by the variable in the result.
   *
   * @return {@link F#NIL} if a variable is neither a symbol nor such a call, or no extremum is
   *         found
   */
  private static @AllowNIL IExpr withSymbolVariables(ISymbol head, IExpr function, IAST varList,
      boolean isMax, EvalEngine engine) {
    IASTAppendable symbols = F.ListAlloc(varList.argSize());
    IASTAppendable toSymbols = F.ListAlloc(varList.argSize());
    IASTAppendable fromSymbols = F.ListAlloc(varList.argSize());
    for (IExpr variable : varList) {
      if (variable.isSymbol()) {
        symbols.append(variable);
        continue;
      }
      if (!variable.isAST() || variable.isList() || variable.isNumericFunction(true)
          || !variable.isFree(v -> v.isPattern(), true)) {
        return F.NIL;
      }
      ISymbol symbol = F.Dummy("v" + symbols.argSize());
      symbols.append(symbol);
      toSymbols.append(F.Rule(variable, symbol));
      fromSymbols.append(F.Rule(symbol, variable));
    }
    IExpr renamed = function.replaceAll(toSymbols).orElse(function);
    if (!renamed.isFree(x -> toSymbols.exists(rule -> rule.first().equals(x)), true)) {
      // a variable which the rules didn't reach
      return F.NIL;
    }
    IExpr result = multivariateExtremum(head, renamed, symbols, isMax, engine);
    if (result.isNIL() || !result.isList()) {
      return result;
    }
    return result.replaceAll(fromSymbols).orElse(result);
  }

  /**
   * <code>{f, c1, c2, ...}</code> is <code>{f, c1 &amp;&amp; c2 &amp;&amp; ...}</code>, and a
   * constraint <code>Element(vars, Integers)</code> which names every variable is the domain
   * argument; <code>Element(vars, Reals)</code> says nothing new.
   *
   * @return the call in its plain form, or {@link F#NIL} if it has this form already or the
   *         integer variables are only a part of the variables
   */
  /** Set while a caller needs extrema which hold exactly, see {@link #exactOnly}. */
  private static final ThreadLocal<Boolean> EXACT_ONLY =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  /**
   * Run <code>work</code> with <code>Maximize</code> and <code>Minimize</code> answering exact
   * extrema only, without the numeric fallback: <code>FunctionRange</code> takes their values for
   * bounds, and a numeric maximum <code>0.0</code> of <code>-1.0+Tanh(x)</code> is no bound which
   * is attained.
   */
  static <T> T exactOnly(java.util.function.Supplier<T> work) {
    Boolean previous = EXACT_ONLY.get();
    EXACT_ONLY.set(Boolean.TRUE);
    try {
      return work.get();
    } finally {
      EXACT_ONLY.set(previous);
    }
  }

  /**
   * The exact extremum, or for a problem with machine numbers which the exact methods leave open,
   * the numeric one of <code>numericHead</code> - if it passes
   * {@link #isNumericExtremum(IAST, IExpr, boolean, EvalEngine)}.
   */
  static IExpr withNumericFallback(IAST ast, ISymbol numericHead, EvalEngine engine,
      java.util.function.Supplier<IExpr> exact) {
    if (ast.argSize() < 2 || !ast.arg1().has(x -> x.isInexactNumber(), false)
        || (ast.isAST3() && ast.arg3() != S.Reals) || EXACT_ONLY.get()) {
      return exact.get();
    }
    IExpr result;
    boolean quiet = engine.isQuietMode();
    try {
      engine.setQuietMode(true);
      result = exact.get();
    } finally {
      engine.setQuietMode(quiet);
    }
    if (result.isPresent()) {
      final IExpr exactPoint = result;
      return DataPrecision.with(ast.arg1(), engine, () -> withNumericPoint(exactPoint, engine));
    }
    IExpr numeric = engine.evaluate(F.binaryAST2(numericHead, ast.arg1(), ast.arg2()));
    if (numeric.isAST(numericHead)
        || !isNumericExtremum(ast, numeric, numericHead == S.NMaximize, engine)) {
      return F.NIL;
    }
    return numeric;
  }

  /**
   * The extremum <code>{value, {x-&gt;x0, ...}}</code> of a problem with machine numbers with an
   * exact value and the exact coordinates <code>x0</code> of its point evaluated to machine
   * numbers, too, or to numbers with the precision of the engine.
   */
  private static IExpr withNumericPoint(IExpr result, EvalEngine engine) {
    if (!result.isList2() || !result.second().isListOfRules()) {
      return result;
    }
    return F.list(numericValue(result.first(), engine), ((IAST) result.second())
        .map(rule -> F.Rule(rule.first(), numericValue(rule.second(), engine)), 1));
  }

  /** The inexact number of an exact numeric value, or <code>value</code> itself. */
  private static IExpr numericValue(IExpr value, EvalEngine engine) {
    if (value.isInexactNumber() || value.isDirectedInfinity() || value.isIndeterminate()) {
      return value;
    }
    // N(x) of one argument gives a machine number whatever the precision of the engine is
    final IExpr number =
        engine.isArbitraryMode() ? engine.evalN(value, engine.getNumericPrecision())
            : engine.evalN(value);
    return number.isNumber() ? number : value;
  }

  /**
   * Whether the answer <code>{value, {x->x0, ...}}</code> of a numeric search can stand for the
   * extremum: a finite value at a finite point, which no feasible point near it, or a little
   * further away along one variable, improves. <code>NMaximize({-1.0+Tanh(x), x>0}, x)</code>
   * stops where the function is flat up to rounding, and a point far away is still a little better;
   * and an
   * "unbounded" <code>{-Infinity, {x->Indeterminate}}</code> of a bounded function is no
   * minimum either. The point itself is not tested against the constraints: the search reads a
   * strict inequality as non-strict.
   */
  private static boolean isNumericExtremum(IAST ast, IExpr numeric, boolean isMax,
      EvalEngine engine) {
    if (!numeric.isList() || numeric.argSize() != 2 || !numeric.second().isListOfRules()) {
      return false;
    }
    IExpr value = numeric.first();
    if (!value.isReal() || !Double.isFinite(value.evalf())) {
      return false;
    }
    final double best = value.evalf();
    final IAST point = (IAST) numeric.second();
    final IExpr arg1 = ast.arg1();
    final IExpr objective = arg1.isList() ? arg1.first() : arg1;
    final IExpr constraints =
        arg1.isList() && arg1.argSize() > 1 ? ((IAST) arg1).rest().apply(S.And) : S.True;
    final double tolerance = 1.0e-10 * Math.max(1.0, Math.abs(best));
    final double[] steps = {1.0e-4, 1.0e-2, 1.0, 100.0};
    final boolean quiet = engine.isQuietMode();
    try {
      engine.setQuietMode(true);
      for (int i = 1; i < point.size(); i++) {
        IExpr coordinate = point.get(i).second();
        if (!coordinate.isReal() || !Double.isFinite(coordinate.evalf())) {
          return false;
        }
        double c = coordinate.evalf();
        double scale = Math.max(1.0, Math.abs(c));
        // the values next to the point are the same: the function is flat up to rounding there
        boolean flat = true;
        boolean near = false;
        for (double step : steps) {
          for (int sign = -1; sign <= 1; sign += 2) {
            IExpr shifted = F.num(c + sign * step * scale);
            IAST moved = point.setAtCopy(i, F.Rule(point.get(i).first(), shifted));
            if (!engine.evaluate(constraints.replaceAll(moved).orElse(constraints)).isTrue()) {
              continue;
            }
            IExpr f = engine.evalN(objective.replaceAll(moved).orElse(objective));
            if (f.isReal()) {
              double fv = f.evalf();
              if (step == steps[0]) {
                flat &= fv == best;
                near = true;
              }
              if (step >= 1.0) {
                // a point far away which is better at all, or as good where the function is flat:
                // the search stopped on an asymptote
                if (isMax ? fv > best || (flat && near && fv == best)
                    : fv < best || (flat && near && fv == best)) {
                  return false;
                }
              } else if (isMax ? fv > best + tolerance : fv < best - tolerance) {
                return false;
              }
            }
          }
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    } finally {
      engine.setQuietMode(quiet);
    }
    return true;
  }

  /**
   * The objective of a problem <code>{f}</code> without constraints; else the problem without its
   * <code>Element(x, Reals | Integers)</code> constraints and without the
   * constraints which evaluated to <code>True</code>. A constraint which evaluated to
   * <code>False</code> leaves no feasible point.
   *
   * @return {@link F#NIL} if there is nothing to rewrite
   */
  static IExpr plainForm(IAST ast, boolean isMax, EvalEngine engine) {
    IExpr function = ast.arg1();
    if (function.isList1() && !function.first().isList()) {
      return ast.setAtCopy(1, function.first());
    }
    if (!function.isList() || function.argSize() < 2) {
      return F.NIL;
    }
    IAST variables = ast.arg2().isList() ? (IAST) ast.arg2() : F.List(ast.arg2());
    List<IExpr> conjuncts = new ArrayList<>();
    for (int i = 2; i <= function.argSize(); i++) {
      flattenConstraints(((IAST) function).get(i), conjuncts);
    }
    IASTAppendable constraints = F.ast(S.And, conjuncts.size());
    List<IExpr> integers = new ArrayList<>();
    boolean changed = function.argSize() > 2;
    for (IExpr c : conjuncts) {
      if (c.isTrue()) {
        changed = true;
      } else if (c.isFalse()) {
        // There are no values of `1` for which the constraints `2` are satisfied and the
        // objective function `3` is real valued.
        Errors.printMessage(ast.topHead(), "infeas", F.List(variables, S.False, function.first()),
            engine);
        return F.list(isMax ? F.CNInfinity : F.CInfinity,
            variables.map(v -> F.Rule(v, S.Indeterminate), 1));
      } else if (c.isAST(S.Element, 3) && (c.second() == S.Integers || c.second() == S.Reals)) {
        IAST named = c.first().isList() || c.first().isAlternatives() ? (IAST) c.first()
            : F.List(c.first());
        for (IExpr v : named) {
          if (!variables.contains(v)) {
            return F.NIL;
          }
          if (c.second() == S.Integers && !integers.contains(v)) {
            integers.add(v);
          }
        }
        changed = true;
      } else {
        constraints.append(c);
      }
    }
    List<IExpr> parameterConditions =
        removeIndependentConditions(constraints, function.first(), variables);
    changed |= !parameterConditions.isEmpty();
    if (!changed || (!integers.isEmpty() && integers.size() != variables.argSize())) {
      return F.NIL;
    }
    IExpr plain = constraints.argSize() == 0 ? function.first()
        : F.List(function.first(), constraints.oneIdentity1());
    IAST rewritten;
    if (integers.isEmpty()) {
      rewritten = ast.setAtCopy(1, plain);
    } else if (ast.isAST3() && ast.arg3() != S.Integers) {
      return F.NIL;
    } else {
      rewritten = F.ternaryAST3(ast.head(), plain, ast.arg2(), S.Integers);
    }
    if (parameterConditions.isEmpty()) {
      return rewritten;
    }
    return underParameterConditions(rewritten, parameterConditions, isMax, engine);
  }

  /**
   * Take the relations out of the <code>constraints</code> which are on parameters alone: they have
   * none of the variables, and no symbol of the objective or of the other constraints, so the
   * extremum doesn't depend on them.
   */
  private static List<IExpr> removeIndependentConditions(IASTAppendable constraints,
      IExpr objective, IAST variables) {
    List<IExpr> conditions = new ArrayList<>();
    for (int i = constraints.argSize(); i >= 1; i--) {
      final IExpr c = constraints.get(i);
      if (!(c.isRelationalBinary() || c.isOr() || c.isNot() || c.isAST(S.Unequal))
          || !variables.forAll(v -> c.isFree(v))) {
        continue;
      }
      final IAST parameters = VariablesSet.getVariables(c);
      final int position = i;
      if (parameters.argSize() == 0 || !parameters.forAll(s -> objective.isFree(s))) {
        continue;
      }
      boolean shared = false;
      for (int j = 1; j <= constraints.argSize(); j++) {
        final IExpr other = constraints.get(j);
        // a constraint with a variable which also has one of the parameters
        shared |= j != position && !variables.forAll(v -> other.isFree(v))
            && !parameters.forAll(s -> other.isFree(s));
      }
      if (!shared) {
        conditions.add(0, c);
        constraints.remove(i);
      }
    }
    return conditions;
  }

  /**
   * The extremum of the problem without the conditions on the parameters, which holds where they
   * are true. Elsewhere there is no feasible point.
   */
  private static @org.matheclipse.core.annotation.AllowNIL IExpr underParameterConditions(IAST problem, List<IExpr> conditions,
      boolean isMax, EvalEngine engine) {
    IExpr result = engine.evaluate(problem);
    if (!result.isList2() || !result.second().isList()
        || !((IAST) result.second()).forAll(x -> x.isRuleAST())) {
      return F.NIL;
    }
    IASTAppendable and = F.ast(S.And, conditions.size());
    conditions.forEach(and::append);
    final IExpr condition = engine.evaluate(and.oneIdentity1());
    final IExpr bound = isMax ? F.CNInfinity : F.CInfinity;
    return F.list(F.Piecewise(F.list(F.list(result.first(), condition)), bound),
        ((IAST) result.second()).map(S.List, rule -> F.Rule(rule.first(),
            F.Piecewise(F.list(F.list(rule.second(), condition)), S.Indeterminate))));
  }

  /** The result of a problem without a bound, with its message for the two functions. */
  private static IExpr unboundedResult(ISymbol head, IAST varList, boolean isMax,
      EvalEngine engine) {
    if (head == S.Minimize || head == S.Maximize) {
      // The `1` is not attained at any point satisfying the constraints.
      Errors.printMessage(head, "natt", F.List(isMax ? "maximum" : "minimum"), engine);
    }
    return F.list(isMax ? F.CInfinity : F.CNInfinity,
        varList.map(v -> F.Rule(v, S.Indeterminate), 1));
  }

  /**
   * An equation <code>v == e</code> for a variable which is not in <code>e</code>: the problem
   * without <code>v</code> is solved and the value of <code>v</code> put back.
   */
  private static IExpr eliminatedExtremum(ISymbol head, IExpr objective, IExpr constraint,
      IAST varList, EvalEngine engine) {
    List<IExpr> conjuncts = new ArrayList<>();
    flattenConstraints(constraint, conjuncts);
    for (int k = 0; k < conjuncts.size(); k++) {
      IExpr c = conjuncts.get(k);
      if (!c.isAST(S.Equal, 3)) {
        continue;
      }
      if (innermostRoot(objective, varList).isPresent() && !c.first().isSymbol()
          && !c.second().isSymbol()) {
        c = solvedLinearEquation(c, varList, engine);
      }
      for (int side = 1; side <= 2; side++) {
        final IExpr v = ((IAST) c).get(side);
        final IExpr e = ((IAST) c).get(3 - side);
        if (!v.isSymbol() || !varList.contains(v) || !e.isFree(v) || !e.isPolynomial(varList)) {
          continue;
        }
        IASTAppendable rest = F.ast(S.And, conjuncts.size());
        for (int j = 0; j < conjuncts.size(); j++) {
          if (j != k) {
            IExpr other = engine.evaluate(F.xreplace(conjuncts.get(j), v, e));
            if (other.isFalse()) {
              return F.NIL;
            }
            if (!other.isTrue()) {
              rest.append(other);
            }
          }
        }
        IAST otherVars = varList.removeIf(x -> x.equals(v));
        if (otherVars.argSize() == 0) {
          return F.NIL;
        }
        IExpr reduced = engine.evaluate(F.xreplace(objective, v, e));
        IExpr problem = rest.argSize() == 0 ? reduced : F.List(reduced, rest.oneIdentity1());
        IExpr result = engine.evalQuiet(F.binaryAST2(head, problem,
            otherVars.argSize() == 1 && rest.argSize() == 0 ? otherVars.arg1() : otherVars));
        if (!result.isList2() || !result.second().isList()) {
          return F.NIL;
        }
        IAST rules = (IAST) result.second();
        IExpr value = engine.evaluate(F.ReplaceAll(e, rules));
        IASTAppendable all = F.ListAlloc(varList.argSize());
        for (IExpr variable : varList) {
          if (variable.equals(v)) {
            all.append(F.Rule(v, result.first().isDirectedInfinity() ? S.Indeterminate : value));
          } else {
            IExpr rule = F.NIL;
            for (IExpr r : rules) {
              if (r.isRule() && r.first().equals(variable)) {
                rule = r;
              }
            }
            if (rule.isNIL()) {
              return F.NIL;
            }
            all.append(rule);
          }
        }
        return F.list(result.first(), all);
      }
    }
    return F.NIL;
  }

  /**
   * The linear equation solved for its last variable with a number as coefficient, as
   * <code>z == 1-x-y</code> for <code>x+y+z == 1</code>; the equation itself for any other form.
   */
  private static IExpr solvedLinearEquation(IExpr equation, IAST varList, EvalEngine engine) {
    IExpr difference = engine.evaluate(F.Expand(F.Subtract(equation.first(), equation.second())));
    for (int i = varList.argSize(); i >= 1; i--) {
      final IExpr v = varList.get(i);
      IExpr coefficient = engine.evaluate(F.D(difference, v));
      if (coefficient.isNumber() && !coefficient.isZero()) {
        return F.Equal(v, engine.evaluate(F.Expand(
            F.Divide(F.Subtract(F.Times(coefficient, v), difference), coefficient))));
      }
    }
    return equation;
  }

  /**
   * A value is visibly not negative: a number which is not negative, an even power, an absolute
   * value, or a sum or product of such terms. Nothing else is tried.
   */
  private static boolean isVisiblyNonNegative(IExpr expr) {
    if (expr.isReal()) {
      return !expr.isNegative();
    }
    if (expr.isAbs()) {
      return true;
    }
    if (expr.isPower() && expr.exponent().isInteger()) {
      return ((IInteger) expr.exponent()).isEven() ? expr.base().isRealResult()
          || expr.base().isPolynomialStruct() || !expr.base().isNumber()
          : isVisiblyNonNegative(expr.base());
    }
    if (expr.isPlus() || expr.isTimes()) {
      for (IExpr arg : (IAST) expr) {
        if (!isVisiblyNonNegative(arg)) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  /** A value is visibly positive: a sum of terms which are not negative with a positive one. */
  private static boolean isVisiblyPositive(IExpr expr) {
    if (expr.isReal()) {
      return expr.isPositive();
    }
    if (expr.isPower() && expr.exponent().isInteger()) {
      return isVisiblyPositive(expr.base());
    }
    if (expr.isTimes()) {
      for (IExpr arg : (IAST) expr) {
        if (!isVisiblyPositive(arg)) {
          return false;
        }
      }
      return true;
    }
    if (expr.isPlus()) {
      boolean positive = false;
      for (IExpr arg : (IAST) expr) {
        if (!isVisiblyNonNegative(arg)) {
          return false;
        }
        positive |= isVisiblyPositive(arg);
      }
      return positive;
    }
    return false;
  }

  /**
   * The bound <code>f &gt;= bound</code> (or <code>&lt;=</code>) for all real values of the
   * variables is visible from the form of the difference: its numerator factors into terms
   * which are not negative and its denominator is positive.
   */
  private static boolean isBoundVisible(IExpr objective, IExpr bound, IAST varList, boolean isMax,
      EvalEngine engine) {
    for (IExpr variable : varList) {
      if (!variable.isSymbol()) {
        return false;
      }
    }
    IExpr difference = isMax ? F.Subtract(bound, objective) : F.Subtract(objective, bound);
    IExpr plain = engine.evalQuiet(difference);
    if (isRationalIn(plain, varList) && isVisiblyNonNegative(plain)) {
      // a sum of squares as it is written: (x^2-1)^2+(x+y)^2 - 0, whose expanded numerator
      // doesn't show it any more
      return true;
    }
    IExpr together = engine.evalQuiet(F.Together(difference));
    IExpr numerator = engine.evalQuiet(F.Factor(F.Numerator(together)));
    IExpr denominator = engine.evalQuiet(F.Denominator(together));
    return isRationalIn(numerator, varList) && isRationalIn(denominator, varList)
        && isVisiblyNonNegative(numerator) && isVisiblyPositive(denominator);
  }

  /** Numbers, the variables, sums, products and integer powers: real for real variables. */
  private static boolean isRationalIn(IExpr expr, IAST varList) {
    if (expr.isReal() || varList.contains(expr)) {
      return true;
    }
    if (expr.isPower() && expr.exponent().isInteger()) {
      return isRationalIn(expr.base(), varList);
    }
    if (expr.isPlus() || expr.isTimes()) {
      for (IExpr arg : (IAST) expr) {
        if (!isRationalIn(arg, varList)) {
          return false;
        }
      }
      return true;
    }
    return false;
  }

  /**
   * A straight ray on which the objective runs to <code>-Infinity</code> (for a minimum) and
   * every constraint holds: the problem has no bound. The rays start at a few points with small
   * integer coordinates and have small integer directions; on a ray the objective and the
   * constraints are polynomials in one variable whose coefficients decide.
   */
  private static boolean isUnboundedOnRay(IExpr objective, List<IExpr> equalities,
      List<IExpr> inequalities, List<Integer> inequalitySigns, List<Boolean> strict, IExpr[] vars,
      boolean isMax, EvalEngine engine) {
    final int n = vars.length;
    if (n > 5) {
      return false;
    }
    final int reach = n <= 3 ? 2 : 1;
    final int width = 2 * reach + 1;
    int directions = 1;
    for (int i = 0; i < n; i++) {
      directions *= width;
    }
    final ISymbol t = F.Dummy("t");
    final int[] bases = {0, 1, -1, 2, -2};
    for (int base : bases) {
      for (int code = 0; code < directions; code++) {
        int rest = code;
        boolean zero = true;
        IASTAppendable rules = F.ListAlloc(n);
        for (int i = 0; i < n; i++) {
          int d = rest % width - reach;
          rest /= width;
          zero &= d == 0;
          rules.append(F.Rule(vars[i], F.Plus(F.ZZ(base), F.Times(F.ZZ(d), t))));
        }
        if (zero) {
          continue;
        }
        IExpr onRay = engine.evaluate(F.Expand(F.ReplaceAll(objective, rules)));
        IExpr degree = engine.evaluate(F.Exponent(onRay, t));
        if (!onRay.isPolynomial(t) || !degree.isInteger() || !degree.isPositive()) {
          continue;
        }
        IExpr lead = engine.evaluate(F.Coefficient(onRay, t, degree));
        if (!(isMax ? lead.isPositive() : lead.isNegative())) {
          continue;
        }
        boolean feasible = true;
        for (int j = 0; feasible && j < equalities.size(); j++) {
          feasible = engine.evaluate(F.Expand(F.ReplaceAll(equalities.get(j), rules))).isZero();
        }
        for (int j = 0; feasible && j < inequalities.size(); j++) {
          IExpr g = inequalities.get(j);
          if (inequalitySigns.get(j) > 0) {
            g = F.Negate(g);
          }
          // g <= 0 for all t >= 0 if no coefficient is positive
          IExpr coefficients =
              engine.evaluate(F.CoefficientList(F.Expand(F.ReplaceAll(g, rules)), t));
          feasible = coefficients.isList();
          if (feasible) {
            for (IExpr c : (IAST) coefficients) {
              feasible &= c.isReal() && !c.isPositive();
            }
            if (feasible && strict.get(j)) {
              feasible = coefficients.argSize() > 0 && coefficients.first().isNegative();
            }
          }
        }
        if (feasible) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * The extremum of a function of several variables without constraints, which is not a
   * quadratic form: a sum of functions of one variable each, a polynomial which grows in every
   * direction, a function whose bound is visible from its form (a valley along a curve), or a
   * polynomial without a bound.
   */
  private static IExpr unconstrainedExtremum(ISymbol head, IExpr function, IAST varList,
      boolean isMax, EvalEngine engine) {
    try {
      final boolean report = head == S.Minimize || head == S.Maximize;
      final int n = varList.argSize();
      final IExpr[] vars = new IExpr[n];
      for (int i = 0; i < n; i++) {
        vars[i] = varList.get(i + 1);
      }
      final boolean polynomial = function.isPolynomial(varList);
      if (polynomial) {
        if (report) {
          IExpr separable = separableExtremum(head, function, varList, isMax, engine);
          if (separable.isPresent()) {
            return separable;
          }
        }
        IExpr squares = sumOfSquaresZero(function, varList, vars, isMax, engine);
        if (squares.isPresent()) {
          return squares;
        }
        if (isUnboundedOnRay(function, new ArrayList<>(), new ArrayList<>(), new ArrayList<>(),
            new ArrayList<>(), vars, isMax, engine)) {
          return unboundedResult(head, varList, isMax, engine);
        }
      }
      IASTAppendable equations = F.ListAlloc(n);
      List<IExpr> gradient = new ArrayList<>();
      for (IExpr v : vars) {
        IExpr derivative = engine.evaluate(F.D(function, v));
        gradient.add(engine.evalQuiet(F.Numerator(F.Together(derivative))));
        equations.append(F.Equal(derivative, F.C0));
      }
      IExpr solution = engine.evalQuiet(F.SolveDistinct(equations, varList, S.Reals));
      if (!solution.isListOfLists() || !solution.isFree(S.ConditionalExpression, true)) {
        return F.NIL;
      }
      boolean complete = true;
      IExpr bestValue = F.NIL;
      IAST bestRules = F.NIL;
      List<IExpr> openValues = new ArrayList<>();
      // A factor which all derivatives share vanishes on a curve or surface of stationary
      // points, which the solutions above need not show. Points of it are candidates; the set
      // of candidates is then not known to be complete.
      IExpr shared = commonFactor(gradient, varList, engine);
      if (shared.isPresent()) {
        complete = false;
        for (IAST point : pointsOnZeroSet(shared, vars, engine)) {
          IExpr value = engine.evaluate(applyRules(function, point));
          if (!isRealValue(value, engine)) {
            continue;
          }
          int order =
              bestValue.isNIL() ? (isMax ? 1 : -1) : compareValues(value, bestValue, engine);
          if (order != Integer.MIN_VALUE && (isMax ? order > 0 : order < 0)) {
            bestValue = value;
            bestRules = point;
          }
        }
      }
      for (IExpr rules : (IAST) solution) {
        IAST solutionRules = (IAST) rules;
        IAST point = orderedVarRules(solutionRules, vars);
        boolean determined = point.isPresent();
        for (int i = 1; determined && i < point.size(); i++) {
          determined = isFreeOfAll(((IAST) point.get(i)).second(), vars);
        }
        IExpr value;
        if (determined) {
          value = engine.evaluate(applyRules(function, point));
        } else {
          // a family of stationary points: its value counts if it is the same for all of them
          value = engine.evalQuiet(F.Simplify(F.ReplaceAll(function, solutionRules)));
          if (isFreeOfAll(value, vars)) {
            point = familyMember(function, solutionRules, vars, value, engine);
            if (point.isNIL() && isRealValue(value, engine)) {
              openValues.add(value);
              continue;
            }
          }
        }
        if (point.isNIL() || !isFreeOfAll(value, vars) || !isRealValue(value, engine)) {
          complete = false;
          continue;
        }
        int order = bestValue.isNIL() ? (isMax ? 1 : -1) : compareValues(value, bestValue, engine);
        if (order == Integer.MIN_VALUE) {
          return F.NIL;
        }
        if ((isMax ? order > 0 : order < 0)
            || (order == 0 && bestRules.isPresent() && isLexSmaller(point, bestRules))) {
          bestValue = value;
          bestRules = point;
        }
      }
      if (bestValue.isNIL()) {
        return F.NIL;
      }
      boolean proved = isBoundVisible(function, bestValue, varList, isMax, engine);
      if (!proved && polynomial && complete && isCoercive(function, vars, isMax, engine)) {
        proved = true;
        for (IExpr open : openValues) {
          int order = compareValues(open, bestValue, engine);
          proved &= order != Integer.MIN_VALUE && !(isMax ? order > 0 : order < 0);
        }
      }
      if (!proved) {
        return F.NIL;
      }
      IASTAppendable simplified = F.ListAlloc(bestRules.argSize());
      for (IExpr rule : bestRules) {
        simplified.append(F.Rule(rule.first(), simplifyCriticalValue(rule.second(), engine)));
      }
      return F.list(simplifyCriticalValue(bestValue, engine), simplified);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /** The time for the real zeros of the squares of a sum of squares, in milliseconds. */
  private static final long SUM_OF_SQUARES_MILLIS = 2000L;

  /**
   * The minimum <code>0</code> of a sum of even powers of polynomials, the maximum <code>0</code>
   * of its negative: it is attained where all the bases vanish, which is a smaller system than
   * the one of the gradient - <code>(x-1)^2+(x*y-1)^2+(y-1)^2</code> is <code>0</code> at
   * <code>x==1, y==1</code>. Of several such points the lexically smallest is taken.
   *
   * @return {@link F#NIL} if the function isn't such a sum or its bases have no common real zero
   */
  private static @AllowNIL IExpr sumOfSquaresZero(IExpr function, IAST varList, IExpr[] vars,
      boolean isMax, EvalEngine engine) {
    final IExpr sum = isMax ? engine.evaluate(F.Negate(function)) : function;
    if (!sum.isPlus()) {
      return F.NIL;
    }
    IASTAppendable equations = F.ast(S.And, sum.argSize());
    for (IExpr term : (IAST) sum) {
      IExpr power = term;
      if (term.isTimes() && term.argSize() == 2 && term.first().isRational()
          && term.first().isPositive()) {
        power = term.second();
      }
      if (!power.isPower() || !power.exponent().isInteger()
          || !((IInteger) power.exponent()).isEven() || !power.exponent().isPositive()
          || !isRationalIn(power.base(), varList)) {
        return F.NIL;
      }
      equations.append(F.Equal(power.base(), F.C0));
    }
    IExpr solutions = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Solve(equations, varList, S.Reals)), SUM_OF_SQUARES_MILLIS);
    if (!solutions.isListOfLists()) {
      return F.NIL;
    }
    IAST best = F.NIL;
    for (IExpr solution : (IAST) solutions) {
      IAST point = orderedVarRules((IAST) solution, vars);
      if (point.isNIL()) {
        continue;
      }
      boolean real = true;
      for (int i = 1; real && i < point.size(); i++) {
        IExpr value = ((IAST) point.get(i)).second();
        real = isFreeOfAll(value, vars) && value.isRealResult();
      }
      if (real && (best.isNIL() || isLexSmaller(point, best))) {
        best = point;
      }
    }
    if (best.isNIL()) {
      return F.NIL;
    }
    IASTAppendable rules = F.ListAlloc(best.argSize());
    for (IExpr rule : best) {
      rules.append(F.Rule(rule.first(), simplifyCriticalValue(rule.second(), engine)));
    }
    return F.list(F.C0, rules);
  }

  /**
   * The greatest common divisor of polynomials, if it is not a number.
   *
   * @return {@link F#NIL} if the polynomials have no common factor with a variable
   */
  private static IExpr commonFactor(List<IExpr> polynomials, IAST varList, EvalEngine engine) {
    IExpr gcd = F.NIL;
    for (IExpr p : polynomials) {
      if (!p.isPolynomial(varList)) {
        return F.NIL;
      }
      if (p.isZero()) {
        continue;
      }
      gcd = gcd.isNIL() ? p : engine.evalQuiet(F.PolynomialGCD(gcd, p));
      if (gcd.isNumber() || !gcd.isPolynomial(varList)) {
        return F.NIL;
      }
    }
    return gcd.isPresent() && !gcd.isNumber() ? gcd : F.NIL;
  }

  /**
   * A few real points of <code>g == 0</code>: all variables but one get a small number and the
   * equation is solved for the last one.
   */
  private static List<IAST> pointsOnZeroSet(IExpr g, IExpr[] vars, EvalEngine engine) {
    List<IAST> points = new ArrayList<>();
    final IExpr[] trials = {F.C1, F.CN1, F.C2, F.C0, F.C1D2, F.C3};
    for (IExpr trial : trials) {
      for (int last = vars.length - 1; last >= 0 && points.size() < 12; last--) {
        if (g.isFree(vars[last])) {
          continue;
        }
        IExpr restricted = g;
        for (int i = 0; i < vars.length; i++) {
          if (i != last) {
            restricted = F.xreplace(restricted, vars[i], trial);
          }
        }
        List<IExpr> roots = realSolutions(engine.evaluate(restricted), vars[last], engine);
        if (roots == null) {
          continue;
        }
        for (IExpr root : roots) {
          IASTAppendable point = F.ListAlloc(vars.length);
          for (int i = 0; i < vars.length; i++) {
            point.append(F.Rule(vars[i], i == last ? root : trial));
          }
          points.add(point);
        }
      }
    }
    return points;
  }

  /**
   * One point of a family of stationary points which is given by rules for a part of the
   * variables: the other variables get a small number. The point is returned only if the
   * objective has exactly the value of the family there.
   */
  private static IAST familyMember(IExpr function, IAST solutionRules, IExpr[] vars, IExpr value,
      EvalEngine engine) {
    final IExpr[] trials = {F.C1, F.C2, F.CN1, F.C3, F.C1D2, F.C0};
    for (IExpr trial : trials) {
      IASTAppendable free = F.ListAlloc(vars.length);
      for (IExpr v : vars) {
        boolean ruled = false;
        for (IExpr rule : solutionRules) {
          ruled |= rule.isRule() && rule.first().equals(v);
        }
        if (!ruled) {
          free.append(F.Rule(v, trial));
        }
      }
      IASTAppendable point = F.ListAlloc(vars.length);
      boolean real = true;
      for (IExpr v : vars) {
        IExpr coordinate = engine.evalQuiet(F.ReplaceAll(F.ReplaceAll(v, solutionRules), free));
        real &= isFreeOfAll(coordinate, vars) && isRealValue(coordinate, engine);
        point.append(F.Rule(v, coordinate));
      }
      if (real) {
        IExpr attained = engine.evalQuiet(F.Subtract(applyRules(function, point), value));
        if (attained.isZero() || signAtPoint(attained, engine) == 0) {
          return point;
        }
      }
    }
    return F.NIL;
  }

  /** A polynomial which is a sum of polynomials in one variable each: one problem for each. */
  private static IExpr separableExtremum(ISymbol head, IExpr function, IAST varList,
      boolean isMax, EvalEngine engine) {
    IExpr expanded = engine.evaluate(F.Expand(function));
    IAST terms = expanded.isPlus() ? (IAST) expanded : F.Plus(expanded);
    final int n = varList.argSize();
    IASTAppendable[] parts = new IASTAppendable[n];
    for (int i = 0; i < n; i++) {
      parts[i] = F.PlusAlloc(4);
    }
    IASTAppendable constant = F.PlusAlloc(2);
    for (IExpr term : terms) {
      int owner = -1;
      for (int i = 0; i < n; i++) {
        if (!term.isFree(varList.get(i + 1))) {
          if (owner >= 0) {
            return F.NIL;
          }
          owner = i;
        }
      }
      (owner < 0 ? constant : parts[owner]).append(term);
    }
    IASTAppendable value = F.PlusAlloc(n + 1);
    value.append(constant.oneIdentity0());
    IASTAppendable rules = F.ListAlloc(n);
    for (int i = 0; i < n; i++) {
      IExpr v = varList.get(i + 1);
      if (parts[i].argSize() == 0) {
        rules.append(F.Rule(v, F.C0));
        continue;
      }
      IExpr result = engine.evalQuiet(F.binaryAST2(head, parts[i].oneIdentity0(), v));
      if (!result.isList2() || !result.second().isList1()) {
        return F.NIL;
      }
      if (result.first().isDirectedInfinity()) {
        return unboundedResult(head, varList, isMax, engine);
      }
      value.append(result.first());
      rules.append(result.second().first());
    }
    return F.list(engine.evaluate(value), rules);
  }

  /**
   * A constrained problem for which the stationary points prove nothing: it may have no bound,
   * which a ray shows, or a bound which is visible from the form of the objective and attained
   * at a stationary point in the region.
   */
  private static IExpr unprovedRegionExtremum(ISymbol head, IExpr objective, IExpr constraint,
      IAST varList, boolean isMax, EvalEngine engine) {
    try {
      final int n = varList.argSize();
      final IExpr[] vars = new IExpr[n];
      for (int i = 0; i < n; i++) {
        vars[i] = varList.get(i + 1);
      }
      List<IExpr> conjuncts = new ArrayList<>();
      flattenConstraints(constraint, conjuncts);
      List<IExpr> equalities = new ArrayList<>();
      List<IExpr> inequalities = new ArrayList<>();
      List<Integer> signs = new ArrayList<>();
      List<Boolean> strict = new ArrayList<>();
      for (IExpr c : conjuncts) {
        if (!parseComparator(c, engine, equalities, inequalities, signs, strict)) {
          return F.NIL;
        }
      }
      if (isPolynomialProblem(objective, equalities, inequalities, varList) && isUnboundedOnRay(
          objective, equalities, inequalities, signs, strict, vars, isMax, engine)) {
        return unboundedResult(head, varList, isMax, engine);
      }
      IExpr candidate = lagrangeExtremum(head, objective, constraint, varList, isMax,
          MODE_ANY_POINT, deadline(), engine);
      if (candidate.isList2() && candidate.second().isList()
          && isBoundVisible(objective, candidate.first(), varList, isMax, engine)) {
        return candidate;
      }
      return F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * Compute the global extremum of a univariate objective <code>f(x)</code> over the feasible real
   * region described by a single constraint (or conjunction / disjunction of constraints). The
   * feasible region is derived as {@link org.matheclipse.core.expression.F#IntervalData} via
   * {@link IntervalDataSym#toIntervalData(IExpr, IExpr, EvalEngine, boolean)}. The candidate set
   * consists of the interior stationary points (the real roots of <code>f'(x) == 0</code> that lie
   * strictly inside the region) and the closed finite interval endpoints; unbounded ends are
   * handled by the limit of <code>f</code> towards <code>+/-Infinity</code> (an objective-improving
   * unbounded end yields <code>Infinity</code> / <code>-Infinity</code>). Following the WMA
   * conventions, an open endpoint isn't attained and the global optimum is taken over all attained
   * candidates.
   *
   * @param head the calling symbol ({@code Maximize} or {@code Minimize}) used for messages
   * @param objective the univariate objective function <code>f(x)</code>
   * @param constraint the constraint defining the feasible region
   * @param x the (single) variable
   * @param isMax <code>true</code> for a maximum, <code>false</code> for a minimum
   * @param engine the evaluation engine
   * @return the result <code>{value, {x -> p}}</code> or {@link F#NIL} if the region couldn't be
   *         determined as an interval
   */
  public static IExpr univariateConstrainedExtremum(ISymbol head, IExpr objective, IExpr constraint,
      IExpr x, boolean isMax, EvalEngine engine) {
    try {
      if (!x.isSymbol()) {
        return F.NIL;
      }
      IAST varList = F.list(x);
      // First detect an objective-improving unbounded end of the feasible region: derive the
      // region as interval data and, for every infinite end, test the limit of the objective.
      IExpr region = IntervalDataSym.toIntervalData(constraint, x, engine, true);
      if (region != null && region.isIntervalData()) {
        IAST intervalData = (IAST) region;
        if (intervalData.argSize() == 0) {
          return infeasible(head, objective, constraint, F.list(x), isMax, engine);
        }
        if (hasKinkFunction(objective, x)
            && engine.evalQuiet(F.Denominator(F.Together(objective))).isFree(x)) {
          // smooth between the kinks and without poles: decided piece by piece
          IExpr unbounded = unboundedUnivariateExtremum(objective, x, intervalData, isMax, true, engine);
          if (unbounded.isPresent()) {
            return withLimitMessage(head, unbounded, objective, constraint, x, isMax, engine);
          }
          IExpr pieces = univariateIntervalExtremum(objective, x, intervalData, isMax, engine);
          if (pieces.isPresent()) {
            return withLimitMessage(head, pieces, objective, constraint, x, isMax, engine);
          }
        }
        if (isPoleAwareQuotient(objective, x, engine)) {
          // a rational objective (or one with only polynomial poles) is decided with its poles
          IAST domain = quotientDomain(objective, x, engine);
          IAST feasible = domain == null ? F.NIL
              : isRealLine(domain) ? intervalData
                  : IntervalDataSym.intersection(intervalData, domain, engine, true);
          if (feasible.isPresent()) {
            if (feasible.argSize() == 0) {
              // no feasible point where the objective is real valued (like WMA)
              Errors.printMessage(head, "infeas", F.List(F.List(x), constraint, objective),
                  engine);
              return F.list(isMax ? F.CNInfinity : F.CInfinity,
                  F.list(F.Rule(x, S.Indeterminate)));
            }
            IExpr quotient =
                quotientConstrainedExtremum(head, objective, x, feasible, isMax, engine);
            if (quotient.isPresent()) {
              return quotient;
            }
          }
        }
        IExpr unbounded = unboundedUnivariateExtremum(objective, x, intervalData, isMax, true, engine);
        if (unbounded.isPresent()) {
          return withLimitMessage(head, unbounded, objective, constraint, x, isMax, engine);
        }
        IExpr interval = univariateIntervalExtremum(objective, x, intervalData, isMax, engine);
        if (interval.isPresent() || !isRationalObjective(objective, x, engine)) {
          // the Lagrange method drops periodic families of stationary points and misses limits
          // at the ends of the region; a non rational objective which cannot be decided here
          // stays unevaluated
          return interval.isPresent()
              ? withLimitMessage(head, interval, objective, constraint, x, isMax, engine)
              : F.NIL;
        }
      }
      // Delegate the finite (compact-region) case to the proven multivariate KKT / Lagrange
      // machinery with the single variable as a one-element variable list.
      return multivariateExtremum(head, F.List(objective, constraint), varList, isMax, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(head, rex);
    }
  }

  /**
   * The result <code>{value, {x -> point}}</code>, with a message if the value is only a limit: the
   * point violates the constraint or the objective has no value there.
   */
  private static IExpr withLimitMessage(ISymbol head, IExpr result, IExpr objective,
      IExpr constraint, IExpr x, boolean isMax, EvalEngine engine) {
    if ((head == S.Maximize || head == S.Minimize) && result.isList2()
        && result.second().isList1() && result.second().first().isRuleAST()) {
      final IExpr point = result.second().first().second();
      if (point.isDirectedInfinity() || result.first().isDirectedInfinity()
          || engine.evalQuiet(F.xreplace(constraint, x, point)).isFalse()
          || !engine.evalQuiet(F.xreplace(objective, x, point)).isSpecialsFree()) {
        printNotAttained(head, result.first(), point, isMax, engine);
      }
    }
    return result;
  }

  /**
   * The message for an extremum which is only a limit: a finite value at a finite point is a result
   * on the boundary. An objective which is unbounded towards <code>Infinity</code> has no message.
   */
  private static void printNotAttained(ISymbol head, IExpr value, IExpr point, boolean isMax,
      EvalEngine engine) {
    final boolean isUnbounded = value.isDirectedInfinity();
    final boolean atInfinity = point.isDirectedInfinity();
    if (!isUnbounded || !atInfinity) {
      Errors.printMessage(head, isUnbounded || atInfinity ? "natt" : "wksol",
          F.List(isMax ? "maximum" : "minimum"), engine);
    }
  }

  /** The most members of a periodic family of stationary points which are enumerated. */
  private static final int FAMILY_ENUMERATION_LIMIT = 1000;

  /**
   * Optimize a univariate objective which isn't a rational function over the feasible intervals.
   * The candidates are the real stationary points inside an interval - including the members of a
   * periodic family <code>a+b*C(1)</code> which lie in it, which the Lagrange method doesn't see -
   * the closed endpoints, and the limits at the open or infinite ends, which are not attained:
   * <code>Minimize({Sin(t), t&gt;0}, t)</code> is <code>{-1, {t-&gt;3*Pi/2}}</code>.
   *
   * @return <code>{value, {x-&gt;point}}</code> or {@link F#NIL} if a candidate cannot be
   *         determined
   */
  private static IExpr univariateIntervalExtremum(IExpr objective, IExpr x, IAST intervalData,
      boolean isMax, EvalEngine engine) {
    boolean kinked = hasKinkFunction(objective, x);
    List<IExpr> kinks = new ArrayList<IExpr>();
    List<IExpr[]> kinkFamilies = new ArrayList<IExpr[]>();
    if (kinked && !kinkPoints(objective, x, kinks, kinkFamilies, engine)) {
      return F.NIL;
    }
    if (objective.isFree(x)) {
      return constantOn(objective, x, intervalData, engine);
    }
    Extremum best = new Extremum(isMax);
    // the first piece on which the objective is constant and which no constraint cuts off
    final boolean realLine = isRealLine(intervalData);
    IExpr flatValue = F.NIL;
    IExpr flatPoint = F.NIL;
    for (int i = 1; i < intervalData.size(); i++) {
      IAST interval = intervalEntry(intervalData, i);
      if (interval.isNIL()) {
        return F.NIL;
      }
      IExpr lo = interval.arg1();
      IExpr hi = interval.arg4();
      boolean loClosed = interval.arg2() == S.LessEqual;
      boolean hiClosed = interval.arg3() == S.LessEqual;
      if (!kinked) {
        if (!pieceCandidates(objective, x, lo, loClosed, hi, hiClosed, best, engine)) {
          return F.NIL;
        }
        continue;
      }
      // split the interval at the kinks: on every piece the objective is a smooth branch
      List<IExpr> breaks = kinksInside(kinks, kinkFamilies, lo, hi, engine);
      if (breaks == null) {
        return F.NIL;
      }
      IExpr pieceLo = lo;
      boolean pieceLoClosed = loClosed;
      for (int j = 0; j <= breaks.size(); j++) {
        IExpr pieceHi = j < breaks.size() ? breaks.get(j) : hi;
        boolean pieceHiClosed = j < breaks.size() || hiClosed;
        IExpr branch = pieceBranch(objective, x, pieceLo, pieceHi, engine);
        if (branch.isNIL() || !pieceCandidates(branch, x, pieceLo, pieceLoClosed, pieceHi,
            pieceHiClosed, best, engine)) {
          return F.NIL;
        }
        if ((realLine ? breaks.size() > 0 : j > 0 && j < breaks.size()) && branch.isFree(x)
            && (flatValue.isNIL() || isBetter(branch, flatValue, isMax, engine))) {
          flatValue = branch;
          flatPoint = j == 0 ? engine.evaluate(F.Subtract(pieceHi, F.C1))
              : j == breaks.size() ? engine.evaluate(F.Plus(pieceLo, F.C1))
                  : innerPoint(pieceLo, pieceHi, engine);
        }
        pieceLo = pieceHi;
        pieceLoClosed = true;
      }
    }
    if (best.value.isNIL()) {
      return F.NIL;
    }
    final IExpr point = flatValue.isPresent() && !isBetter(best.value, flatValue, isMax, engine) //
        ? flatPoint
        : best.point;
    return F.list(best.value, F.list(F.Rule(x, point)));
  }

  /** The constant objective at a point of the first interval. */
  @AllowNIL
  private static IExpr constantOn(IExpr objective, IExpr x, IAST intervalData, EvalEngine engine) {
    final IAST interval = intervalData.argSize() > 0 ? intervalEntry(intervalData, 1) : F.NIL;
    if (interval.isNIL()) {
      return F.NIL;
    }
    final IExpr lo = interval.arg1();
    final IExpr hi = interval.arg4();
    final IExpr point;
    if (interval.arg2() == S.LessEqual) {
      point = lo;
    } else if (interval.arg3() == S.LessEqual) {
      point = hi;
    } else if (lo.isNegativeInfinity()) {
      point = hi.isInfinity() ? F.C0 : engine.evaluate(F.Subtract(hi, F.C1));
    } else {
      point = hi.isInfinity() ? engine.evaluate(F.Plus(lo, F.C1)) : innerPoint(lo, hi, engine);
    }
    return F.list(objective, F.list(F.Rule(x, point)));
  }

  private static boolean isBetter(IExpr value, IExpr other, boolean isMax, EvalEngine engine) {
    return engine.evalTrue(isMax ? F.Greater(value, other) : F.Less(value, other));
  }

  /**
   * Add the candidates of a smooth objective on one interval: the real stationary points inside
   * it, the members of a periodic family of stationary points which lie in it, the closed
   * endpoints and the limits at the open or infinite ends.
   *
   * @return <code>false</code> if a candidate cannot be determined
   */
  private static boolean pieceCandidates(IExpr objective, IExpr x, IExpr lo, boolean loClosed,
      IExpr hi, boolean hiClosed, Extremum best, EvalEngine engine) {
    IExpr derivative = S.D.of(engine, objective, x);
    List<IExpr> stationary = new ArrayList<IExpr>();
    List<IExpr[]> families = new ArrayList<IExpr[]>();
    if (!engine.evalQuiet(F.Together(derivative)).isZero()) {
      if (derivative.isTimes()) {
        // the factors without a zero: E^(1/x)/x^2
        IASTAppendable factors = F.TimesAlloc(derivative.argSize());
        for (IExpr factor : (IAST) derivative) {
          if (!factor.isExp() && !(factor.isPower() && factor.exponent().isNegativeResult())) {
            factors.append(factor);
          }
        }
        derivative = factors.oneIdentity1();
      }
      IExpr solution = derivative.isNumber() && !derivative.isZero() ? F.CEmptyList : F.NIL;
      if (solution.isNIL() && derivative.has(y -> y.isInexactNumber(), false)
          && Double.isFinite(endValue(lo, engine)) && Double.isFinite(endValue(hi, engine))) {
        // infinitely many zeros on the real line may be finitely many in the interval
        solution = NSolve.rootsBetween(derivative, x, lo, hi, engine);
      }
      if (solution.isNIL()) {
        solution = engine.evalQuiet(F.SolveDistinct(F.Equal(derivative, F.C0), x, S.Reals));
      }
      if (!solution.isList() || !solution.isFree(S.Solve)
          || !realPointsAndFamilies((IAST) solution, stationary, families, engine)) {
        return false;
      }
    }
    // a constant objective takes its value at the ends of the interval
    for (IExpr point : stationary) {
      if (isInside(point, lo, loClosed, hi, hiClosed, engine)
          && !best.consider(engine.evaluate(F.xreplace(objective, x, point)), point, true,
              engine)) {
        return false;
      }
    }
    // on an unbounded interval every family is constant valued (else it declines), so its
    // members bound the values which a non existing limit at infinity leaves open
    boolean periodic = !families.isEmpty();
    for (IExpr[] family : families) {
      if (!familyCandidates(objective, x, family[0], family[1], lo, loClosed, hi, hiClosed, best,
          engine)) {
        return false;
      }
    }
    // the limits at a point inside the interval where the objective has no value
    for (IExpr pole : singularPointsInside(objective, x, lo, hi, engine)) {
      if (!engine.evalQuiet(F.xreplace(objective, x, pole)).isRealResult()) {
        for (String direction : new String[] {"FromAbove", "FromBelow"}) {
          IExpr limit = oneSidedLimit(objective, x, pole, direction, engine);
          if (!limit.isInfinity() && !limit.isNegativeInfinity()
              && !best.consider(limit, pole, false, engine)) {
            return false;
          }
        }
      }
    }
    return endCandidate(objective, x, lo, loClosed, F.CNInfinity, periodic, best, engine)
        && endCandidate(objective, x, hi, hiClosed, F.CInfinity, periodic, best, engine);
  }

  /**
   * Split the solutions <code>{{x-&gt;p1}, ...}</code> of a univariate equation into real points
   * and periodic families <code>{offset, step}</code> of the form
   * <code>ConditionalExpression(offset+step*C(1), C(1) &isin; Integers)</code>.
   *
   * @return <code>false</code> if a solution is of another form
   */
  private static boolean realPointsAndFamilies(IAST solution, List<IExpr> points,
      List<IExpr[]> families, EvalEngine engine) {
    ISymbol k = F.Dummy("k");
    for (IExpr rules : solution) {
      if (!rules.isList1() || !rules.first().isRule()) {
        return false;
      }
      IExpr point = rules.first().second();
      if (point.isConditionalExpression()) {
        IExpr condition = point.second();
        if (!condition.isAST(S.Element, 3) || !condition.first().isAST(S.C, 2)
            || condition.second() != S.Integers) {
          return false;
        }
        IExpr c = condition.first();
        IExpr member = F.subst(point.first(), x2 -> x2.equals(c) ? k : F.NIL);
        if (!member.isFree(S.C, true)) {
          return false;
        }
        IExpr offset = engine.evaluate(F.subst(member, k, F.C0));
        IExpr step = engine.evaluate(F.D(member, k));
        if (!offset.isRealResult() || !step.isRealResult() || step.isZero()
            || !engine.evaluate(F.D(step, k)).isZero()) {
          return false;
        }
        families.add(new IExpr[] {offset, step});
      } else if (point.isRealResult()) {
        if (!points.contains(point)) {
          points.add(point);
        }
      } else {
        return false;
      }
    }
    return true;
  }

  /** Whether <code>Abs</code>, <code>Max</code> or <code>Min</code> of <code>x</code> occurs. */
  private static boolean hasKinkFunction(IExpr objective, IExpr x) {
    return !objective.isFree(
        e -> (e.isAbs() || e.isAST(S.Max) || e.isAST(S.Min)) && !e.isFree(x), false);
  }

  /**
   * The real kinks of the objective and the periodic families of kinks.
   *
   * @return <code>false</code> if the kinks cannot be determined
   */
  private static boolean kinkPoints(IExpr objective, IExpr x, List<IExpr> kinks,
      List<IExpr[]> families, EvalEngine engine) {
    List<IExpr> equations = new ArrayList<IExpr>();
    if (!collectKinkEquations(objective, x, equations)) {
      return false;
    }
    for (IExpr equation : equations) {
      IExpr solution = engine.evalQuiet(F.SolveDistinct(F.Equal(equation, F.C0), x, S.Reals));
      if (!solution.isList() || !solution.isFree(S.Solve)
          || !realPointsAndFamilies((IAST) solution, kinks, families, engine)) {
        return false;
      }
    }
    return true;
  }

  /**
   * The kinks strictly inside the interval, in increasing order, including the members of the
   * periodic families of kinks.
   *
   * @return <code>null</code> if they cannot be ordered, or a family meets an unbounded interval
   */
  private static List<IExpr> kinksInside(List<IExpr> kinks, List<IExpr[]> families, IExpr lo,
      IExpr hi, EvalEngine engine) {
    double loD = endValue(lo, engine);
    double hiD = endValue(hi, engine);
    if (Double.isNaN(loD) || Double.isNaN(hiD)) {
      return null;
    }
    List<IExpr> points = new ArrayList<IExpr>(kinks);
    for (IExpr[] family : families) {
      double a = engine.evalQuiet(F.N(family[0])).evalfNaN();
      double b = Math.abs(engine.evalQuiet(F.N(family[1])).evalfNaN());
      if (Double.isNaN(a) || Double.isNaN(b) || b == 0.0 || Double.isInfinite(loD)
          || Double.isInfinite(hiD)) {
        return null;
      }
      long first = (long) Math.floor((loD - a) / b);
      long last = (long) Math.ceil((hiD - a) / b);
      if (last - first > FAMILY_ENUMERATION_LIMIT) {
        return null;
      }
      IExpr step = engine.evaluate(F.Abs(family[1]));
      for (long m = first; m <= last; m++) {
        points.add(engine.evaluate(F.Plus(family[0], F.Times(F.ZZ(m), step))));
      }
    }
    List<IExpr> inside = new ArrayList<IExpr>();
    List<Double> values = new ArrayList<Double>();
    for (IExpr point : points) {
      double d = engine.evalQuiet(F.N(point)).evalfNaN();
      if (Double.isNaN(d)) {
        return null;
      }
      if (d <= loD || d >= hiD || !engine.evalTrue(F.Less(lo, point))
          || !engine.evalTrue(F.Less(point, hi))) {
        continue;
      }
      int position = 0;
      while (position < values.size() && values.get(position) < d) {
        position++;
      }
      if (position < values.size() && values.get(position) == d) {
        continue;
      }
      values.add(position, d);
      inside.add(position, point);
    }
    return inside;
  }

  /**
   * The smooth branch of the objective between two neighboured kinks: every <code>Abs(u)</code>
   * becomes <code>u</code> or <code>-u</code>, and every <code>Max</code> or <code>Min</code> the
   * argument which wins, as decided at three inner points of the piece.
   *
   * @return {@link F#NIL} if the branch changes inside the piece or cannot be decided
   */
  @AllowNIL
  private static IExpr pieceBranch(IExpr objective, IExpr x, IExpr lo, IExpr hi,
      EvalEngine engine) {
    IExpr[] samples;
    if (lo.isNegativeInfinity() && hi.isInfinity()) {
      samples = new IExpr[] {F.CN1, F.C0, F.C1};
    } else if (lo.isNegativeInfinity()) {
      samples = new IExpr[] {F.Subtract(hi, F.C3), F.Subtract(hi, F.C2), F.Subtract(hi, F.C1)};
    } else if (hi.isInfinity()) {
      samples = new IExpr[] {F.Plus(lo, F.C1), F.Plus(lo, F.C2), F.Plus(lo, F.C3)};
    } else {
      IExpr width = F.Subtract(hi, lo);
      samples = new IExpr[] {F.Plus(lo, F.Times(F.C1D4, width)),
          F.Plus(lo, F.Times(F.C1D2, width)), F.Plus(lo, F.Times(F.QQ(3, 4), width))};
    }
    IExpr branch = F.NIL;
    for (IExpr sample : samples) {
      IExpr at = engine.evaluate(sample);
      IExpr candidate = branchAt(objective, x, at, engine);
      if (candidate.isNIL() || (branch.isPresent() && !branch.equals(candidate))) {
        return F.NIL;
      }
      branch = candidate;
    }
    return engine.evaluate(branch);
  }

  /** The branch of <code>expr</code> which holds near the point <code>x==at</code>. */
  @AllowNIL
  private static IExpr branchAt(IExpr expr, IExpr x, IExpr at, EvalEngine engine) {
    if (!expr.isAST() || expr.isFree(x)) {
      return expr;
    }
    IAST ast = (IAST) expr;
    IASTMutable result = ast.copy();
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = branchAt(ast.get(i), x, at, engine);
      if (arg.isNIL()) {
        return F.NIL;
      }
      result.set(i, arg);
    }
    if (ast.isAbs()) {
      double sign = valueAt(ast.arg1(), x, at, engine);
      if (Double.isNaN(sign) || sign == 0.0) {
        return F.NIL;
      }
      return sign > 0 ? result.arg1() : F.Negate(result.arg1());
    }
    if (ast.isAST(S.Max) || ast.isAST(S.Min)) {
      boolean max = ast.isAST(S.Max);
      int winner = 0;
      double winnerValue = Double.NaN;
      for (int i = 1; i < ast.size(); i++) {
        double d = valueAt(ast.get(i), x, at, engine);
        if (Double.isNaN(d)) {
          return F.NIL;
        }
        if (winner == 0 || (max ? d > winnerValue : d < winnerValue)) {
          winner = i;
          winnerValue = d;
        } else if (d == winnerValue) {
          return F.NIL;
        }
      }
      return winner == 0 ? F.NIL : result.get(winner);
    }
    return result;
  }

  /** The numeric value of an end of an interval; <code>NaN</code> if it is no real number. */
  private static double endValue(IExpr end, EvalEngine engine) {
    if (end.isNegativeInfinity()) {
      return Double.NEGATIVE_INFINITY;
    }
    if (end.isInfinity()) {
      return Double.POSITIVE_INFINITY;
    }
    return engine.evalQuiet(F.N(end)).evalfNaN();
  }

  private static double valueAt(IExpr expr, IExpr x, IExpr at, EvalEngine engine) {
    return engine.evalQuiet(F.N(F.xreplace(expr, x, at))).evalfNaN();
  }

  /**
   * Add the real points where the objective has no derivative to the candidates: the zeros of the
   * argument of an <code>Abs(u)</code> and the points where the two arguments of
   * <code>Max(a, b)</code> or <code>Min(a, b)</code> are equal. <code>Abs(x^2-2)</code> has its
   * minimum at <code>Sqrt(2)</code>, where the equation of the derivative has no root.
   *
   * @return <code>false</code> if the points cannot be determined
   */
  private static boolean addKinks(IExpr objective, IExpr x, List<IExpr> candidates,
      EvalEngine engine) {
    List<IExpr> kinks = new ArrayList<IExpr>();
    if (!collectKinkEquations(objective, x, kinks)) {
      return false;
    }
    for (IExpr kink : kinks) {
      IExpr solution = engine.evalQuiet(F.SolveDistinct(F.Equal(kink, F.C0), x, S.Reals));
      if (!solution.isList() || !solution.isFree(S.Solve)) {
        return false;
      }
      for (IExpr rules : (IAST) solution) {
        if (!rules.isList1() || !rules.first().isRule()) {
          return false;
        }
        IExpr point = rules.first().second();
        if (!point.isRealResult()) {
          // a family of kinks of a periodic argument
          return false;
        }
        if (!candidates.contains(point)) {
          candidates.add(point);
        }
      }
    }
    return true;
  }

  /** Collect the expressions whose zeros are the kinks of the subexpressions of <code>expr</code>. */
  private static boolean collectKinkEquations(IExpr expr, IExpr x, List<IExpr> kinks) {
    if (!expr.isAST() || expr.isFree(x)) {
      return true;
    }
    IAST ast = (IAST) expr;
    if (ast.isAbs()) {
      kinks.add(ast.arg1());
    } else if (ast.isAST(S.Max) || ast.isAST(S.Min)) {
      if (ast.argSize() > 8) {
        return false;
      }
      for (int i = 1; i < ast.size(); i++) {
        if (ast.get(i).isList()) {
          return false;
        }
        for (int j = i + 1; j < ast.size(); j++) {
          kinks.add(F.Subtract(ast.get(i), ast.get(j)));
        }
      }
    }
    for (IExpr arg : ast) {
      if (!collectKinkEquations(arg, x, kinks)) {
        return false;
      }
    }
    return true;
  }

  /** Test if the objective is a rational function of <code>x</code>. */
  private static boolean isRationalObjective(IExpr objective, IExpr x, EvalEngine engine) {
    IExpr together = engine.evalQuiet(F.Together(objective));
    return engine.evalQuiet(F.Numerator(together)).isPolynomial(x)
        && engine.evalQuiet(F.Denominator(together)).isPolynomial(x);
  }

  /** The best value found so far; an attained value wins a tie against a limit. */
  private static final class Extremum {
    final boolean isMax;
    IExpr value = F.NIL;
    IExpr point = F.NIL;
    double numeric;
    boolean attained;

    Extremum(boolean isMax) {
      this.isMax = isMax;
    }

    /** @return <code>false</code> if the value is not a real number */
    boolean consider(IExpr candidate, IExpr at, boolean isAttained, EvalEngine engine) {
      double d = engine.evalQuiet(F.N(candidate)).evalfNaN();
      if (Double.isNaN(d) || Double.isInfinite(d)) {
        return false;
      }
      if (value.isPresent()) {
        double tolerance = Config.SPECIAL_FUNCTIONS_TOLERANCE * Math.max(1.0, Math.abs(d));
        double improvement = isMax ? d - numeric : numeric - d;
        if (improvement < -tolerance || (improvement <= tolerance && (attained || !isAttained))) {
          return true;
        }
      }
      value = candidate;
      point = at;
      numeric = d;
      attained = isAttained;
      return true;
    }
  }

  private static boolean isInside(IExpr point, IExpr lo, boolean loClosed, IExpr hi,
      boolean hiClosed, EvalEngine engine) {
    return engine.evalTrue(loClosed ? F.LessEqual(lo, point) : F.Less(lo, point))
        && engine.evalTrue(hiClosed ? F.LessEqual(point, hi) : F.Less(point, hi));
  }

  /**
   * Whether the objective takes the same value at the five members <code>-2, ..., 2</code> of a
   * family of points.
   *
   * @param member the member of the family for an index
   * @return <code>1</code> if it does, <code>0</code> if the values differ and <code>-1</code> if
   *         one of them is no real number
   */
  private static int sameValueAlongFamily(IExpr objective, IExpr x,
      java.util.function.IntFunction<IExpr> member, EvalEngine engine) {
    boolean constant = true;
    double reference = Double.NaN;
    for (int m = -2; m <= 2; m++) {
      double d = engine.evalQuiet(F.N(F.xreplace(objective, x, member.apply(m)))).evalfNaN();
      if (Double.isNaN(d)) {
        return -1;
      }
      if (m == -2) {
        reference = d;
      } else if (Math.abs(d - reference) > Config.SPECIAL_FUNCTIONS_TOLERANCE
          * Math.max(1.0, Math.abs(reference))) {
        constant = false;
      }
    }
    return constant ? 1 : 0;
  }

  /**
   * Whether a solution of <code>f'(x) == 0</code> is a periodic family
   * <code>ConditionalExpression(offset + step*C(1), C(1) &isin; Integers)</code>. A solution with
   * any other condition - one on a parameter, say - is none.
   */
  private static boolean isPeriodicFamily(IExpr solution) {
    return solution.isConditionalExpression() && solution.second().isAST(S.Element, 3)
        && solution.second().first().isAST(S.C, 2) && solution.second().second() == S.Integers
        && !solution.first().isFree(solution.second().first());
  }

  private static IExpr familyMemberAt(IExpr solution, int index) {
    final IExpr constant = solution.second().first();
    final IExpr k = F.ZZ(index);
    return F.subst(solution.first(), e -> e.equals(constant) ? k : F.NIL);
  }

  /**
   * The stationary point which stands for a solution of <code>f'(x) == 0</code>: the solution
   * itself, or for a periodic family its member with <code>C(1) = 0</code>, if the function takes
   * the same value at every member - as <code>Sin(2*t)</code> does at <code>Pi/4 + Pi*C(1)</code>.
   *
   * @return {@link F#NIL} if the function changes along the family
   */
  static IExpr familyMember(IExpr function, IExpr x, IExpr solution, EvalEngine engine) {
    if (!isPeriodicFamily(solution)) {
      return solution;
    }
    if (sameValueAlongFamily(function, x, m -> familyMemberAt(solution, m), engine) != 1) {
      return F.NIL;
    }
    return engine.evaluate(familyMemberAt(solution, 0));
  }

  /** How many points of one period are sampled to confirm an extremum of a periodic family. */
  private static final int PERIOD_SAMPLES = 720;

  /**
   * Whether the extremum found at a member of a periodic family holds over the whole period: the
   * function is sampled between two neighbouring members, and a sample which is no real number or
   * lies beyond the value - near a pole, say - refutes it. A stationary point alone is only a
   * local extremum.
   *
   * @param solution a solution of <code>f'(x) == 0</code>; anything but a periodic family is
   *        confirmed without sampling
   * @param maximum <code>true</code> for a maximum, <code>false</code> for a minimum
   */
  static boolean holdsOverPeriod(IExpr function, IExpr x, IExpr solution, IExpr value,
      boolean maximum, EvalEngine engine) {
    if (!isPeriodicFamily(solution)) {
      return true;
    }
    double start = engine.evalQuiet(F.N(familyMemberAt(solution, 0))).evalfNaN();
    double end = engine.evalQuiet(F.N(familyMemberAt(solution, 1))).evalfNaN();
    double bound = engine.evalQuiet(F.N(value)).evalfNaN();
    if (Double.isNaN(start) || Double.isNaN(end) || Double.isNaN(bound) || start == end) {
      return false;
    }
    double tolerance = Config.SPECIAL_FUNCTIONS_TOLERANCE * Math.max(1.0, Math.abs(bound));
    for (int i = 1; i < PERIOD_SAMPLES; i++) {
      double point = start + (end - start) * i / PERIOD_SAMPLES;
      double sample = engine.evalQuiet(F.N(F.xreplace(function, x, F.num(point)))).evalfNaN();
      if (!Double.isFinite(sample)
          || (maximum ? sample > bound + tolerance : sample < bound - tolerance)) {
        return false;
      }
    }
    return true;
  }

  /** The half width of the range sampled by {@link #holdsOnSamples}. */
  private static final double SAMPLE_RANGE = 20.0;

  /** The number of points sampled by {@link #holdsOnSamples}. */
  private static final int RANGE_SAMPLES = 1000;

  /** Whether <code>function</code> has a circular function of <code>x</code>. */
  private static boolean hasTrigonometricOf(IExpr function, IExpr x) {
    return function.has(e -> e.isAST1() && !e.isFree(x, true)
        && (e.isAST(S.Sin) || e.isAST(S.Cos) || e.isAST(S.Tan) || e.isAST(S.Cot)
            || e.isAST(S.Sec) || e.isAST(S.Csc)), true);
  }

  /**
   * Whether no sample of <code>function</code> on <code>[-SAMPLE_RANGE, SAMPLE_RANGE]</code> lies
   * beyond <code>value</code>. Samples which aren't real numbers are skipped, and a value which
   * isn't a number holds.
   *
   * @param maximum <code>true</code> for a maximum, <code>false</code> for a minimum
   */
  private static boolean holdsOnSamples(IExpr function, IExpr x, IExpr value, boolean maximum,
      EvalEngine engine) {
    double bound = engine.evalQuiet(F.N(value)).evalfNaN();
    if (Double.isNaN(bound)) {
      // a value with parameters isn't compared with samples
      return true;
    }
    double tolerance = Config.SPECIAL_FUNCTIONS_TOLERANCE * Math.max(1.0, Math.abs(bound));
    for (int i = 0; i <= RANGE_SAMPLES; i++) {
      engine.checkTimeLimit();
      double point = -SAMPLE_RANGE + 2.0 * SAMPLE_RANGE * i / RANGE_SAMPLES;
      double sample = engine.evalQuiet(F.N(F.xreplace(function, x, F.num(point)))).evalfNaN();
      if (Double.isFinite(sample)
          && (maximum ? sample > bound + tolerance : sample < bound - tolerance)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Add the members <code>offset+step*k</code> of a periodic family of stationary points which lie
   * in the interval. On an unbounded interval this is only possible if the objective takes the
   * same value at every member.
   */
  private static boolean familyCandidates(IExpr objective, IExpr x, IExpr offset, IExpr step,
      IExpr lo, boolean loClosed, IExpr hi, boolean hiClosed, Extremum best, EvalEngine engine) {
    double a = engine.evalQuiet(F.N(offset)).evalfNaN();
    double b = engine.evalQuiet(F.N(step)).evalfNaN();
    if (Double.isNaN(a) || Double.isNaN(b)) {
      return false;
    }
    int sameValue = sameValueAlongFamily(objective, x,
        m -> F.Plus(offset, F.Times(F.ZZ(m), step)), engine);
    if (sameValue < 0) {
      return false;
    }
    boolean constant = sameValue == 1;
    double loD = endValue(lo, engine);
    double hiD = endValue(hi, engine);
    if (Double.isNaN(loD) || Double.isNaN(hiD)) {
      return false;
    }
    double k1 = (loD - a) / b;
    double k2 = (hiD - a) / b;
    double kMin = Math.min(k1, k2);
    double kMax = Math.max(k1, k2);
    long first;
    long last;
    if (Double.isInfinite(kMin) && Double.isInfinite(kMax)) {
      first = -1;
      last = 1;
    } else if (Double.isInfinite(kMin)) {
      first = (long) Math.floor(kMax) - 2;
      last = (long) Math.floor(kMax) + 1;
    } else if (Double.isInfinite(kMax)) {
      first = (long) Math.ceil(kMin) - 1;
      last = (long) Math.ceil(kMin) + 2;
    } else {
      first = (long) Math.ceil(kMin) - 1;
      last = (long) Math.floor(kMax) + 1;
    }
    if (!constant && (Double.isInfinite(kMin) || Double.isInfinite(kMax))) {
      return false;
    }
    if (last - first > FAMILY_ENUMERATION_LIMIT) {
      if (!constant) {
        return false;
      }
      last = first + 3;
    }
    for (long m = first; m <= last; m++) {
      IExpr point = engine.evaluate(F.Plus(offset, F.Times(F.ZZ(m), step)));
      if (isInside(point, lo, loClosed, hi, hiClosed, engine)) {
        if (!best.consider(engine.evaluate(F.xreplace(objective, x, point)), point, true,
            engine)) {
          return false;
        }
        if (constant) {
          return true;
        }
      }
    }
    return true;
  }

  /**
   * Add the value at a closed finite end, or the limit towards an open or infinite end, which is
   * not attained. A limit which doesn't exist, like the one of <code>Sin(x)</code> at infinity,
   * adds no candidate if a periodic family of stationary points bounds the values.
   */
  private static boolean endCandidate(IExpr objective, IExpr x, IExpr end, boolean closed,
      IExpr infinity, boolean periodic, Extremum best, EvalEngine engine) {
    if (end.equals(infinity)) {
      IExpr limit = engine.evalQuiet(F.Limit(objective, F.Rule(x, infinity)));
      if (periodic && (limit.isAST(S.Interval) || limit.isIndeterminate()
          || limit.isAST(S.Limit))) {
        return true;
      }
      if (limit.isInfinity() || limit.isNegativeInfinity()) {
        // an end which improves the objective was already detected
        return true;
      }
      return best.consider(limit, infinity, false, engine);
    }
    IExpr value = engine.evalQuiet(F.xreplace(objective, x, end));
    if (closed && !value.isIndeterminate()) {
      return best.consider(value, end, true, engine);
    }
    // an open end, or a closed end where the objective is undefined - 0^0 of x^x at x==0, which
    // FunctionDomain(x^x,x) gives as x>=0: the end is not attained, and its limit bounds the values
    if (value.isRealResult() && !value.isDirectedInfinity() && !value.isIndeterminate()) {
      return best.consider(value, end, false, engine);
    }
    // from the inside of the interval: Log(x)/x has another limit on the left of 0
    IExpr limit = oneSidedLimit(objective, x, end,
        infinity.isNegativeInfinity() ? "FromAbove" : "FromBelow", engine);
    if (limit.isInfinity() || limit.isNegativeInfinity()) {
      return true;
    }
    return best.consider(limit, end, false, engine);
  }

  /**
   * The <code>i</code>-th entry <code>{lo, rel, rel, hi}</code> of an
   * {@link org.matheclipse.core.expression.F#IntervalData} list.
   *
   * @return {@link F#NIL} if the entry is not a list of 4 elements
   */
  private static IAST intervalEntry(IAST intervalData, int i) {
    IExpr entry = intervalData.get(i);
    if (entry.isList() && ((IAST) entry).argSize() == 4) {
      return (IAST) entry;
    }
    return F.NIL;
  }

  /**
   * Detect an objective-improving unbounded end of the univariate feasible region. For every
   * interval entry <code>{min, minType, maxType, max}</code> with an infinite end, the limit of
   * <code>f(x)</code> towards that end is computed; if it tends to <code>+Infinity</code> (for a
   * maximum) or <code>-Infinity</code> (for a minimum) the problem is unbounded and
   * <code>{+/-Infinity, {x -> +/-Infinity}}</code> is returned.
   *
   * @param objective the univariate objective function
   * @param x the (single) variable
   * @param intervalData the feasible region as
   *        {@link org.matheclipse.core.expression.F#IntervalData}
   * @param isMax <code>true</code> for a maximum, <code>false</code> for a minimum
   * @param realPoints whether the variable is real, so that finite ends of the region and poles
   *        inside are approached too, <code>false</code> for an integer
   * @param engine the evaluation engine
   * @return the unbounded result or {@link F#NIL} if no end is objective-improving
   */
  private static IExpr unboundedUnivariateExtremum(IExpr objective, IExpr x, IAST intervalData,
      boolean isMax, boolean realPoints, EvalEngine engine) {
    for (int i = 1; i < intervalData.size(); i++) {
      IAST sub = intervalEntry(intervalData, i);
      if (sub.isNIL()) {
        continue;
      }
      IExpr min = sub.arg1();
      IExpr max = sub.arg4();
      if (max.isInfinity()) {
        IExpr limit = S.Limit.of(objective, F.Rule(x, F.CInfinity));
        if (isMax ? limit.isInfinity() : limit.isNegativeInfinity()) {
          return F.list(isMax ? F.CInfinity : F.CNInfinity, F.list(F.Rule(x, F.CInfinity)));
        }
      }
      if (min.isNegativeInfinity()) {
        IExpr limit = S.Limit.of(objective, F.Rule(x, F.CNInfinity));
        if (isMax ? limit.isInfinity() : limit.isNegativeInfinity()) {
          return F.list(isMax ? F.CInfinity : F.CNInfinity, F.list(F.Rule(x, F.CNInfinity)));
        }
      }
      if (!realPoints) {
        // no integer comes close to a finite end or to a pole
        continue;
      }
      if (!min.isNegativeInfinity() && isUnboundedEnd(objective, x, min,
          sub.arg2() == S.LessEqual, true, isMax, engine)) {
        return F.list(isMax ? F.CInfinity : F.CNInfinity, F.list(F.Rule(x, min)));
      }
      if (!max.isInfinity() && isUnboundedEnd(objective, x, max, sub.arg3() == S.LessEqual,
          false, isMax, engine)) {
        return F.list(isMax ? F.CInfinity : F.CNInfinity, F.list(F.Rule(x, max)));
      }
      for (IExpr pole : singularPointsInside(objective, x, min, max, engine)) {
        if (isUnboundedEnd(objective, x, pole, false, true, isMax, engine)
            || isUnboundedEnd(objective, x, pole, false, false, isMax, engine)) {
          return F.list(isMax ? F.CInfinity : F.CNInfinity, F.list(F.Rule(x, pole)));
        }
      }
    }
    return F.NIL;
  }

  /**
   * Whether the objective tends to <code>Infinity</code> for a maximum, or to
   * <code>-Infinity</code> for a minimum, towards the finite point <code>end</code>.
   *
   * @param closed whether the point belongs to the region: with a real value there it is no pole
   * @param fromAbove the side from which the point is approached
   */
  private static boolean isUnboundedEnd(IExpr objective, IExpr x, IExpr end, boolean closed,
      boolean fromAbove, boolean isMax, EvalEngine engine) {
    IExpr value = engine.evalQuiet(F.xreplace(objective, x, end));
    if (value.isRealResult() && !value.isDirectedInfinity() && !value.isIndeterminate()) {
      return false;
    }
    if (closed && value.isFree(e -> e.isDirectedInfinity() || e.isIndeterminate(), true)) {
      return false;
    }
    IExpr limit = oneSidedLimit(objective, x, end, fromAbove ? "FromAbove" : "FromBelow", engine);
    return isMax ? limit.isInfinity() : limit.isNegativeInfinity();
  }

  /**
   * An interval of the length of one period of <code>objective</code> which starts or ends at the
   * finite end of the infinite <code>interval</code>.
   *
   * @return {@link F#NIL} if the objective has no known period
   */
  private static @AllowNIL IAST onePeriod(IExpr objective, IExpr x, IAST interval,
      EvalEngine engine) {
    final IExpr lower = interval.arg1();
    final IExpr upper = interval.arg4();
    if (!lower.isNegativeInfinity() && !upper.isInfinity()) {
      return F.NIL;
    }
    final IExpr period = engine.evalQuiet(F.binaryAST2(S.FunctionPeriod, objective, x));
    if (!period.isNumericFunction(true) || !period.isPositiveResult()) {
      return F.NIL;
    }
    if (lower.isNegativeInfinity()) {
      final IExpr end = upper.isInfinity() ? F.C0 : upper;
      final IExpr start = engine.evaluate(F.Subtract(end, period));
      return F.List(start, relationAt(objective, x, start, engine),
          upper.isInfinity() ? S.Less : interval.arg3(), end);
    }
    final IExpr end = engine.evaluate(F.Plus(lower, period));
    return F.List(lower, interval.arg2(), relationAt(objective, x, end, engine), end);
  }

  /** {@link S#Less} if the objective has no value at <code>point</code>. */
  private static IExpr relationAt(IExpr objective, IExpr x, IExpr point, EvalEngine engine) {
    return engine.evalQuiet(F.xreplace(objective, x, point)).isSpecialsFree() ? S.LessEqual
        : S.Less;
  }

  /**
   * The intervals of a condition for <code>x</code>, split at the points inside where a function of
   * the objective is singular: on every piece the objective is continuous, if its functions are.
   * An infinite interval with infinitely many of these points is replaced by one period of a
   * periodic objective, which has the same values.
   *
   * @return lists <code>{lo, Less|LessEqual, Less|LessEqual, hi}</code>, no list if the condition
   *         isn't known as a union of intervals, or <code>null</code> if there are too many or
   *         infinitely many pieces
   */
  static List<IAST> piecesBetweenSingularPoints(IExpr objective, IExpr x, IExpr condition,
      EvalEngine engine) {
    final List<IAST> pieces = new ArrayList<>();
    if (!condition.isFree(
        c -> c.isAST(S.NotElement) || (c.isAST(S.Element, 3) && c.second() != S.Reals), true)) {
      // the integers of an interval aren't pieces of it
      return pieces;
    }
    final IExpr region = IntervalDataSym.toIntervalData(condition, x, engine, true);
    if (region == null || !region.isIntervalData()) {
      return pieces;
    }
    final java.util.Set<IExpr> zeros = new java.util.LinkedHashSet<>();
    collectSingularFunctions(objective, x, zeros);
    final List<IExpr> points = new ArrayList<>();
    final List<IExpr[]> families = new ArrayList<>();
    for (IExpr zero : zeros) {
      final IExpr solution = engine.evalQuiet(F.SolveDistinct(F.Equal(zero, F.C0), x, S.Reals));
      if (!solution.isList() || !solution.isFree(S.Solve)
          || !realPointsAndFamilies((IAST) solution, points, families, engine)) {
        return new ArrayList<>();
      }
    }
    for (int i = 1; i < ((IAST) region).size(); i++) {
      IAST interval = intervalEntry((IAST) region, i);
      if (interval.isNIL()) {
        return new ArrayList<>();
      }
      List<IExpr> inside =
          kinksInside(points, families, interval.arg1(), interval.arg4(), engine);
      if (inside == null) {
        interval = onePeriod(objective, x, interval, engine);
        inside = interval.isNIL() ? null
            : kinksInside(points, families, interval.arg1(), interval.arg4(), engine);
        if (inside == null) {
          return null;
        }
      }
      IExpr lower = interval.arg1();
      IExpr lowerRelation = interval.arg2();
      for (IExpr point : inside) {
        pieces.add(F.List(lower, lowerRelation, S.Less, point));
        lower = point;
        lowerRelation = S.Less;
      }
      pieces.add(F.List(lower, lowerRelation, interval.arg3(), interval.arg4()));
    }
    return pieces;
  }

  /**
   * The points strictly between <code>lo</code> and <code>hi</code> where a part of the objective
   * has a pole or a logarithmic singularity: <code>Pi/2</code> for <code>Tan(x)</code> on
   * <code>0 &lt; x &lt; 2</code>. Parts whose singular points cannot be determined are left out.
   */
  private static List<IExpr> singularPointsInside(IExpr objective, IExpr x, IExpr lo, IExpr hi,
      EvalEngine engine) {
    java.util.Set<IExpr> zeros = new java.util.LinkedHashSet<>();
    collectSingularFunctions(objective, x, zeros);
    List<IExpr> inside = new ArrayList<>();
    for (IExpr zero : zeros) {
      IExpr solution = engine.evalQuiet(F.SolveDistinct(F.Equal(zero, F.C0), x, S.Reals));
      List<IExpr> points = new ArrayList<>();
      List<IExpr[]> families = new ArrayList<>();
      if (!solution.isList() || !solution.isFree(S.Solve)
          || !realPointsAndFamilies((IAST) solution, points, families, engine)) {
        continue;
      }
      List<IExpr> breaks = kinksInside(points, families, lo, hi, engine);
      if (breaks != null) {
        inside.addAll(breaks);
      } else if (!families.isEmpty()) {
        // too many or infinitely many members: the ones next to the finite end
        final List<IExpr> next = new ArrayList<>();
        final IExpr end = lo.isNegativeInfinity() ? hi.isInfinity() ? F.C0 : hi : lo;
        for (IExpr[] family : families) {
          final IExpr step = engine.evaluate(F.Abs(family[1]));
          final IExpr index =
              engine.evaluate(F.Floor(F.Divide(F.Subtract(end, family[0]), step)));
          for (int i = -1; i <= 1; i++) {
            final IExpr point =
                engine.evaluate(F.Plus(family[0], F.Times(F.Plus(index, F.ZZ(i)), step)));
            if (isInside(point, lo, false, hi, false, engine)) {
              next.add(point);
            }
          }
        }
        final double endValue = end.evalfNaN();
        next.sort(java.util.Comparator
            .comparingDouble((IExpr point) -> Math.abs(point.evalfNaN() - endValue)));
        inside.addAll(next);
      }
    }
    return inside;
  }

  /** The functions of <code>x</code> at whose zeros a part of the objective is singular. */
  private static void collectSingularFunctions(IExpr expr, IExpr x, java.util.Set<IExpr> zeros) {
    if (!expr.isAST() || expr.isFree(x)) {
      return;
    }
    if (expr.isPower() && expr.exponent().isNegativeResult()) {
      zeros.add(expr.base());
    } else if (expr.isLog()) {
      zeros.add(expr.first());
    } else if (expr.isAST(S.Tan, 2) || expr.isAST(S.Sec, 2)) {
      zeros.add(F.Cos(expr.first()));
    } else if (expr.isAST(S.Cot, 2) || expr.isAST(S.Csc, 2)) {
      zeros.add(F.Sin(expr.first()));
    }
    for (IExpr arg : (IAST) expr) {
      collectSingularFunctions(arg, x, zeros);
    }
  }

  /** Maximum number of integer points enumerated for an integer-domain optimization. */
  private static final int INTEGER_ENUMERATION_LIMIT = 100_000;

  /**
   * Optimize a univariate objective over the integer points of the feasible region (the
   * {@code Integers} domain of {@code Maximize}/{@code Minimize}). The feasible real region is
   * derived as interval data; an objective-improving unbounded end yields {@code +/-Infinity}, and
   * otherwise the integer candidates (enumerated within every bounded interval entry and taken from
   * the integer neighbors of the real stationary points) are evaluated and the global optimum is
   * returned.
   *
   * @param head the calling symbol ({@code Maximize} or {@code Minimize}) used for messages
   * @param function the objective {@code f} or {@code {f, constraint}}
   * @param x the (single) integer variable
   * @param isMax {@code true} for a maximum, {@code false} for a minimum
   * @param engine the evaluation engine
   * @return the result {@code {value, {x -> p}}} or {@link F#NIL}
   */
  public static IExpr univariateIntegerExtremum(ISymbol head, IExpr function, IExpr x,
      boolean isMax, EvalEngine engine) {
    try {
      if (!x.isSymbol()) {
        return F.NIL;
      }
      IExpr objective;
      IExpr constraint;
      if (function.isList2()) {
        objective = function.first();
        constraint = function.second();
      } else if (!function.isList()) {
        objective = function;
        constraint = S.True;
      } else {
        return F.NIL;
      }

      IExpr region = constraint == S.True ? F.CRealsIntervalData
          : IntervalDataSym.toIntervalData(constraint, x, engine, true);
      if (region == null || !region.isIntervalData()) {
        return F.NIL;
      }
      IAST intervalData = (IAST) region;
      if (intervalData.argSize() == 0) {
        // no real point, so no integer point
        return infeasible(head, objective, constraint, F.list(x), isMax, engine);
      }

      // an objective-improving unbounded end gives +/-Infinity (integer limit == real limit here)
      IExpr unbounded =
          unboundedUnivariateExtremum(objective, x, intervalData, isMax, false, engine);
      if (unbounded.isPresent()) {
        return unbounded;
      }

      List<IInteger> candidates = new ArrayList<>();
      // integer neighbors of the real stationary points (interior / unbounded-but-not-improving
      // ends)
      IExpr derivative = S.D.of(engine, objective, x);
      IExpr solution = engine.evaluate(F.SolveDistinct(F.Equal(derivative, F.C0), x, S.Reals));
      if (solution.isListOfLists()) {
        IAST solutions = (IAST) solution;
        for (int s = 1; s < solutions.size(); s++) {
          IExpr rules = solutions.get(s);
          if (rules.isList1() && rules.first().isRule()) {
            IExpr r = rules.first().second();
            if (r.isReal()) {
              addNeighborIntegers(candidates, r, engine);
            }
          }
        }
      }
      final int degree = objective.isPolynomial(F.list(x))
          ? engine.evaluate(F.Exponent(objective, x)).toIntDefault()
          : -1;
      final boolean lowDegree = degree >= 0 && degree <= 2;
      // enumerate the integer points of every interval entry
      for (int i = 1; i < intervalData.size(); i++) {
        IAST sub = intervalEntry(intervalData, i);
        if (sub.isNIL()) {
          continue;
        }
        IExpr min = sub.arg1();
        boolean minClosed = sub.arg2() == S.LessEqual;
        boolean maxClosed = sub.arg3() == S.LessEqual;
        IExpr max = sub.arg4();
        boolean loBounded = !min.isNegativeInfinity() && !min.isInfinity();
        boolean hiBounded = !max.isInfinity() && !max.isNegativeInfinity();
        if (loBounded && hiBounded) {
          IInteger lo = integerLowerBound(min, minClosed, engine);
          IInteger hi = integerUpperBound(max, maxClosed, engine);
          if (lo == null || hi == null) {
            return F.NIL;
          }
          if (lowDegree && hi.subtract(lo).isGT(F.ZZ(INTEGER_ENUMERATION_LIMIT))) {
            // a linear or quadratic objective takes its extremum over the integers of an
            // interval at an end or at a neighbor of its stationary point
            if (!lo.isGT(hi)) {
              candidates.add(lo);
              candidates.add(hi);
            }
            continue;
          }
          long loL;
          long hiL;
          try {
            loL = lo.toLong();
            hiL = hi.toLong();
          } catch (ArithmeticException ae) {
            return F.NIL;
          }
          if (hiL - loL > INTEGER_ENUMERATION_LIMIT) {
            return F.NIL;
          }
          for (long v = loL; v <= hiL; v++) {
            candidates.add(F.ZZ(v));
          }
        } else if (loBounded) {
          IInteger lo = integerLowerBound(min, minClosed, engine);
          if (lo != null) {
            candidates.add(lo);
          }
        } else if (hiBounded) {
          IInteger hi = integerUpperBound(max, maxClosed, engine);
          if (hi != null) {
            candidates.add(hi);
          }
        }
      }

      IExpr bestValue = F.NIL;
      IExpr bestPoint = F.NIL;
      for (IInteger candidate : candidates) {
        if (!isFeasibleInteger(constraint, x, candidate, engine)) {
          continue;
        }
        IExpr value = engine.evaluate(F.xreplace(objective, x, candidate));
        if (!value.isFree(x)) {
          continue;
        }
        if (!bestValue.isPresent()) {
          bestValue = value;
          bestPoint = candidate;
        } else {
          boolean better =
              isMax ? value.greater(bestValue).isTrue() : value.less(bestValue).isTrue();
          if (better) {
            bestValue = value;
            bestPoint = candidate;
          }
        }
      }
      if (bestValue.isPresent()) {
        return engine.evaluate(F.list(bestValue, F.list(F.Rule(x, bestPoint))));
      }
      return Errors.printMessage(head, "natt", F.List(isMax ? "maximum" : "minimum"), engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(head, rex);
    }
  }

  /** Add the integer floor and ceiling of the real value {@code r} to {@code candidates}. */
  private static void addNeighborIntegers(List<IInteger> candidates, IExpr r, EvalEngine engine) {
    IExpr floor = S.Floor.of(engine, r);
    if (floor.isInteger()) {
      candidates.add((IInteger) floor);
    }
    IExpr ceiling = S.Ceiling.of(engine, r);
    if (ceiling.isInteger()) {
      candidates.add((IInteger) ceiling);
    }
  }

  /**
   * Smallest integer satisfying the lower bound {@code min} ({@code closed} controls whether an
   * integer-valued bound is included). Returns {@code null} if the bound isn't a determined number.
   */
  private static IInteger integerLowerBound(IExpr min, boolean closed, EvalEngine engine) {
    IExpr ceiling = S.Ceiling.of(engine, min);
    if (!ceiling.isInteger()) {
      return null;
    }
    IInteger lo = (IInteger) ceiling;
    if (!closed && lo.equals(min)) {
      lo = lo.add(F.C1);
    }
    return lo;
  }

  /** Largest integer satisfying the upper bound {@code max} (see {@link #integerLowerBound}). */
  private static IInteger integerUpperBound(IExpr max, boolean closed, EvalEngine engine) {
    IExpr floor = S.Floor.of(engine, max);
    if (!floor.isInteger()) {
      return null;
    }
    IInteger hi = (IInteger) floor;
    if (!closed && hi.equals(max)) {
      hi = hi.subtract(F.C1);
    }
    return hi;
  }

  /** Test whether the integer {@code candidate} satisfies the constraint. */
  private static boolean isFeasibleInteger(IExpr constraint, IExpr x, IInteger candidate,
      EvalEngine engine) {
    if (constraint == S.True) {
      return true;
    }
    IExpr value = engine.evaluate(F.xreplace(constraint, x, candidate));
    return value.isTrue();
  }

  /**
   * Compute the symbolic closed form of a linear objective <code>a.v + c0</code> optimized over an
   * axis-aligned ellipsoid constraint <code>Sum(k_i*v_i^2) &lt;= B</code> (with all
   * <code>k_i &gt; 0</code>).
   *
   * @param head the calling symbol ({@code Maximize} or {@code Minimize}) used for messages
   * @param objective the linear objective function
   * @param constraint the ellipsoid constraint <code>Sum(k_i*v_i^2) &lt;= B</code>
   * @param varList the list of variables
   * @param isMax <code>true</code> for a maximum, <code>false</code> for a minimum
   * @param engine the evaluation engine
   * @return the result <code>{value, {v_i -> p_i}}</code> or {@link F#NIL} if the pattern doesn't
   *         match
   */
  public static IExpr linearEllipsoidExtremum(ISymbol head, IExpr objective, IExpr constraint,
      IAST varList, boolean isMax, EvalEngine engine) {
    try {
      // constraint must be `lhs <= rhs`
      if (!constraint.isAST(S.LessEqual, 3)) {
        return F.NIL;
      }
      IExpr lhs = constraint.first();
      IExpr rhs = constraint.second();
      int n = varList.argSize();
      IExpr[] vars = new IExpr[n];
      for (int i = 0; i < n; i++) {
        vars[i] = varList.get(i + 1);
      }

      // extract linear objective coefficients: objective == Sum(a_i*v_i) + c0
      IExpr[] a = new IExpr[n];
      IExpr linApprox = F.NIL;
      boolean allZero = true;
      for (int i = 0; i < n; i++) {
        a[i] = S.Coefficient.of(engine, objective, vars[i]);
        if (!isFreeOfAll(a[i], vars)) {
          return F.NIL;
        }
        linApprox = linApprox.isPresent() ? F.Plus(linApprox, F.Times(a[i], vars[i]))
            : F.Times(a[i], vars[i]);
        if (!a[i].isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
          allZero = false;
        }
      }
      IExpr c0 = replaceAllByZero(objective, vars, engine);
      if (!isFreeOfAll(c0, vars)) {
        return F.NIL;
      }
      IExpr linearRemainder = engine.evaluate(F.Subtract(objective, F.Plus(linApprox, c0)));
      if (!linearRemainder.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
        return F.NIL;
      }
      if (allZero) {
        // The `1` is not attained at any point satisfying the constraints.
        return Errors.printMessage(head, "natt", F.List(isMax ? "maximum" : "minimum"));
      }

      // extract ellipsoid constraint: lhs == Sum(k_i*v_i^2) + constLhs, no cross/linear terms
      IExpr[] k = new IExpr[n];
      IExpr quadApprox = F.NIL;
      IExpr s2 = F.C0; // Sum(a_i^2 / k_i)
      for (int i = 0; i < n; i++) {
        k[i] = S.Coefficient.of(engine, lhs, vars[i], F.C2);
        if (!isFreeOfAll(k[i], vars) || !k[i].isPositiveResult()) {
          return F.NIL;
        }
        IExpr lin = S.Coefficient.of(engine, lhs, vars[i], F.C1);
        if (!lin.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
          return F.NIL;
        }
        IExpr term = F.Times(k[i], F.Sqr(vars[i]));
        quadApprox = quadApprox.isPresent() ? F.Plus(quadApprox, term) : term;
        s2 = F.Plus(s2, F.Divide(F.Sqr(a[i]), k[i]));
      }
      IExpr constLhs = replaceAllByZero(lhs, vars, engine);
      // verify there are no cross terms and nothing else
      IExpr quadRemainder = engine.evaluate(F.Subtract(lhs, F.Plus(quadApprox, constLhs)));
      if (!quadRemainder.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
        return F.NIL;
      }

      // Sum(k_i*v_i^2) <= B with B = rhs - constLhs
      IExpr b = engine.evaluate(F.Subtract(rhs, constLhs));
      if (b.isNegativeResult()) {
        return infeasible(head, objective, constraint, varList, isMax, engine);
      }
      IExpr sumA2K = engine.evaluate(s2);
      IExpr factor = isMax ? F.C1 : F.CN1;
      IExpr normFactor = F.Sqrt(F.Divide(b, sumA2K)); // Sqrt(B / Sum(a_i^2/k_i))

      IExpr value = F.Plus(c0, F.Times(factor, F.Sqrt(F.Times(b, sumA2K))));
      IASTAppendable rules = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        rules.append(F.Rule(vars[i], F.Times(factor, F.Divide(a[i], k[i]), normFactor)));
      }
      return engine.evaluate(F.list(value, rules));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(head, rex);
    }
  }

  /**
   * Compute the symbolic closed form of an unconstrained multivariate quadratic
   * <code>f = v^T.Q.v + b.v + c0</code>. If the Hessian is positive definite (for a minimum) or
   * negative definite (for a maximum) there is a unique extremum at the solution of
   * <code>Grad(f) == 0</code>.
   *
   * @param head the calling symbol ({@code Maximize} or {@code Minimize}) used for messages
   * @param function the quadratic objective function
   * @param varList the list of variables
   * @param isMax <code>true</code> for a maximum, <code>false</code> for a minimum
   * @param engine the evaluation engine
   * @return the result <code>{value, {v_i -> p_i}}</code> or {@link F#NIL} if the function isn't a
   *         quadratic with definite Hessian
   */
  public static IExpr quadraticExtremum(ISymbol head, IExpr function, IAST varList, boolean isMax,
      EvalEngine engine) {
    try {
      int n = varList.argSize();
      IExpr[] vars = new IExpr[n];
      IExpr[] grad = new IExpr[n];
      IASTAppendable equations = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        vars[i] = varList.get(i + 1);
        grad[i] = S.D.of(engine, function, vars[i]);
        equations.append(F.Equal(grad[i], F.C0));
      }
      // Hessian must be constant (function quadratic in the variables)
      IExpr[][] hessian = new IExpr[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          IExpr hij = S.D.of(engine, grad[i], vars[j]);
          if (!isFreeOfAll(hij, vars)) {
            return F.NIL;
          }
          hessian[i][j] = hij;
        }
      }
      // definiteness via Sylvester's criterion: for a maximum test -Hessian
      IExpr[][] testMatrix = hessian;
      if (isMax) {
        testMatrix = new IExpr[n][n];
        for (int i = 0; i < n; i++) {
          for (int j = 0; j < n; j++) {
            testMatrix[i][j] = engine.evaluate(F.Negate(hessian[i][j]));
          }
        }
      }
      if (!isPositiveDefinite(testMatrix, n, engine)) {
        return F.NIL;
      }
      IExpr solution = engine.evaluate(F.SolveDistinct(equations, varList, S.Reals));
      if (!solution.isListOfLists() || solution.size() < 2) {
        return F.NIL;
      }
      IAST rules = (IAST) solution.first();
      IExpr value = function;
      for (int i = 1; i < rules.size(); i++) {
        IAST rule = (IAST) rules.get(i);
        value = F.xreplace(value, rule.first(), rule.second());
      }
      value = engine.evaluate(value);
      return engine.evaluate(F.list(value, rules));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(head, rex);
    }
  }

  /**
   * Compute the symbolic extrema of an objective subject to one or more smooth constraints using
   * the Lagrange / KKT conditions.
   *
   * @param head the calling symbol ({@code Maximize} or {@code Minimize}) used for messages
   * @param objective the objective function
   * @param constraint a single equality / inequality constraint or an {@code And}/{@code List} of
   *        them
   * @param varList the list of variables
   * @param isMax <code>true</code> for a maximum, <code>false</code> for a minimum
   * @param engine the evaluation engine
   * @return the result <code>{value, {v_i -> p_i}}</code> or {@link F#NIL} if no candidate is found
   */
  public static IExpr lagrangeExtremum(ISymbol head, IExpr objective, IExpr constraint,
      IAST varList, boolean isMax, EvalEngine engine) {
    // a caller which only looks for a point of the region takes any stationary point in it
    return lagrangeExtremum(head, objective, constraint, varList, isMax,
        head == S.Minimize || head == S.Maximize ? MODE_PROVED : MODE_ANY_POINT, deadline(),
        engine);
  }

  /** The extremum, which is returned only with a proof that there is one. */
  private static final int MODE_PROVED = 0;

  /**
   * Only the value is wanted, as a bound of the objective on the region: a family of stationary
   * points along which the objective is constant counts with its value, and so does a point
   * whose feasibility is not decided. The value is then a bound, which may not be attained.
   */
  private static final int MODE_BOUND = 1;

  /** Any stationary point which is in the region, for a caller which looks for an instance. */
  private static final int MODE_ANY_POINT = 2;

  /** The time one optimization may take with all of its Solve calls. */
  private static final long OPTIMIZATION_MILLIS = 30_000L;

  /** The time in nanoseconds at which an optimization which starts now gives up. */
  private static long deadline() {
    return System.nanoTime() + (long) (OPTIMIZATION_MILLIS * 1.0e6
        * org.matheclipse.core.basic.MachineProfile.getScale());
  }

  private static IExpr lagrangeExtremum(ISymbol head, IExpr objective, IExpr constraint,
      IAST varList, boolean isMax, int mode, long deadline, EvalEngine engine) {
    final boolean boundOnly = mode == MODE_BOUND;
    try {
      int n = varList.argSize();
      IExpr[] vars = new IExpr[n];
      for (int i = 0; i < n; i++) {
        vars[i] = varList.get(i + 1);
      }

      // parse the constraint(s) into equality boundary expressions (eq == 0) and inequality
      // boundary expressions (with the feasible-interior sign)
      List<IExpr> conjuncts = new ArrayList<>();
      flattenConstraints(constraint, conjuncts);
      if (conjuncts.isEmpty()) {
        return F.NIL;
      }
      List<IExpr> equalities = new ArrayList<>();
      List<IExpr> inequalities = new ArrayList<>();
      List<Integer> inequalitySigns = new ArrayList<>(); // -1: feasible g<=0 ; +1: feasible g>=0
      List<Boolean> strict = new ArrayList<>();
      for (IExpr c : conjuncts) {
        if (!parseComparator(c, engine, equalities, inequalities, inequalitySigns, strict)) {
          return F.NIL;
        }
      }

      int m = inequalities.size();
      if (m > 16) {
        // too many inequality constraints for active-set enumeration
        return F.NIL;
      }

      // precompute the gradient of the objective
      IExpr[] df = new IExpr[n];
      for (int i = 0; i < n; i++) {
        df[i] = S.D.of(engine, objective, vars[i]);
      }

      List<IExpr> candidateValues = new ArrayList<>();
      List<IAST> candidateRules = new ArrayList<>();
      // the values of families of stationary points along which the objective is constant
      List<IExpr> familyValues = new ArrayList<>();

      // enumerate every active set of inequality constraints (equality constraints are always
      // active). For each active set enforce the KKT stationarity condition via vanishing minors
      // and solve together with the active boundary equations.
      for (int mask = 0; mask < (1 << m); mask++) {
        if (System.nanoTime() > deadline) {
          // the active sets which are left may hold the extremum
          return F.NIL;
        }
        List<IExpr> activeG = new ArrayList<>(equalities);
        for (int i = 0; i < m; i++) {
          if ((mask & (1 << i)) != 0) {
            activeG.add(inequalities.get(i));
          }
        }
        int k = activeG.size();

        IASTAppendable equations = F.ListAlloc();
        // stationarity: all (k+1)x(k+1) minors of [Grad(f); Grad(g_i...)] vanish
        if (k + 1 <= n) {
          IExpr[][] matrixRows = new IExpr[k + 1][n];
          matrixRows[0] = df;
          for (int r = 0; r < k; r++) {
            IExpr[] dg = new IExpr[n];
            for (int i = 0; i < n; i++) {
              dg[i] = S.D.of(engine, activeG.get(r), vars[i]);
            }
            matrixRows[r + 1] = dg;
          }
          List<IExpr> minors = new ArrayList<>();
          for (int[] cols : combinations(n, k + 1)) {
            IASTAppendable matrix = F.ListAlloc(k + 1);
            for (int r = 0; r <= k; r++) {
              IASTAppendable row = F.ListAlloc(k + 1);
              for (int col : cols) {
                row.append(matrixRows[r][col]);
              }
              matrix.append(row);
            }
            IExpr det = S.Det.of(engine, matrix);
            minors.add(det);
            equations.append(F.Equal(det, F.C0));
          }
          if (mode != MODE_ANY_POINT && k < n - 1
              && commonFactor(minors, varList, engine).isPresent()) {
            // the stationary points of this active set include a curve or a surface, which the
            // solutions of the system need not show: the candidates would not be complete
            return F.NIL;
          }
        }
        // active constraint boundary equations
        for (IExpr g : activeG) {
          equations.append(F.Equal(g, F.C0));
        }
        if (equations.isEmpty()) {
          continue;
        }
        IExpr solution = engine.evalQuiet(F.SolveDistinct(equations, varList, S.Reals));
        if (!collectCandidatesMulti(solution, vars, objective, equalities, inequalities,
            inequalitySigns, candidateValues, candidateRules, familyValues, mode, engine)) {
          // the stationary points of this active set are not known completely: a family of
          // them, or a system which is not solved. The best of the others proves nothing.
          return F.NIL;
        }
      }

      if (mode == MODE_ANY_POINT) {
        // the best of the points which satisfy the strict inequalities strictly
        int chosen = -1;
        for (int i = 0; i < candidateRules.size(); i++) {
          if (!isStrictlyFeasible(candidateRules.get(i), inequalities, inequalitySigns, strict,
              engine)) {
            continue;
          }
          if (chosen < 0) {
            chosen = i;
            continue;
          }
          int order = compareValues(candidateValues.get(i), candidateValues.get(chosen), engine);
          if (order != Integer.MIN_VALUE && ((isMax ? order > 0 : order < 0) || (order == 0
              && isLexSmaller(candidateRules.get(i), candidateRules.get(chosen))))) {
            chosen = i;
          }
        }
        return chosen < 0 ? F.NIL
            : engine.evaluate(F.list(candidateValues.get(chosen), candidateRules.get(chosen)));
      }
      if (candidateValues.isEmpty()) {
        if (!boundOnly && isReducedToFalse(constraint, varList, engine)) {
          // There are no values of `1` for which the constraints `2` are satisfied and the
          // objective function `3` is real valued.
          Errors.printMessage(head, "infeas", F.List(varList, constraint, objective), engine);
          return F.list(isMax ? F.CNInfinity : F.CInfinity,
              varList.map(v -> F.Rule(v, S.Indeterminate), 1));
        }
        return F.NIL;
      }

      // select the global minimum / maximum (deterministic lexicographic tie-break)
      int best = -1;
      IExpr bestValue = F.NIL;
      for (int i = 0; i < candidateValues.size(); i++) {
        IExpr value = candidateValues.get(i);
        if (best < 0) {
          best = i;
          bestValue = value;
          continue;
        }
        int order = compareValues(value, bestValue, engine);
        if (order == Integer.MIN_VALUE) {
          return F.NIL;
        }
        boolean better = isMax ? order > 0 : order < 0;
        if (better) {
          best = i;
          bestValue = value;
        } else if (order == 0 && !boundOnly
            && isLexSmaller(candidateRules.get(i), candidateRules.get(best))) {
          best = i;
          bestValue = value;
        }
      }
      if (boundOnly) {
        // a bound over the closure of the region is a bound over the region
        if (!isPolynomialProblem(objective, equalities, inequalities, varList)
            || !isBoundedRegion(equalities, inequalities, inequalitySigns, vars, engine)) {
          return F.NIL;
        }
        return F.list(simplifyCriticalValue(bestValue, engine), F.CEmptyList);
      }
      for (IExpr familyValue : familyValues) {
        // a family may have no point in the region: it is harmless only if its value is not
        // better than the one of a point which is in the region
        int order = compareValues(familyValue, bestValue, engine);
        if (order == Integer.MIN_VALUE || (isMax ? order > 0 : order < 0)) {
          return F.NIL;
        }
      }
      IAST bestRules = candidateRules.get(best);
      // The best stationary point is the extremum only if there is one. A continuous objective
      // has one on a closed and bounded region; otherwise the bound itself is proved.
      boolean closed = !strict.contains(Boolean.TRUE);
      if (!closed && !isStrictlyFeasible(bestRules, inequalities, inequalitySigns, strict, engine)) {
        // the extremum over the closure lies on an excluded boundary: it is not attained
        return F.NIL;
      }
      if (!isPolynomialProblem(objective, equalities, inequalities, varList)
          || !(isBoundedRegion(equalities, inequalities, inequalitySigns, vars, engine)
              || isCoercive(objective, vars, isMax, engine))) {
        if (!isBoundProved(objective, constraint, varList, bestValue, isMax, engine)) {
          return F.NIL;
        }
      }
      IASTAppendable simplifiedRules = F.ListAlloc(bestRules.argSize());
      for (int i = 1; i <= bestRules.argSize(); i++) {
        IAST rule = (IAST) bestRules.get(i);
        simplifiedRules.append(F.Rule(rule.first(), simplifyCriticalValue(rule.second(), engine)));
      }
      return engine.evaluate(F.list(simplifyCriticalValue(bestValue, engine), simplifiedRules));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(head, rex);
    }
  }

  /**
   * Parse a single comparator constraint into equality / inequality boundary expressions, expanding
   * chained relations into their consecutive binary pairs.
   *
   * @param c the comparator constraint
   * @param engine the evaluation engine
   * @param equalities collector for equality boundary expressions (<code>g == 0</code>)
   * @param inequalities collector for inequality boundary expressions
   * @param inequalitySigns collector for the feasible-interior sign of each inequality
   * @return <code>true</code> if the constraint was a supported comparator, <code>false</code>
   *         otherwise
   */
  private static boolean parseComparator(IExpr c, EvalEngine engine, List<IExpr> equalities,
      List<IExpr> inequalities, List<Integer> inequalitySigns, List<Boolean> strict) {
    boolean equality = false;
    int sign;
    if (c.isAST(S.Equal)) {
      equality = true;
      sign = 0;
    } else if (c.isAST(S.LessEqual) || c.isAST(S.Less)) {
      sign = -1;
    } else if (c.isAST(S.GreaterEqual) || c.isAST(S.Greater)) {
      sign = 1;
    } else {
      return false;
    }
    // need at least two arguments (a binary relation); chained relations have more
    if (c.size() < 3) {
      return false;
    }
    IAST relation = (IAST) c;
    // a_1 OP a_2 OP ... OP a_p == AND of consecutive binary relations OP(a_i, a_{i+1})
    for (int i = 1; i < relation.size() - 1; i++) {
      IExpr g = engine.evaluate(F.Subtract(relation.get(i), relation.get(i + 1)));
      if (equality) {
        equalities.add(g);
      } else {
        inequalities.add(g);
        inequalitySigns.add(sign);
        strict.add(c.isAST(S.Less) || c.isAST(S.Greater));
      }
    }
    return true;
  }

  /** The point satisfies every strict inequality strictly. */
  private static boolean isStrictlyFeasible(IAST ordered, List<IExpr> inequalities,
      List<Integer> inequalitySigns, List<Boolean> strict, EvalEngine engine) {
    for (int i = 0; i < inequalities.size(); i++) {
      if (!strict.get(i)) {
        continue;
      }
      IExpr v = engine.evaluate(applyRules(inequalities.get(i), ordered));
      int sign = signAtPoint(v, engine);
      if (sign == Integer.MIN_VALUE || sign == 0 || sign != inequalitySigns.get(i)) {
        return false;
      }
    }
    return true;
  }

  /** Objective and constraints are polynomials in the variables. */
  private static boolean isPolynomialProblem(IExpr objective, List<IExpr> equalities,
      List<IExpr> inequalities, IAST varList) {
    if (!objective.isPolynomial(varList)) {
      return false;
    }
    for (IExpr g : equalities) {
      if (!g.isPolynomial(varList)) {
        return false;
      }
    }
    for (IExpr g : inequalities) {
      if (!g.isPolynomial(varList)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Test if the region of polynomial constraints is bounded, by rules which are sufficient but
   * not necessary:
   * <ul>
   * <li>a linear constraint bounds a variable from one side if the other variables in it are
   * bounded from the sides which matter (a box, a simplex);</li>
   * <li>a constraint <code>g &lt;= 0</code> or <code>g == 0</code> whose terms of the highest
   * degree are a positive definite form in all of its variables bounds these variables (a
   * ball, an ellipsoid, <code>x^4+y^4 &lt;= 1</code>);</li>
   * <li>an equation <code>c*v^q + r == 0</code> with a constant <code>c</code> bounds
   * <code>v</code> if the variables of <code>r</code> are bounded.</li>
   * </ul>
   */
  private static boolean isBoundedRegion(List<IExpr> equalities, List<IExpr> inequalities,
      List<Integer> inequalitySigns, IExpr[] vars, EvalEngine engine) {
    final int n = vars.length;
    boolean[] lower = new boolean[n];
    boolean[] upper = new boolean[n];
    // all constraints as g <= 0
    List<IExpr> atMostZero = new ArrayList<>();
    for (IExpr g : equalities) {
      atMostZero.add(g);
      atMostZero.add(engine.evaluate(F.Negate(g)));
    }
    for (int i = 0; i < inequalities.size(); i++) {
      IExpr g = inequalities.get(i);
      atMostZero.add(inequalitySigns.get(i) < 0 ? g : engine.evaluate(F.Negate(g)));
    }
    for (IExpr g : atMostZero) {
      boundByDefiniteForm(g, vars, lower, upper, engine);
    }
    List<IExpr[]> linear = new ArrayList<>();
    for (IExpr g : atMostZero) {
      IExpr[] c = linearCoefficients(g, vars, engine);
      if (c != null) {
        linear.add(c);
      }
    }
    boolean changed = true;
    while (changed) {
      changed = false;
      for (IExpr[] c : linear) {
        for (int i = 0; i < n; i++) {
          int sign = constantSign(c[i]);
          if (sign == 0 || (sign > 0 ? upper[i] : lower[i])) {
            continue;
          }
          boolean bounded = true;
          for (int j = 0; j < n && bounded; j++) {
            if (j != i && !c[j].isZero()) {
              int sj = constantSign(c[j]);
              // the other terms must not run to -Infinity
              bounded = sj > 0 ? lower[j] : sj < 0 ? upper[j] : false;
            }
          }
          if (bounded) {
            if (sign > 0) {
              upper[i] = true;
            } else {
              lower[i] = true;
            }
            changed = true;
          }
        }
      }
      for (IExpr g : equalities) {
        for (int i = 0; i < n; i++) {
          if ((lower[i] && upper[i]) || g.isFree(vars[i]) || !g.isPolynomial(vars[i])) {
            continue;
          }
          IExpr degree = engine.evaluate(F.Exponent(g, vars[i]));
          IExpr lead = engine.evaluate(F.Coefficient(g, vars[i], degree));
          if (!degree.isInteger() || !degree.isPositive() || !lead.isNumber() || lead.isZero()) {
            continue;
          }
          IExpr rest = engine.evaluate(F.Expand(F.Subtract(g, F.Times(lead, F.Power(vars[i], degree)))));
          boolean bounded = rest.isFree(vars[i]);
          for (int j = 0; j < n && bounded; j++) {
            if (j != i && !rest.isFree(vars[j])) {
              bounded = lower[j] && upper[j];
            }
          }
          if (bounded) {
            lower[i] = true;
            upper[i] = true;
            changed = true;
          }
        }
      }
    }
    for (int i = 0; i < n; i++) {
      if (!lower[i] || !upper[i]) {
        return false;
      }
    }
    return true;
  }

  /**
   * The objective runs to <code>Infinity</code> (for a minimum) in every direction: the points
   * with a value up to the one of a candidate are a bounded set, on which the extremum exists.
   */
  private static boolean isCoercive(IExpr objective, IExpr[] vars, boolean isMax,
      EvalEngine engine) {
    boolean[] lower = new boolean[vars.length];
    boolean[] upper = new boolean[vars.length];
    boundByDefiniteForm(isMax ? engine.evaluate(F.Negate(objective)) : objective, vars, lower,
        upper, engine);
    for (int i = 0; i < vars.length; i++) {
      if (!lower[i] || !upper[i]) {
        return false;
      }
    }
    return true;
  }

  /** The sign of a number, or 0 if it is 0 or not a real number. */
  private static int constantSign(IExpr c) {
    return c.isPositive() ? 1 : c.isNegative() ? -1 : c.isPositiveResult() ? 1
        : c.isNegativeResult() ? -1 : 0;
  }

  /**
   * <code>g &lt;= 0</code> with a positive definite form of the highest degree in all variables
   * of <code>g</code>: these variables are bounded.
   */
  private static void boundByDefiniteForm(IExpr g, IExpr[] vars, boolean[] lower,
      boolean[] upper, EvalEngine engine) {
    List<Integer> own = new ArrayList<>();
    IASTAppendable ownVars = F.ListAlloc(vars.length);
    for (int i = 0; i < vars.length; i++) {
      if (!g.isFree(vars[i])) {
        own.add(i);
        ownVars.append(vars[i]);
      }
    }
    if (own.isEmpty() || !g.isPolynomial(ownVars)) {
      return;
    }
    // the terms of the highest total degree: scale every variable by t
    ISymbol t = F.Dummy("t");
    IExpr scaled = g;
    for (int i : own) {
      scaled = F.xreplace(scaled, vars[i], F.Times(t, vars[i]));
    }
    scaled = engine.evaluate(F.Expand(scaled));
    int degree = engine.evaluate(F.Exponent(scaled, t)).toIntDefault();
    if (degree < 2 || (degree & 1) == 1) {
      return;
    }
    IExpr form = engine.evaluate(F.Expand(F.Coefficient(scaled, t, F.ZZ(degree))));
    final int k = own.size();
    boolean definite;
    if (degree == 2) {
      IExpr[][] matrix = new IExpr[k][k];
      for (int i = 0; i < k; i++) {
        for (int j = 0; j < k; j++) {
          matrix[i][j] = engine.evaluate(
              F.Times(F.C1D2, F.D(F.D(form, vars[own.get(i)]), vars[own.get(j)])));
        }
      }
      definite = isPositiveDefinite(matrix, k, engine);
    } else {
      // a sum of positive multiples of the pure powers of all variables
      IExpr rest = form;
      definite = true;
      for (int i : own) {
        IExpr c = engine.evaluate(F.Coefficient(form, vars[i], F.ZZ(degree)));
        definite &= c.isNumber() && c.isPositive();
        rest = F.Subtract(rest, F.Times(c, F.Power(vars[i], F.ZZ(degree))));
      }
      definite &= engine.evaluate(F.Expand(rest)).isZero();
    }
    if (definite) {
      for (int i : own) {
        lower[i] = true;
        upper[i] = true;
      }
    }
  }

  /** The time the proof of a bound over an unbounded region may take. */
  private static final long BOUND_PROOF_MILLIS = 10_000L;

  /**
   * Prove that no point of the region has a value beyond <code>bound</code>: the statement
   * <code>constraint &amp;&amp; f &lt; bound</code> (or <code>&gt;</code>) reduces to
   * <code>False</code> over the reals.
   */
  private static boolean isBoundProved(IExpr objective, IExpr constraint, IAST varList,
      IExpr bound, boolean isMax, EvalEngine engine) {
    IASTAppendable statement = F.ast(S.And);
    List<IExpr> conjuncts = new ArrayList<>();
    flattenConstraints(constraint, conjuncts);
    statement.appendAll(conjuncts);
    statement.append(isMax ? F.Greater(objective, bound) : F.Less(objective, bound));
    return isReducedToFalse(statement, varList, engine);
  }

  /**
   * <code>Reduce</code> of the statement over the reals is <code>False</code>, within a time
   * limit. The call is marked as one from an optimizer, so that <code>Reduce</code> does not
   * come back to the optimizers for it.
   */
  private static boolean isReducedToFalse(IExpr statement, IAST varList, EvalEngine engine) {
    final long millis =
        (long) (BOUND_PROOF_MILLIS * org.matheclipse.core.basic.MachineProfile.getScale());
    engine.incOptimizeExpressionDepth();
    try {
      IExpr reduced = org.matheclipse.core.integrate.IntegrateTimeBudget
          .runWithin(() -> engine.evalQuiet(F.Reduce(statement, varList, S.Reals)), millis);
      return reduced.isPresent() && reduced.isFalse();
    } finally {
      engine.decOptimizeExpressionDepth();
    }
  }

  /**
   * Recursively flatten a constraint expression into its individual conjuncts. {@link S#And} and
   * {@link S#List} nodes are descended into; everything else is added as a single conjunct.
   *
   * @param constraint the constraint expression
   * @param conjuncts the collector for the individual constraints
   */
  private static void flattenConstraints(IExpr constraint, List<IExpr> conjuncts) {
    if (constraint.isAST(S.And) || constraint.isList()) {
      IAST ast = (IAST) constraint;
      for (int i = 1; i < ast.size(); i++) {
        flattenConstraints(ast.get(i), conjuncts);
      }
    } else {
      conjuncts.add(constraint);
    }
  }

  /**
   * Collect fully determined, feasible candidate points from a {@code Solve} result, evaluating the
   * objective at each point.
   */
  private static boolean collectCandidatesMulti(IExpr solution, IExpr[] vars, IExpr objective,
      List<IExpr> equalities, List<IExpr> inequalities, List<Integer> inequalitySigns,
      List<IExpr> values, List<IAST> rulesList, List<IExpr> familyValues, int mode,
      EvalEngine engine) {
    final boolean boundOnly = mode == MODE_BOUND;
    final boolean anyPoint = mode == MODE_ANY_POINT;
    if (solution.isEmptyList()) {
      return true;
    }
    if (!solution.isListOfLists() || !solution.isFree(S.ConditionalExpression, true)) {
      // for a point of the region the other active sets are still worth a look
      return anyPoint;
    }
    IAST solutions = (IAST) solution;
    for (int s = 1; s < solutions.size(); s++) {
      IAST solutionRules = (IAST) solutions.get(s);
      IAST ordered = orderedVarRules(solutionRules, vars);
      boolean determined = ordered.isPresent();
      // every variable must be determined to a value free of the variables
      for (int i = 1; determined && i < ordered.size(); i++) {
        determined = isFreeOfAll(((IAST) ordered.get(i)).second(), vars);
      }
      if (!determined) {
        if (anyPoint) {
          continue;
        }
        // a family of points: its value counts if it is the same for all of them
        IExpr familyValue = engine.evaluate(F.ReplaceAll(objective, solutionRules));
        if (!isFreeOfAll(familyValue, vars) || !isRealValue(familyValue, engine)) {
          return false;
        }
        if (boundOnly) {
          values.add(familyValue);
          rulesList.add(solutionRules);
        } else {
          familyValues.add(familyValue);
        }
        continue;
      }
      int feasible =
          feasibility(ordered, equalities, inequalities, inequalitySigns, engine);
      if (feasible == 0 && !boundOnly) {
        if (anyPoint) {
          continue;
        }
        return false;
      }
      if (feasible < 0) {
        continue;
      }
      IExpr functionValue = engine.evaluate(applyRules(objective, ordered));
      if (!isFreeOfAll(functionValue, vars) || !isRealValue(functionValue, engine)) {
        if (anyPoint) {
          continue;
        }
        return false;
      }
      values.add(functionValue);
      rulesList.add(ordered);
    }
    return true;
  }

  /**
   * The sign of a real value at a candidate point. A value which is 0 is recognized exactly: on
   * an active constraint the numeric value is rounding noise of either sign.
   *
   * @return <code>-1</code>, <code>0</code>, <code>1</code> or {@link Integer#MIN_VALUE} if the
   *         sign is not decided
   */
  private static int signAtPoint(IExpr value, EvalEngine engine) {
    if (value.isZero()) {
      return 0;
    }
    if (value.isReal()) {
      return value.isNegative() ? -1 : 1;
    }
    if (engine.evalQuiet(F.Simplify(value)).isZero()) {
      return 0;
    }
    // with 60 digits a value which is not 0 shows its sign; the machine value of a constraint
    // which holds with equality is rounding noise
    IExpr precise = org.matheclipse.core.eval.CompareUtil.evalPrecise(value, 60, engine);
    double d = precise.evalfNaN();
    if (Double.isNaN(d) || Double.isInfinite(d)) {
      return Integer.MIN_VALUE;
    }
    if (Math.abs(d) > 1.0e-30) {
      return d < 0.0 ? -1 : 1;
    }
    // 0 to 30 digits, which the simplifier did not prove
    return engine.evalQuiet(F.PossibleZeroQ(value)).isTrue() ? 0 : Integer.MIN_VALUE;
  }

  /**
   * Test whether the point satisfies every constraint.
   *
   * @return 1 if it does, -1 if a constraint is violated, 0 if a constraint is not decided
   */
  private static int feasibility(IAST ordered, List<IExpr> equalities, List<IExpr> inequalities,
      List<Integer> inequalitySigns, EvalEngine engine) {
    for (IExpr g : equalities) {
      IExpr v = engine.evaluate(applyRules(g, ordered));
      int sign = signAtPoint(v, engine);
      if (sign == Integer.MIN_VALUE) {
        return 0;
      }
      if (sign != 0) {
        return -1;
      }
    }
    for (int i = 0; i < inequalities.size(); i++) {
      IExpr v = engine.evaluate(applyRules(inequalities.get(i), ordered));
      int sign = signAtPoint(v, engine);
      if (sign == Integer.MIN_VALUE) {
        return 0;
      }
      if (sign != 0 && sign != inequalitySigns.get(i)) {
        return -1;
      }
    }
    return 1;
  }

  /**
   * Build a rule list <code>{v_1 -> .., v_n -> ..}</code> in the order of <code>vars</code> from a
   * {@code Solve} solution. Returns {@link F#NIL} if some variable isn't determined.
   */
  private static IAST orderedVarRules(IAST solutionRules, IExpr[] vars) {
    IASTAppendable rules = F.ListAlloc(vars.length);
    for (IExpr var : vars) {
      IExpr value = F.NIL;
      for (int i = 1; i < solutionRules.size(); i++) {
        IAST rule = (IAST) solutionRules.get(i);
        if (rule.first().equals(var)) {
          value = rule.second();
          break;
        }
      }
      if (!value.isPresent()) {
        return F.NIL;
      }
      rules.append(F.Rule(var, value));
    }
    return rules;
  }

  /** Apply a list of replacement rules to an expression (without evaluating). */
  private static IExpr applyRules(IExpr expr, IAST rules) {
    IExpr result = expr;
    for (int i = 1; i < rules.size(); i++) {
      IAST rule = (IAST) rules.get(i);
      result = F.xreplace(result, rule.first(), rule.second());
    }
    return result;
  }

  /**
   * Lexicographic comparison of two ordered rule lists by their right-hand values. Used as a
   * deterministic tie-break preferring the "smallest" point among equal optima.
   */
  private static boolean isLexSmaller(IAST a, IAST b) {
    for (int i = 1; i < a.size(); i++) {
      IExpr av = ((IAST) a.get(i)).second();
      IExpr bv = ((IAST) b.get(i)).second();
      if (av.less(bv).isTrue()) {
        return true;
      }
      if (av.greater(bv).isTrue()) {
        return false;
      }
    }
    return false;
  }

  /**
   * Test whether an <code>n x n</code> symmetric matrix is positive definite using Sylvester's
   * criterion (all leading principal minors are positive).
   */
  private static boolean isPositiveDefinite(IExpr[][] matrix, int n, EvalEngine engine) {
    for (int size = 1; size <= n; size++) {
      IASTAppendable sub = F.ListAlloc(size);
      for (int i = 0; i < size; i++) {
        IASTAppendable row = F.ListAlloc(size);
        for (int j = 0; j < size; j++) {
          row.append(matrix[i][j]);
        }
        sub.append(row);
      }
      IExpr det = S.Det.of(engine, sub);
      if (!det.isPositiveResult()) {
        return false;
      }
    }
    return true;
  }

  /**
   * Replace every variable in <code>vars</code> by <code>0</code> in <code>expr</code> and evaluate
   * (used to extract the constant term).
   */
  private static IExpr replaceAllByZero(IExpr expr, IExpr[] vars, EvalEngine engine) {
    IExpr result = expr;
    for (IExpr var : vars) {
      result = F.xreplace(result, var, F.C0);
    }
    return engine.evaluate(result);
  }

  /** Return <code>true</code> if <code>expr</code> is free of all the given variables. */
  private static boolean isFreeOfAll(IExpr expr, IExpr[] vars) {
    for (IExpr var : vars) {
      if (!expr.isFree(var)) {
        return false;
      }
    }
    return true;
  }

  /** The number of exact relaxations the branch and bound search for integer points may solve. */
  private static final int MAX_INTEGER_LP_NODES = 2000;

  /**
   * The exact optimum of a linear objective under linear constraints with rational coefficients,
   * where some or all variables are integers: the variables named by a constraint
   * <code>Element(x | y, Integers)</code>, <code>Element({x, y}, Integers)</code> or all of them for
   * the domain argument <code>Integers</code>. The rational simplex method on the relaxations and
   * branch and bound find the integer point; a strict inequality of integer variables
   * <code>a.x &lt; b</code> is <code>a.x &lt;= b'</code> with the largest attainable
   * <code>b' &lt; b</code>.
   *
   * @param head {@code Maximize} or {@code Minimize}
   * @return <code>{value, {x -> x0, ...}}</code>, or {@link F#NIL} if the problem has not this form
   *         or isn't decided
   */
  static IExpr integerLinearExtremum(ISymbol head, IAST ast, boolean isMax, EvalEngine engine) {
    IExpr function = ast.arg1();
    if (!function.isList() || function.argSize() < 2) {
      return F.NIL;
    }
    IAST varList = ast.arg2().makeList();
    final int n = varList.argSize();
    if (n == 0) {
      return F.NIL;
    }
    IExpr[] vars = new IExpr[n];
    for (int i = 0; i < n; i++) {
      IExpr v = varList.get(i + 1);
      if (v.isNumber() || v.isList() || !v.isVariable() && !v.isAST()) {
        return F.NIL;
      }
      vars[i] = v;
    }
    boolean[] integer = new boolean[n];
    boolean anyInteger = false;
    if (ast.isAST3()) {
      if (ast.arg3() == S.Integers) {
        java.util.Arrays.fill(integer, true);
        anyInteger = true;
      } else if (ast.arg3() != S.Reals) {
        return F.NIL;
      }
    }
    List<IExpr> conjuncts = new ArrayList<>();
    for (int i = 2; i <= function.argSize(); i++) {
      flattenConstraints(((IAST) function).get(i), conjuncts);
    }
    List<IExpr> relations = new ArrayList<>();
    for (IExpr c : conjuncts) {
      if (c.isAST(S.Element, 3)) {
        if (c.second() != S.Integers && c.second() != S.Reals) {
          return F.NIL;
        }
        List<IExpr> named = new ArrayList<>();
        domainVariables(c.first(), named);
        for (IExpr v : named) {
          int index = varList.indexOf(v) - 1;
          if (index < 0) {
            return F.NIL;
          }
          if (c.second() == S.Integers) {
            integer[index] = true;
            anyInteger = true;
          }
        }
      } else if (c.argSize() > 2 && (c.isAST(S.Less) || c.isAST(S.LessEqual)
          || c.isAST(S.Greater) || c.isAST(S.GreaterEqual) || c.isAST(S.Equal))) {
        // a chain a <= x <= b
        for (int i = 1; i < c.argSize(); i++) {
          relations.add(F.binaryAST2(c.head(), ((IAST) c).get(i), ((IAST) c).get(i + 1)));
        }
      } else if (!c.isTrue()) {
        relations.add(c);
      }
    }
    if (!anyInteger) {
      return F.NIL;
    }
    try {
      IExpr objective = function.first();
      IExpr[] objectiveCoefficients = linearCoefficients(objective, vars, engine);
      BigFraction[] c = rationalRow(objectiveCoefficients, n + 1);
      if (c == null) {
        return F.NIL;
      }
      final int m = relations.size();
      BigFraction[][] a = new BigFraction[m][];
      int[] rel = new int[m];
      BigFraction[] b = new BigFraction[m];
      for (int k = 0; k < m; k++) {
        IExpr r = relations.get(k);
        if (!r.isAST() || r.argSize() != 2) {
          return F.NIL;
        }
        final boolean strict = r.isAST(S.Less) || r.isAST(S.Greater);
        IExpr difference;
        if (r.isAST(S.LessEqual) || r.isAST(S.Less) || r.isAST(S.Equal)) {
          difference = F.Subtract(r.first(), r.second());
        } else if (r.isAST(S.GreaterEqual) || r.isAST(S.Greater)) {
          difference = F.Subtract(r.second(), r.first());
        } else {
          return F.NIL;
        }
        // difference <= 0, < 0 or == 0
        BigFraction[] row = rationalRow(linearCoefficients(engine.evaluate(difference), vars, engine),
            n + 1);
        if (row == null) {
          return F.NIL;
        }
        BigFraction bound = row[n].negate();
        if (strict) {
          // a.x < bound with integer variables and integer coefficients: a.x <= Ceiling(bound)-1
          java.math.BigInteger scale = java.math.BigInteger.ONE;
          for (int j = 0; j < n; j++) {
            if (row[j].signum() != 0) {
              if (!integer[j]) {
                return F.NIL;
              }
              java.math.BigInteger d = row[j].getDenominator();
              scale = scale.divide(scale.gcd(d)).multiply(d);
            }
          }
          BigFraction factor = new BigFraction(scale);
          for (int j = 0; j < n; j++) {
            row[j] = row[j].multiply(factor);
          }
          BigFraction scaled = bound.multiply(factor);
          java.math.BigInteger[] qr =
              scaled.getNumerator().divideAndRemainder(scaled.getDenominator());
          // the largest integer below scaled
          java.math.BigInteger below = qr[1].signum() > 0 ? qr[0]
              : qr[0].subtract(java.math.BigInteger.ONE);
          bound = new BigFraction(below);
        }
        a[k] = java.util.Arrays.copyOf(row, n);
        rel[k] = r.isAST(S.Equal) ? RationalSimplex.EQ : RationalSimplex.LEQ;
        b[k] = bound;
      }
      BigFraction[] cost = java.util.Arrays.copyOf(c, n);
      if (isMax) {
        for (int j = 0; j < n; j++) {
          cost[j] = cost[j].negate();
        }
      }
      RationalSimplex.Result result =
          RationalSimplex.minimizeInteger(cost, a, rel, b, integer, MAX_INTEGER_LP_NODES);
      if (result.status == RationalSimplex.Status.INFEASIBLE) {
        // There are no values of `1` for which the constraints `2` are satisfied and the
        // objective function `3` is real valued.
        IASTAppendable constraint = F.ast(S.And, conjuncts.size());
        constraint.appendAll(conjuncts);
        Errors.printMessage(head, "infeas",
            F.List(varList, constraint.oneIdentity1(), objective), engine);
        return F.list(isMax ? F.CNInfinity : F.CInfinity,
            varList.map(v -> F.Rule(v, S.Indeterminate), 1));
      }
      if (result.status != RationalSimplex.Status.OPTIMAL) {
        return F.NIL;
      }
      BigFraction value = c[n];
      IASTAppendable rules = F.ListAlloc(n);
      for (int j = 0; j < n; j++) {
        value = value.add(c[j].multiply(result.point[j]));
        rules.append(F.Rule(vars[j], rational(result.point[j])));
      }
      return F.list(rational(value), rules);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /** The variables of <code>x</code>, <code>{x, y}</code> or <code>x | y</code>. */
  private static void domainVariables(IExpr variables, List<IExpr> named) {
    if (variables.isList() || variables.isAlternatives()) {
      for (IExpr v : (IAST) variables) {
        domainVariables(v, named);
      }
    } else {
      named.add(variables);
    }
  }

  /**
   * The rational numbers of <code>coefficients</code>, or <code>null</code> if there is no row or
   * one of them isn't rational.
   */
  private static BigFraction[] rationalRow(IExpr[] coefficients, int length) {
    if (coefficients == null || coefficients.length != length) {
      return null;
    }
    BigFraction[] row = new BigFraction[length];
    for (int j = 0; j < length; j++) {
      if (!coefficients[j].isRational()) {
        return null;
      }
      row[j] = ((IRational) coefficients[j]).toBigFraction();
    }
    return row;
  }

  private static IExpr rational(BigFraction value) {
    if (value.getDenominator().equals(java.math.BigInteger.ONE)) {
      return F.ZZ(value.getNumerator());
    }
    return F.QQ(value.getNumerator(), value.getDenominator());
  }

  /**
   * Exact (rational) linear programming. Optimizes a linear (affine) objective over a feasible
   * region described by a conjunction of linear equalities / inequalities via vertex enumeration.
   *
   * @param head the calling symbol ({@code Maximize} or {@code Minimize}) used for messages
   * @param objective the linear objective function
   * @param constraint a single linear (in)equality or an {@code And} of them
   * @param varList the list of variables
   * @param isMax <code>true</code> for a maximum, <code>false</code> for a minimum
   * @param engine the evaluation engine
   * @return the result <code>{value, {v_i -> p_i}}</code> or {@link F#NIL} if the pattern doesn't
   *         match
   */
  public static IExpr linearProgrammingExtremum(ISymbol head, IExpr objective, IExpr constraint,
      IAST varList, boolean isMax, EvalEngine engine) {
    try {
      int n = varList.argSize();
      IExpr[] vars = new IExpr[n];
      for (int i = 0; i < n; i++) {
        vars[i] = varList.get(i + 1);
      }
      // objective must be affine in the variables
      IExpr[] objCoeff = linearCoefficients(objective, vars, engine);
      if (objCoeff == null) {
        return F.NIL;
      }

      // collect the constraints: an And, and chains like 0 <= k < 30, become binary relations
      List<IExpr> conjuncts = binaryRelations(constraint);

      // each constraint becomes a boundary expression E (E <= 0 for inequalities, E == 0 for
      // equalities) plus its normal vector
      List<IExpr> boundary = new ArrayList<>();
      List<Boolean> isEquality = new ArrayList<>();
      List<Boolean> isStrict = new ArrayList<>();
      List<IExpr[]> normals = new ArrayList<>();
      for (IExpr c : conjuncts) {
        IExpr expr;
        boolean eq;
        if (c.isAST(S.LessEqual, 3) || c.isAST(S.Less, 3)) {
          expr = F.Subtract(c.first(), c.second());
          eq = false;
        } else if (c.isAST(S.GreaterEqual, 3) || c.isAST(S.Greater, 3)) {
          expr = F.Subtract(c.second(), c.first());
          eq = false;
        } else if (c.isAST(S.Equal, 3)) {
          expr = F.Subtract(c.first(), c.second());
          eq = true;
        } else {
          return F.NIL; // unsupported constraint type
        }
        expr = engine.evaluate(expr);
        IExpr[] coeff = linearCoefficients(expr, vars, engine);
        if (coeff == null) {
          return F.NIL; // not linear
        }
        IExpr[] normal = new IExpr[n];
        System.arraycopy(coeff, 0, normal, 0, n);
        boundary.add(expr);
        isEquality.add(eq);
        isStrict.add(c.isAST(S.Less) || c.isAST(S.Greater));
        normals.add(normal);
      }
      int m = boundary.size();

      // unbounded detection: look for an objective-improving extreme ray of the recession cone
      // (intersection of n-1 constraint hyperplanes through the origin)
      for (int[] combo : combinations(m, n - 1)) {
        IExpr nullSpace;
        if (combo.length == 0) {
          nullSpace = F.NIL;
        } else {
          IASTAppendable matrix = F.ListAlloc(combo.length);
          for (int idx : combo) {
            IExpr[] nb = normals.get(idx);
            IASTAppendable row = F.ListAlloc(n);
            for (int j = 0; j < n; j++) {
              row.append(nb[j]);
            }
            matrix.append(row);
          }
          nullSpace = LinearAlgebra.pivotNullSpace(matrix, engine);
        }
        if (!nullSpace.isList()) {
          continue;
        }
        IAST nsList = (IAST) nullSpace;
        for (int r = 1; r < nsList.size(); r++) {
          IExpr dir = nsList.get(r);
          if (!dir.isList() || ((IAST) dir).argSize() != n) {
            continue;
          }
          IExpr[] base = new IExpr[n];
          for (int j = 0; j < n; j++) {
            base[j] = ((IAST) dir).get(j + 1);
          }
          for (int sign = 0; sign < 2; sign++) {
            IExpr[] ray = base;
            if (sign == 1) {
              ray = new IExpr[n];
              for (int j = 0; j < n; j++) {
                ray[j] = engine.evaluate(F.Negate(base[j]));
              }
            }
            if (isRecession(ray, normals, isEquality, engine)
                && isImproving(objCoeff, ray, isMax, engine)) {
              IASTAppendable rules = F.ListAlloc(n);
              for (int j = 0; j < n; j++) {
                rules.append(F.Rule(vars[j], S.Indeterminate));
              }
              return F.list(isMax ? F.CInfinity : F.CNInfinity, rules);
            }
          }
        }
      }

      // vertex enumeration: choose n boundary hyperplanes, solve, keep feasible vertices
      IExpr bestValue = F.NIL;
      IAST bestRules = F.NIL;
      for (int[] combo : combinations(m, n)) {
        IASTAppendable equations = F.ListAlloc(n);
        for (int idx : combo) {
          equations.append(F.Equal(boundary.get(idx), F.C0));
        }
        IExpr solution = engine.evalQuiet(F.SolveDistinct(equations, varList, S.Reals));
        if (!solution.isListOfLists()) {
          continue;
        }
        IAST solutions = (IAST) solution;
        for (int s = 1; s < solutions.size(); s++) {
          IAST ordered = orderedVarRules((IAST) solutions.get(s), vars);
          if (!ordered.isPresent()) {
            continue;
          }
          boolean determined = true;
          for (int i = 1; i < ordered.size(); i++) {
            if (!isFreeOfAll(((IAST) ordered.get(i)).second(), vars)) {
              determined = false;
              break;
            }
          }
          if (!determined || !isFeasible(boundary, isEquality, ordered, engine)) {
            continue;
          }
          IExpr value = engine.evaluate(applyRules(objective, ordered));
          if (!isFreeOfAll(value, vars)) {
            continue;
          }
          if (!bestValue.isPresent()) {
            bestValue = value;
            bestRules = ordered;
          } else {
            boolean better =
                isMax ? value.greater(bestValue).isTrue() : value.less(bestValue).isTrue();
            if (better || (value.equals(bestValue) && isLexSmaller(ordered, bestRules))) {
              bestValue = value;
              bestRules = ordered;
            }
          }
        }
      }
      if (bestValue.isPresent()) {
        for (int i = 0; i < m; i++) {
          if (isStrict.get(i) && engine.evaluate(applyRules(boundary.get(i), bestRules)).isZero()) {
            // the best vertex lies on the boundary of a strict inequality: it is returned anyway
            Errors.printMessage(head, "wksol", F.List(isMax ? "maximum" : "minimum"), engine);
            break;
          }
        }
        return engine.evaluate(F.list(bestValue, bestRules));
      }
      return F.NIL;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(head, rex);
    }
  }

  /**
   * The relations of a constraint as binary relations: the arguments of an {@link S#And}, and the
   * links of a chain like <code>Inequality(0, LessEqual, k, Less, 30)</code> or
   * <code>a &lt; b &lt; c</code>.
   */
  private static List<IExpr> binaryRelations(IExpr constraint) {
    List<IExpr> conjuncts = new ArrayList<>();
    flattenConstraints(constraint, conjuncts);
    List<IExpr> relations = new ArrayList<>(conjuncts.size());
    for (IExpr c : conjuncts) {
      if (c.isAST(S.Inequality) && c.size() >= 6) {
        relations.addAll(CompareUtil.inequality2And((IAST) c).asArgsList());
      } else if (c.size() > 3 && (c.isAST(S.Less) || c.isAST(S.LessEqual) || c.isAST(S.Greater)
          || c.isAST(S.GreaterEqual) || c.isAST(S.Equal))) {
        IAST chain = (IAST) c;
        for (int i = 2; i < chain.size(); i++) {
          relations.add(F.binaryAST2(chain.head(), chain.get(i - 1), chain.get(i)));
        }
      } else {
        relations.add(c);
      }
    }
    return relations;
  }

  /**
   * Extract the affine coefficients of <code>expr</code> with respect to <code>vars</code>. Returns
   * an array of length <code>n+1</code> or <code>null</code> if <code>expr</code> isn't affine in
   * the variables.
   */
  private static IExpr[] linearCoefficients(IExpr expr, IExpr[] vars, EvalEngine engine) {
    int n = vars.length;
    IExpr[] res = new IExpr[n + 1];
    IExpr approx = F.NIL;
    for (int i = 0; i < n; i++) {
      IExpr ci = S.Coefficient.of(engine, expr, vars[i]);
      if (!isFreeOfAll(ci, vars)) {
        return null;
      }
      res[i] = ci;
      approx = approx.isPresent() ? F.Plus(approx, F.Times(ci, vars[i])) : F.Times(ci, vars[i]);
    }
    IExpr constant = replaceAllByZero(expr, vars, engine);
    if (!isFreeOfAll(constant, vars)) {
      return null;
    }
    res[n] = constant;
    IExpr remainder =
        engine.evaluate(F.Subtract(expr, F.Plus(approx.isPresent() ? approx : F.C0, constant)));
    if (!remainder.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
      return null;
    }
    return res;
  }

  /**
   * Exact global extremum of a bounded linear-trigonometric objective of the form
   * <code>a*Sin(x) + b*Cos(x) + c</code> (with <code>a</code>, <code>b</code>, <code>c</code> free
   * of <code>x</code>). Such an objective is bounded with amplitude
   * <code>R = Sqrt(a^2 + b^2)</code>, so its global maximum is <code>c + R</code> and its global
   * minimum is <code>c - R</code>, attained at <code>x = ArcTan(b, a)</code> (maximum) or
   * <code>x = ArcTan(-b, -a)</code> (minimum). This covers <code>Sin(x)</code>, <code>Cos(x)</code>
   * and their linear combinations following the WMA conventions.
   *
   * @param objective the objective function
   * @param x the (single) variable
   * @param isMax <code>true</code> for a maximum, <code>false</code> for a minimum
   * @param engine the evaluation engine
   * @return the result <code>{value, {x -> p}}</code> or {@link F#NIL} if the objective isn't of
   *         the supported linear-trigonometric form
   */
  public static IExpr linearTrigExtremum(IExpr objective, IExpr x, boolean isMax,
      EvalEngine engine) {
    try {
      if (!x.isSymbol()) {
        return F.NIL;
      }
      // must actually contain Sin(x) or Cos(x)
      if (objective.isFree(S.Sin) && objective.isFree(S.Cos)) {
        return F.NIL;
      }
      IExpr sinX = F.Sin(x);
      IExpr cosX = F.Cos(x);
      // a*Sin(x) + b*Cos(x) + c, treating Sin(x) and Cos(x) as independent generators
      IExpr a = S.Coefficient.of(engine, objective, sinX);
      if (!a.isFree(x)) {
        return F.NIL;
      }
      IExpr b = S.Coefficient.of(engine, objective, cosX);
      if (!b.isFree(x)) {
        return F.NIL;
      }
      IExpr c = engine.evaluate(F.xreplace(F.xreplace(objective, sinX, F.C0), cosX, F.C0));
      if (!c.isFree(x)) {
        return F.NIL;
      }
      // verify objective == a*Sin(x) + b*Cos(x) + c (rejects Sin(x)^2, Sin(2*x), Tan(x), ...)
      IExpr remainder =
          engine.evaluate(F.Subtract(objective, F.Plus(F.Times(a, sinX), F.Times(b, cosX), c)));
      if (!remainder.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
        return F.NIL;
      }
      IExpr r = engine.evaluate(F.Sqrt(F.Plus(F.Sqr(a), F.Sqr(b))));
      if (r.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
        // constant objective: leave it for the other paths
        return F.NIL;
      }
      IExpr value;
      IExpr point;
      if (isMax) {
        value = engine.evaluate(F.Plus(c, r));
        point = engine.evaluate(F.ArcTan(b, a));
      } else {
        value = engine.evaluate(F.Subtract(c, r));
        point = engine.evaluate(F.ArcTan(F.Negate(b), F.Negate(a)));
      }
      return engine.evaluate(F.list(value, F.list(F.Rule(x, point))));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /** Test whether <code>point</code> satisfies every constraint (E &lt;= 0 or E == 0). */
  private static boolean isFeasible(List<IExpr> boundary, List<Boolean> isEquality, IAST point,
      EvalEngine engine) {
    for (int i = 0; i < boundary.size(); i++) {
      IExpr value = engine.evaluate(applyRules(boundary.get(i), point));
      if (isEquality.get(i)) {
        if (!value.isZero()) {
          return false;
        }
      } else if (!(value.isZero() || value.isNegativeResult())) {
        return false;
      }
    }
    return true;
  }

  /** Test whether <code>ray</code> belongs to the recession cone of the feasible region. */
  private static boolean isRecession(IExpr[] ray, List<IExpr[]> normals, List<Boolean> isEquality,
      EvalEngine engine) {
    for (int i = 0; i < normals.size(); i++) {
      IExpr d = dot(normals.get(i), ray, engine);
      if (isEquality.get(i)) {
        if (!d.isZero()) {
          return false;
        }
      } else if (!(d.isZero() || d.isNegativeResult())) {
        return false;
      }
    }
    return true;
  }

  /** Test whether moving along <code>ray</code> strictly improves the objective. */
  private static boolean isImproving(IExpr[] objCoeff, IExpr[] ray, boolean isMax,
      EvalEngine engine) {
    IExpr d = F.C0;
    for (int j = 0; j < ray.length; j++) {
      d = F.Plus(d, F.Times(objCoeff[j], ray[j]));
    }
    d = engine.evaluate(d);
    return isMax ? d.isPositiveResult() : d.isNegativeResult();
  }

  /** Exact dot product of two vectors. */
  private static IExpr dot(IExpr[] a, IExpr[] b, EvalEngine engine) {
    IExpr d = F.C0;
    for (int j = 0; j < a.length; j++) {
      d = F.Plus(d, F.Times(a[j], b[j]));
    }
    return engine.evaluate(d);
  }

  /** Generate all <code>k</code>-element index combinations from <code>{0, .., m-1}</code>. */
  private static List<int[]> combinations(int m, int k) {
    List<int[]> result = new ArrayList<>();
    if (k < 0 || k > m) {
      return result;
    }
    if (k == 0) {
      result.add(new int[0]);
      return result;
    }
    int[] combo = new int[k];
    for (int i = 0; i < k; i++) {
      combo[i] = i;
    }
    while (true) {
      result.add(combo.clone());
      int i = k - 1;
      while (i >= 0 && combo[i] == m - k + i) {
        i--;
      }
      if (i < 0) {
        break;
      }
      combo[i]++;
      for (int j = i + 1; j < k; j++) {
        combo[j] = combo[j - 1] + 1;
      }
    }
    return result;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    // a trailing Method -> ... rule is not counted
    return OptimizationMethod.trailingMethod(ast, 2).isPresent() ? ARGS_3_4 : ARGS_2_3;
  }

  public static IAST maximizeCubicPolynomial(ExprPolynomial polynomial, IExpr x) {
    return cubicPolynomialExtremum(polynomial, x, true);
  }

  /**
   * The global extremum of a polynomial of degree at most 3, as a piecewise function of its
   * coefficients.
   *
   * @param polynomial the polynomial in <code>x</code>
   * @param x the variable
   * @param isMax <code>true</code> for the maximum, <code>false</code> for the minimum
   * @return {@link F#NIL} if the degree is higher than 3
   */
  static IAST cubicPolynomialExtremum(ExprPolynomial polynomial, IExpr x, boolean isMax) {
    if (polynomial.degree(0) > 3) {
      return F.NIL;
    }
    // solve cubic or quadratic maximize or minimize:
    IExpr[] coefficients =
        Minimize.polynomialCoefficients(polynomial, isMax ? "Maximize" : "Minimize");
    IExpr a = coefficients[0];
    IExpr b = coefficients[1];
    IExpr c = coefficients[2];
    IExpr d = coefficients[3];
    IExpr e = coefficients[4];
    if (!a.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
      return F.NIL;
    }
    // the value an unbounded polynomial approaches
    IExpr unbounded = isMax ? F.CInfinity : F.CNInfinity;
    // the sign of the quadratic coefficient for which the stationary point is the extremum
    IExpr cBounded = isMax ? F.Less(c, F.C0) : F.Greater(c, F.C0);
    IExpr value =
        F.Times(F.C1D4, F.Power(c, F.CN1), F.Plus(F.Negate(F.Sqr(d)), F.Times(F.C4, c, e)));
    IExpr point = F.Times(F.CN1D2, F.Power(c, F.CN1), d);
    IExpr constant;
    IExpr stationary;
    if (b.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
      // quadratic
      if (c.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
        if (d.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
          // The `1` is not attained at any point satisfying the constraints.
          return Errors.printMessage(isMax ? S.Maximize : S.Minimize, "natt",
              F.List(isMax ? "maximum" : "minimum"));
        }
        // linear
        return F.list(F.Piecewise(F.list(F.list(e, F.Equal(d, F.C0))), unbounded), F.list(
            F.Rule(x, F.Piecewise(F.list(F.list(F.C0, F.Equal(d, F.C0))), S.Indeterminate))));
      }
      constant =
          F.And(F.Equal(d, F.C0), isMax ? F.LessEqual(c, F.C0) : F.GreaterEqual(c, F.C0));
      stationary =
          F.Or(F.And(F.Greater(d, F.C0), cBounded), F.And(F.Less(d, F.C0), cBounded));
    } else {
      // cubic
      constant = F.Or(F.And(F.Equal(d, F.C0), F.Equal(c, F.C0), F.Equal(b, F.C0)),
          F.And(F.Equal(d, F.C0), cBounded, F.Equal(b, F.C0)));
      stationary = F.Or(F.And(F.Greater(d, F.C0), cBounded, F.Equal(b, F.C0)),
          F.And(F.Less(d, F.C0), cBounded, F.Equal(b, F.C0)));
    }
    return F.list(
        F.Piecewise(F.list(F.list(e, constant), F.list(value, stationary)), unbounded),
        F.list(F.Rule(x, F.Piecewise(F.list(F.list(point, stationary), F.list(F.C0, constant)),
            F.Indeterminate))));
  }

  public static IAST maximizeExprPolynomial(final IExpr expr, IAST varList) {
    IAST result = F.NIL;
    try {
      // try to generate a common expression polynomial
      ExprPolynomialRing ring = new ExprPolynomialRing(ExprRingFactory.CONST, varList);
      ExprPolynomial ePoly = ring.create(expr, false, false, false);
      ePoly = ePoly.multiplyByMinimumNegativeExponents();
      result = Maximize.maximizeCubicPolynomial(ePoly, varList.arg1());
      return result;
    } catch (ArithmeticException | JASConversionException e2) {
      // not a polynomial of this ring: the other methods are tried
      return F.NIL;
    }
  }

  /**
   * The global extremum of a univariate function which is a quotient <code>num/den</code> of a
   * pole free numerator and a polynomial denominator, e.g. a rational function or
   * <code>E^x/(x^2-1)</code>. Unlike a pure critical point search this takes the real poles and
   * the limits at <code>+/-Infinity</code> into account:
   * <ul>
   * <li>if the function tends to <code>-Infinity</code> (minimum) at a real pole, the result is
   * <code>{-Infinity, {x -&gt; pole}}</code> for the smallest such pole,</li>
   * <li>if a limit at <code>+/-Infinity</code> is smaller than every critical value, the extremum
   * isn't attained and the result is <code>{limit, {x -&gt; -Infinity}}</code> (or
   * <code>Infinity</code>),</li>
   * <li>otherwise the smallest critical value with the smallest critical point.</li>
   * </ul>
   * The message <code>natt</code> is printed if the extremum is not attained (like WMA).
   *
   * @param head {@code Maximize} or {@code Minimize}, used for messages
   * @param function the objective
   * @param x the variable
   * @param isMax <code>true</code> for the maximum
   * @param engine the evaluation engine
   * @return the extremum or {@link F#NIL} if the function isn't of this form or the extremum
   *         couldn't be determined
   */
  public static IExpr quotientExtremum(ISymbol head, IExpr function, IExpr x, boolean isMax,
      EvalEngine engine) {
    if (!isPoleAwareQuotient(function, x, engine)) {
      return F.NIL;
    }
    IAST domain = quotientDomain(function, x, engine);
    if (domain == null) {
      return F.NIL;
    }
    if (!isRealLine(domain)) {
      // e.g. `Sqrt(x)/(x^2+1)` is only real for x>=0; a closed end of the domain is attained
      return quotientConstrainedExtremum(head, function, x, domain, isMax, engine);
    }
    QuotientExtremum extremum =
        quotientExtremumOn(function, x, F.CNInfinity, F.CInfinity, isMax, engine);
    if (extremum == null) {
      return F.NIL;
    }
    if (!extremum.attained) {
      printNotAttained(head, extremum.value, extremum.point, isMax, engine);
    }
    return F.list(extremum.value, F.list(F.Rule(x, extremum.point)));
  }

  /**
   * The extremum of a function for which {@link #isPoleAwareQuotient(IExpr, IExpr, EvalEngine)}
   * holds over a feasible region given as {@link F#IntervalData}. The interior of every interval
   * is decided by {@link #quotientExtremumOn(IExpr, IExpr, IExpr, IExpr, boolean, EvalEngine)},
   * its closed finite ends which aren't poles are attained candidates. An unbounded interval
   * (e.g. <code>-Infinity</code> at a pole inside the region) decides the result; the first one in
   * ascending order is taken. An attained value wins a tie against a limit.
   *
   * @return <code>{value, {x -&gt; point}}</code> or {@link F#NIL} if it couldn't be determined
   */
  private static IExpr quotientConstrainedExtremum(ISymbol head, IExpr objective, IExpr x,
      IAST intervalData, boolean isMax, EvalEngine engine) {
    List<IExpr> poles = quotientPoles(objective, x, engine);
    if (poles == null) {
      return F.NIL;
    }
    IExpr bestValue = F.NIL;
    IExpr bestPoint = F.NIL;
    boolean bestAttained = false;
    for (int i = 1; i < intervalData.size(); i++) {
      IAST interval = intervalEntry(intervalData, i);
      if (interval.isNIL()) {
        return F.NIL;
      }
      IExpr lo = interval.arg1();
      IExpr hi = interval.arg4();
      if (!(lo.isNegativeInfinity() || lo.isNumericFunction(true))
          || !(hi.isInfinity() || hi.isNumericFunction(true))) {
        // a bound with a parameter
        return F.NIL;
      }
      List<QuotientExtremum> candidates = new ArrayList<QuotientExtremum>();
      if (lo.equals(hi)) {
        // a single point
        if (!isPole(lo, poles)) {
          IExpr value = engine.evaluate(F.xreplace(objective, x, lo));
          candidates.add(new QuotientExtremum(value, lo, true, false));
        }
      } else {
        QuotientExtremum inner = quotientExtremumOn(objective, x, lo, hi, isMax, engine);
        if (inner == null) {
          return F.NIL;
        }
        if (inner.unbounded) {
          printNotAttained(head, inner.value, inner.point, isMax, engine);
          return F.list(inner.value, F.list(F.Rule(x, inner.point)));
        }
        candidates.add(inner);
        for (int j = 0; j < 2; j++) {
          IExpr end = j == 0 ? lo : hi;
          boolean closed = (j == 0 ? interval.arg2() : interval.arg3()) == S.LessEqual;
          if (closed && !end.isInfinity() && !end.isNegativeInfinity() && !isPole(end, poles)) {
            IExpr value = engine.evaluate(F.xreplace(objective, x, end));
            candidates.add(new QuotientExtremum(value, end, true, false));
          }
        }
      }
      for (QuotientExtremum candidate : candidates) {
        if (!isRealValue(candidate.value, engine)) {
          return F.NIL;
        }
        if (bestValue.isNIL()) {
          bestValue = candidate.value;
          bestPoint = candidate.point;
          bestAttained = candidate.attained;
          continue;
        }
        int compare = compareValues(candidate.value, bestValue, engine);
        if (compare == Integer.MIN_VALUE) {
          return F.NIL;
        }
        if (isMax) {
          compare = -compare;
        }
        if (compare < 0) {
          bestValue = candidate.value;
          bestPoint = candidate.point;
          bestAttained = candidate.attained;
        } else if (compare == 0 && candidate.attained && !bestAttained) {
          bestPoint = candidate.point;
          bestAttained = true;
        }
      }
    }
    if (bestValue.isNIL()) {
      return F.NIL;
    }
    if (!bestAttained) {
      printNotAttained(head, bestValue, bestPoint, isMax, engine);
    }
    return F.list(bestValue, F.list(F.Rule(x, bestPoint)));
  }

  /** Test whether the numeric value of <code>point</code> is one of the <code>poles</code>. */
  private static boolean isPole(IExpr point, List<IExpr> poles) {
    for (IExpr pole : poles) {
      if (pole.equals(point)) {
        return true;
      }
      try {
        double p = pole.evalf();
        double d = point.evalf();
        if (Math.abs(p - d) <= Config.SPECIAL_FUNCTIONS_TOLERANCE * Math.max(1.0, Math.abs(p))) {
          return true;
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
    }
    return false;
  }

  /** The extremum of a function on an open interval. */
  static final class QuotientExtremum {
    /** the extremal value, or the infimum/supremum if it isn't attained */
    final IExpr value;
    /** the point where the value is attained, or approached */
    final IExpr point;
    /** <code>true</code> if the value is attained at <code>point</code> */
    final boolean attained;
    /** <code>true</code> if the value is <code>+/-Infinity</code> */
    final boolean unbounded;

    QuotientExtremum(IExpr value, IExpr point, boolean attained, boolean unbounded) {
      this.value = value;
      this.point = point;
      this.attained = attained;
      this.unbounded = unbounded;
    }
  }

  /**
   * Test whether <code>function</code> is a quotient <code>num/den</code> of a pole free numerator
   * and a polynomial denominator in <code>x</code>, which isn't a polynomial itself.
   */
  static boolean isPoleAwareQuotient(IExpr function, IExpr x, EvalEngine engine) {
    if (!function.isAST() || function.isPolynomial(x) || !x.isSymbol()
        || !function.isFree(t -> t.isInexactNumber(), true)) {
      return false;
    }
    IExpr[] parts = AlgebraUtil.numeratorDenominator((IAST) function, true, engine);
    IExpr denominator = parts[1];
    IExpr numerator = denominator.isOne() ? parts[2] : parts[0];
    // a numerator like `Sqrt(x)` which isn't real for every x restricts the domain, see
    // quotientDomain()
    return denominator.isPolynomial(x) && !Reduce.hasPole(numerator, x);
  }

  /**
   * The real domain of a function for which
   * {@link #isPoleAwareQuotient(IExpr, IExpr, EvalEngine)} holds, without its poles: all
   * {@link S#Reals} if the numerator is real for every real <code>x</code>, otherwise the
   * {@link S#FunctionDomain} as {@link F#IntervalData}, e.g. <code>0&lt;=x&lt;1||x&gt;1</code> for
   * <code>Sqrt(x)/(x-1)</code>.
   *
   * @return the domain or <code>null</code> if it couldn't be determined as intervals with
   *         numeric bounds
   */
  static IAST quotientDomain(IExpr function, IExpr x, EvalEngine engine) {
    IExpr[] parts = AlgebraUtil.numeratorDenominator((IAST) function, true, engine);
    IExpr numerator = parts[1].isOne() ? parts[2] : parts[0];
    if (Reduce.isTotalRealFunction(numerator, x)) {
      return F.CRealsIntervalData;
    }
    final boolean quiet = engine.isQuietMode();
    final IExpr domain;
    try {
      engine.setQuietMode(true);
      domain = MinMaxFunctions.intervalDomain(function, x, engine);
    } finally {
      engine.setQuietMode(quiet);
    }
    if (domain.isAST(S.FunctionDomain) || domain.isFalse()) {
      return null;
    }
    IAST intervalData = IntervalDataSym.toIntervalData(domain, x, engine, true);
    if (intervalData == null || intervalData.isNIL() || !intervalData.isIntervalData()) {
      return null;
    }
    for (int i = 1; i < intervalData.size(); i++) {
      IAST entry = intervalEntry(intervalData, i);
      if (entry.isNIL()) {
        return null;
      }
      IExpr lo = entry.arg1();
      IExpr hi = entry.arg4();
      if (!(lo.isNegativeInfinity() || lo.isNumericFunction(true))
          || !(hi.isInfinity() || hi.isNumericFunction(true))) {
        return null;
      }
    }
    return intervalData;
  }

  /** Test whether the interval data is the whole real line. */
  static boolean isRealLine(IAST intervalData) {
    if (intervalData.argSize() != 1 || !intervalData.arg1().isList()) {
      return false;
    }
    IAST only = (IAST) intervalData.arg1();
    return only.argSize() == 4 && only.arg1().isNegativeInfinity() && only.arg4().isInfinity();
  }

  /**
   * The real poles of a function for which {@link #isPoleAwareQuotient(IExpr, IExpr, EvalEngine)}
   * holds, sorted ascending, or <code>null</code> if they couldn't be determined.
   */
  static List<IExpr> quotientPoles(IExpr function, IExpr x, EvalEngine engine) {
    IExpr[] parts = AlgebraUtil.numeratorDenominator((IAST) function, true, engine);
    return realSolutions(parts[1], x, engine);
  }

  /**
   * The extremum of a function for which {@link #isPoleAwareQuotient(IExpr, IExpr, EvalEngine)}
   * holds on the open interval <code>lower &lt; x &lt; upper</code>. The ends may be
   * <code>-Infinity</code> / <code>Infinity</code> or poles of the function.
   *
   * @return the extremum or <code>null</code> if it couldn't be determined
   */
  static QuotientExtremum quotientExtremumOn(IExpr function, IExpr x, IExpr lower, IExpr upper,
      boolean isMax, EvalEngine engine) {
    // minimize s*f
    final IExpr s = isMax ? F.CN1 : F.C1;
    final IExpr g = engine.evaluate(F.Times(s, function));
    final IExpr worst = isMax ? F.CInfinity : F.CNInfinity;
    final double lowerValue = lower.isNegativeInfinity() ? Double.NEGATIVE_INFINITY //
        : lower.evalf();
    final double upperValue = upper.isInfinity() ? Double.POSITIVE_INFINITY //
        : upper.evalf();

    // an interior pole where the function tends to -Infinity
    List<IExpr> poles = quotientPoles(function, x, engine);
    if (poles == null) {
      return null;
    }
    // the finite limits, which are not attained, and their points: Sin(x)/x at 0
    List<IExpr[]> limits = new ArrayList<IExpr[]>();
    for (IExpr pole : poles) {
      double d = pole.evalf();
      if (d <= lowerValue || d >= upperValue) {
        continue;
      }
      for (String direction : new String[] {"FromBelow", "FromAbove"}) {
        IExpr value = oneSidedLimit(g, x, pole, direction, engine);
        if (value.isNegativeInfinity()) {
          return new QuotientExtremum(worst, pole, false, true);
        }
        limits.add(new IExpr[] {value, pole});
      }
    }

    // the limits at the ends of the interval
    IExpr lowerLimit = lower.isNegativeInfinity() //
        ? engine.evalQuiet(F.Limit(g, F.Rule(x, F.CNInfinity))) //
        : oneSidedLimit(g, x, lower, "FromAbove", engine);
    IExpr upperLimit = upper.isInfinity() //
        ? engine.evalQuiet(F.Limit(g, F.Rule(x, F.CInfinity))) //
        : oneSidedLimit(g, x, upper, "FromBelow", engine);
    if (lowerLimit.isNegativeInfinity()) {
      return new QuotientExtremum(worst, lower, false, true);
    }
    if (upperLimit.isNegativeInfinity()) {
      return new QuotientExtremum(worst, upper, false, true);
    }

    // the critical points inside the interval, in ascending order
    IExpr derivative = engine.evaluate(F.Together(F.D(g, x)));
    IExpr derivativeNumerator = derivative;
    if (derivative.isAST()) {
      IExpr[] parts = AlgebraUtil.numeratorDenominator((IAST) derivative, true, engine);
      derivativeNumerator = parts[1].isOne() ? parts[2] : parts[0];
    }
    List<IExpr> critical = realSolutions(derivativeNumerator, x, engine);
    if (critical == null) {
      // e.g. `ArcSin(x)/(x-2)`: the critical points can't be solved, but on a bounded interval the
      // derivative may be proven to keep its sign - then the extrema lie at the ends
      if (lower.isNegativeInfinity() || upper.isInfinity()) {
        return null;
      }
      if (derivativeSign(engine.evaluate(F.D(g, x)), x, lower, upper, engine) != 0) {
        critical = new ArrayList<IExpr>();
      } else {
        // e.g. `ArcCos(x)/(x-1/2)`: locate the critical points numerically as
        // `Root({eq&, c})`
        critical = numericCriticalPoints(derivativeNumerator, x, lowerValue, upperValue, engine);
        if (critical == null) {
          return null;
        }
      }
    }
    critical = new ArrayList<IExpr>(critical);
    if (!addKinks(function, x, critical, engine)) {
      return null;
    }
    IExpr bestValue = F.NIL;
    IExpr bestPoint = F.NIL;
    for (IExpr point : critical) {
      double d = engine.evalQuiet(F.N(point)).evalfNaN();
      if (Double.isNaN(d) || d <= lowerValue || d >= upperValue) {
        continue;
      }
      IExpr value = engine.evaluate(F.xreplace(g, x, point));
      if (!isRealValue(value, engine)) {
        continue;
      }
      if (bestValue.isNIL()) {
        bestValue = value;
        bestPoint = point;
        continue;
      }
      int compare = compareValues(value, bestValue, engine);
      if (compare == Integer.MIN_VALUE) {
        return null;
      }
      if (compare < 0) {
        bestValue = value;
        bestPoint = point;
      }
    }

    // the smallest one of the limits, which is never attained
    limits.add(0, new IExpr[] {lowerLimit, lower});
    limits.add(1, new IExpr[] {upperLimit, upper});
    IExpr limit = F.NIL;
    IExpr limitPoint = F.NIL;
    for (IExpr[] entry : limits) {
      IExpr value = entry[0];
      if (value.isInfinity()) {
        continue;
      }
      if (!value.isRealResult() || value.isDirectedInfinity() || value.isComplexInfinity()) {
        return null;
      }
      if (limit.isNIL() || S.Less.ofQ(engine, value, limit)) {
        limit = value;
        limitPoint = entry[1];
      }
    }
    if (bestValue.isPresent()) {
      int compare = limit.isNIL() ? -1 : compareValues(bestValue, limit, engine);
      if (compare == Integer.MIN_VALUE) {
        return null;
      }
      if (compare <= 0) {
        IExpr value = simplifyCriticalValue(engine.evaluate(F.Times(s, bestValue)), engine);
        return new QuotientExtremum(value, simplifyCriticalValue(bestPoint, engine), true, false);
      }
    }
    if (limit.isNIL()) {
      // both limits are +Infinity and there's no critical point
      return null;
    }
    return new QuotientExtremum(engine.evaluate(F.Times(s, limit)), limitPoint, false, false);
  }

  /** The time limit for the simplified form of an extremum. */
  private static final long SIMPLIFY_MILLIS = 2000;

  /**
   * Simplify the value of the objective (or the point) at a critical point, e.g.
   * <code>(-1+Sqrt(3)+(2-Sqrt(3))^2)/(-1+(2-Sqrt(3))^2)</code> to <code>-Sqrt(3)/2</code>. The
   * simplified form is only taken if it isn't larger.
   */
  private static IExpr simplifyCriticalValue(IExpr value, EvalEngine engine) {
    if (value.isNumber() || !value.isAST() || !value.isFree(S.Root, true)) {
      return value;
    }
    // the common denominator of the radicals of a quartic root may take minutes
    IExpr simplified =
        TimeLimits.callOrNil(engine, () -> engine.evalQuiet(F.Simplify(value)), SIMPLIFY_MILLIS);
    if (simplified.isPresent() && simplified.leafCount() <= value.leafCount()) {
      return simplified;
    }
    return value;
  }

  /**
   * Compare a real candidate <code>value</code> with the best value so far.
   *
   * @param value the value of the candidate
   * @param bestValue the best value so far or {@link F#NIL} if there is none yet
   * @param isMax <code>true</code> for a maximum, <code>false</code> for a minimum
   * @param engine the evaluation engine
   * @return the sign of <code>value - bestValue</code> (the improving sign if there is no best
   *         value yet), or {@link Integer#MIN_VALUE} if <code>value</code> is not real or the
   *         comparison is undecided
   */
  private static int orderAgainstBest(IExpr value, IExpr bestValue, boolean isMax,
      EvalEngine engine) {
    if (!isRealValue(value, engine)) {
      return Integer.MIN_VALUE;
    }
    return bestValue.isNIL() ? (isMax ? 1 : -1) : compareValues(value, bestValue, engine);
  }

  /**
   * Compare two real values: exactly by the sign of their difference (<code>Less(-2/15*Pi,
   * -2/15*Pi)</code> isn't decided), otherwise numerically, e.g. for values at a numeric
   * <code>Root({eq&amp;, c})</code>.
   *
   * @return <code>-1</code>, <code>0</code>, <code>1</code> or {@link Integer#MIN_VALUE} if the
   *         values can't be compared
   */
  private static int compareValues(IExpr a, IExpr b, EvalEngine engine) {
    IExpr difference = engine.evaluate(F.Subtract(a, b));
    if (difference.isZero()) {
      return 0;
    }
    if (difference.isNegativeResult()) {
      return -1;
    }
    if (difference.isPositiveResult()) {
      return 1;
    }
    double d = engine.evalQuiet(F.N(difference)).evalfNaN();
    double scale = Math.abs(engine.evalQuiet(F.N(a)).evalfNaN());
    if (Double.isNaN(d) || Double.isInfinite(d) || Double.isNaN(scale)) {
      return Integer.MIN_VALUE;
    }
    if (Math.abs(d) <= Config.SPECIAL_FUNCTIONS_TOLERANCE * Math.max(1.0, scale)) {
      return 0;
    }
    return d < 0.0 ? -1 : 1;
  }

  /** Test whether the value is real: exactly or numerically, e.g. with a numeric root inside. */
  private static boolean isRealValue(IExpr value, EvalEngine engine) {
    if (value.isDirectedInfinity() || value.isComplexInfinity() || value.isIndeterminate()) {
      return false;
    }
    if (value.isRealResult()) {
      return true;
    }
    if (!value.isFree(S.Root, true)) {
      IExpr numeric = engine.evalQuiet(F.N(value));
      if (numeric.isReal()) {
        double d = numeric.evalfNaN();
        return !Double.isNaN(d) && !Double.isInfinite(d);
      }
    }
    return false;
  }

  /** The number of samples of the numeric critical point search. */
  private static final int CRITICAL_POINT_SAMPLES = 400;

  /**
   * Locate the real roots of <code>eq</code> inside the open interval <code>(lower, upper)</code>
   * numerically by the sign changes between equidistant samples, refined by bisection. Every root
   * is returned as <code>Root({eq&amp;, c})</code>.
   *
   * @return the roots sorted ascending, or <code>null</code> if <code>eq</code> can't be evaluated
   *         numerically
   */
  private static List<IExpr> numericCriticalPoints(IExpr eq, IExpr x, double lower,
      double upper, EvalEngine engine) {
    IAST pureFunction = F.Function(F.subst(eq, x, F.Slot1));
    List<IExpr> roots = new ArrayList<IExpr>();
    double width = (upper - lower) / CRITICAL_POINT_SAMPLES;
    double previousX = lower + 0.5 * width;
    double previous = numericValue(eq, x, previousX, engine);
    if (Double.isNaN(previous)) {
      return null;
    }
    for (int k = 1; k < CRITICAL_POINT_SAMPLES; k++) {
      double currentX = lower + (k + 0.5) * width;
      double current = numericValue(eq, x, currentX, engine);
      if (Double.isNaN(current)) {
        return null;
      }
      if (current == 0.0 || previous * current < 0.0) {
        double a = previousX;
        double b = currentX;
        double fa = previous;
        for (int i = 0; i < 100 && current != 0.0; i++) {
          double m = 0.5 * (a + b);
          double fm = numericValue(eq, x, m, engine);
          if (Double.isNaN(fm)) {
            return null;
          }
          if (fm == 0.0) {
            a = m;
            b = m;
            break;
          }
          if (fa * fm < 0.0) {
            b = m;
          } else {
            a = m;
            fa = fm;
          }
        }
        double c = current == 0.0 ? currentX : 0.5 * (a + b);
        roots.add(F.Root(F.list(pureFunction, F.num(c))));
      }
      previousX = currentX;
      previous = current;
    }
    return roots;
  }

  private static double numericValue(IExpr expr, IExpr x, double value, EvalEngine engine) {
    try {
      double d = engine.evalQuiet(F.N(F.subst(expr, x, F.num(value)))).evalfNaN();
      return Double.isInfinite(d) ? Double.NaN : d;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Double.NaN;
    }
  }

  /** The number of subintervals for the interval arithmetic sign test of a derivative. */
  private static final int SIGN_TEST_SUBINTERVALS = 64;

  /**
   * Prove with interval arithmetic that <code>derivative</code> keeps its sign on the bounded
   * interval <code>[lower, upper]</code>: the interval is split into subintervals, the derivative
   * is evaluated on each of them, and every enclosure must lie in <code>[0, Infinity]</code> (or
   * every one in <code>[-Infinity, 0]</code>). Enclosures with an infinite end, e.g. from
   * <code>1/Sqrt(1-x^2)</code> at the end <code>x==1</code>, are allowed.
   *
   * @return <code>1</code> if the derivative is non negative, <code>-1</code> if it is non positive,
   *         <code>0</code> if its sign couldn't be proven
   */
  private static int derivativeSign(IExpr derivative, IExpr x, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (derivative.isAST(S.D)) {
      return 0;
    }
    IExpr step = engine.evaluate(F.Divide(F.Subtract(upper, lower), F.ZZ(SIGN_TEST_SUBINTERVALS)));
    int sign = 0;
    for (int k = 0; k < SIGN_TEST_SUBINTERVALS; k++) {
      IExpr a = engine.evaluate(F.Plus(lower, F.Times(F.ZZ(k), step)));
      IExpr b = k == SIGN_TEST_SUBINTERVALS - 1 ? upper
          : engine.evaluate(F.Plus(lower, F.Times(F.ZZ(k + 1), step)));
      IExpr enclosure =
          engine.evalQuiet(F.subst(derivative, x, F.Interval(F.List(a, b))));
      if (!enclosure.isAST(S.Interval) || enclosure.argSize() < 1) {
        return 0;
      }
      for (IExpr part : (IAST) enclosure) {
        if (!part.isList2()) {
          return 0;
        }
        double min;
        double max;
        try {
          min = part.first().isNegativeInfinity() ? Double.NEGATIVE_INFINITY
              : part.first().evalf();
          max = part.second().isInfinity() ? Double.POSITIVE_INFINITY
              : part.second().evalf();
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return 0;
        }
        final int partSign = min >= 0.0 ? 1 : max <= 0.0 ? -1 : 0;
        if (partSign == 0 || (sign != 0 && partSign != sign)) {
          return 0;
        }
        sign = partSign;
      }
    }
    return sign;
  }

  private static IExpr oneSidedLimit(IExpr g, IExpr x, IExpr point, String direction,
      EvalEngine engine) {
    return engine.evalQuiet(
        F.Limit(g, F.Rule(x, point), F.Rule(S.Direction, F.stringx(direction))));
  }

  /**
   * The real solutions of <code>expr == 0</code> sorted ascending, or <code>null</code> if they
   * couldn't be determined.
   */
  private static List<IExpr> realSolutions(IExpr expr, IExpr x, EvalEngine engine) {
    List<IExpr> result = new ArrayList<>();
    if (expr.isFree(x)) {
      return expr.isZero() ? null : result;
    }
    IExpr solutions = engine.evalQuiet(F.SolveDistinct(F.Equal(expr, F.C0), x, S.Reals));
    if (!solutions.isList() || !solutions.isFree(S.Solve, true)
        || !solutions.isFree(S.ConditionalExpression, true)) {
      return null;
    }
    List<Double> values = new ArrayList<>();
    for (IExpr rules : (IAST) solutions) {
      if (!rules.isList1() || !rules.first().isRule() || !rules.first().first().equals(x)) {
        return null;
      }
      IExpr value = rules.first().second();
      double d;
      try {
        d = value.evalf();
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return null;
      }
      if (Double.isNaN(d) || Double.isInfinite(d)) {
        return null;
      }
      int pos = 0;
      while (pos < values.size() && values.get(pos) < d) {
        pos++;
      }
      values.add(pos, d);
      result.add(pos, value);
    }
    return result;
  }

  /**
   * The global extremum of a function of one variable which is a polynomial in <code>x</code>
   * and in terms <code>Abs(g)</code> with polynomials <code>g</code>. Between the real roots of
   * the <code>g</code> the function is one polynomial, so the extremum is at such a root or at a
   * stationary point of a piece; the two outer pieces decide whether it is unbounded.
   *
   * @return {@link F#NIL} if the function is not of this form or a root is not found
   */
  static IExpr absoluteValueExtremum(IExpr function, IExpr x, boolean isMax, EvalEngine engine) {
    if (function.isFree(S.Abs, true) || !x.isSymbol()) {
      return F.NIL;
    }
    List<IExpr> arguments = new ArrayList<>();
    collectAbsArguments(function, arguments);
    List<IExpr> breakpoints = new ArrayList<>();
    List<Double> positions = new ArrayList<>();
    for (IExpr g : arguments) {
      if (!g.isPolynomial(x)) {
        return F.NIL;
      }
      List<IExpr> roots = realSolutions(g, x, engine);
      if (roots == null) {
        return F.NIL;
      }
      for (IExpr root : roots) {
        double d = root.evalf();
        int pos = 0;
        while (pos < positions.size() && positions.get(pos) < d - 1.0e-12) {
          pos++;
        }
        if (pos < positions.size() && Math.abs(positions.get(pos) - d) <= 1.0e-12) {
          continue;
        }
        positions.add(pos, d);
        breakpoints.add(pos, root);
      }
    }
    final int cells = positions.size() + 1;
    List<IExpr> candidates = new ArrayList<>(breakpoints);
    // a point inside of the first piece on which the function is constant
    List<IExpr> flat = new ArrayList<>();
    for (int cell = 0; cell < cells; cell++) {
      final double from = cell == 0 ? Double.NEGATIVE_INFINITY : positions.get(cell - 1);
      final double to = cell == cells - 1 ? Double.POSITIVE_INFINITY : positions.get(cell);
      final double sample = cells == 1 ? 0.0
          : cell == 0 ? to - 1.0 : cell == cells - 1 ? from + 1.0 : (from + to) / 2.0;
      final boolean[] signKnown = {true};
      IExpr piece = engine.evaluate(F.Expand(F.subst(function, t -> {
        if (t.isAbs()) {
          double v = numericValue(t.first(), x, sample, engine);
          signKnown[0] &= v < 0.0 || v > 0.0;
          return v < 0.0 ? F.Negate(t.first()) : t.first();
        }
        return F.NIL;
      })));
      if (!signKnown[0] || !piece.isPolynomial(x)) {
        return F.NIL;
      }
      IExpr derivative = engine.evaluate(F.D(piece, x));
      if (derivative.isZero()) {
        // a constant piece: attained at each of its points
        if (cells == 1) {
          candidates.add(F.C0);
        } else if (cell == 0) {
          flat.add(engine.evaluate(F.Subtract(breakpoints.get(0), F.C1)));
        } else if (cell == cells - 1) {
          flat.add(engine.evaluate(F.Plus(breakpoints.get(cell - 1), F.C1)));
        } else {
          flat.add(innerPoint(breakpoints.get(cell - 1), breakpoints.get(cell), engine));
        }
      } else {
        List<IExpr> stationary = realSolutions(derivative, x, engine);
        if (stationary == null) {
          return F.NIL;
        }
        for (IExpr point : stationary) {
          double d = point.evalf();
          if (d > from && d < to) {
            candidates.add(point);
          }
        }
        if (cell == 0 || cell == cells - 1) {
          for (int end = 0; end < 2; end++) {
            if ((end == 0 && cell != 0) || (end == 1 && cell != cells - 1)) {
              continue;
            }
            IExpr direction = end == 0 ? F.CNInfinity : F.CInfinity;
            IExpr limit = engine.evalQuiet(F.Limit(piece, F.Rule(x, direction)));
            if (isMax ? limit.isInfinity() : limit.isNegativeInfinity()) {
              return F.list(limit, F.list(F.Rule(x, direction)));
            }
            if (!(isMax ? limit.isNegativeInfinity() : limit.isInfinity())) {
              return F.NIL;
            }
          }
        }
      }
    }
    IExpr bestValue = F.NIL;
    IExpr bestPoint = F.NIL;
    double bestPosition = Double.NaN;
    for (int i = 0; i < candidates.size(); i++) {
      IExpr point = candidates.get(i);
      IExpr value = engine.evaluate(F.xreplace(function, x, point));
      int order = orderAgainstBest(value, bestValue, isMax, engine);
      if (order == Integer.MIN_VALUE) {
        return F.NIL;
      }
      double position = point.evalf();
      if ((isMax ? order > 0 : order < 0) || (order == 0 && position < bestPosition)) {
        bestValue = value;
        bestPoint = point;
        bestPosition = position;
      }
    }
    if (bestValue.isNIL()) {
      return F.NIL;
    }
    for (IExpr point : flat) {
      if (orderAgainstBest(engine.evaluate(F.xreplace(function, x, point)), bestValue, isMax,
          engine) == 0) {
        bestPoint = point;
        break;
      }
    }
    return F.list(simplifyCriticalValue(bestValue, engine), F.list(F.Rule(x, bestPoint)));
  }

  /** The middle of the interval, or of its part below <code>0</code>, which divides it, too. */
  private static IExpr innerPoint(IExpr lo, IExpr hi, EvalEngine engine) {
    final IExpr upper = endValue(lo, engine) < 0.0 && endValue(hi, engine) > 0.0 ? F.C0 : hi;
    return engine.evaluate(F.Times(F.C1D2, F.Plus(lo, upper)));
  }

  private static void collectAbsArguments(IExpr expr, List<IExpr> arguments) {
    if (expr.isAbs()) {
      if (!arguments.contains(expr.first())) {
        arguments.add(expr.first());
      }
      return;
    }
    if (expr.isAST()) {
      ((IAST) expr).forEach(arg -> collectAbsArguments(arg, arguments));
    }
  }

  /**
   * The extremum of a polynomial which is bounded on the side in question: the best value at
   * a real root of the derivative, of several such points the smallest. The roots may be
   * <code>Root</code> objects, for which a second derivative test decides nothing.
   */
  static IExpr polynomialExtremum(IExpr function, IExpr x, boolean isMax, EvalEngine engine) {
    List<IExpr> stationary = realSolutions(engine.evaluate(F.D(function, x)), x, engine);
    if (stationary == null || stationary.isEmpty()) {
      return F.NIL;
    }
    IExpr bestValue = F.NIL;
    IExpr bestPoint = F.NIL;
    for (IExpr point : stationary) {
      IExpr value = engine.evaluate(F.xreplace(function, x, point));
      int order = orderAgainstBest(value, bestValue, isMax, engine);
      if (order == Integer.MIN_VALUE) {
        return F.NIL;
      }
      // the points come in ascending order: the first best one stays
      if (isMax ? order > 0 : order < 0) {
        bestValue = value;
        bestPoint = point;
      }
    }
    return F.list(simplifyCriticalValue(bestValue, engine), F.list(F.Rule(x, bestPoint)));
  }

  /**
   * Test if <code>function</code> is real at the far point <code>x == sample</code>, which stands
   * for one side of the real line.
   *
   * @return <code>false</code> if the value is not known to be real
   */
  private static boolean isRealTowards(IExpr function, IExpr x, double sample,
      EvalEngine engine) {
    IExpr value = engine.evalQuiet(F.xreplace(function, x, F.num(sample)));
    return value.isRealResult();
  }

  public static IExpr maximize(ISymbol head, IExpr function, IExpr x, EvalEngine engine) {
    return extremum(head, function, x, true, engine);
  }

  /**
   * The global extremum of a univariate function: closed forms for special shapes first, then the
   * limits at <code>+/-Infinity</code> and the stationary points which pass the second derivative
   * test.
   *
   * @param head the head of the calling function
   * @param function the objective
   * @param x the variable
   * @param isMax <code>true</code> for the maximum, <code>false</code> for the minimum
   * @param engine the evaluation engine
   * @return {@link F#NIL} if the extremum is not decided
   */
  static @AllowNIL IExpr extremum(ISymbol head, IExpr function, IExpr x, boolean isMax,
      EvalEngine engine) {
    if (isTrigonometricPolynomial(function, x)) {
      // the first attempt may fail for a stationary point which isn't found
      final IExpr result =
          engine.withQuietMode(() -> stationaryExtremum(head, function, x, isMax, engine));
      return result.isPresent() || frequency(function, x) > MAX_FREQUENCY ? result
          : TimeLimits.callOrNil(engine,
              () -> halfAngleExtremum(head, function, x, isMax, engine),
              MachineProfile.millis(HALF_ANGLE_MILLIS));
    }
    return stationaryExtremum(head, function, x, isMax, engine);
  }

  /** The largest frequency for {@link #halfAngleExtremum}, whose polynomials have twice the degree. */
  private static final long MAX_FREQUENCY = 12L;

  /** The time for {@link #halfAngleExtremum}. */
  private static final long HALF_ANGLE_MILLIS = 10_000L;

  /**
   * An upper bound for the largest <code>n</code> in the sum of <code>Sin(n*x)</code> and
   * <code>Cos(n*x)</code> to which a {@link #isTrigonometricPolynomial} expands.
   */
  private static long frequency(IExpr function, IExpr x) {
    if (function.isFree(x)) {
      return 0L;
    }
    if (function.isSin() || function.isCos()) {
      final IExpr argument = function.first();
      return argument.equals(x) ? 1L : bounded(Math.abs(argument.first().evalf()));
    }
    if (function.isPower()) {
      return bounded(function.exponent().evalf() * frequency(function.base(), x));
    }
    long result = 0L;
    for (IExpr f : (IAST) function) {
      final long n = frequency(f, x);
      result = function.isTimes() ? bounded((double) result + n) : Math.max(result, n);
    }
    return result;
  }

  private static long bounded(double n) {
    return n <= MAX_FREQUENCY ? (long) n : MAX_FREQUENCY + 1L;
  }

  /**
   * Whether <code>function</code> is a polynomial with rational coefficients in <code>Sin(n*x)</code>
   * and <code>Cos(n*x)</code> with integers <code>n</code>.
   */
  private static boolean isTrigonometricPolynomial(IExpr function, IExpr x) {
    if (function.isFree(x)) {
      return function.isRational();
    }
    if (function.isSin() || function.isCos()) {
      final IExpr argument = function.first();
      return argument.equals(x) || argument.isTimes() && argument.argSize() == 2
          && argument.first().isInteger() && argument.second().equals(x);
    }
    if (function.isPower()) {
      return function.exponent().isInteger() && function.exponent().isPositive()
          && isTrigonometricPolynomial(function.base(), x);
    }
    return (function.isPlus() || function.isTimes())
        && ((IAST) function).forAll(f -> isTrigonometricPolynomial(f, x));
  }

  /**
   * The extremum of a polynomial in <code>Sin(n*x)</code> and <code>Cos(n*x)</code> over one period
   * <code>-Pi &lt; x &lt;= Pi</code>: a rational function of <code>t == Tan(x/2)</code>, whose limit
   * for <code>t -> Infinity</code> is the value at <code>Pi</code>.
   */
  private static @AllowNIL IExpr halfAngleExtremum(ISymbol head, IExpr function, IExpr x,
      boolean isMax, EvalEngine engine) {
    // x itself is the variable t: the roots of a polynomial in a dummy variable are numbers
    final IExpr denominator = F.Plus(F.C1, F.Sqr(x));
    final IExpr expanded = engine.evalQuiet(F.TrigExpand(function));
    final IExpr rational = engine.evalQuiet(F.Together(F.subst(expanded, e -> {
      if (e.isSin() && e.first().equals(x)) {
        return F.Divide(F.Times(F.C2, x), denominator);
      }
      if (e.isCos() && e.first().equals(x)) {
        return F.Divide(F.Subtract(F.C1, F.Sqr(x)), denominator);
      }
      return F.NIL;
    })));
    if (rational.has(e -> (e.isSin() || e.isCos()) && !e.isFree(x), false)) {
      return F.NIL;
    }
    final IExpr atPi = engine.evalQuiet(F.subst(function, x, S.Pi));
    final IExpr optimum =
        engine.evalQuiet(F.binaryAST2(isMax ? S.Maximize : S.Minimize, rational, x));
    if (!optimum.isList2() || !optimum.second().isList1()
        || !optimum.second().first().isRuleAST()) {
      return F.NIL;
    }
    final IExpr point = optimum.second().first().second();
    if (!optimum.isFree(e -> e.isInexactNumber(), false)) {
      return F.NIL;
    }
    if (!point.isNumericFunction(true) || isBetter(atPi, optimum.first(), isMax, engine)) {
      return holdsOnSamples(function, x, atPi, isMax, engine)
          ? F.list(atPi, F.list(F.Rule(x, S.Pi)))
          : F.NIL;
    }
    final IExpr reduced = TimeLimits.evaluateOrNil(F.RootReduce(optimum.first()),
        MachineProfile.millis(MAX_REDUCED_VALUE_MILLIS));
    final IExpr value =
        reduced.isPresent() && reduced.isFree(S.RootReduce) ? reduced : optimum.first();
    return holdsOnSamples(function, x, value, isMax, engine)
        ? F.list(value, F.list(F.Rule(x, engine.evaluate(F.Times(F.C2, F.ArcTan(point))))))
        : F.NIL;
  }

  /** The time for one <code>Root</code> object as the value of {@link #halfAngleExtremum}. */
  private static final long MAX_REDUCED_VALUE_MILLIS = 2000L;

  /**
   * The global extremum of a univariate function from its shape, its limits and its stationary
   * points, see {@link #extremum}.
   */
  private static @AllowNIL IExpr stationaryExtremum(ISymbol head, IExpr function, IExpr x,
      boolean isMax, EvalEngine engine) {
    try {
      if (function.isFree(x) && (function.isRealResult() || !function.isNumericFunction(true))) {
        // a constant: attained everywhere
        return F.list(function, F.list(F.Rule(x, F.C0)));
      }
      IExpr piecewise = absoluteValueExtremum(function, x, isMax, engine);
      if (piecewise.isPresent()) {
        return piecewise;
      }
      if (x.isSymbol() && hasKinkFunction(function, x)
          && engine.evalQuiet(F.Denominator(F.Together(function))).isFree(x)) {
        // smooth between the kinks and without poles: decided piece by piece
        final IAST realLine = F.CRealsIntervalData;
        piecewise = unboundedUnivariateExtremum(function, x, realLine, isMax, true, engine);
        if (piecewise.isNIL()) {
          piecewise = univariateIntervalExtremum(function, x, realLine, isMax, engine);
        }
        if (piecewise.isPresent()) {
          return piecewise;
        }
      }
      // bounded linear-trigonometric objective (a*Sin(x) + b*Cos(x) + c)
      IExpr trig = linearTrigExtremum(function, x, isMax, engine);
      if (trig.isPresent()) {
        return trig;
      }
      if (function.isPolynomial(x)) {
        // the objective of `x+1/x` must not be multiplied by `x`
        IExpr temp = isMax ? maximizeExprPolynomial(function, F.list(x))
            : Minimize.minimizeExprPolynomial(function, F.list(x));
        if (temp.isPresent()) {
          return temp;
        }
      }
      IExpr quotient = quotientExtremum(head, function, x, isMax, engine);
      if (quotient.isPresent()) {
        return quotient;
      }

      if (!isRealTowards(function, x, -1.0e100, engine)
          || !isRealTowards(function, x, 1.0e100, engine)) {
        // the limits at +/-Infinity only count where the function is real: optimize over the real
        // domain instead, or leave the problem undecided if that domain isn't known
        IExpr domain = MinMaxFunctions.intervalDomain(function, x, engine);
        if (!domain.isTrue()) {
          if (domain.isFalse() || domain.isAST(S.FunctionDomain)) {
            return F.NIL;
          }
          return univariateConstrainedExtremum(head, function, domain, x, isMax, engine);
        }
      }

      // the value an unbounded function approaches
      IExpr unbounded = isMax ? F.CInfinity : F.CNInfinity;
      IExpr yNInf = S.Limit.of(function, F.Rule(x, F.CNInfinity));
      if (isMax ? yNInf.isInfinity() : yNInf.isNegativeInfinity()) {
        return F.list(unbounded, F.list(F.Rule(x, F.CNInfinity)));
      }
      IExpr yInf = S.Limit.of(function, F.Rule(x, F.CInfinity));
      if (isMax ? yInf.isInfinity() : yInf.isNegativeInfinity()) {
        return F.list(unbounded, F.list(F.Rule(x, F.CInfinity)));
      }

      if (function.isPolynomial(x)) {
        // bounded on that side, as the limits show: the best value at a stationary point
        IExpr polynomial = polynomialExtremum(function, x, isMax, engine);
        if (polynomial.isPresent()) {
          return polynomial;
        }
      }
      IExpr first_derivative = S.D.of(engine, function, x);
      IExpr second_derivative = S.D.of(engine, first_derivative, x);
      IExpr candidates = engine.evaluate(F.SolveDistinct(F.Equal(first_derivative, F.C0), x, S.Reals));
      if (candidates.isFree(S.Solve)) {
        IExpr bestCandidate = F.NIL;
        IExpr bestValue = isMax ? F.CNInfinity : F.CInfinity;
        IExpr bestSolution = F.NIL;
        if (candidates.isListOfLists()) {
          for (int i = 1; i < candidates.size(); i++) {
            IExpr solution = ((IAST) candidates).get(i).first().second();
            IExpr candidate = familyMember(function, x, solution, engine);
            if (candidate.isNIL()) {
              // a family of stationary points along which the function changes decides nothing
              return F.NIL;
            }
            IExpr value = engine.evaluate(F.xreplace(second_derivative, x, candidate));
            // the second derivative test, which may use the assumptions
            if (isMax ? value.isNegativeResult() : value.isPositiveResult()) {
              IExpr functionValue = engine.evaluate(F.xreplace(function, x, candidate));
              if (functionValue.has(y -> y.isTrigFunction(), false)) {
                // Sin(1+5*(-1/5+Pi/10)) is Sin(Pi/2)
                final IExpr expanded = engine.evaluate(F.ExpandAll(functionValue));
                if (expanded.leafCount() < functionValue.leafCount()) {
                  functionValue = expanded;
                }
              }
              if (isMax ? functionValue.greater(bestValue).isTrue()
                  : S.Less.ofQ(functionValue, bestValue)) {
                bestValue = functionValue;
                bestCandidate = candidate;
                bestSolution = solution;
              }
            }
          }
          if (bestCandidate.isPresent()) {
            if (!holdsOverPeriod(function, x, bestSolution, bestValue, isMax, engine)) {
              // only a local extremum: the function is better elsewhere in the period
              return F.NIL;
            }
            if (!isPeriodicFamily(bestSolution) && hasTrigonometricOf(function, x)
                && !holdsOnSamples(function, x, bestValue, isMax, engine)) {
              // the stationary points of a trigonometric function came as single values: the
              // branches the inverse functions lost may hold a better one
              return F.NIL;
            }
            return F.list(bestValue, F.list(F.Rule(x, bestCandidate)));
          }
        }
        // no stationary point is recognized as an extremum: nothing is decided
        return F.NIL;
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(isMax ? S.Maximize : S.Minimize, rex);
    }
    return F.NIL;
  }
}
