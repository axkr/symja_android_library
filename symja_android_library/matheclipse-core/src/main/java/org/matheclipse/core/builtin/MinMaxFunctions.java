package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import org.hipparchus.analysis.MultivariateFunction;
import org.hipparchus.optim.InitialGuess;
import org.hipparchus.optim.LocalizedOptimFormats;
import org.hipparchus.optim.MaxEval;
import org.hipparchus.optim.OptimizationData;
import org.hipparchus.optim.PointValuePair;
import org.hipparchus.optim.SimpleBounds;
import org.hipparchus.optim.linear.LinearConstraint;
import org.hipparchus.optim.linear.LinearConstraintSet;
import org.hipparchus.optim.linear.LinearObjectiveFunction;
import org.hipparchus.optim.linear.NonNegativeConstraint;
import org.hipparchus.optim.linear.PivotSelectionRule;
import org.hipparchus.optim.linear.SimplexSolver;
import org.hipparchus.optim.nonlinear.scalar.GoalType;
import org.hipparchus.optim.nonlinear.scalar.MultivariateOptimizer;
import org.hipparchus.optim.nonlinear.scalar.ObjectiveFunction;
import org.hipparchus.optim.nonlinear.scalar.noderiv.BOBYQAOptimizer;
import org.hipparchus.optim.univariate.BrentOptimizer;
import org.hipparchus.optim.univariate.SearchInterval;
import org.hipparchus.optim.univariate.UnivariateObjectiveFunction;
import org.hipparchus.optim.univariate.UnivariatePointValuePair;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.Expr2LP;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.AssignedSymbols;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.ArgumentTypeStopException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.ExprAnalyzer;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.MultiVariateNumerical;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.numerics.optim.DifferentialEvolution;
import org.matheclipse.core.numerics.optim.PowellSearch;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.reflection.system.FindMinimum;
import org.matheclipse.core.reflection.system.FindRoot;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.optimization.ILinearOptimizer;
import org.matheclipse.core.optimization.LinearExtremum;
import org.matheclipse.core.optimization.OptimizationMethod;
import org.matheclipse.core.optimization.OptimizationVariables;
import org.matheclipse.core.optimization.ProblemPrecision;
import org.matheclipse.core.reflection.system.Maximize;
import org.matheclipse.core.reflection.system.Minimize;
import org.matheclipse.core.sympy.calculus.Util;

/**
 * The MinMaxFunctions class is a part of the symbolic math library and is used for mathematical
 * optimization. It contains several nested classes, each representing a different mathematical
 * function or operation. The class contains a static initializer block that sets evaluators for
 * various mathematical functions.
 */
public class MinMaxFunctions {
  /**
   *
   *
   * <pre>
   * <code>ArgMax(function, variable)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a maximizer point for a univariate <code>function</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Arg_max">Wikipedia - Arg max</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; ArgMax(x*10-x^2, x)
   * 5
   * </code>
   * </pre>
   */
  private static class ArgMax extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr x = ast.arg2();
      if (OptimizationVariables.isInvalid(ast.topHead(), x, false, engine)) {
        return F.NIL;
      }
      final IExpr point =
          OptimizationVariables.optimizeWithSymbols(ast, problem -> evaluate(problem, engine));
      if (point.isPresent()) {
        return point == ast ? F.NIL : point;
      }
      if (ast.arg1().isList() || x.isList() || x.isAST(S.Element, 3)) {
        // {objective, constraints} or several variables: the point of the extremum
        return constrainedPoint(engine.evaluate(constrained(ast.arg1(), x)),
            x.isAST(S.Element, 3) ? x.first() : x);
      }
      if (x.isSymbol() || (x.isAST() && !x.isList())) {
        IExpr result = optimize(ast.topHead(), ast.arg1(), x, engine);
        if (result.isList() && result.argSize() >= 1 && result.last().isList()) {
          IAST subList = (IAST) result.last();
          if (subList.argSize() >= 1 && subList.last().isRule()) {
            return subList.last().second();
          }
        }
      }
      return F.NIL;
    }

    /** The optimization result <code>{value, {x -> point}}</code> of <code>function</code>. */
    protected IExpr optimize(ISymbol head, IExpr function, IExpr x, EvalEngine engine) {
      return Maximize.maximize(head, function, x, engine);
    }

    /** The optimization of <code>{objective, constraints}</code>. */
    protected IAST constrained(IExpr problem, IExpr x) {
      return F.Maximize(problem, x);
    }

    /** The values of the variables in <code>{value, {x -> point, ...}}</code>. */
    private static @AllowNIL IExpr constrainedPoint(IExpr result, IExpr x) {
      if (!result.isList2() || !result.second().isList()
          || !((IAST) result.second()).forAll(r -> r.isRuleAST())) {
        return F.NIL;
      }
      IAST rules = (IAST) result.second();
      if (x.isList()) {
        return rules.map(S.List, r -> r.second());
      }
      return rules.isList1() ? rules.arg1().second() : F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>ArgMin(function, variable)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a minimizer point for a univariate <code>function</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Arg_max">Wikipedia - Arg max</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; ArgMin(x*10+x^2, x)
   * -5
   * </code>
   * </pre>
   */
  private static class ArgMin extends ArgMax {

    @Override
    protected IExpr optimize(ISymbol head, IExpr function, IExpr x, EvalEngine engine) {
      return Minimize.minimize(head, function, x, engine);
    }

    @Override
    protected IAST constrained(IExpr problem, IExpr x) {
      return F.Minimize(problem, x);
    }
  }

  private static class FunctionContinuous extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      IExpr domain = ast.isAST3() ? ast.arg3() : S.Reals;

      IExpr function = arg1;
      IExpr constraints = S.True;

      // Handle the syntax: FunctionContinuous[{f, cons}, x]
      // We differentiate {f1, f2} (list of functions) from {f, cons} (function and constraint)
      // by checking if the second element looks like a constraint (inequality/logical).
      if (arg1.isList() && arg1.argSize() == 2) {
        IExpr maybeCons = arg1.second();
        if (isLikelyConstraint(maybeCons)) {
          function = arg1.first();
          constraints = maybeCons;
        }
      }

      IAST variables = arg2.isList() ? (IAST) arg2 : F.List(arg2);

      if (isNowhereFinite(function)
          || function.isList() && ((IAST) function).exists(x -> isNowhereFinite(x))) {
        return S.False;
      }

      // 1. Calculate the set of discontinuities for the function(s)
      // The finite ends of a real domain don't count: ArcSin(x) is continuous for -1<=x<=1.
      final Set<IExpr> conditions = new LinkedHashSet<>();
      final boolean complete = FunctionDiscontinuities.collectDiscontinuities(
          engine.evaluate(function), variables, conditions, domain, false);
      final IExpr discontinuities =
          engine.evalQuiet(FunctionDiscontinuities.disjunction(conditions));

      if (discontinuities.isFalse()) {
        // No discontinuities found -> Function is continuous, if all its parts are known
        return complete ? S.True : F.NIL;
      }
      if (discontinuities.isTrue()) {
        // Discontinuous everywhere or indeterminate
        return S.False;
      }

      // 2. Check if the discontinuities exist within the valid constraints
      // We form the logical expression: Discontinuities && Constraints
      IExpr problem = constraints.isTrue() ? discontinuities : F.And(discontinuities, constraints);

      // 3. Use Resolve to check satisfiability
      // If we find an instance, it means a discontinuity exists in the domain -> Continuous =
      // False.
      // If we find no instances ({}), it means no discontinuity in domain -> Continuous = True.
      IAST exists = F.Exists(variables, problem);
      IAST resolve = F.binaryAST2(S.Resolve, exists, domain);
      IExpr result = engine.evaluate(resolve);

      if (result.isTrue()) {
        return S.False;
      }
      if (result.isFalse()) {
        return complete ? S.True : F.NIL;
      }

      // If Resolve returns unevaluated, we cannot decide.
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    /** Whether the function has no finite value; one which only has an infinite bound may have. */
    private static boolean isNowhereFinite(IExpr function) {
      return function.isDirectedInfinity() || function.isIndeterminate()
          // t+Infinity
          || (function.isPlus() || function.isTimes())
              && ((IAST) function).exists(x -> isNowhereFinite(x));
    }

    /**
     * Helper to determine if an expression is likely a constraint (logical or relational).
     */
    private boolean isLikelyConstraint(IExpr expr) {
      if (expr.isAST()) {
        IExpr head = expr.head();
        if (head.isBuiltInSymbol()) {
          switch (((IBuiltInSymbol) head).ordinal()) {
            case ID.Equal:
            case ID.Unequal:
            case ID.Less:
            case ID.LessEqual:
            case ID.Greater:
            case ID.GreaterEqual:
            case ID.Inequality:
            case ID.And:
            case ID.Or:
            case ID.Not:
            case ID.Nand:
            case ID.Nor:
            case ID.Xor:
            case ID.Implies:
            case ID.Element:
              return true;
            default:
              return false;
          }
        }
      }
      return false;
    }
  }

  /**
   * Collect the boundaries of a condition of a <code>Piecewise</code>, <code>x==0</code> for
   * <code>x&lt;0</code>, both ends of a chain like <code>0&lt;x&lt;1</code>.
   *
   * @param cond the condition
   * @param variables the variables; a boundary which is free of them is no boundary
   * @param conditions collects the boundaries as equations
   */
  private static void extractBoundaries(IExpr cond, IAST variables, Set<IExpr> conditions) {
    Predicate<IExpr> isVariable = x -> variables.contains(x);
    if (!cond.isAST() || cond.isFree(isVariable, false)) {
      return;
    }
    IAST ast = (IAST) cond;
    switch (ast.headID()) {
      case ID.Less:
      case ID.LessEqual:
      case ID.Greater:
      case ID.GreaterEqual:
      case ID.Equal:
      case ID.Unequal:
        for (int i = 2; i < ast.size(); i++) {
          addBoundary(ast.get(i - 1), ast.get(i), isVariable, conditions);
        }
        break;
      case ID.Inequality:
        // Inequality(a, Less, x, LessEqual, b)
        for (int i = 3; i < ast.size(); i += 2) {
          addBoundary(ast.get(i - 2), ast.get(i), isVariable, conditions);
        }
        break;
      case ID.And:
      case ID.Or:
      case ID.Not:
        for (IExpr arg : ast) {
          extractBoundaries(arg, variables, conditions);
        }
        break;
      default:
        break;
    }
  }

  private static void addBoundary(IExpr lhs, IExpr rhs, Predicate<IExpr> isVariable,
      Set<IExpr> conditions) {
    if (!lhs.isFree(isVariable, false)) {
      conditions.add(F.Equal(lhs, rhs));
    } else if (!rhs.isFree(isVariable, false)) {
      // 0<x: the boundary is x==0
      conditions.add(F.Equal(rhs, lhs));
    }
  }

  private static class FunctionDiscontinuities extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr function = ast.arg1();
      IAST variables = ast.arg2().makeList();
      IExpr domain = ast.isAST3() ? ast.arg3() : S.Reals;

      Set<IExpr> discontinuities = new LinkedHashSet<>();
      if (!collectDiscontinuities(function, variables, discontinuities, domain, true)) {
        // Warning: the set of discontinuities may be incomplete due to missing domain and
        // discontinuity information for some of the functions involved.
        Errors.printMessage(S.FunctionDiscontinuities, "unkds", F.CEmptyList, engine);
      }

      return disjunction(discontinuities);
    }

    private static IExpr disjunction(Set<IExpr> conditions) {
      if (conditions.isEmpty()) {
        return S.False;
      }
      if (conditions.size() == 1) {
        return conditions.iterator().next();
      }
      final IASTAppendable or = F.Or();
      or.appendAll(conditions);
      return or;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    /**
     * <code>If(cond, t, f)</code> or <code>Piecewise({{val, cond}, ...}, default)</code> may jump
     * at the boundaries of the conditions, and wherever a value does. A condition is no function
     * whose discontinuities count.
     *
     * @return <code>false</code> if the discontinuities of a value may be incomplete
     */
    private static boolean conditionalDiscontinuities(IAST ast, IAST variables,
        Set<IExpr> conditions, IExpr domain, boolean withEnds) {
      boolean noWarning = true;
      if (ast.isAST(S.If)) {
        extractBoundaries(ast.arg1(), variables, conditions);
        for (int i = 2; i < ast.size(); i++) {
          noWarning &= collectDiscontinuities(ast.get(i), variables, conditions, domain, withEnds);
        }
        return noWarning;
      }
      for (IExpr piece : (IAST) ast.arg1()) {
        if (!piece.isList2()) {
          return false;
        }
        extractBoundaries(piece.second(), variables, conditions);
        noWarning &= collectDiscontinuities(piece.first(), variables, conditions, domain, withEnds);
      }
      if (ast.isAST2()) {
        noWarning &= collectDiscontinuities(ast.arg2(), variables, conditions, domain, withEnds);
      }
      return noWarning;
    }

    /**
     * Recursively collects discontinuity conditions.
     *
     * @param expr The expression to analyze.
     * @param variables The variables of interest.
     * @param conditions The set to populate with conditions.
     * @param domain The domain (Reals or Complexes).
     * @param withEnds Whether the finite ends of the real domain of an inverse function count.
     */
    private static boolean collectDiscontinuities(IExpr expr, IAST variables, Set<IExpr> conditions,
        IExpr domain, boolean withEnds) {
      // Check if expression depends on any variable
      if (expr.isFree(x -> variables.contains(x), false) || variables.contains(expr)) {
        return true;
      }

      if (expr.isAST()) {
        IAST ast = (IAST) expr;
        IExpr head = ast.head();
        if (ast.isAST(S.If, 3, 5) || (ast.isAST(S.Piecewise, 2, 3) && ast.arg1().isList())) {
          return conditionalDiscontinuities(ast, variables, conditions, domain, withEnds);
        }

        // Recurse check arguments first
        boolean noWarning = true;
        for (IExpr arg : ast) {
          if (!collectDiscontinuities(arg, variables, conditions, domain, withEnds)) {
            noWarning = false;
          }
        }

        if (head.isBuiltInSymbol() && ast.argSize() >= 1) {
          IExpr arg1 = ast.arg1();
          switch (((IBuiltInSymbol) head).ordinal()) {
            case ID.Plus:
            case ID.Times:
            case ID.Abs:
            case ID.Min:
            case ID.Max:
            case ID.Sin:
            case ID.Cos:
            case ID.Sinh:
            case ID.Cosh:
            case ID.Tanh:
            case ID.Sinc:
            case ID.ArcSinh:
            case ID.Erf:
            case ID.Erfc:
            case ID.Erfi:
            case ID.AiryAi:
            case ID.AiryAiPrime:
            case ID.AiryBi:
            case ID.AiryBiPrime:
            case ID.DawsonF:
            case ID.FresnelC:
            case ID.FresnelS:
            case ID.SinIntegral:
            case ID.SinhIntegral:
              // continuous on the whole domain; the arguments were checked above
              return noWarning;
            case ID.ArcTan:
            case ID.CubeRoot:
            case ID.Fibonacci:
            case ID.Gudermannian:
            case ID.Haversine:
            case ID.HeavisideLambda:
            case ID.Im:
            case ID.LogisticSigmoid:
            case ID.LucasL:
            case ID.Ramp:
            case ID.Re:
            case ID.Sech:
            case ID.TriangleWave:
            case ID.UnitTriangle:
              // continuous for real arguments
              return noWarning && ast.isAST1() && domain == S.Reals;
            case ID.Clip:
              if (ast.isAST3()) {
                if (!ast.arg2().isList2()) {
                  return false;
                }
                // the values outside of the interval may differ from the bounds
                conditions.add(F.Equal(arg1, ast.arg2().first()));
                conditions.add(F.Equal(arg1, ast.arg2().second()));
              }
              return noWarning && domain == S.Reals;
            case ID.Surd:
              if (!ast.isAST2() || domain != S.Reals || !ast.arg2().isInteger()) {
                return false;
              }
              if (ast.arg2().isNegative()) {
                conditions.add(F.Equal(arg1, F.C0));
              }
              if (ast.arg2().isEvenResult()) {
                conditions.add(F.Less(arg1, F.C0));
              }
              return noWarning;
            case ID.IntegerPart:
            case ID.FractionalPart:
              // every integer but 0
              conditions.add(
                  F.And(F.Equal(F.Sin(F.Times(S.Pi, arg1)), F.C0), F.GreaterEqual(arg1, F.C1)));
              conditions.add(
                  F.And(F.Equal(F.Sin(F.Times(S.Pi, arg1)), F.C0), F.LessEqual(arg1, F.CN1)));
              return noWarning && domain == S.Reals;
            case ID.SawtoothWave:
            case ID.SquareWave:
              if (!ast.isAST1()) {
                return false;
              }
              conditions.add(F.Equal(
                  F.Sin(F.Times(ast.isAST(S.SquareWave) ? F.C2 : F.C1, S.Pi, arg1)), F.C0));
              return noWarning && domain == S.Reals;
            case ID.UnitBox:
            case ID.HeavisidePi:
              for (IExpr arg : ast) {
                conditions.add(F.Equal(arg, F.CN1D2));
                conditions.add(F.Equal(arg, F.C1D2));
              }
              return noWarning && domain == S.Reals;
            case ID.PrimePi:
              conditions.add(F.Element(arg1, S.Primes));
              return noWarning && domain == S.Reals;
            case ID.KroneckerDelta:
              if (ast.isAST1()) {
                conditions.add(F.Equal(arg1, F.C0));
                return noWarning;
              }
              for (int i = 2; i < ast.size(); i++) {
                conditions.add(F.Equal(arg1, ast.get(i)));
              }
              return noWarning && ast.isAST2();
            case ID.ArcCot:
            case ID.ArcCsch:
            case ID.Coth:
            case ID.Csch:
            case ID.ExpIntegralEi:
              conditions.add(F.Equal(arg1, F.C0));
              return noWarning && ast.isAST1() && domain == S.Reals;
            case ID.Zeta:
              conditions.add(F.Equal(arg1, F.C1));
              return noWarning && ast.isAST1();
            case ID.ArcSin:
            case ID.ArcCos:
              conditions.add(withEnds ? F.LessEqual(arg1, F.CN1) : F.Less(arg1, F.CN1));
              conditions.add(withEnds ? F.GreaterEqual(arg1, F.C1) : F.Greater(arg1, F.C1));
              return noWarning && domain == S.Reals;
            case ID.ArcTanh:
              conditions.add(F.LessEqual(arg1, F.CN1));
              conditions.add(F.GreaterEqual(arg1, F.C1));
              return noWarning && domain == S.Reals;
            case ID.ArcCosh:
              conditions.add(withEnds ? F.LessEqual(arg1, F.C1) : F.Less(arg1, F.C1));
              return noWarning && domain == S.Reals;
            case ID.ArcSech:
              conditions.add(F.LessEqual(arg1, F.C0));
              conditions.add(withEnds ? F.GreaterEqual(arg1, F.C1) : F.Greater(arg1, F.C1));
              return noWarning && domain == S.Reals;
            case ID.ArcSec:
            case ID.ArcCsc:
              conditions.add(withEnds ? F.LessEqual(F.CN1, arg1, F.C1)
                  : F.Less(F.CN1, arg1, F.C1));
              return noWarning && domain == S.Reals;
            case ID.ArcCoth:
              conditions.add(F.LessEqual(F.CN1, arg1, F.C1));
              return noWarning && domain == S.Reals;
            case ID.CosIntegral:
            case ID.CoshIntegral:
              conditions.add(F.LessEqual(arg1, F.C0));
              return noWarning && domain == S.Reals;
            case ID.Floor:
            case ID.Ceiling:
              conditions.add(F.Equal(F.Sin(F.Times(S.Pi, arg1)), F.C0));
              return noWarning;
            case ID.Round:
              IExpr arg2 = F.C1;
              if (ast.isAST2()) {
                arg2 = ast.arg2();
              }
              conditions
                  .add(F.Equal(F.Sin(F.Times(S.Pi, F.Plus(F.C1D2, F.Divide(arg1, arg2)))), F.C0));
              return noWarning;
            case ID.Sign:
            case ID.UnitStep:
            case ID.HeavisideTheta:
            case ID.DiracDelta:
            case ID.DiscreteDelta:
              // Discontinuous at zero
              for (IExpr arg : ast) {
                conditions.add(F.Equal(arg, F.C0));
              }
              return noWarning;
            case ID.Mod:
            case ID.Quotient:
              // Mod(x, m, d) and Quotient(x, m, d) are discontinuous when (x-d)/m is an integer
              if (ast.argSize() == 2 || ast.argSize() == 3) {
                IExpr x = ast.isAST3() ? F.Subtract(arg1, ast.arg3()) : arg1;
                IExpr y = ast.arg2();
                conditions.add(F.Or(F.Equal(y, F.C0),
                    F.Equal(F.Sin(F.Times(F.Pi, x, F.Power(y, F.CN1))), F.C0)));
                return noWarning;
              }
              return false;
            case ID.Tan:
            case ID.Sec:
              // Poles when Cos(x) == 0
              conditions.add(F.Equal(F.Cos(arg1), F.C0));
              return noWarning;
            case ID.Cot:
            case ID.Csc:
              // Poles when Sin(x) == 0
              conditions.add(F.Equal(F.Sin(arg1), F.C0));
              return noWarning;
            case ID.Log:
              if (domain == S.Complexes) {
                // Branch cut (-Infinity, 0] => Im(arg) == 0 && Re(arg) <= 0
                IAST andCondition = F.And(F.Equal(F.Im(arg1), F.C0), F.LessEqual(F.Re(arg1), F.C0));
                IAST orCondition = F.Or(F.Equal(arg1, F.C0), andCondition);
                conditions.add(orCondition);
              } else {
                conditions.add(F.LessEqual(arg1, F.C0));
              }
              return noWarning;
            case ID.Power:
              IExpr base = ast.base();
              IExpr exponent = ast.exponent();
              if (exponent.isInteger()) {
                if (exponent.isNegative()) {
                  conditions.add(F.Equal(base, F.C0));
                }
              } else {
                // Non-integer exponent
                if (domain == S.Complexes) {
                  // Branch cut (-inf, 0]
                  conditions.add(F.And(F.Equal(F.Im(base), F.C0), F.LessEqual(F.Re(base), F.C0)));
                } else {
                  // For Reals x^y (y non-integer) -> x <= 0
                  conditions.add(F.LessEqual(base, F.C0));
                }
              }
              return noWarning;
            case ID.Beta:
              // Beta(x,y) = Gamma(x)Gamma(y)/Gamma(x+y)
              // Discontinuities at x <= 0 integers or y <= 0 integers
              for (IExpr arg : ast) {
                conditions.add(
                    F.And(F.Equal(F.Sin(F.Times(S.Pi, arg)), F.C0), F.LessEqual(F.Re(arg), F.C0)));
              }
              return noWarning;
            case ID.Gamma:
            case ID.LogGamma:
            case ID.Factorial:
              // Gamma is singular at non-positive integers.
              conditions
                  .add(F.And(F.Equal(F.Sin(F.Times(S.Pi, arg1)), F.C0), F.LessEqual(arg1, F.C0)));
              return noWarning;
            case ID.Piecewise:
              // not a list of pieces
              return false;
            default:
              break;
          }
        }
      }
      return false;
    }
  }

  /**
   * The intervals in the domain of a function of <code>x</code>: without the integer points of
   * <code>x^x</code> for negative <code>x</code>, and without families of intervals with an integer
   * parameter.
   *
   * @return a condition for <code>x</code>, or an unevaluated <code>FunctionDomain</code>
   */
  public static IExpr intervalDomain(IExpr function, IExpr x, EvalEngine engine) {
    final IAST call = F.FunctionDomain(function, x);
    IExpr domain = new FunctionDomain(false).evaluate(call, engine);
    if (domain.isNIL()) {
      return call;
    }
    domain = engine.evaluate(domain);
    if (domain.isOr() && !domain.isFree(S.Element, true)) {
      IASTAppendable intervals = F.OrAlloc(domain.argSize());
      for (IExpr part : (IAST) domain) {
        if (!part.makeAST(S.And).exists(condition -> condition.isAST(S.Element))) {
          intervals.append(part);
        }
      }
      if (!intervals.isAST0()) {
        return intervals.oneIdentity1();
      }
    }
    return domain;
  }

  private static final class FunctionDomain extends AbstractFunctionEvaluator {
    /** Write the domain of a periodic function as intervals with an integer parameter. */
    private final boolean families;

    FunctionDomain() {
      this(true);
    }

    FunctionDomain(boolean families) {
      this.families = families;
    }

    private static final class ComplexesDomain {
      IAST variables;

      public ComplexesDomain(IAST variables) {
        this.variables = variables;
      }

      /**
       * Recursively determine the domain of a function over the complexes as a logical expression.
       *
       * @param expr the expression to find the domain for.
       * @param variables the variables in the expression.
       * @param engine the evaluation engine.
       * @return a logical expression representing the domain, or {@link F#NIL} if no constraints
       *         are found.
       */
      private @AllowNIL IExpr complexesDomain(IExpr expr) {
        if (expr.isFree(x -> variables.contains(x), false)) {
          return F.NIL;
        }

        if (expr.isAST()) {
          IAST ast = (IAST) expr;
          IASTAppendable andConditions = F.And();

          // Recurse on arguments
          for (IExpr arg : ast) {
            IExpr argDomain = complexesDomain(arg);
            if (argDomain.isPresent()) {
              andConditions.append(argDomain);
            }
          }

          // Add constraints from the head of the expression
          if (ast.isPower()) {
            IExpr base = ast.arg1();
            IExpr exponent = ast.arg2();
            // base!=0||Re(exponent)>0
            andConditions.append(F.Or(F.Unequal(base, F.C0), F.Greater(F.Re(exponent), F.C0)));
          } else if (ast.isTimes()) {
            Optional<IExpr[]> parts = AlgebraUtil.fractionalParts(ast, false);
            if (parts.isPresent()) {
              IExpr denominator = parts.get()[1];
              if (!denominator.isOne()) {
                andConditions.append(F.Unequal(denominator, F.C0));
              }
            }
          } else {
            int headID = ast.headID();
            if (headID >= 0) {
              int argSize = ast.argSize();
              if (argSize == 1) {
                arg1ComplexesDomain(ast, andConditions, headID);
              }
            }
          }

          if (andConditions.isAST0()) {
            return S.True;
          }
          if (andConditions.isAST1()) {
            return andConditions.arg1();
          }
          return andConditions;
        }

        return F.NIL;
      }

      private void arg1ComplexesDomain(IAST ast, IASTAppendable andConditions, int headID) {
        IExpr z = ast.arg1();
        switch (headID) {

          case ID.Cos:
          case ID.Sin:
            break;
          case ID.Cot:
          case ID.Csc:
            // arg != k * Pi
            andConditions.append(F.NotElement(F.Times(z, F.Power(S.Pi, F.CN1)), S.Integers));
            break;
          case ID.Coth:
          case ID.Csch:
            // -I*z / Pi is not an integer
            andConditions.append(F.NotElement(F.Times(F.CNI, z, F.Power(S.Pi, F.CN1)), S.Integers));
            break;
          case ID.Tan:
          case ID.Sec:
            // arg != (k + 1/2) * Pi
            andConditions
                .append(F.NotElement(F.Plus(F.C1D2, F.Times(z, F.Power(S.Pi, F.CN1))), S.Integers));
            break;
          case ID.Tanh:
            // 1/2+(-I*z)/Pi∉Integers
            andConditions.append(
                F.NotElement(F.Plus(F.C1D2, F.Times(F.CNI, F.Power(F.Pi, F.CN1), z)), F.Integers));
            break;
          case ID.ArcTan:
          case ID.ArcCot:
            andConditions.append(F.Unequal(z, F.CI));
            andConditions.append(F.Unequal(z, F.CNI));
            break;
          case ID.ArcTanh:
          case ID.ArcCoth:
            andConditions.append(F.Unequal(z, F.C1));
            andConditions.append(F.Unequal(z, F.CN1));
            break;
          case ID.Zeta:
            andConditions.append(F.Unequal(z, F.C1));
            break;
          case ID.ArcSec:
          case ID.ArcCsc:
          case ID.ArcCsch:
          case ID.ArcSech:
          case ID.Log:
          case ID.ExpIntegralEi:
          case ID.CosIntegral:
          case ID.CoshIntegral:
            andConditions.append(F.Unequal(z, F.C0));
            break;
          case ID.Gamma:
            // z is not a non-positive integer
            andConditions.append(F.Or(F.Greater(F.Re(z), F.C0), F.NotElement(z, S.Integers)));
            break;
          default:
        }
      }
    }

    private static final class RealsDomain {
      IAST variables;
      EvalEngine engine;

      public RealsDomain(IAST variables, EvalEngine engine) {
        this.variables = variables;
        this.engine = engine;
      }

      /**
       * Recursively determine the domain of a function as a logical expression.
       *
       * @param expr the expression to find the domain for.
       * @param variables the variables in the expression.
       * @param engine the evaluation engine.
       * @return a logical expression representing the domain, or {@link F#NIL} if no constraints
       *         are found.
       */
      private @AllowNIL IExpr realsDomain(IExpr expr) {
        if (isFreeOfVariables(expr)) {
          return F.NIL;
        }

        if (expr.isAST()) {
          IAST ast = (IAST) expr;
          IASTAppendable andConditions = F.And();

          // Recurse on arguments
          for (IExpr arg : ast) {
            IExpr argDomain = realsDomain(arg);
            if (argDomain.isPresent()) {
              andConditions.append(argDomain);
            }
          }

          // Add constraints from the head of the expression
          if (ast.isPower()) {
            IExpr x = ast.arg1();
            IExpr n = ast.arg2();
            boolean evaled = false;
            if (!isFreeOfVariables(n)) {
              // Case f(x)^g(x): 0^0 of x^x is Indeterminate
              if (!isFreeOfVariables(x)) {
                if (variables.argSize() == 1) {
                  IExpr power = powerDomain(x, n, variables.arg1());
                  if (power.isPresent()) {
                    andConditions.append(power);
                    evaled = true;
                  }
                }
              } else if (x.isNegativeResult()) {
                // a power of a negative number
                andConditions.append(F.Element(n, S.Integers));
                evaled = true;
              }
            } else {
              if (n.isIntegerResult()) {
                if (n.isNegativeResult()) {
                  IExpr denominator = x;
                  if (denominator.isAST(S.Gamma, 2)) {
                    // Gamma has no zeros
                    evaled = true;
                  } else if (variables.argSize() == 1 && isFreeOfParameters(denominator)) {
                    IExpr rootsCondition = roots(denominator, variables.arg1(), engine);
                    if (rootsCondition.isPresent()) {
                      andConditions.append(rootsCondition);
                      evaled = true;
                    }
                  } else {
                    // Case f(x)^-n -> requires f(x) != 0
                    andConditions.append(F.Unequal(x, F.C0));
                    evaled = true;
                  }
                }
              } else if (n.isFraction()) {
                // Case f(x)^(p/q)
                IFraction frac = (IFraction) n;
                if (frac.denominator().isEven()) {
                  // requires f(x) >= 0, and f(x) > 0 for a negative exponent
                  andConditions.append(frac.isNegative() ? F.Greater(x, F.C0)
                      : F.GreaterEqual(x, F.C0));
                  evaled = true;
                }
              } else if (n.isNumericFunction(true) || n.isNegativeResult()) {

                // Case f(x)^y, y is non-integer constant -> requires f(x) >= 0, and f(x) > 0 for a
                // negative y
                andConditions.append(n.isNegativeResult() ? F.Greater(x, F.C0)
                    : F.GreaterEqual(x, F.C0));
                evaled = true;
              }
            }
            if (!evaled) {
              // (n∈Integers&&x!=0)||(n∈Integers&&n>=1)||(x>=0&&n>0)||x>0
              andConditions.append(F.Or(F.And(F.Element(n, F.Integers), F.Unequal(x, F.C0)),
                  F.And(F.Element(n, F.Integers), F.GreaterEqual(n, F.C1)),
                  F.And(F.GreaterEqual(x, F.C0), F.Greater(n, F.C0)), F.Greater(x, F.C0)));
            }
          } else {
            int headID = ast.headID();
            if (headID >= 0) {
              int argSize = ast.argSize();
              if (argSize == 1) {
                arg1RealsDomain(ast, andConditions, headID);
              } else if (argSize == 2) {
                arg2RealsDomain(ast, andConditions, headID);
              }
            }
          }

          if (andConditions.isAST0()) {
            return S.True;
          }
          if (andConditions.isAST1()) {
            return andConditions.arg1();
          }
          return andConditions;
        }

        return F.NIL;
      }

      /**
       * The domain of <code>base^n</code>, if both depend on <code>x</code>: where the base is
       * positive, or <code>0</code> with a positive exponent, and the points with an integer
       * exponent elsewhere. For <code>x^x</code> it is
       * <code>(x&#8712;Integers&amp;&amp;x&lt;=-1)||x&gt;0</code>.
       *
       * @return {@link F#NIL} if a condition isn't solved by intervals of <code>x</code>
       */
      private @AllowNIL IExpr powerDomain(IExpr base, IExpr n, IExpr x) {
        final IAST positiveBase = intervals(F.Greater(base, F.C0), x);
        final IAST zeroBase = intervals(F.Equal(base, F.C0), x);
        final IAST positiveExponent = intervals(F.Greater(n, F.C0), x);
        final IAST largeExponent = intervals(F.GreaterEqual(n, F.C1), x);
        if (positiveBase.isNIL() || zeroBase.isNIL() || positiveExponent.isNIL()
            || largeExponent.isNIL()) {
          return F.NIL;
        }
        final IAST reals = IntervalDataSym.reals();
        final IAST always = IntervalDataSym.union(positiveBase,
            IntervalDataSym.intersection(zeroBase, positiveExponent, engine), engine);
        final IAST outside = IntervalDataSym.intervalDataComplement(reals, always, engine);
        final IAST smallExponent =
            IntervalDataSym.intervalDataComplement(reals, largeExponent, engine);
        if (outside.isNIL() || smallExponent.isNIL()) {
          return F.NIL;
        }
        final IAST excluded = IntervalDataSym.intersection(zeroBase, smallExponent, engine);
        final IAST notExcluded = IntervalDataSym.intervalDataComplement(reals, excluded, engine);
        if (notExcluded.isNIL()) {
          return F.NIL;
        }
        IAST integerPart = IntervalDataSym.intersection(outside, notExcluded, engine);
        final boolean everywhere = integerPart.equals(outside);
        if (n.equals(x)) {
          integerPart = withIntegerBounds(integerPart);
        }
        final IExpr alwaysCondition =
            always.isAST0() ? S.False : IntervalDataSym.intervalToOr(always, x);
        if (integerPart.isNIL() || alwaysCondition.isNIL()) {
          return F.NIL;
        }
        if (integerPart.isAST0()) {
          return alwaysCondition;
        }
        final IExpr integerExponent = F.Element(n, S.Integers);
        return F.Or(everywhere ? integerExponent
            : F.And(integerExponent, IntervalDataSym.intervalToOr(integerPart, x)),
            alwaysCondition);
      }

      /** The intervals between the first and the last integer in each of the intervals. */
      private @AllowNIL IAST withIntegerBounds(IAST intervals) {
        IASTAppendable result = F.IntervalDataAlloc(intervals.argSize());
        for (IExpr interval : intervals) {
          final IAST list = (IAST) interval;
          IExpr low = list.arg1();
          IExpr high = list.arg4();
          IExpr lowType = list.arg2();
          IExpr highType = list.arg3();
          if (!low.isNegativeInfinity()) {
            low = engine.evaluate(lowType == S.Less ? F.Plus(F.Floor(low), F.C1) : F.Ceiling(low));
            lowType = S.LessEqual;
          }
          if (!high.isInfinity()) {
            high = engine
                .evaluate(highType == S.Less ? F.Plus(F.Ceiling(high), F.CN1) : F.Floor(high));
            highType = S.LessEqual;
          }
          final IExpr nonEmpty = engine.evaluate(F.LessEqual(low, high));
          if (nonEmpty.isTrue()) {
            result.append(F.List(low, lowType, highType, high));
          } else if (!nonEmpty.isFalse()) {
            return F.NIL;
          }
        }
        return result;
      }

      /** The solutions of a relation of <code>x</code> as intervals with constant bounds. */
      private @AllowNIL IAST intervals(IExpr relation, IExpr x) {
        IExpr condition = engine.evaluate(relation);
        for (int i = 0; i < 2; i++) {
          if (condition.isTrue()) {
            return IntervalDataSym.reals();
          }
          if (condition.isFalse()) {
            return IntervalDataSym.emptySet();
          }
          final IExpr data = i == 0 && condition.isEqual() ? F.NIL
              : IntervalDataSym.toIntervalData(condition, x, engine, false);
          final IExpr interval = data.isPresent() ? engine.evaluate(data) : F.NIL;
          if (interval.isIntervalData() && interval.isFree(x, true)) {
            return (IAST) interval;
          }
          if (i == 0) {
            condition = reducedCondition(condition, x, false);
            if (condition.isNIL()) {
              return F.NIL;
            }
          }
        }
        return F.NIL;
      }

      /**
       * Is <code>expr</code> free of all {@link #variables}? <code>expr.isFree(variables)</code>
       * would look for the list itself.
       */
      private boolean isFreeOfVariables(IExpr expr) {
        return expr.isFree(x -> variables.contains(x), false);
      }

      /** Whether the {@link #variables} are the only variables of <code>expr</code>. */
      private boolean isFreeOfParameters(IExpr expr) {
        return expr.isFree(x -> x.isVariable() && !variables.contains(x), false);
      }

      private void arg1RealsDomain(IAST ast, IASTAppendable andConditions, int headID) {
        IExpr x = ast.arg1();
        IAST ineq;
        switch (headID) {
          case ID.ArcCot:
          case ID.ArcTan:
          case ID.ArcSinh:
          case ID.Cos:
          case ID.Cosh:
          case ID.Sin:
          case ID.Sinh:
          case ID.Sech:
          case ID.Tanh:
            break;
          case ID.ArcCos:
          case ID.ArcSin:
            // ineq = F.LessEqual(F.CN1, x, F.C1);
            ineq = F.And(F.GreaterEqual(x, F.CN1), F.LessEqual(x, F.C1));
            andConditions.append(reduceRelation(ineq).orElse(ineq));
            break;
          case ID.ArcCsc:
          case ID.ArcSec:
            ineq = F.Or(F.LessEqual(x, F.CN1), F.GreaterEqual(x, F.C1));
            andConditions.append(reduceRelation(ineq).orElse(ineq));
            break;
          case ID.ArcCosh:
            ineq = F.GreaterEqual(x, F.C1);
            andConditions.append(reduceRelation(ineq).orElse(ineq));
            break;
          case ID.ArcCoth:
            ineq = F.Or(F.Less(x, F.CN1), F.Greater(x, F.C1));
            andConditions.append(reduceRelation(ineq).orElse(ineq));
            break;
          case ID.ArcCsch:
            ineq = F.Or(F.Less(x, F.C0), F.Greater(x, F.C0));
            andConditions.append(reduceRelation(ineq).orElse(ineq));
            break;
          case ID.ArcSech:
            ineq = F.And(F.Greater(x, F.C0), F.LessEqual(x, F.C1));
            andConditions.append(reduceRelation(ineq).orElse(ineq));
            break;
          case ID.ArcTanh:
            ineq = F.And(F.Greater(x, F.CN1), F.Less(x, F.C1));
            andConditions.append(reduceRelation(ineq).orElse(ineq));
            break;
          case ID.Cot:
            // x != k * Pi
            andConditions.append(F.NotElement(F.Times(x, F.Power(S.Pi, F.CN1)), S.Integers));
            break;
          case ID.Coth:
          case ID.Csch:
            // x != 0
            ineq = F.Or(F.Greater(x, F.C0), F.Less(x, F.C0));
            andConditions.append(reduceRelation(ineq).orElse(ineq));
            break;
          case ID.Csc:
            // x != k * Pi
            andConditions.append(F.NotElement(F.Times(x, F.Power(S.Pi, F.CN1)), S.Integers));
            break;
          case ID.Gamma:
            // x>0||x∉Integers
            andConditions.append(F.Or(F.Greater(x, F.C0), F.NotElement(x, F.Integers)));
            break;
          case ID.Log:
          case ID.LogGamma:
          case ID.CosIntegral:
          case ID.CoshIntegral:
            appendRelation(andConditions, F.Greater(x, F.C0));
            break;
          case ID.Factorial:
          case ID.HarmonicNumber:
          case ID.PolyGamma:
            // no pole at a negative integer
            andConditions.append(F.Or(F.GreaterEqual(x, headID == ID.PolyGamma ? F.C1 : F.C0),
                F.NotElement(x, F.Integers)));
            break;
          case ID.Zeta:
            appendRelation(andConditions, F.Or(F.Less(x, F.C1), F.Greater(x, F.C1)));
            break;
          case ID.ExpIntegralEi:
            appendRelation(andConditions, F.Or(F.Less(x, F.C0), F.Greater(x, F.C0)));
            break;
          case ID.LogIntegral:
            appendRelation(andConditions,
                F.Or(F.And(F.GreaterEqual(x, F.C0), F.Less(x, F.C1)), F.Greater(x, F.C1)));
            break;
          case ID.EllipticK:
            appendRelation(andConditions, F.Less(x, F.C1));
            break;
          case ID.EllipticE:
            appendRelation(andConditions, F.LessEqual(x, F.C1));
            break;
          case ID.ProductLog:
            appendRelation(andConditions, F.GreaterEqual(x, F.Negate(F.Exp(F.CN1))));
            break;
          case ID.InverseErf:
            appendRelation(andConditions, F.And(F.Greater(x, F.CN1), F.Less(x, F.C1)));
            break;
          case ID.InverseErfc:
            appendRelation(andConditions, F.And(F.Greater(x, F.C0), F.Less(x, F.C2)));
            break;
          case ID.InverseHaversine:
            appendRelation(andConditions, F.And(F.GreaterEqual(x, F.C0), F.LessEqual(x, F.C1)));
            break;
          case ID.Sec:
            // x != (k + 1/2) * Pi
            andConditions
                .append(F.NotElement(F.Plus(F.C1D2, F.Times(x, F.Power(S.Pi, F.CN1))), S.Integers));
            break;
          case ID.Tan:
            // x != (k + 1/2) * Pi
            andConditions
                .append(F.NotElement(F.Plus(F.C1D2, F.Times(x, F.Power(S.Pi, F.CN1))), S.Integers));
            break;
          default:
            break;
        }
      }

      /** The domain of a function of an index and a variable. */
      private void arg2RealsDomain(IAST ast, IASTAppendable andConditions, int headID) {
        final IExpr n = ast.arg1();
        final IExpr x = ast.arg2();
        if (headID == ID.Surd) {
          if (x.isInteger() && ((IInteger) x).isEven()) {
            appendRelation(andConditions, F.GreaterEqual(n, F.C0));
          }
          return;
        }
        if (!isFreeOfVariables(n)) {
          return;
        }
        switch (headID) {
          case ID.BesselK:
          case ID.BesselY:
          case ID.ExpIntegralE:
            appendRelation(andConditions, F.Greater(x, F.C0));
            break;
          case ID.BesselI:
          case ID.BesselJ:
            if (n.isNumericFunction(true) && !n.isInteger()) {
              appendRelation(andConditions,
                  n.isNegativeResult() ? F.Greater(x, F.C0) : F.GreaterEqual(x, F.C0));
            }
            break;
          case ID.PolyGamma:
            if (n.isInteger() && !n.isNegative()) {
              andConditions.append(F.Or(F.Greater(x, F.C0), F.NotElement(x, F.Integers)));
            }
            break;
          case ID.PolyLog:
            if (n.isReal() && n.greater(F.C1).isTrue()) {
              appendRelation(andConditions, F.LessEqual(x, F.C1));
            }
            break;
          default:
            break;
        }
      }

      private void appendRelation(IASTAppendable andConditions, IAST relation) {
        andConditions.append(reduceRelation(relation).orElse(relation));
      }

      private @AllowNIL IExpr reduceRelation(IAST inequation) {
        VariablesSet vset = new VariablesSet(inequation);
        IAST reduceVariables = vset.reduceVariables(variables);
        if (reduceVariables.argSize() == 1) {
          final IExpr variable = reduceVariables.arg1();
          IExpr intervalData = IntervalDataSym.toIntervalData(inequation, variable, engine, false);
          if (intervalData.isPresent()) {
            IExpr interval = engine.evaluate(intervalData);
            if (interval.isIntervalData() && interval.argSize() > 0) {
              IExpr intervalToOr = IntervalDataSym.intervalToOr((IAST) interval, variable);
              if (intervalToOr.isPresent()) {
                return intervalToOr;
              }
            }
          }
        }
        return F.NIL;
      }

    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr function = ast.arg1();
      // IExpr vars = ast.arg2();

      final IAST variables =
          Validate.checkIsVariableOrVariableList(ast, 2, S.FunctionDomain, engine);
      if (variables.isNIL()) {
        return F.NIL;
      }
      //
      // if (!vars.isList()) {
      // if (!vars.isVariable()) {
      // return F.NIL;
      // }
      // variables = vars.makeList();
      // } else {
      // variables = (IAST) vars;
      // }

      IBuiltInSymbol domain = S.Reals;
      try {
        if (ast.isAST3()) {
          if (ast.arg3() == S.Complexes) {
            domain = S.Complexes;
          } else if (ast.arg3() == S.Reals) {
            domain = S.Reals;
          } else {
            // Domain specification `1` should be Reals or Complexes.
            return Errors.printMessage(S.FunctionDomain, "bdom", F.list(ast.arg3()), engine);
          }
        }
        VariablesSet vset = new VariablesSet(variables);
        if (vset.isEmpty()) {
          return S.True;
        }
        if (domain == S.Reals && hasNonRealConstant(function, variables, engine)) {
          // the function has no real values
          return S.False;
        }
        if (function.isFree(v -> variables.contains(v), false)) {
          // constant w.r.t. the variables -> defined everywhere
          return S.True;
        }
        if (domain == S.Reals && variables.exists(v -> !v.isSymbol())) {
          // a variable like x(1) is replaced by a symbol
          IASTAppendable symbols = F.ListAlloc(variables.argSize());
          IExpr newFunction = function;
          for (int i = 1; i < variables.size(); i++) {
            IExpr symbol = F.Dummy("x");
            symbols.append(symbol);
            newFunction = F.subst(newFunction, variables.get(i), symbol);
          }
          IExpr result = engine.evaluate(F.FunctionDomain(newFunction, symbols, S.Reals));
          if (!result.isFree(S.FunctionDomain, true)) {
            return F.NIL;
          }
          for (int i = 1; i < variables.size(); i++) {
            result = F.subst(result, symbols.get(i), variables.get(i));
          }
          return result;
        }
        // parameters are real numbers
        final VariablesSet parameters = new VariablesSet(function);
        final boolean hasParameters = parameters.getVarList().exists(v -> !variables.contains(v));
        if (hasParameters) {
          vset.addVarList(function);
        }

        if (domain != null && function.isNumericFunction(vset)) {
          IExpr result = F.NIL;
          if (domain == S.Complexes) {
            ComplexesDomain cd = new ComplexesDomain(variables);
            result = cd.complexesDomain(function);
            if (result.isPresent()) {
              return withoutDuplicates(engine.evaluate(result));
            }
          } else {
            RealsDomain rd = new RealsDomain(variables, engine);
            result = rd.realsDomain(function);
            if (result.isPresent()) {
              result = engine.evaluate(result);
              if (variables.argSize() == 1
                  && result.isFree(x -> x.isVariable() && x != S.Integers
                      && !variables.contains(x), false)) {
                IExpr intervals = IntervalDataSym.normalizeExpr(result.makeAST(S.And),
                    variables.arg1(), engine);
                if (intervals.isNIL()) {
                  intervals = reducedCondition(result, variables.arg1(), families);
                }
                if (intervals.isNIL()) {
                  intervals = withoutImpliedConditions(result, variables.arg1(), engine);
                }
                result = intervals.orElse(result);
              }
              return chainBoundedIntervals(result);
            }
          }

        }

      } catch (ArgumentTypeStopException atse) {
        if (Config.SHOW_STACKTRACE) {
          atse.printStackTrace();
        }
        // Unable to find the domain with the available methods.
        return Errors.printMessage(S.FunctionDomain, "nmet", F.CEmptyList, engine);
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    /**
     * The intervals of a condition such as <code>x-Sqrt(x)&gt;=0</code>, which needs its zeros:
     * <code>x==0||x&gt;=1</code>.
     *
     * @param families accept intervals with an integer parameter
     * @return {@link F#NIL} if the condition isn't reduced to finitely many relations of
     *         <code>x</code> with constants
     */
    private static @AllowNIL IExpr reducedCondition(IExpr condition, IExpr x,
        boolean families) {
      if (condition.isTrue() || condition.isFalse() || !condition.isFree(S.Element, true)) {
        return F.NIL;
      }
      IExpr reduced =
          TimeLimits.evaluateOrNil(F.Reduce(condition, x, S.Reals), REAL_ROOTS_MILLIS);
      return reduced.isPresent() && isRelationsWithConstants(reduced, x, families) ? reduced
          : F.NIL;
    }

    /**
     * Simplify a conjunction of intervals and of conditions with integer points. A part
     * <code>n&#8712;Integers&amp;&amp;c</code> is dropped if <code>c</code> doesn't hold in the
     * intervals, a condition which holds everywhere in them is dropped, and so are the intervals if
     * they contain all parts of the condition: <code>x&gt;0&amp;&amp;((x&#8712;Integers&amp;&amp;
     * x&lt;=-1)||x&gt;0)</code> is <code>x&gt;0</code>.
     *
     * @return {@link F#NIL} if there is nothing to simplify
     */
    private static @AllowNIL IExpr withoutImpliedConditions(IExpr condition, IExpr x,
        EvalEngine engine) {
      if (!condition.isAnd() || condition.isFree(S.Element, true)) {
        return F.NIL;
      }
      final IAST and = (IAST) condition;
      final IASTAppendable plain = F.AndAlloc(and.argSize());
      final IASTAppendable others = F.AndAlloc(and.argSize());
      and.forEach(arg -> (arg.isFree(S.Element, true) ? plain : others).append(arg));
      if (plain.isAST0() || !others.forAll(arg -> arg.isOr())) {
        return F.NIL;
      }
      final IAST window = IntervalDataSym.toIntervalData(plain, x, engine, false);
      if (!window.isPresent() || !window.isIntervalData()) {
        return F.NIL;
      }
      boolean inside = true;
      final IASTAppendable result = F.AndAlloc(and.argSize());
      for (IExpr other : others) {
        final IASTAppendable parts = F.OrAlloc(other.argSize());
        boolean implied = false;
        for (IExpr part : (IAST) other) {
          final IASTAppendable bounds = F.AndAlloc(2);
          part.makeAST(S.And).forEach(c -> {
            if (c.isFree(S.Element, true)) {
              bounds.append(c);
            }
          });
          final IAST set = bounds.isAST0() ? IntervalDataSym.reals()
              : IntervalDataSym.toIntervalData(bounds, x, engine, false);
          if (!set.isPresent() || !set.isIntervalData()) {
            return F.NIL;
          }
          final IAST common = IntervalDataSym.intersection(set, window, engine);
          if (common.isAST0()) {
            continue;
          }
          if (common.equals(window) && part.isFree(S.Element, true)) {
            implied = true;
            break;
          }
          inside = inside && common.equals(set);
          parts.append(part);
        }
        if (!implied) {
          result.append(parts.isAST0() ? S.False : parts.oneIdentity1());
        }
      }
      if (!inside || result.isAST0()) {
        result.append(IntervalDataSym.intervalToOr(window, x));
      }
      return engine.evaluate(result.oneIdentity1());
    }

    private static boolean isRelationsWithConstants(IExpr expr, IExpr x, boolean families) {
      if (expr.isTrue() || expr.isFalse()
          || (families && expr.isAST(S.Element, 3) && expr.first().isAST(S.C, 2)
              && expr.second() == S.Integers)) {
        return true;
      }
      if (expr.isAnd() || expr.isOr()) {
        return ((IAST) expr).forAll(arg -> isRelationsWithConstants(arg, x, families));
      }
      return (expr.isRelational() || expr.isEqual() || expr.isAST(S.Unequal))
          && ((IAST) expr).forAll(arg -> arg.equals(x) || arg.isFree(x))
          && (families || expr.isFree(arg -> arg.isAST(S.C, 2), false));
    }

    /** A conjunction with each of its conditions only once. */
    private static IExpr withoutDuplicates(IExpr conditions) {
      if (!conditions.isAnd()) {
        return conditions;
      }
      Set<IExpr> distinct = new LinkedHashSet<IExpr>();
      ((IAST) conditions).forEach(distinct::add);
      if (distinct.size() == conditions.argSize()) {
        return conditions;
      }
      IASTAppendable result = F.ast(S.And, distinct.size());
      distinct.forEach(result::append);
      return result.oneIdentity0();
    }

    /**
     * Whether <code>expr</code> contains a constant which isn't a real number, like
     * <code>Sqrt(-2)</code> in <code>x+Sqrt(-2)</code>.
     */
    private static boolean hasNonRealConstant(IExpr expr, IAST variables, EvalEngine engine) {
      if (expr.isIndeterminate() || expr.isDirectedInfinity()) {
        return true;
      }
      if (expr.isComplex() || expr.isComplexNumeric()) {
        return true;
      }
      if (!expr.isAST() || expr.isList()) {
        return false;
      }
      if (expr.isNumericFunction(true)) {
        IExpr value = engine.evalQuiet(F.N(expr));
        return value.isComplexNumeric() && Math.abs(value.im().evalf()) > 1.0e-10
            || value.isDirectedInfinity() || value.isIndeterminate();
      }
      return ((IAST) expr).exists(x -> hasNonRealConstant(x, variables, engine));
    }

    /**
     * The condition <code>denominator != 0</code> from the real solutions of
     * <code>denominator == 0</code>, for an equation without a polynomial in <code>x</code>.
     */
    private static @AllowNIL IExpr realRoots(IExpr denominator, IExpr x, EvalEngine engine) {
      IExpr reduced = TimeLimits.evaluateOrNil(
          F.Reduce(F.Equal(denominator, F.C0), x, S.Reals), REAL_ROOTS_MILLIS);
      if (reduced.isFalse()) {
        return S.True;
      }
      if (reduced.isNIL()) {
        return F.NIL;
      }
      IASTAppendable condition = F.And();
      for (IExpr root : reduced.makeAST(S.Or)) {
        if (!root.isAST(S.Equal, 3) || !root.first().equals(x) || !root.second().isFree(x)) {
          return F.NIL;
        }
        condition.append(
            F.Or(F.Less(x, root.second()), F.Greater(x, root.second())));
      }
      return condition.oneIdentity0();
    }

    private static final int REAL_ROOTS_MILLIS = 5000;

    private static IExpr roots(IExpr denominator, IExpr x, EvalEngine engine)
        throws ArgumentTypeStopException {
      if (!denominator.isPolynomial(x)) {
        IExpr condition = realRoots(denominator, x, engine);
        if (condition.isPresent()) {
          return condition;
        }
      }
      IExpr roots = RootsFunctions.roots(denominator, false, x.makeList(), engine);
      if (roots.isNonEmptyList()) {
        IAST list = (IAST) roots;
        IASTAppendable condition = F.ast(S.And, list.argSize());
        for (int i = 1; i < list.size(); i++) {
          IExpr arg = list.get(i);
          if (arg.isRealResult()) {
            // x<7||x>7
            condition.append(F.Or(F.Less(x, arg), F.Greater(x, arg)));
          }
        }
        if (condition.size() > 1) {
          if (condition.argSize() == 1) {
            return condition.arg1();
          }
          return condition;
        }
        return S.True;
      }

      throw new ArgumentTypeStopException("Roots failed");
    }

    /**
     * Rewrite each two-condition bounded interval {@code x>a && x<b} (and its closed / mixed
     * variants) into the chained inequality {@code a<x<b}. Recurses into the arguments of a
     * top-level {@code Or}; {@code And}s with more than two conditions (e.g. a {@code NotElement}
     * constraint combined with bounds) are left untouched.
     *
     * @param expr the (already normalized) domain expression
     * @return {@code expr} with bounded pairs chained
     */
    private static IExpr chainBoundedIntervals(IExpr expr) {
      // Use isAST(S.Or) rather than isOr(): normalizeExpr can hand back a single-argument
      // Or(And(...)) (which isOr() rejects) that would otherwise flatten back to And-form.
      if (expr.isAST(S.Or)) {
        IAST or = (IAST) expr;
        IASTMutable result = or.copy();
        boolean changed = false;
        for (int i = 1; i < or.size(); i++) {
          IExpr chained = chainBoundedAnd(or.get(i));
          if (chained.isPresent()) {
            result.set(i, chained);
            changed = true;
          }
        }
        return changed ? result : expr;
      }
      return chainBoundedAnd(expr).orElse(expr);
    }

    /**
     * If {@code expr} is a two-argument {@code And} of a lower and an upper bound on the same
     * variable, return the equivalent chained inequality; otherwise {@link F#NIL}.
     */
    private static @AllowNIL IExpr chainBoundedAnd(IExpr expr) {
      if (!expr.isAnd() || expr.size() != 3) {
        return F.NIL;
      }
      IAST and = (IAST) expr;
      // And is Orderless, so the lower/upper condition may appear in either position.
      IExpr chained = chainBoundedPair(and.arg1(), and.arg2());
      if (chained.isNIL()) {
        chained = chainBoundedPair(and.arg2(), and.arg1());
      }
      return chained;
    }

    /**
     * Combine a lower bound ({@code Greater}/{@code GreaterEqual(x, a)}) and an upper bound
     * ({@code Less}/{@code LessEqual(x, b)}) on the same symbol {@code x} into the chained form
     * {@code a<x<b} (homogeneous) or an {@code Inequality[...]} (mixed open/closed). Returns
     * {@link F#NIL} when the pair is not a valid lower/upper bound on a single variable.
     */
    private static @AllowNIL IExpr chainBoundedPair(IExpr lower, IExpr upper) {
      if (!lower.isAST2() || !upper.isAST2()) {
        return F.NIL;
      }
      boolean lowerStrict;
      if (lower.head() == S.Greater) {
        lowerStrict = true;
      } else if (lower.head() == S.GreaterEqual) {
        lowerStrict = false;
      } else {
        return F.NIL;
      }
      boolean upperStrict;
      if (upper.head() == S.Less) {
        upperStrict = true;
      } else if (upper.head() == S.LessEqual) {
        upperStrict = false;
      } else {
        return F.NIL;
      }
      IExpr variable = lower.first();
      if (!variable.isSymbol() || !variable.equals(upper.first())) {
        return F.NIL;
      }
      IExpr lo = lower.second();
      IExpr hi = upper.second();
      if (!lo.isFree(variable) || !hi.isFree(variable)) {
        return F.NIL;
      }
      if (lowerStrict == upperStrict) {
        return lowerStrict ? F.Less(lo, variable, hi) : F.LessEqual(lo, variable, hi);
      }
      return F.Inequality(lo, lowerStrict ? S.Less : S.LessEqual, variable,
          upperStrict ? S.Less : S.LessEqual, hi);
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }


  }


  private static final class FunctionPeriod extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr function = ast.arg1();
      IExpr arg2 = ast.arg2();
      // TODO implement different domains
      // ISymbol domain = S.Reals;
      // if (ast.argSize() >= 3) {
      // if (!domain.equals(ast.arg3())) {
      //
      // }
      // }
      IAST variables = arg2.makeList();
      if (variables.argSize() != 1 || !variables.arg1().isSymbol()) {
        return F.NIL;
      }
      return Util.periodicity(function, (ISymbol) variables.arg1());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.EXPERIMENTAL;
    }

  }


  private static class FunctionSingularities extends AbstractFunctionEvaluator {

    public FunctionSingularities() {}

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr result = singularities(ast, engine);
      // the singularities as solved relations, x==2 instead of -4+2*x==0
      return result.isPresent() ? SolveUtils.tidyRelations(result) : result;
    }

    @AllowNIL
    private IExpr singularities(IAST ast, EvalEngine engine) {
      IExpr function = ast.arg1();
      IExpr vars = ast.arg2();
      IExpr domain = S.Reals; // Default domain

      if (ast.isAST3()) {
        domain = ast.arg3();
      }

      IAST variables;
      if (vars.isList()) {
        variables = (IAST) vars;
      } else if (vars.isSymbol()) {
        variables = F.List(vars);
      } else {
        return F.NIL;
      }

      Set<IExpr> singularities = new LinkedHashSet<>();
      collectSingularities(function, variables, singularities, domain);

      if (singularities.isEmpty()) {
        return S.False;
      }

      if (singularities.size() == 1) {
        return singularities.iterator().next();
      }

      IASTAppendable or = F.Or();
      or.appendAll(singularities);
      return or;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    /**
     * Recursively collects singularity conditions.
     *
     * @param expr The expression to analyze.
     * @param variables The variables of interest.
     * @param conditions The set to populate with conditions (e.g., x == 0).
     */
    private void collectSingularities(IExpr expr, IAST variables, Set<IExpr> conditions,
        IExpr domain) {
      // Check if expression depends on any variable
      if (expr.isFree(x -> variables.contains(x), false)) {
        return;
      }

      if (expr.isAST()) {
        IAST ast = (IAST) expr;
        ISymbol head = ast.topHead();

        // Recurse check arguments first
        for (IExpr arg : ast) {
          collectSingularities(arg, variables, conditions, domain);
        }

        if (domain == S.Complexes) {
          if (ast.isAST(S.Surd, 3)) {
            // the real root is no analytic function of a complex argument anywhere
            conditions.add(S.True);
            return;
          }
          if (ast.isPower()) {
            // Base^Exponent
            IExpr base = ast.base();
            IExpr exponent = ast.exponent();
            if (exponent.isInteger()) {
              if (exponent.isNegative()) {
                // Pole at base == 0
                conditions.add(F.Equal(base, F.C0));
              }
            } else {
              // Branch point at base == 0
              conditions.add(F.Equal(base, F.C0));
              // Branch cut (-inf, 0] => Im(base) == 0 && Re(base) <= 0
              conditions.add(F.And(F.Equal(F.Im(base), F.C0), F.LessEqual(F.Re(base), F.C0)));
            }
          }
          if (ast.argSize() == 1) {
            if (head == S.Log) {
              // Branch point at arg == 0
              conditions.add(F.Equal(ast.arg1(), F.C0));
              // Branch cut (-inf, 0] => Im(arg) == 0 && Re(arg) <= 0
              conditions
                  // CPD-OFF branch points and cuts per function
                  .add(F.And(F.Equal(F.Im(ast.arg1()), F.C0), F.LessEqual(F.Re(ast.arg1()), F.C0)));
            } else if (head == S.Tan || head == S.Sec) {
              // Poles when Cos(x) == 0
              conditions.add(F.Equal(F.Cos(ast.arg1()), F.C0));
            } else if (head == S.Cot || head == S.Csc) {
              // Poles when Sin(x) == 0
              conditions.add(F.Equal(F.Sin(ast.arg1()), F.C0));
            } else if (head == S.ArcSin || head == S.ArcCos || head == S.ArcTanh) {
            // CPD-ON
              // Branch points at z == 1, z == -1
              // CPD-OFF branch points and cuts per function
              IExpr z = ast.arg1();
              conditions.add(F.Equal(F.Subtract(F.C1, z), F.C0));
              conditions.add(F.Equal(F.Plus(F.C1, z), F.C0));
              // Branch cuts: (-inf, -1] U [1, inf)
              conditions.add(F.And(F.Equal(F.Im(z), F.C0), F.LessEqual(F.Re(z), F.CN1)));
              // CPD-ON
              conditions.add(F.And(F.Equal(F.Im(z), F.C0), F.GreaterEqual(F.Re(z), F.C1)));
            } else if (head == S.ArcTan) {
              // Branch points at z == I, z == -I
              IExpr z = ast.arg1();
              conditions.add(F.Equal(F.Plus(F.CI, z), F.C0));
              conditions.add(F.Equal(F.Subtract(F.CI, z), F.C0)); // -I + z == 0
              // Branch cuts: [I, I*inf) U (-I*inf, -I]
              conditions.add(F.And(F.Equal(F.Re(z), F.C0), F.GreaterEqual(F.Im(z), F.C1)));
              conditions.add(F.And(F.Equal(F.Re(z), F.C0), F.LessEqual(F.Im(z), F.CN1)));
            } else if (head == S.ArcCot) {
              // Branch points at z == I, z == -I
              // CPD-OFF branch points and cuts per function
              IExpr z = ast.arg1();
              conditions.add(F.Equal(F.Plus(F.CI, z), F.C0));
              conditions.add(F.Equal(F.Subtract(F.CI, z), F.C0));
              // Branch cut: [-I, I]
              conditions.add(F.And(F.Equal(F.Re(z), F.C0), F.GreaterEqual(F.Im(z), F.CN1),
                  F.LessEqual(F.Im(z), F.C1)));
            } else if (head == S.ArcSec || head == S.ArcCsc) {
            // CPD-ON
              // Branch points z == +/- 1 and z == 0
              IExpr z = ast.arg1();
              // CPD-OFF branch points and cuts per function
              conditions.add(F.Equal(z, F.C0));
              conditions.add(F.Equal(F.Subtract(F.C1, z), F.C0));
              conditions.add(F.Equal(F.Plus(F.C1, z), F.C0));
              // Branch cut: [-1, 1]
              conditions.add(F.And(F.Equal(F.Im(z), F.C0), F.GreaterEqual(F.Re(z), F.CN1),
                  F.LessEqual(F.Re(z), F.C1)));
            } else if (head == S.ArcCosh) {
            // CPD-ON
              // Branch points z == 1, z == -1
              // CPD-OFF branch points and cuts per function
              IExpr z = ast.arg1();
              conditions.add(F.Equal(F.Subtract(F.C1, z), F.C0));
              conditions.add(F.Equal(F.Plus(F.C1, z), F.C0));
              // Branch cut: (-inf, 1]
              conditions.add(F.And(F.Equal(F.Im(z), F.C0), F.LessEqual(F.Re(z), F.C1)));
              // CPD-ON
            } else if (head == S.ArcCoth) {
              // Branch points z == 1, z == -1
              // CPD-OFF branch points and cuts per function
              IExpr z = ast.arg1();
              conditions.add(F.Equal(F.Subtract(F.C1, z), F.C0));
              conditions.add(F.Equal(F.Plus(F.C1, z), F.C0));
              // Branch cut: [-1, 1]
              conditions.add(F.And(F.Equal(F.Im(z), F.C0), F.GreaterEqual(F.Re(z), F.CN1),
                  F.LessEqual(F.Re(z), F.C1)));
            } else if (head == S.ArcSech) {
            // CPD-ON
              // ArcSech(z) = ArcCosh(1/z).
              IExpr z = ast.arg1();
              // CPD-OFF branch points and cuts per function
              conditions.add(F.Equal(z, F.C0));
              conditions.add(F.Equal(F.Subtract(F.C1, z), F.C0));
              conditions.add(F.Equal(F.Plus(F.C1, z), F.C0));
              // Cuts: (-inf, 0] U [1, inf)
              conditions.add(F.And(F.Equal(F.Im(z), F.C0), F.LessEqual(F.Re(z), F.C0)));
              // CPD-ON
              conditions.add(F.And(F.Equal(F.Im(z), F.C0), F.GreaterEqual(F.Re(z), F.C1)));
            } else if (head == S.ArcCsch) {
              // ArcCsch(z) = ArcSinh(1/z).
              IExpr z = ast.arg1();
              // CPD-OFF branch points and cuts per function
              conditions.add(F.Equal(z, F.C0));
              conditions.add(F.Equal(F.Plus(F.CI, z), F.C0));
              conditions.add(F.Equal(F.Subtract(F.CI, z), F.C0));
              // Cut: [-I, I]
              conditions.add(F.And(F.Equal(F.Re(z), F.C0), F.GreaterEqual(F.Im(z), F.CN1),
                  F.LessEqual(F.Im(z), F.C1)));
            }
            // CPD-ON
          }
        } else {
          // Logic for Reals (simplified)
          if (ast.isPower()) {
            // the real root Surd(u, n) is zero where its radicand is
            IExpr base = ast.base().isAST(S.Surd, 3) ? ast.base().first() : ast.base();
            IExpr exponent = ast.exponent();
            if (exponent.isNegative()) {
              conditions.add(F.Equal(base, F.C0));
            } else if (!exponent.isInteger()) {
              conditions.add(F.Equal(base, F.C0));
            }
          } else if (ast.isAST(S.Surd, 3)) {
            // the real root has an infinite derivative where its radicand is zero, as u^(1/n) has
            conditions.add(F.Equal(ast.first(), F.C0));
          }

          if (ast.argSize() == 1) {
            if (head == S.Log) {
              // CPD-OFF branch points and cuts per function
              conditions.add(F.Equal(ast.arg1(), F.C0));
            } else if (head == S.Tan || head == S.Sec) {
              conditions.add(F.Equal(F.Cos(ast.arg1()), F.C0));
            } else if (head == S.Cot || head == S.Csc) {
              conditions.add(F.Equal(F.Sin(ast.arg1()), F.C0));
            } else if (head == S.ArcSec || head == S.ArcCsc || head == S.ArcSech
                || head == S.ArcCsch) {
              conditions.add(F.Equal(ast.arg1(), F.C0));
              // CPD-ON
            }
          }
        }

        if (ast.argSize() == 1) {
          if (head == S.Gamma || head == S.LogGamma || head == S.Factorial) {
            // Gamma is singular at non-positive integers.
            IExpr arg = ast.arg1();
            conditions.add(F.And(F.Equal(F.Sin(F.Times(S.Pi, arg)), F.C0), F.LessEqual(arg, F.C0)));
          }
        }
        int[] piecewise = ast.isPiecewise();
        if (piecewise != null) {
          // Piecewise({{val, cond}, ...})
          // Singularities include the boundaries of the conditions
          IAST list = (IAST) ast.arg1();
          for (IExpr arg : list) {
            if (arg.isList()) {
              IExpr cond = ((IAST) arg).second();
              extractBoundaries(cond, variables, conditions);
            }
          }
        }
      }
    }
  }

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    /**
     * The init method sets the evaluators for various mathematical functions.
     */
    private static void init() {
      S.ArgMax.setEvaluator(new ArgMax());
      S.ArgMin.setEvaluator(new ArgMin());
      S.FunctionContinuous.setEvaluator(new FunctionContinuous());
      S.FunctionDiscontinuities.setEvaluator(new FunctionDiscontinuities());
      S.FunctionDomain.setEvaluator(new FunctionDomain());
      S.FunctionPeriod.setEvaluator(new FunctionPeriod());
      S.FunctionSingularities.setEvaluator(new FunctionSingularities());
      S.NMaximize.setEvaluator(new NMaximize());
      S.NMinimize.setEvaluator(new NMinimize());

      S.NArgMax.setEvaluator(new GlobalExtremum(GoalType.MAXIMIZE, false));
      S.NArgMin.setEvaluator(new GlobalExtremum(GoalType.MINIMIZE, false));
      S.NMaxValue.setEvaluator(new GlobalExtremum(GoalType.MAXIMIZE, true));
      S.NMinValue.setEvaluator(new GlobalExtremum(GoalType.MINIMIZE, true));
      S.FindMinValue.setEvaluator(new FindLocalExtremum(GoalType.MINIMIZE, true));
      S.FindArgMin.setEvaluator(new FindLocalExtremum(GoalType.MINIMIZE, false));
      S.FindMaxValue.setEvaluator(new FindLocalExtremum(GoalType.MAXIMIZE, true));
      S.FindArgMax.setEvaluator(new FindLocalExtremum(GoalType.MAXIMIZE, false));
    }
  }


  /**
   * The range <code>{x, a, b}</code> of a single variable <code>x</code> with numeric bounds, which
   * is only the region where a numerical search starts.
   *
   * @return {@link F#NIL} if <code>spec</code> is no such range
   */
  private static @AllowNIL IAST singleVariableRange(IExpr spec) {
    if (spec.isList3() && spec.first().isSymbol() && spec.second().isNumericFunction(true)
        && spec.getAt(3).isNumericFunction(true)) {
      return (IAST) spec;
    }
    return F.NIL;
  }

  /**
   * The values of the variables of an optimum <code>{value, {x -> x0, ...}}</code>: a single value
   * for a variable which isn't given in a list.
   *
   * @return {@link F#NIL} if <code>optimum</code> has no list of rules
   */
  private static @AllowNIL IExpr argumentValues(IExpr optimum, IExpr variables) {
    if (optimum.isList2() && optimum.second().isListOfRules()) {
      IAST listOfRules = (IAST) optimum.second();
      IAST values = listOfRules.map(x -> x.second());
      if ((!variables.isList() || singleVariableRange(variables).isPresent())
          && values.argSize() == 1) {
        return values.arg1();
      }
      return values;
    }
    return F.NIL;
  }

  /**
   * Print the message <code>head::ivar</code> for an invalid variable, unless the variables are the
   * range <code>{x, a, b}</code> of a single one. <code>{x, a, b}</code> in a list is the start
   * region of <code>x</code>.
   *
   * @return <code>true</code> if a variable is invalid
   */
  private static boolean invalidVariable(ISymbol head, IExpr variables, EvalEngine engine) {
    if (singleVariableRange(variables).isPresent()) {
      return false;
    }
    final IAST specs = variables.makeList();
    for (int i = 1; i < specs.size(); i++) {
      final IExpr spec = specs.get(i);
      if (OptimizationVariables.isInvalid(head,
          spec.isList() && spec.argSize() >= 2 && spec.argSize() <= 4 ? spec.first() : spec, true,
          engine)) {
        return true;
      }
    }
    return false;
  }

  /**
   *
   *
   * <pre>
   * NMaximize(maximize_function, constraints, variables_list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * the <code>NMaximize</code> function provides an implementation of
   * <a href="http://en.wikipedia.org/wiki/Simplex_algorithm">George Dantzig's simplex algorithm</a>
   * for solving linear optimization problems with linear equality and inequality constraints. The
   * variables are free; a non-negative variable needs its constraint.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Linear_programming">Wikipedia - Linear
   * programming</a>
   * </ul>
   *
   * <p>
   * See also: <a href="LinearProgramming.md">LinearProgramming</a>,
   * <a href="NMinimize.md">NMinimize</a>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; NMaximize({-2*x+y-5, x+2*y&lt;=6 &amp;&amp; 3*x + 2*y &lt;= 12 }, {x, y})
   * {-2.0,{x-&gt;0.0,y-&gt;3.0}}
   * </pre>
   *
   * <p>
   * solves the linear problem:
   *
   * <pre>
   * Maximize -2x + y - 5
   * </pre>
   *
   * <p>
   * with the constraints:
   *
   * <pre>
   * x  + 2y &lt;=  6
   * 3x + 2y &lt;= 12
   * x &gt;= 0
   * y &gt;= 0
   * </pre>
   */
  private static final class NMaximize extends NMinimize {

    @Override
    protected GoalType getGoalType() {
      // override the MINIMIZE goal type from super class NMinimize
      return GoalType.MAXIMIZE;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  /**
   *
   *
   * <pre>
   * NMinimize(coefficientsOfLinearObjectiveFunction, constraintList, constraintRelationList)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * the <code>NMinimize</code> function provides an implementation of
   * <a href="http://en.wikipedia.org/wiki/Simplex_algorithm">George Dantzig's simplex algorithm</a>
   * for solving linear optimization problems with linear equality and inequality constraints. The
   * variables are free; a non-negative variable needs its constraint.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Linear_programming">Wikipedia - Linear
   * programming</a>
   * </ul>
   *
   * <p>
   * See also: <a href="LinearProgramming.md">LinearProgramming</a>,
   * <a href="NMaximize.md">NMaximize</a>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; NMinimize({-2*x+y-5, x+2*y&lt;=6 &amp;&amp; 3*x + 2*y &lt;= 12}, {x, y})
   * {-13.0,{x-&gt;4.0,y-&gt;0.0}
   * </pre>
   *
   * <p>
   * solves the linear problem:
   *
   * <pre>
   * Minimize -2x + y - 5
   * </pre>
   *
   * <p>
   * with the constraints:
   *
   * <pre>
   * x  + 2y &lt;=  6
   * 3x + 2y &lt;= 12
   * x &gt;= 0
   * y &gt;= 0
   * </pre>
   */
  private static class NMinimize extends AbstractFunctionEvaluator {

    protected static List<LinearConstraint> getConstraints(VariablesSet vars,
        IAST listOfconstraints) {
      List<LinearConstraint> constraints =
          new ArrayList<LinearConstraint>(listOfconstraints.size());
      listOfconstraints.forEach(x -> {
        Expr2LP x2LP = new Expr2LP(x, vars);
        constraints.add(x2LP.expr2Constraint());
      });
      return constraints;
    }

    protected static LinearObjectiveFunction getObjectiveFunction(VariablesSet vars,
        IExpr objectiveFunction) {
      Expr2LP x2LP = new Expr2LP(objectiveFunction, vars);
      return x2LP.expr2ObjectiveFunction();
    }

    /**
     * @param func function to optimize.
     * @param variables
     * @param init Starting point.
     * @param goal minimization or maximization.
     * @param tolerance tolerance (relative error on the objective function) for "Powell" algorithm.
     * @param lineTolerance tolerance (relative error on the objective function) for the internal
     *        line search algorithm.
     * @param pointTolerance Tolerance for checking that the optimum is correct.
     */
    private static IExpr optimizePowell( //
        MultivariateFunction func, //
        VariablesSet variables, //
        double[] init, //
        GoalType goal, //
        double tolerance, //
        double lineTolerance, //
        double pointTolerance) { //
      final MultivariateOptimizer optim =
          new PowellSearch(tolerance, Math.ulp(1d), lineTolerance, Math.ulp(1d));

      final PointValuePair solution = optim.optimize(//
          new MaxEval(100000), //
          new ObjectiveFunction(func), //
          goal, //
          new InitialGuess(init) //
      );
      // final double[] point = solution.getPoint();
      // System.out.println("sol=" + Arrays.toString(solution.getPoint()));

      double[] values = solution.getPointRef();
      List<IExpr> varList = variables.getArrayList();
      IASTAppendable list =
          F.mapRange(0, varList.size(), i -> F.Rule(varList.get(i), F.num(values[i])));
      IAST result = F.list(F.num(func.value(values)), list);
      return result;
    }

    protected static IAST simplexSolver(VariablesSet variables,
        LinearObjectiveFunction objectiveFunction, OptimizationData... optimizationData)
        throws org.hipparchus.exception.MathRuntimeException {
      SimplexSolver solver = new SimplexSolver();
      PointValuePair solution = solver.optimize(optimizationData);
      double[] values = solution.getPointRef();
      List<IExpr> varList = variables.getArrayList();
      IASTAppendable list =
          F.mapRange(0, values.length, i -> F.Rule(varList.get(i), F.num(values[i])));
      return F.list(F.num(objectiveFunction.value(values)), list);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IAST call = withOptions(ast, engine);
      if (call.isNIL()) {
        return F.NIL;
      }
      // switch to numeric calculation
      final IExpr optimum = numericEval(call, engine);
      return optimum.isPresent() ? result(optimum, call.arg2()) : F.NIL;
    }

    /** The options which are accepted and have no influence on the result. */
    private static final String[] IGNORED_OPTIONS = {"Compiled", "PerformanceGoal"};

    /** The names of the methods; the method which is used depends on the problem. */
    private static final java.util.List<String> METHODS =
        java.util.List.of("NelderMead", "DifferentialEvolution", "SimulatedAnnealing",
            "RandomSearch", "Couenne", OptimizationMethod.ORTOOLS);

    /** The largest number of arguments in front of the options. */
    protected int maximalArguments() {
      return 2;
    }

    /**
     * The value of the function for the optimum <code>{value, {x -> x0, ...}}</code> of the
     * <code>variables</code>.
     */
    protected @AllowNIL IExpr result(IExpr optimum, IExpr variables) {
      return optimum;
    }

    /**
     * The call <code>head(problem, variables, options)</code> with one rule for each option:
     * constraints which are an argument of their own belong to the problem, and an option which
     * isn't given has its default value.
     *
     * @return {@link F#NIL} after a message about an invalid argument or option
     */
    private @AllowNIL IAST withOptions(IAST original, EvalEngine engine) {
      final ISymbol head = original.topHead();
      final IAST ast = ProblemPrecision.withoutOptions(spliceOptionList(original, 3, engine), 3,
          IGNORED_OPTIONS);
      int size = ast.argSize();
      while (size > 0 && ast.get(size).isRuleAST()) {
        size--;
      }
      final int most = maximalArguments();
      if (size < 2) {
        return Errors.printArgMessage(ast, new int[] {2, most}, engine);
      }
      if (size > most) {
        int position = most + 1;
        while (position < size && ast.get(position).isRuleAST()) {
          position++;
        }
        // Options expected (instead of `1`) beyond position `2` in `3`. An option must be a rule
        // or a list of rules.
        return Errors.printNonOption(head, ast, position, most, engine);
      }
      final IAST defaults = org.matheclipse.core.expression.OptionsPattern.optionsList(head, false);
      // the given options and the defaults for the others
      final int numberOfOptions =
          ast.argSize() - size + (defaults.isList() ? defaults.argSize() : 0);
      final IASTAppendable call = F.ast(head, numberOfOptions + 2);
      if (size == 3) {
        final IAST objective = ast.arg1().makeList();
        final IAST constraints = ast.arg2().makeList();
        final IASTAppendable problem =
            F.ListAlloc(objective.argSize() + constraints.argSize());
        problem.appendArgs(objective);
        problem.appendArgs(constraints);
        call.append(problem);
        call.append(ast.arg3());
      } else {
        call.append(ast.arg1());
        call.append(ast.arg2());
      }
      final org.matheclipse.core.eval.util.OptionTable names =
          org.matheclipse.core.eval.util.OptionTable.of(head);
      final IASTAppendable options = F.ListAlloc(numberOfOptions);
      for (int i = size + 1; i < ast.size(); i++) {
        final IExpr rule = ast.get(i);
        final int position = names.indexOf(rule.first());
        if (position < 0) {
          return Errors.printUnknownOption(head, rule, ast, engine);
        }
        final IExpr name = names.name(position);
        if (!options.exists(x -> x.first() == name)) {
          options.append(((IAST) rule).setAtCopy(1, name));
        }
      }
      if (defaults.isList()) {
        for (IExpr rule : defaults) {
          if (rule.isRuleAST() && !options.exists(x -> x.first().equals(rule.first()))) {
            options.append(rule);
          }
        }
      }
      for (IExpr rule : options) {
        if (rule.first() == S.WorkingPrecision
            && !ProblemPrecision.isValidWorkingPrecision(head, rule.second(), engine)) {
          return F.NIL;
        }
        if (rule.first() == S.Method) {
          final IExpr method =
              rule.second().isList() && rule.second().argSize() > 0 ? rule.second().first()
                  : rule.second();
          if (method.isString() && !method.isString("Automatic")
              && METHODS.stream().noneMatch(name -> name.equalsIgnoreCase(method.toString()))) {
            // The value of the option `1` is not Automatic, ... or ...
            return Errors.printMessage(head, "bdmtd", F.list(rule), engine);
          }
        }
      }
      call.appendArgs(options);
      return call;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // the arguments are counted without the options
      return ast.argSize() < 2 ? new int[] {2, maximalArguments()} : ARGS_2_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.List(F.Rule(S.AccuracyGoal, S.Automatic),
          F.Rule(S.EvaluationMonitor, S.None), F.Rule(S.MaxIterations, S.Automatic),
          F.Rule(S.Method, S.Automatic), F.Rule(S.PrecisionGoal, S.Automatic),
          F.Rule(S.StepMonitor, S.None), F.Rule(S.WorkingPrecision, S.MachinePrecision)));
      ProblemPrecision.putMethodMessage(newSymbol, METHODS.toArray(new String[0]));
    }

    protected GoalType getGoalType() {
      return GoalType.MINIMIZE;
    }

    /** The number of relaxations a search for integer values may solve. */
    private static final int MAX_BRANCH_AND_BOUND_NODES = 500;

    /** The number of local searches which are started from the best points of a scanned box. */
    private static final int MAX_BOX_STARTS = 8;

    /** How far a constraint may be violated by a numerical solution. */
    private static final double FEASIBILITY_TOLERANCE = 1e-6;

    /** The state of one <code>NMinimize</code> call. */
    private static final class Search {
      final IAST listOfVariables;
      final VariablesSet vars;
      final EvalEngine engine;
      /** a problem was found to have no point which satisfies its constraints */
      boolean infeasible = false;
      int nodes = 0;
      /**
       * the point <code>{x -> x0, ...}</code> of the problem a node of the branch and bound search
       * was split from, or {@link F#NIL} for a problem which is no part of another one
       */
      IAST parentPoint = F.NIL;
      /** the expression of the option <code>EvaluationMonitor</code>, or <code>None</code> */
      IExpr evaluationMonitor = S.None;
      /** the expression of the option <code>StepMonitor</code>, or <code>None</code> */
      IExpr stepMonitor = S.None;

      Search(IAST listOfVariables, VariablesSet vars, IAST ast, EvalEngine engine) {
        this.listOfVariables = listOfVariables;
        this.vars = vars;
        this.engine = engine;
        for (int i = 3; i < ast.size(); i++) {
          if (ast.get(i).first() == S.EvaluationMonitor) {
            evaluationMonitor = ast.get(i).second();
          } else if (ast.get(i).first() == S.StepMonitor) {
            stepMonitor = ast.get(i).second();
          }
        }
      }

      /** The objective as a function of the point, which runs the monitors. */
      MultivariateFunction objective(IExpr function, boolean minimize) {
        final MultivariateFunction func = new MultiVariateNumerical(function, listOfVariables);
        if (evaluationMonitor == S.None && stepMonitor == S.None) {
          return func;
        }
        final double[] best = {Double.POSITIVE_INFINITY};
        return point -> {
          final double value = func.value(point);
          monitor(evaluationMonitor, point);
          final double cost = minimize ? value : -value;
          if (cost < best[0]) {
            // the search took a step to a better point
            best[0] = cost;
            monitor(stepMonitor, point);
          }
          return value;
        };
      }

      /** Run the monitors at the point of a result <code>{value, {x -> x0, ...}}</code>. */
      IExpr monitored(IExpr result) {
        if (result.isList2() && result.second().isListOfRules()) {
          for (IExpr monitor : new IExpr[] {evaluationMonitor, stepMonitor}) {
            if (monitor != S.None) {
              engine.evaluate(F.subst(monitor, (IAST) result.second()));
            }
          }
        }
        return result;
      }

      private void monitor(IExpr monitor, double[] point) {
        if (monitor != S.None) {
          engine.evaluate(F.subst(monitor, rules(vars.getArrayList(), point)));
        }
      }
    }

    /** Test for an objective without a numeric value, see {@link #sampleWithoutNumber}. */
    private static boolean hasNoNumber(IAST ast, EvalEngine engine) {
      final IAST problem = ast.arg1().makeList();
      return problem.argSize() > 0 && sampleWithoutNumber(ast.topHead(), problem.first(),
          ast.arg2().makeList().map(x -> x.isList() ? x.first() : x, 1), engine).isPresent();
    }

    /**
     * The value of the objective at a sample point, if it is no number but an expression which
     * keeps a symbol or an undefined function, which is reported.
     *
     * @return {@link F#NIL} if the objective has a numeric value there
     */
    private static @AllowNIL IExpr sampleWithoutNumber(ISymbol head, IExpr function, IAST variables,
        EvalEngine engine) {
      final IAST point = variables.map(v -> F.num(0.7390851332151607), 1);
      final IAST rules = F.mapRange(1, variables.size(),
          i -> F.Rule(variables.get(i), point.get(i)));
      IExpr value = engine.evalQuiet(F.N(F.subst(function, rules)));
      if (value.isNumericFunction(true) || value.isIndeterminate() || value.isDirectedInfinity()
          || !value.isAST()) {
        return F.NIL;
      }
      // The function value `1` is not a number at `2` = `3`.
      Errors.printMessage(head, "nnum", F.List(value, variables, point), engine);
      return value;
    }

    @Override
    public @AllowNIL IExpr numericEval(final IAST ast, EvalEngine engine) {
      if (singleVariableRange(ast.arg2()).isPresent()) {
        // NMinimize(f, {x, a, b}) is the range of the single variable x
        return numericEval(ast.setAtCopy(2, F.list(ast.arg2())), engine);
      }
      if (ast.arg2().isList()
          && ((IAST) ast.arg2()).exists(v -> v.isList() && v.argSize() == 3 && v.first().isSymbol())) {
        // NMinimize(f, {{x, a, b}, y}): a <= x <= b is only the region where the search starts,
        // not a constraint; the global search covers it
        IAST specs = (IAST) ast.arg2();
        IASTAppendable variables = F.ListAlloc(specs.argSize());
        for (IExpr spec : specs) {
          if (spec.isList() && spec.argSize() == 3 && spec.first().isSymbol()) {
            variables.append(spec.first());
          } else {
            variables.append(spec);
          }
        }
        return numericEval(ast.setAtCopy(2, variables), engine);
      }
      IAST withDomains = domainsAsConstraints(ast);
      if (withDomains.isPresent()) {
        return numericEval(withDomains, engine);
      }
      if (invalidVariable(ast.topHead(), ast.arg2(), engine)) {
        return F.NIL;
      }
      final IExpr optimum =
          OptimizationVariables.optimizeWithSymbols(ast, problem -> hasNoNumber(ast, engine) //
              ? F.NIL
              : numericEval(problem, engine));
      if (optimum.isPresent()) {
        return optimum == ast ? F.NIL : optimum;
      }
      final IExpr problemWithValues =
          AssignedSymbols.replaceIn(ast.arg1(), ast.arg2().makeList());
      if (problemWithValues != ast.arg1()) {
        return numericEval(ast.setAtCopy(1, engine.evaluate(problemWithValues)), engine);
      }
      IExpr method = OptimizationMethod.methodOption(ast, 3);
      if (OptimizationMethod.useORTools(ast.topHead(), method, ILinearOptimizer.isAvailable(),
          engine)) {
        // a linear problem, Element(x, Integers) conditions make it a mixed integer one
        IAST list1 = ast.arg1().makeList();
        if (list1.argSize() > 0) {
          IExpr result = LinearExtremum.extremum(ast.topHead(), list1.first(), list1.rest(),
              ast.arg2().makeList(), false, getGoalType() == GoalType.MAXIMIZE, true, engine);
          if (result.isPresent()) {
            return result;
          }
        }
      }
      try {
        IAST list1 = ast.arg1().makeList();
        IAST listOfVariables = ast.arg2().makeList();
        VariablesSet vars = new VariablesSet(listOfVariables);
        if (list1.argSize() > 0 && vars.size() > 0) {
          IExpr function = list1.first();
          IExpr noNumber = sampleWithoutNumber(ast.topHead(), function, listOfVariables, engine);
          if (noNumber.isPresent()) {
            return F.NIL;
          }
          // {f, c1, c2, ...} and {f, c1 && c2 && ...} are the same problem
          IExpr constraints = S.True;
          if (list1.argSize() == 2) {
            constraints = list1.arg2();
          } else if (list1.argSize() > 2) {
            constraints = list1.rest().setAtCopy(0, S.And);
          }
          // an equation of two lists {a, b} == {c, d} is the equations a == c && b == d
          constraints = constraints.replaceAll(x -> {
            if (x.isEqual() && x.first().isList() && x.second().isList()
                && x.first().argSize() == x.second().argSize()) {
              IAST left = (IAST) x.first();
              IAST right = (IAST) x.second();
              return F.mapRange(S.And, 1, left.size(), k -> F.Equal(left.get(k), right.get(k)));
            }
            return F.NIL;
          }).orElse(constraints);
          // the search evaluates the objective at points whose coordinates are in the order of
          // vars, the order its result rules name them in
          Search search = new Search(F.ListAlloc(vars.getArrayList()), vars, ast, engine);
          List<IExpr> integerVariables = new ArrayList<IExpr>();
          constraints = withoutDomains(constraints, integerVariables, engine);

          // c1 || c2: the best of the optima of the alternatives
          // an Or at the top keeps its order: of two equal optima the first alternative's is the
          // answer, NMinimize({x^2, x<=-2 || x>=2}, x) is {4.,{x->-2.}}
          IExpr alternatives = constraints.isFree(S.Or) || constraints.isOr() ? constraints
              : engine.evaluate(F.unaryAST1(S.LogicalExpand, constraints));
          IAST branches = alternatives.isOr() ? (IAST) alternatives : F.List(alternatives);
          IExpr best = F.NIL;
          for (int i = 1; i < branches.size(); i++) {
            IExpr branch = branches.get(i);
            if (branch.isFalse()) {
              search.infeasible = true;
              continue;
            }
            IExpr result = integerVariables.isEmpty() //
                ? optimum(function, branch, search)
                : branchAndBound(function, branch, integerVariables, search);
            best = better(best, result);
          }
          if (best.isNIL() && search.infeasible) {
            // There are no points that satisfy the constraints `1`.
            Errors.printMessage(ast.topHead(), "nsol",
                F.List(constraints.isAnd() ? ((IAST) constraints).setAtCopy(0, S.List)
                    : F.List(constraints)),
                engine);
            IASTAppendable rules = F.mapRange(1, listOfVariables.size(),
                i -> F.Rule(listOfVariables.get(i), S.Indeterminate));
            return F.list(getGoalType() == GoalType.MINIMIZE ? F.CInfinity : F.CNInfinity, rules);
          }
          if (isUnboundedResult(best)) {
            // The problem is unbounded.
            Errors.printMessage(ast.topHead(), "ubnd", F.CEmptyList, engine);
            return inGivenOrder(best, listOfVariables, F.list(function, constraints));
          }
          best = search.monitored(inGivenOrder(best, listOfVariables, F.list(function, constraints)));
          return withWorkingPrecision(best, function, constraints, ast, engine);
        }
      } catch (ValidateException ve) {
        return Errors.printMessage(ast.topHead(), ve, engine);
      } catch (org.hipparchus.exception.MathRuntimeException e) {
        return Errors.printMessage(ast.topHead(), e, engine);
      }
      return F.NIL;
    }

    /**
     * <code>NMinimize(f, {x, Element(y, dom), ...})</code> is
     * <code>NMinimize({f, Element(y, dom)}, {x, y, ...})</code>: a domain among the variables is a
     * constraint.
     *
     * @return {@link F#NIL} if no variable is given with a domain
     */
    private static @AllowNIL IAST domainsAsConstraints(IAST ast) {
      IAST specs = ast.arg2().makeList();
      if (!specs.exists(v -> v.isAST(S.Element, 3))) {
        return F.NIL;
      }
      IASTAppendable variables = F.ListAlloc(specs.argSize());
      IAST problem = ast.arg1().makeList();
      IASTAppendable conditions = F.ast(S.And);
      if (problem.argSize() > 1) {
        conditions.appendArgs(problem.rest());
      }
      for (IExpr spec : specs) {
        if (spec.isAST(S.Element, 3)) {
          IExpr domainVariables = spec.first();
          if (domainVariables.isList() || domainVariables.isAlternatives()) {
            variables.appendArgs((IAST) domainVariables);
          } else {
            variables.append(domainVariables);
          }
          conditions.append(spec);
        } else {
          variables.append(spec);
        }
      }
      IAST objective = F.list(problem.arg1(), conditions.oneIdentity1());
      return ast.setAtCopy(1, objective).setAtCopy(2, variables);
    }

    /**
     * The rules of the optimum <code>{value, {x -> x0, ...}}</code> in the order of the given
     * variables. A variable on which neither the objective nor the constraints depend is
     * <code>0.</code>.
     *
     * @param best the optimum
     * @param listOfVariables the variables in the given order
     * @param problem the objective and the constraints
     * @return <code>best</code> if it has no list of rules
     */
    private static IExpr inGivenOrder(IExpr best, IAST listOfVariables, IAST problem) {
      if (!best.isList2() || !best.second().isListOfRules()) {
        return best;
      }
      IAST rules = (IAST) best.second();
      IASTAppendable ordered = F.ListAlloc(listOfVariables.argSize());
      for (IExpr variable : listOfVariables) {
        if (problem.isFree(variable)) {
          ordered.append(F.Rule(variable, F.CD0));
          continue;
        }
        int index = rules.indexOf(rule -> rule.first().equals(variable));
        if (index < 0) {
          return best;
        }
        ordered.append(rules.get(index));
      }
      return F.list(best.first(), ordered);
    }

    /**
     * The machine optimum refined by a local search at the working precision of a
     * <code>WorkingPrecision -> digits</code> option. The refined point is taken only if it
     * satisfies the constraints, stays next to the machine point and is not worse.
     *
     * @param best the machine result <code>{value, {x -> x0, ...}}</code>
     * @return <code>best</code> if there is no such option or the refinement fails
     */
    private @AllowNIL IExpr withWorkingPrecision(IExpr best, IExpr machineFunction,
        IExpr machineConstraints, IAST ast, EvalEngine engine) {
      if (!best.isList2() || !best.second().isListOfRules()) {
        return best;
      }
      long digits = 0L;
      for (int i = 3; i < ast.size(); i++) {
        if (ast.get(i).isRuleAST() && ast.get(i).first() == S.WorkingPrecision) {
          digits = FindRoot.workingPrecision(ast.get(i).second());
        }
      }
      if (digits <= 0L) {
        return best;
      }
      ProblemPrecision.warn(ast.topHead(), machineConstraints.isTrue() //
          ? machineFunction
          : F.list(machineFunction, machineConstraints), (int) digits, engine);
      final IExpr function = ProblemPrecision.exact(machineFunction, (int) digits, engine);
      final IExpr constraints = ProblemPrecision.exact(machineConstraints, (int) digits, engine);
      IAST rules = (IAST) best.second();
      // a local search in all variables first: an optimum next to a bound may lie inside
      IExpr all = refineAt(best, function, constraints, F.CEmptyList, digits, engine);
      if (all.isPresent()) {
        return all;
      }
      // a variable at a bound of a constraint a <= x or x <= b keeps the exact bound, the others
      // are refined by a local search
      List<IExpr> conjuncts = new ArrayList<IExpr>();
      flattenConjuncts(constraints, conjuncts);
      IASTAppendable fixed = F.ListAlloc();
      for (int i = 1; i < rules.size(); i++) {
        IExpr variable = rules.get(i).first();
        IExpr bound = activeBound(variable, rules.get(i).second().evalf(), conjuncts);
        if (bound.isPresent()) {
          fixed.append(F.Rule(variable, bound));
        }
      }
      IExpr atBounds = fixed.argSize() == 0 ? F.NIL
          : refineAt(best, function, constraints, fixed, digits, engine);
      if (atBounds.isPresent()) {
        return atBounds;
      }
      if (ast.has(S.Integers, true)) {
        // integer variables have no Lagrange conditions
        return best;
      }
      // a general constraint which is active at the optimum: the Lagrange conditions
      return FindMinimum.refineConstrained(function, F.List(constraints), rules, (int) digits,
          getGoalType() == GoalType.MAXIMIZE, engine).orElse(best);
    }

    /**
     * The machine optimum <code>best</code> refined at the working precision, with the variables
     * of the rules <code>fixed</code> at their exact values and the others found by a local search.
     *
     * @return {@link F#NIL} if the refined point doesn't satisfy the constraints, leaves the
     *         machine point or is worse
     */
    private @AllowNIL IExpr refineAt(IExpr best, IExpr function, IExpr constraints, IAST fixed, long digits,
        EvalEngine engine) {
      IAST rules = (IAST) best.second();
      IASTAppendable starts = F.ListAlloc();
      for (int i = 1; i < rules.size(); i++) {
        IExpr variable = rules.get(i).first();
        if (!fixed.exists(r -> r.first().equals(variable))) {
          starts.append(F.list(variable, rules.get(i).second()));
        }
      }
      IExpr reduced = F.subst(function, fixed);
      IAST refinedFree = F.CEmptyList;
      IExpr value;
      if (starts.argSize() > 0) {
        ISymbol head = getGoalType() == GoalType.MINIMIZE ? S.FindMinimum : S.FindMaximum;
        IExpr local = engine.evalQuiet(
            F.ternaryAST3(head, reduced, starts, F.Rule(S.WorkingPrecision, F.ZZ(digits))));
        if (!local.isList2() || !local.second().isListOfRules()
            || local.second().argSize() != starts.argSize() || !local.first().isReal()) {
          return F.NIL;
        }
        refinedFree = (IAST) local.second();
        value = local.first();
      } else {
        value = ProblemPrecision.numeric(reduced, (int) digits, engine);
        if (!value.isReal()) {
          return F.NIL;
        }
      }
      IASTAppendable refined = F.ListAlloc(rules.argSize());
      for (int i = 1; i < rules.size(); i++) {
        IExpr variable = rules.get(i).first();
        IExpr after = F.NIL;
        for (IExpr r : fixed) {
          if (r.first().equals(variable)) {
            after = r.second().isZero() ? ApfloatNum.zero(digits) : engine.evalN(r.second(), digits);
          }
        }
        for (IExpr r : refinedFree) {
          if (r.first().equals(variable)) {
            after = r.second();
          }
        }
        double before = rules.get(i).second().evalf();
        if (after.isNIL() || !after.isReal()
            || Math.abs(after.evalf() - before) > 1e-6 * (1.0 + Math.abs(before))) {
          return F.NIL;
        }
        refined.append(F.Rule(variable, after));
      }
      if (!constraints.isTrue()
          && !engine.evalQuiet(F.subst(F.subst(constraints, fixed), refinedFree)).isTrue()) {
        return F.NIL;
      }
      double machine = best.first().evalf();
      double slack = 1e-10 * (1.0 + Math.abs(machine));
      double refinedValue = value.evalf();
      if (getGoalType() == GoalType.MINIMIZE ? refinedValue > machine + slack
          : refinedValue < machine - slack) {
        return F.NIL;
      }
      return F.list(value, refined);
    }

    /**
     * The exact bound <code>a</code> of a constraint <code>a <= x</code>, <code>x <= a</code> (or
     * with <code>&lt;</code>, <code>&gt;=</code>, <code>&gt;</code>) which the machine optimum
     * <code>value</code> of <code>x</code> lies on.
     *
     * @return {@link F#NIL} if the variable isn't at such a bound
     */
    private static @AllowNIL IExpr activeBound(IExpr variable, double value, List<IExpr> conjuncts) {
      for (IExpr c : conjuncts) {
        if (c.argSize() != 2 || !(c.isAST(S.LessEqual) || c.isAST(S.Less)
            || c.isAST(S.GreaterEqual) || c.isAST(S.Greater))) {
          continue;
        }
        IExpr bound = c.first().equals(variable) ? c.second()
            : c.second().equals(variable) ? c.first() : F.NIL;
        if (bound.isPresent() && bound.isRealResult() && bound.isNumericFunction()
            && !bound.isInexactNumber()) {
          double b = bound.evalf();
          if (Math.abs(value - b) <= 1e-7 * (1.0 + Math.abs(b))) {
            return bound;
          }
        }
      }
      return F.NIL;
    }

    /** The better one of two results <code>{value, rules}</code>; {@link F#NIL} is no result. */
    private IExpr better(IExpr first, IExpr second) {
      if (first.isNIL()) {
        return second;
      }
      if (second.isNIL()) {
        return first;
      }
      double a = objective(first);
      double b = objective(second);
      return (getGoalType() == GoalType.MINIMIZE ? b < a : b > a) ? second : first;
    }

    /** The value of a result <code>{value, rules}</code>, infinite for an unbounded problem. */
    private static double objective(IExpr result) {
      IExpr value = result.first();
      if (value.isNegativeInfinity()) {
        return Double.NEGATIVE_INFINITY;
      }
      if (value.isInfinity()) {
        return Double.POSITIVE_INFINITY;
      }
      return value.evalf();
    }

    /**
     * The result of a problem which has no optimum because the objective falls (for
     * <code>NMaximize</code> rises) without bound on the points which satisfy the constraints:
     * <code>{-Infinity, {x -> Indeterminate, ...}}</code>.
     */
    private IAST unboundedResult(Search search) {
      IAST variables = search.listOfVariables;
      return F.list(getGoalType() == GoalType.MINIMIZE ? F.CNInfinity : F.CInfinity,
          F.mapRange(1, variables.size(), i -> F.Rule(variables.get(i), S.Indeterminate)));
    }

    private static boolean isUnboundedResult(IExpr result) {
      return result.isList2() && (result.first().isInfinity() || result.first().isNegativeInfinity());
    }

    /**
     * Take the domain conditions <code>Element(x, Integers)</code>,
     * <code>Element({x,y}, Integers)</code> and <code>Element(x | y, Integers)</code> out of the
     * constraints; <code>Element(x, Reals)</code> says nothing new. Nested lists and conjunctions of
     * constraints, as in <code>{f, {c1, {c2, c3}}}</code>, are one flat conjunction.
     *
     * @param integerVariables gets the variables which have to be integers
     * @return the remaining constraints, <code>True</code> if there are none
     */
    private static IExpr withoutDomains(IExpr constraints, List<IExpr> integerVariables,
        EvalEngine engine) {
      if (!constraints.isList() && constraints.isFree(S.Element)
          && !(constraints.isAnd() && ((IAST) constraints).exists(c -> c.isList() || c.isAnd()))) {
        // a flat conjunction without domain conditions stays as it is
        return constraints;
      }
      List<IExpr> conjuncts = new ArrayList<IExpr>();
      flattenConjuncts(constraints, conjuncts);
      IASTAppendable rest = F.ast(S.And, conjuncts.size());
      for (IExpr conjunct : conjuncts) {
        if (conjunct.isAST(S.Element, 3)
            && (conjunct.second() == S.Integers || conjunct.second() == S.Reals)) {
          if (conjunct.second() == S.Integers) {
            collectDomainVariables(conjunct.first(), integerVariables);
          }
          continue;
        }
        if (!conjunct.isTrue()) {
          rest.append(conjunct);
        }
      }
      return rest.argSize() == 0 ? S.True : rest.oneIdentity1();
    }

    /**
     * The conjuncts of nested lists and conjunctions of constraints; a chain
     * <code>a <= x <= b</code> is the two relations <code>a <= x</code> and <code>x <= b</code>.
     */
    private static void flattenConjuncts(IExpr constraints, List<IExpr> conjuncts) {
      if (constraints.isList() || constraints.isAnd()) {
        for (IExpr c : (IAST) constraints) {
          flattenConjuncts(c, conjuncts);
        }
      } else if (constraints.argSize() > 2 && (constraints.isAST(S.Less)
          || constraints.isAST(S.LessEqual) || constraints.isAST(S.Greater)
          || constraints.isAST(S.GreaterEqual) || constraints.isAST(S.Equal))) {
        for (IExpr link : ((IAST) constraints).chainToAnd()) {
          conjuncts.add(link);
        }
      } else {
        conjuncts.add(constraints);
      }
    }

    /** The variables of <code>x</code>, <code>{x, y}</code> or <code>x | y</code>. */
    private static void collectDomainVariables(IExpr variables, List<IExpr> integerVariables) {
      if (variables.isList() || variables.isAlternatives()) {
        for (IExpr v : (IAST) variables) {
          collectDomainVariables(v, integerVariables);
        }
      } else if (!integerVariables.contains(variables)) {
        integerVariables.add(variables);
      }
    }

    /**
     * The optimum of <code>function</code> under the conjunction <code>constraints</code>:
     * <ul>
     * <li>no constraints: a Powell search from the origin,
     * <li>a linear objective and linear constraints: the simplex algorithm,
     * <li>every variable in a finite interval: local searches from the best points of a scan of the
     * box, so that the answer is the global optimum and not the local one next to the origin,
     * <li>else the local constrained search from a few start points and from the best points of
     * population searches.
     * </ul>
     *
     * @return {@link F#NIL} if no point which satisfies the constraints was found
     */
    private @AllowNIL IExpr optimum(IExpr function, IExpr constraints, Search search) {
      if (constraints.isTrue()) {
        return unconstrainedOptimum(function, search);
      }
      ExprAnalyzer exprAnalyzer = new ExprAnalyzer(function, search.listOfVariables, search.engine);
      if (exprAnalyzer.simplifyAndAnalyze() == ExprAnalyzer.LINEAR) {
        try {
          IExpr linear = optimizeSimplexSolver(constraints, search.vars, function);
          if (linear.isPresent()) {
            return linear;
          }
        } catch (org.hipparchus.exception.MathIllegalStateException mise) {
          if (mise.getSpecifier() == LocalizedOptimFormats.NO_FEASIBLE_SOLUTION) {
            search.infeasible = true;
            return F.NIL;
          }
          if (mise.getSpecifier() == LocalizedOptimFormats.UNBOUNDED_SOLUTION) {
            return unboundedResult(search);
          }
          throw mise;
        }
      }
      return constrainedOptimum(function, constraints, search);
    }

    /**
     * The optimum without constraints. The Powell search from the origin finds the local optimum
     * next to the origin: <code>NMinimize(x^4-3*x^2+x, x)</code> stopped at <code>-1.07</code>,
     * where the minimum is <code>-3.51</code> at <code>x == -1.3</code>. So a population search is
     * started around the origin as well, and a Powell search from its best point. Its result is
     * the answer only if it is better than the one from the origin: a problem which has one
     * optimum gets the result it always had.
     */
    private @AllowNIL IExpr unconstrainedOptimum(IExpr function, Search search) {
      final int dimension = search.vars.size();
      final boolean minimize = getGoalType() == GoalType.MINIMIZE;
      final MultivariateFunction func = search.objective(function, minimize);
      final MultivariateFunction cost = minimize ? func : point -> -func.value(point);
      double[] init = new double[dimension];
      double[] best = null;
      double bestCost = Double.POSITIVE_INFINITY;
      org.hipparchus.exception.MathRuntimeException failure = null;
      try {
        best = powell(func, init);
        bestCost = cost.value(best);
        if (Double.isNaN(bestCost)) {
          best = null;
          bestCost = Double.POSITIVE_INFINITY;
        }
      } catch (org.hipparchus.exception.MathRuntimeException mre) {
        failure = mre;
      }
      if (bestCost == Double.NEGATIVE_INFINITY) {
        return unboundedResult(search);
      }
      final double[] local = best;
      final double localCost = bestCost;
      double[] lower = new double[dimension];
      double[] upper = new double[dimension];
      for (int k = 0; k < GLOBAL_START_REGIONS.length; k++) {
        final double region = GLOBAL_START_REGIONS[k];
        java.util.Arrays.fill(lower, -region);
        java.util.Arrays.fill(upper, region);
        // The population stays in the region; the Powell search from its best point is free to
        // leave it. Of equal optima the one next to the origin is wanted, as for the periodic
        // Sin(x)+Sin(10*x/3): a bias below the noise of the search tells them apart.
        final MultivariateFunction biased = point -> cost.value(point) + 1e-9 * norm(point) / region;
        DifferentialEvolution.Result global = DifferentialEvolution.minimize(biased, lower, upper,
            true, null, populationSize(dimension), GLOBAL_GENERATIONS, GLOBAL_SEED + k);
        if (global == null) {
          continue;
        }
        double[] candidate = global.point;
        double candidateCost = cost.value(candidate);
        try {
          double[] polished = powell(func, candidate);
          double polishedCost = cost.value(polished);
          if (polishedCost <= candidateCost) {
            candidate = polished;
            candidateCost = polishedCost;
          }
        } catch (org.hipparchus.exception.MathRuntimeException mre) {
          // the point of the population search is the candidate
        }
        if (isBetter(candidateCost, bestCost)
            // of the equal optima of a periodic function the one next to the origin
            || (isBetter(bestCost, localCost) && !isBetter(bestCost, candidateCost)
                && 2.0 * norm(candidate) < norm(best))) {
          best = candidate;
          bestCost = candidateCost;
          if (bestCost == Double.NEGATIVE_INFINITY) {
            return unboundedResult(search);
          }
        }
      }
      if (best == null) {
        if (failure != null) {
          throw failure;
        }
        return F.NIL;
      }
      double factor = WIDER_REGION_FACTOR;
      for (int k = 0; k < MAX_WIDER_REGIONS; k++) {
        // a local search left the regions: search the region it reached as well, and if this finds
        // nothing better a much larger one
        final double reached = norm(best);
        if (reached <= GLOBAL_START_REGIONS[GLOBAL_START_REGIONS.length - 1]
            || reached > MAX_WIDER_REGION) {
          break;
        }
        java.util.Arrays.fill(lower, -factor * reached);
        java.util.Arrays.fill(upper, factor * reached);
        DifferentialEvolution.Result global = DifferentialEvolution.minimize(cost, lower, upper,
            true, null, populationSize(dimension), GLOBAL_GENERATIONS,
            GLOBAL_SEED + GLOBAL_START_REGIONS.length + k);
        if (global == null) {
          break;
        }
        double[] candidate = global.point;
        try {
          double[] polished = powell(func, candidate);
          if (cost.value(polished) <= cost.value(candidate)) {
            candidate = polished;
          }
        } catch (org.hipparchus.exception.MathRuntimeException mre) {
          // the point of the population search is the candidate
        }
        final double candidateCost = cost.value(candidate);
        if (isBetter(candidateCost, bestCost)) {
          best = candidate;
          bestCost = candidateCost;
          factor = WIDER_REGION_FACTOR;
        } else if (factor > WIDER_REGION_FACTOR) {
          break;
        } else {
          factor = 10.0 * WIDER_REGION_FACTOR;
        }
      }
      if (isUnbounded(cost, best, bestCost, cost.value(init))) {
        return unboundedResult(search);
      }
      return F.list(F.num(func.value(best)), rules(search.vars.getArrayList(), best));
    }

    /** The half widths of the boxes in which the population searches without constraints start. */
    private static final double[] GLOBAL_START_REGIONS = {3.0, 30.0};

    private static final int GLOBAL_GENERATIONS = 300;

    /** The number of searches of regions around an optimum outside of the start regions. */
    private static final int MAX_WIDER_REGIONS = 6;

    /** The size of the next region as a multiple of the distance of the optimum so far. */
    private static final double WIDER_REGION_FACTOR = 3.0;

    /** An optimum farther away than this is one of an unbounded search. */
    private static final double MAX_WIDER_REGION = 1.0e6;

    /** The seed of the population searches: the same problem gets the same answer every time. */
    private static final long GLOBAL_SEED = 0x5DEECE66DL;

    private static int populationSize(int dimension) {
      return Math.min(Math.max(15 * dimension, 20), 150);
    }

    /**
     * <code>true</code> if the cost <code>candidate</code> is lower than <code>incumbent</code> by
     * more than the noise of two searches which end in the same optimum.
     */
    private static boolean isBetter(double candidate, double incumbent) {
      if (Double.isNaN(candidate)) {
        return false;
      }
      if (Double.isInfinite(incumbent)) {
        return candidate < incumbent;
      }
      return candidate < incumbent - 1e-8 * (1.0 + Math.abs(incumbent));
    }

    /**
     * <code>true</code> if the search ran away: its end point is far from the origin, and further
     * out on the ray through it the cost does not rise - as for <code>x^3-x</code>, which has no
     * lower bound, and for <code>Exp(x)</code>, which does not take its infimum.
     */
    private static boolean isUnbounded(MultivariateFunction cost, double[] point,
        double pointCost, double originCost) {
      return isUnbounded(cost, point, pointCost, originCost, p -> true);
    }

    /**
     * <code>true</code> if the search ran away to points which satisfy the constraints: its end
     * point is far from the origin, and further out on a ray through it the points satisfy the
     * constraints and the cost does not rise. The ray scales all coordinates of the end point, or
     * only its large ones, so that a variable which a constraint like <code>y == 1</code> holds
     * stays where it is.
     *
     * @param feasible tests if a point satisfies the constraints
     */
    private static boolean isUnbounded(MultivariateFunction cost, double[] point,
        double pointCost, double originCost, Predicate<double[]> feasible) {
      if (pointCost == Double.NEGATIVE_INFINITY) {
        return true;
      }
      double norm = norm(point);
      if (norm < 0.99 * GLOBAL_START_REGIONS[GLOBAL_START_REGIONS.length - 1]) {
        // inside of the region of the population search
        return false;
      }
      if (norm > 1e8
          && pointCost < -1e15 * (1.0 + (Double.isFinite(originCost) ? Math.abs(originCost) : 0.0))) {
        // an oscillating objective whose amplitude grows without bound
        return true;
      }
      return isRisingNowhere(cost, point, pointCost, 0.0, feasible)
          || isRisingNowhere(cost, point, pointCost, 0.1 * norm, feasible);
    }

    /**
     * <code>true</code> if on the ray which scales the coordinates of <code>point</code> whose
     * absolute value exceeds <code>threshold</code> the points satisfy the constraints and the cost
     * does not rise.
     */
    private static boolean isRisingNowhere(MultivariateFunction cost, double[] point,
        double pointCost, double threshold, Predicate<double[]> feasible) {
      double previous = pointCost;
      double[] further = new double[point.length];
      for (double scale = 2.0; scale <= 1e7; scale *= scale < 8.0 ? 2.0 : 100.0) {
        for (int d = 0; d < point.length; d++) {
          further[d] = Math.abs(point[d]) > threshold ? scale * point[d] : point[d];
        }
        double value = cost.value(further);
        if (Double.isNaN(value) || value > previous || !feasible.test(further)) {
          return false;
        }
        previous = value;
      }
      return true;
    }

    private static double norm(double[] point) {
      double norm = 0.0;
      for (double x : point) {
        norm = Math.max(norm, Math.abs(x));
      }
      return norm;
    }

    /** Ends a search at a point where the objective is infinite in the direction of the goal. */
    private static final class UnboundedObjective extends RuntimeException {
      private static final long serialVersionUID = 1L;

      private final double[] point;

      UnboundedObjective(double[] point) {
        super("unbounded objective", null, false, false);
        this.point = point;
      }
    }

    /**
     * The end point of a Powell search for the optimum of <code>func</code> from <code>init</code>.
     *
     * <p>
     * The optimizer stops when the difference of two values is small, which <code>Infinity -
     * Infinity</code> never is: it would use up all of its evaluations. So the search ends at the
     * first point whose value overflows to the best one there is, where the problem is unbounded,
     * and a value which overflows in the other direction is the worst finite one.
     */
    private double[] powell(MultivariateFunction func, double[] init) {
      final double sign = getGoalType() == GoalType.MINIMIZE ? 1.0 : -1.0;
      final MultivariateFunction finite = point -> {
        final double value = func.value(point);
        if (!Double.isInfinite(value)) {
          return value;
        }
        if (sign * value < 0.0) {
          throw new UnboundedObjective(point.clone());
        }
        return sign * Double.MAX_VALUE;
      };
      final MultivariateOptimizer optim =
          new PowellSearch(1e-9, Math.ulp(1d), 1e-9, Math.ulp(1d));
      try {
        return optim.optimize(new MaxEval(100000), new ObjectiveFunction(finite), getGoalType(),
            new InitialGuess(init)).getPoint();
      } catch (UnboundedObjective unbounded) {
        return unbounded.point;
      }
    }

    /**
     * The linear program, or {@link F#NIL} if a constraint isn't linear. The variables are free:
     * <code>NMinimize({x+y, x>=-1 && y>=-2}, {x,y})</code> is <code>-3</code>, not the
     * <code>0</code> a non-negativity constraint gave.
     */
    private @AllowNIL IExpr optimizeSimplexSolver(IExpr constraintExpr, VariablesSet variables,
        IExpr function) {
      IExpr listOfconstraints = constraintExpr.makeAST(S.And);
      try {
        // lc1 && lc2 && lc3...
        LinearObjectiveFunction objectiveFunction = getObjectiveFunction(variables, function);
        List<LinearConstraint> constraints = getConstraints(variables, (IAST) listOfconstraints);
        return simplexSolver(variables, objectiveFunction, objectiveFunction,
            new LinearConstraintSet(constraints), getGoalType(), new NonNegativeConstraint(false),
            PivotSelectionRule.BLAND);
      } catch (ArgumentTypeException | ClassCastException | ArithmeticException ex) {
        // a constraint which isn't linear
        return F.NIL;
      }
    }

    /**
     * The constrained optimum found by the local constrained solver of <code>FindMinimum</code> /
     * <code>FindMaximum</code>. A result which violates the constraints is no answer: for
     * contradictory constraints the local solver stops at a point which satisfies none of them.
     */
    private @AllowNIL IExpr constrainedOptimum(IExpr function, IExpr constraints, Search search) {
      final EvalEngine engine = search.engine;
      final List<IExpr> variables = search.vars.getArrayList();
      boolean[] onlyBounds = new boolean[1];
      final double[][] bounds = bounds(constraints, variables, onlyBounds, engine);
      if (isFiniteBox(bounds)) {
        return boxOptimum(function, constraints, bounds, onlyBounds[0], search);
      }
      boolean violated = false;
      final IExpr[] starts = {F.C0, F.C1, F.CN1};
      IASTAppendable lastSpecs = F.NIL;
      // A local search may end where it starts: the origin is a stationary point of x^2, so the
      // search for the maximum of x^2 under x^2<=4 stays at the minimum 0. The best of the local
      // optima of all starts is the answer; of equal ones the first.
      // With two or more variables the starts {1,-1,1,...} and {-1,1,-1,...} leave the diagonal:
      // on it x*y is x^2, and the searches for the minimum of x*y under x+y<=7 stopped at the
      // saddle point 0.
      IExpr best = F.NIL;
      double bestCost = Double.POSITIVE_INFINITY;
      final boolean minimize = getGoalType() == GoalType.MINIMIZE;
      final int fixedCount = variables.size() >= 2 ? starts.length + 2 : starts.length;
      final boolean isPart = search.parentPoint.isPresent();
      final int startCount = isPart ? fixedCount + 1 : fixedCount;
      for (int i = 0; i < startCount; i++) {
        IASTAppendable specs = F.ListAlloc(variables.size());
        for (int d = 0; d < variables.size(); d++) {
          IExpr start = i == fixedCount ? parentStart(search.parentPoint, variables.get(d), bounds[d])
              : i < starts.length ? starts[i]
                  : (d % 2 == 0) == (i == starts.length) ? F.C1 : F.CN1;
          specs.append(F.list(variables.get(d), start));
        }
        lastSpecs = specs;
        // the failures of the local searches are quiet: there may be no point to find
        IExpr result = localSearch(function, constraints, specs, true, engine);
        if (result.isPresent()) {
          if (isFeasible(constraints, (IAST) result.second(), engine)) {
            double value = result.first().evalfNaN();
            double cost = minimize ? value : -value;
            if (Double.isNaN(cost)) {
              // no real value: this start gives no candidate
              continue;
            }
            if (best.isNIL() || isBetter(cost, bestCost)) {
              best = result;
              bestCost = cost;
            }
          } else {
            violated = true;
          }
        }
      }
      if (!isPart) {
        // hundreds of problems may be parts of one, too many for a population search in each
        best = populationSearch(function, constraints, bounds, onlyBounds[0], best, search);
      }
      if (best.isNIL() && variables.size() == 1) {
        // the objective may be no number at any of the fixed starts, like a logarithm of an
        // exponential which underflows: start where it is one
        best = sampledSearch(function, constraints, search);
      }
      if (best.isPresent()) {
        return ranAway(function, constraints, best, search) ? unboundedResult(search) : best;
      }
      if (!violated) {
        // no local search ended: the constraints may have no point at all
        violated = hasNoFeasiblePoint(constraints, search);
        if (!violated) {
          // the last local search says why it failed
          localSearch(function, constraints, lastSpecs, false, engine);
        }
      }
      if (violated) {
        search.infeasible = true;
      }
      return F.NIL;
    }

    /** The value of a variable at the point, moved into the bounds of the variable. */
    private static IExpr parentStart(IAST point, IExpr variable, double[] bounds) {
      for (IExpr rule : point) {
        if (rule.first().equals(variable)) {
          final double value =
              Math.min(bounds[1], Math.max(bounds[0], rule.second().evalfNaN()));
          return Double.isFinite(value) ? F.num(value) : F.C0;
        }
      }
      return F.C0;
    }

    /**
     * The optimum of population searches in regions which the bounds of the single variables cut
     * off. The local searches from fixed starts all end in the optimum next to the origin:
     * <code>NMinimize({x^2-10*Cos(4*x), x>=1}, x)</code> stopped at the bound <code>x == 1</code>.
     * 
     * @param bounds the lower and upper bounds of the variables, which may be infinite
     * @param onlyBounds <code>true</code> if the constraints are these bounds and nothing else
     * @param best the best result <code>{value, {x -> x0, ...}}</code> so far or {@link F#NIL}
     * @return <code>best</code> if the searches find nothing better
     */
    private @AllowNIL IExpr populationSearch(IExpr function, IExpr constraints, double[][] bounds,
        boolean onlyBounds, @AllowNIL IExpr best, Search search) {
      final IExpr violation = onlyBounds ? F.C0 : violationOf(constraints);
      if (violation.isNIL()) {
        return best;
      }
      final List<IExpr> variables = search.vars.getArrayList();
      final int dimension = variables.size();
      final boolean minimize = getGoalType() == GoalType.MINIMIZE;
      final MultivariateFunction func = search.objective(function, minimize);
      final MultivariateFunction violated =
          onlyBounds ? point -> 0.0 : new MultiVariateNumerical(violation, search.listOfVariables);
      // A point inside of the tolerance of an inequality has a better value than the optimum on the
      // boundary, so the population has to satisfy the inequalities exactly. It can only come near
      // to the points of an equation: the best one is a start for the local search and no result.
      final boolean equations = !constraints.isFree(S.Equal, true);
      final double tolerance = equations ? FEASIBILITY_TOLERANCE * FEASIBILITY_TOLERANCE : 0.0;
      double bestCost = Double.POSITIVE_INFINITY;
      if (best.isPresent()) {
        final double value = best.first().evalfNaN();
        bestCost = minimize ? value : -value;
      }
      final double[] lower = new double[dimension];
      final double[] upper = new double[dimension];
      for (int k = 0; k < CONSTRAINED_START_REGIONS.length + MAX_WIDER_REGIONS; k++) {
        final double region;
        if (k < CONSTRAINED_START_REGIONS.length) {
          region = CONSTRAINED_START_REGIONS[k];
        } else {
          // the optimum is outside of the regions so far: search the region it is in as well
          final double reached = best.isPresent() ? distance(variables, best, bounds) : Double.NaN;
          if (!(reached > CONSTRAINED_START_REGIONS[CONSTRAINED_START_REGIONS.length - 1]
              && reached <= MAX_WIDER_REGION)) {
            break;
          }
          region = WIDER_REGION_FACTOR * reached;
        }
        for (int d = 0; d < dimension; d++) {
          lower[d] = Double.isFinite(bounds[d][0]) ? bounds[d][0]
              : Double.isFinite(bounds[d][1]) ? bounds[d][1] - 2.0 * region : -region;
          upper[d] = Double.isFinite(bounds[d][1]) ? bounds[d][1] : lower[d] + 2.0 * region;
          if (!(lower[d] <= upper[d])) {
            return best;
          }
        }
        // Every point which satisfies the constraints is better than one which doesn't, and of
        // those the one with the smaller violation. Of equal optima the one next to the origin.
        final MultivariateFunction cost = point -> {
          final double violationOfPoint = violated.value(point);
          if (!(violationOfPoint <= tolerance)) {
            return 1e100 * (1.0 + violationOfPoint);
          }
          final double value = func.value(point);
          return (minimize ? value : -value) + 1e-9 * norm(point) / region;
        };
        DifferentialEvolution.Result global = DifferentialEvolution.minimize(cost, lower, upper,
            true, null, populationSize(dimension), GLOBAL_GENERATIONS, GLOBAL_SEED + k);
        boolean improved = false;
        if (global != null) {
          final IAST point = rules(variables, global.point);
          IASTAppendable specs = F.ListAlloc(dimension);
          for (int d = 0; d < dimension; d++) {
            specs.append(F.list(variables.get(d), F.num(global.point[d])));
          }
          final boolean isResult = !equations && violated.value(global.point) == 0.0;
          for (IExpr candidate : new IExpr[] {
              isResult ? F.list(F.num(func.value(global.point)), point) : F.NIL,
              localSearch(function, constraints, specs, true, search.engine)}) {
            if (candidate.isPresent()
                && isFeasible(constraints, (IAST) candidate.second(), search.engine)) {
              final double value = candidate.first().evalfNaN();
              final double candidateCost = minimize ? value : -value;
              if (improved ? candidateCost < bestCost : isBetter(candidateCost, bestCost)) {
                best = candidate;
                bestCost = candidateCost;
                improved = true;
              }
            }
          }
        }
        if (!improved && k >= CONSTRAINED_START_REGIONS.length) {
          break;
        }
      }
      return best;
    }

    /**
     * The half widths of the regions of the population searches under constraints. They need one
     * more than the searches without: a constraint often moves the optimum out of the first.
     */
    private static final double[] CONSTRAINED_START_REGIONS = {3.0, 10.0, 30.0};

    /** The largest distance of a variable from its bound, or from 0 if it has none. */
    private static double distance(List<IExpr> variables, IExpr optimum, double[][] bounds) {
      double distance = 0.0;
      for (IExpr rule : (IAST) optimum.second()) {
        final int d = variables.indexOf(rule.first());
        if (d < 0) {
          return Double.NaN;
        }
        if (Double.isFinite(bounds[d][0]) && Double.isFinite(bounds[d][1])) {
          continue;
        }
        final double origin = Double.isFinite(bounds[d][0]) ? bounds[d][0]
            : Double.isFinite(bounds[d][1]) ? bounds[d][1] : 0.0;
        distance = Math.max(distance, Math.abs(rule.second().evalfNaN() - origin));
      }
      return distance;
    }

    /** The magnitudes of the sample points of {@link #sampledSearch}. */
    private static final double[] SAMPLE_MAGNITUDES =
        {0.01, 0.1, 0.5, 2.0, 5.0, 10.0, 30.0, 100.0, 300.0, 1000.0};

    /**
     * The optimum of one variable searched from the best sample point at which the constraints hold
     * and the objective is a number.
     *
     * @return {@link F#NIL} if there is no such point or no local search from it ends
     */
    private @AllowNIL IExpr sampledSearch(IExpr function, IExpr constraints, Search search) {
      final IExpr variable = search.vars.getArrayList().get(0);
      final boolean minimize = getGoalType() == GoalType.MINIMIZE;
      final MultivariateFunction func = search.objective(function, minimize);
      double start = Double.NaN;
      double startCost = Double.POSITIVE_INFINITY;
      for (double magnitude : SAMPLE_MAGNITUDES) {
        for (double x : new double[] {magnitude, -magnitude}) {
          search.engine.checkTimeLimit();
          double value = func.value(new double[] {x});
          double cost = minimize ? value : -value;
          if (Double.isFinite(cost) && cost < startCost && isFeasible(constraints,
              rules(search.vars.getArrayList(), new double[] {x}), search.engine)) {
            start = x;
            startCost = cost;
          }
        }
      }
      if (Double.isNaN(start)) {
        return F.NIL;
      }
      IExpr result = localSearch(function, constraints, F.list(F.list(variable, F.num(start))),
          true, search.engine);
      if (result.isPresent()
          && isFeasible(constraints, (IAST) result.second(), search.engine)
          && !Double.isNaN(result.first().evalfNaN())) {
        return result;
      }
      return F.NIL;
    }

    /**
     * <code>true</code> if the local constrained search ran away to points which satisfy the
     * constraints and where the objective keeps falling (for <code>NMaximize</code> rising):
     * <code>NMaximize({x*y, x+y<=7}, {x,y})</code> has no maximum, its search ended at
     * <code>x == y == -2.8*10^14</code>.
     *
     * @param best the result <code>{value, {x -> x0, ...}}</code> of the local search
     */
    private boolean ranAway(IExpr function, IExpr constraints, IExpr best, Search search) {
      final List<IExpr> variables = search.vars.getArrayList();
      final IAST rules = (IAST) best.second();
      final double[] point = new double[variables.size()];
      for (int d = 0; d < point.length; d++) {
        IExpr variable = variables.get(d);
        IExpr value = F.NIL;
        for (IExpr rule : rules) {
          if (rule.first().equals(variable)) {
            value = rule.second();
          }
        }
        double v = value.isPresent() ? value.evalfNaN() : Double.NaN;
        if (!Double.isFinite(v)) {
          return false;
        }
        point[d] = v;
      }
      final MultivariateFunction func = new MultiVariateNumerical(function, search.listOfVariables);
      final MultivariateFunction cost =
          getGoalType() == GoalType.MINIMIZE ? func : p -> -func.value(p);
      final double pointCost = cost.value(point);
      if (Double.isNaN(pointCost)) {
        return false;
      }
      return isUnbounded(cost, point, pointCost, cost.value(new double[point.length]),
          p -> isFeasible(constraints, rules(variables, p), search.engine));
    }

    /**
     * Test if no point satisfies the conjunction <code>constraints</code>: the least violation of
     * the constraints, which a population search finds, is not zero.
     * <code>x^2+y^2<=1 && x+y>=3</code> has no point.
     *
     * @return <code>false</code> if a point satisfies the constraints, or if their violation cannot
     *         be measured
     */
    private boolean hasNoFeasiblePoint(IExpr constraints, Search search) {
      final IExpr violation = violationOf(constraints);
      if (violation.isNIL()) {
        return false;
      }
      final MultivariateFunction func =
          new MultiVariateNumerical(violation, search.listOfVariables);
      final int dimension = search.vars.size();
      final double[] lower = new double[dimension];
      final double[] upper = new double[dimension];
      double least = Double.POSITIVE_INFINITY;
      for (int k = 0; k < GLOBAL_START_REGIONS.length; k++) {
        java.util.Arrays.fill(lower, -GLOBAL_START_REGIONS[k]);
        java.util.Arrays.fill(upper, GLOBAL_START_REGIONS[k]);
        DifferentialEvolution.Result global = DifferentialEvolution.minimize(func, lower, upper,
            true, null, populationSize(dimension), GLOBAL_GENERATIONS, GLOBAL_SEED + k);
        if (global != null) {
          least = Math.min(least, func.value(global.point));
        }
      }
      // the squares of the violations: a point on the boundary of a feasible set is far below
      return least > FEASIBILITY_TOLERANCE && !Double.isInfinite(least);
    }

    /**
     * The sum of the squares of the amounts by which a point violates the relations of the
     * conjunction <code>constraints</code>, see {@link #isFeasible(IExpr, IAST, EvalEngine)}.
     *
     * @return {@link F#NIL} if a conjunct is no relation which can be measured
     */
    private static @AllowNIL IExpr violationOf(IExpr constraints) {
      IAST conjuncts = constraints.isAnd() ? (IAST) constraints : F.And(constraints);
      IASTAppendable sum = F.PlusAlloc(conjuncts.size());
      for (int i = 1; i < conjuncts.size(); i++) {
        IExpr conjunct = conjuncts.get(i);
        final boolean less = conjunct.isAST(S.Less) || conjunct.isAST(S.LessEqual);
        final boolean greater = conjunct.isAST(S.Greater) || conjunct.isAST(S.GreaterEqual);
        final boolean equal = conjunct.isAST(S.Equal);
        if ((!less && !greater && !equal) || conjunct.argSize() < 2) {
          return F.NIL;
        }
        IAST relation = (IAST) conjunct;
        for (int j = 2; j < relation.size(); j++) {
          IExpr difference = F.Subtract(relation.get(j - 1), relation.get(j));
          if (equal) {
            sum.append(F.Sqr(difference));
          } else {
            // a <= b is violated by Max(0, a-b), a >= b by Max(0, b-a)
            sum.append(F.Sqr(F.Max(F.C0, less ? difference : F.Negate(difference))));
          }
        }
      }
      return sum.oneIdentity0();
    }

    private @AllowNIL IExpr localSearch(IExpr function, IExpr constraints, IAST specs, boolean quiet,
        EvalEngine engine) {
      final IAST problem = F.list(function, constraints);
      IAST search = F.binaryAST2(getGoalType() == GoalType.MINIMIZE ? S.FindMinimum : S.FindMaximum,
          problem, specs);
      IExpr result = quiet ? engine.evalQuiet(search) : engine.evaluate(search);
      if (result.isList2() && result.first().isReal() && result.second().isListOfRules()) {
        return result;
      }
      return F.NIL;
    }

    /**
     * The global optimum on a box: scan the box, and start the local constrained search from the
     * best points of the scan which satisfy the constraints.
     * <code>NMaximize({x*Cos(x), 0<=x<=16}, x)</code> is <code>12.6</code> at
     * <code>x == 12.6</code>, where the search from the origin stopped at the first local maximum
     * <code>0.56</code>.
     */
    private @AllowNIL IExpr boxOptimum(IExpr function, IExpr constraints, double[][] box, boolean onlyBounds,
        Search search) {
      final EvalEngine engine = search.engine;
      final List<IExpr> variables = search.vars.getArrayList();
      final int dimension = variables.size();
      final boolean minimize = getGoalType() == GoalType.MINIMIZE;
      final MultivariateFunction func = search.objective(function, minimize);
      final int perDimension =
          dimension == 1 ? 1000 : dimension == 2 ? 61 : dimension == 3 ? 15 : 0;
      final int samples = perDimension == 0 ? 4000 : (int) Math.pow(perDimension, dimension);
      double[][] points = new double[samples][];
      double[] values = new double[samples];
      int count = 0;
      double[] point = new double[dimension];
      for (int k = 0; k < samples; k++) {
        int index = k;
        for (int d = 0; d < dimension; d++) {
          double fraction;
          if (perDimension == 0) {
            fraction = halton(k + 1, PRIMES[d % PRIMES.length]);
          } else {
            fraction = (index % perDimension + 0.5) / perDimension;
            index /= perDimension;
          }
          point[d] = box[d][0] + fraction * (box[d][1] - box[d][0]);
        }
        double value;
        try {
          value = func.value(point);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          continue;
        }
        if (Double.isNaN(value) || Double.isInfinite(value)) {
          continue;
        }
        points[count] = point.clone();
        values[count++] = minimize ? value : -value;
      }
      // the best points of the scan first; the starts are taken apart from each other, so that
      // they are not all in the one basin which has the best samples
      Integer[] order = new Integer[count];
      for (int i = 0; i < count; i++) {
        order[i] = i;
      }
      final double[] sortValues = values;
      java.util.Arrays.sort(order, (a, b) -> Double.compare(sortValues[a], sortValues[b]));
      final double separation = perDimension == 0 ? 0.1 : 2.5 / perDimension;
      double[][] bestPoints = new double[MAX_BOX_STARTS][];
      int found = 0;
      int tested = 0;
      for (int i = 0; i < count && found < MAX_BOX_STARTS && tested < 40 * MAX_BOX_STARTS; i++) {
        double[] candidate = points[order[i]];
        boolean apart = true;
        for (int j = 0; j < found && apart; j++) {
          double distance = 0.0;
          for (int d = 0; d < dimension; d++) {
            double width = box[d][1] - box[d][0];
            distance = Math.max(distance,
                width == 0.0 ? 0.0 : Math.abs(candidate[d] - bestPoints[j][d]) / width);
          }
          apart = distance > separation;
        }
        if (!apart) {
          continue;
        }
        tested++;
        if (isFeasible(constraints, rules(variables, candidate), engine)) {
          bestPoints[found++] = candidate;
        }
      }
      if (found == 0) {
        // no point of the scan satisfies the constraints: the middle of the box is the start
        bestPoints[0] = new double[dimension];
        for (int d = 0; d < dimension; d++) {
          bestPoints[0][d] = 0.5 * (box[d][0] + box[d][1]);
        }
        found = 1;
      }
      IExpr best = F.NIL;
      boolean violated = false;
      for (int k = 0; k < found; k++) {
        if (onlyBounds) {
          // the box is all there is: a deterministic local search inside of it, where the bounded
          // method of FindMinimum is a randomized one
          double[] local = boxLocalSearch(func, box, bestPoints[k], minimize,
              perDimension == 0 ? 0.05 : 1.0 / perDimension);
          if (local != null) {
            best = better(best, F.list(F.num(func.value(local)), rules(variables, local)));
            continue;
          }
        }
        IASTAppendable specs = F.ListAlloc(dimension);
        for (int d = 0; d < dimension; d++) {
          specs.append(F.list(variables.get(d), F.num(bestPoints[k][d])));
        }
        IExpr result = localSearch(function, constraints, specs, true, engine);
        if (result.isPresent()) {
          if (isFeasible(constraints, (IAST) result.second(), engine)) {
            best = better(best, result);
          } else {
            violated = true;
          }
        }
      }
      if (onlyBounds && dimension >= 2) {
        // The scan is thin in a box of many variables, and its local searches start in the best
        // cells only: of the 5 variables of a Schwefel function one stayed in the wrong basin. A
        // population search finds the basin; its result is the answer only if it is better.
        best = boxGlobalSearch(func, box, best, search);
      }
      if (best.isNIL() && violated) {
        search.infeasible = true;
      }
      return best;
    }

    private IExpr boxGlobalSearch(MultivariateFunction func, double[][] box, IExpr best,
        Search search) {
      final List<IExpr> variables = search.vars.getArrayList();
      final int dimension = box.length;
      final boolean minimize = getGoalType() == GoalType.MINIMIZE;
      final MultivariateFunction cost = minimize ? func : point -> -func.value(point);
      double[] lower = new double[dimension];
      double[] upper = new double[dimension];
      for (int d = 0; d < dimension; d++) {
        lower[d] = box[d][0];
        upper[d] = box[d][1];
        if (!(upper[d] > lower[d])) {
          return best;
        }
      }
      double bestCost = Double.POSITIVE_INFINITY;
      if (best.isPresent()) {
        double value = best.first().evalf();
        bestCost = minimize ? value : -value;
      }
      for (int k = 0; k < BOX_GLOBAL_RUNS; k++) {
        DifferentialEvolution.Result global = DifferentialEvolution.minimize(cost, lower, upper,
            true, null, populationSize(dimension), GLOBAL_GENERATIONS, GLOBAL_SEED + 16 + k);
        if (global == null) {
          continue;
        }
        double[] candidate = global.point;
        double candidateCost = global.value;
        double[] polished = boxLocalSearch(func, box, candidate, minimize, 0.01);
        if (polished != null) {
          double polishedCost = cost.value(polished);
          if (polishedCost <= candidateCost) {
            candidate = polished;
            candidateCost = polishedCost;
          }
        }
        if (isBetter(candidateCost, bestCost)) {
          bestCost = candidateCost;
          best = F.list(F.num(func.value(candidate)), rules(variables, candidate));
        }
      }
      return best;
    }

    /** The number of population searches in a box, each with random numbers of its own. */
    private static final int BOX_GLOBAL_RUNS = 2;

    /**
     * The local optimum of <code>func</code> in the box next to <code>start</code>: Brent's method
     * on the neighbouring cells of the scan for one variable, Powell's BOBYQA method for more.
     *
     * @param cell the size of a cell of the scan, as a fraction of the width of the box
     * @return <code>null</code> if the search fails
     */
    private static double[] boxLocalSearch(MultivariateFunction func, double[][] box,
        double[] start, boolean minimize, double cell) {
      final int dimension = start.length;
      final double[] width = new double[dimension];
      for (int d = 0; d < dimension; d++) {
        width[d] = box[d][1] - box[d][0];
        if (!(width[d] > 0.0)) {
          return null;
        }
      }
      try {
        if (dimension == 1) {
          double left = Math.max(box[0][0], start[0] - cell * width[0]);
          double right = Math.min(box[0][1], start[0] + cell * width[0]);
          UnivariatePointValuePair result =
              new BrentOptimizer(1e-12, 1e-14).optimize(new MaxEval(10000),
                  new UnivariateObjectiveFunction(t -> func.value(new double[] {t})),
                  minimize ? GoalType.MINIMIZE : GoalType.MAXIMIZE,
                  new SearchInterval(left, right, Math.min(right, Math.max(left, start[0]))));
          return new double[] {result.getPoint()};
        }
        // in the coordinates u of the unit cube, so that one trust region radius fits every
        // variable
        final MultivariateFunction scaled = u -> {
          double[] x = new double[dimension];
          for (int d = 0; d < dimension; d++) {
            x[d] = box[d][0] + Math.min(1.0, Math.max(0.0, u[d])) * width[d];
          }
          return func.value(x);
        };
        double[] u0 = new double[dimension];
        double[] zeros = new double[dimension];
        double[] ones = new double[dimension];
        for (int d = 0; d < dimension; d++) {
          u0[d] = (start[d] - box[d][0]) / width[d];
          ones[d] = 1.0;
        }
        PointValuePair result = new BOBYQAOptimizer(2 * dimension + 1, Math.min(0.25, cell), 1e-12)
            .optimize(new MaxEval(20000), new ObjectiveFunction(scaled),
                minimize ? GoalType.MINIMIZE : GoalType.MAXIMIZE, new InitialGuess(u0),
                new SimpleBounds(zeros, ones));
        double[] u = result.getPointRef();
        double[] x = new double[dimension];
        for (int d = 0; d < dimension; d++) {
          x[d] = box[d][0] + Math.min(1.0, Math.max(0.0, u[d])) * width[d];
        }
        return x;
      } catch (org.hipparchus.exception.MathRuntimeException mre) {
        return null;
      }
    }

    private static final int[] PRIMES = {2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37};

    /** The <code>index</code>-th member of the Halton sequence to the given base. */
    private static double halton(int index, int base) {
      double result = 0.0;
      double fraction = 1.0 / base;
      for (int i = index; i > 0; i /= base) {
        result += fraction * (i % base);
        fraction /= base;
      }
      return result;
    }

    private static IAST rules(List<IExpr> variables, double[] point) {
      return F.mapRange(0, variables.size(), i -> F.Rule(variables.get(i), F.num(point[i])));
    }

    /**
     * The interval of every variable which the constraints state as bounds of the single variable,
     * like <code>0 <= x <= 16</code> or <code>x >= -3 && x < 5</code>.
     *
     * @param onlyBounds is set to <code>true</code> if the constraints are such bounds only
     * @return <code>{{lower, upper}, ...}</code> in the order of the variables; a bound which is not
     *         stated is infinite
     */
    private static double[][] bounds(IExpr constraints, List<IExpr> variables, boolean[] onlyBounds,
        EvalEngine engine) {
      onlyBounds[0] = true;
      final int n = variables.size();
      double[][] box = new double[n][];
      for (int i = 0; i < n; i++) {
        box[i] = new double[] {Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY};
      }
      IAST conjuncts = constraints.isAnd() ? (IAST) constraints : F.And(constraints);
      for (int i = 1; i < conjuncts.size(); i++) {
        IExpr conjunct = conjuncts.get(i);
        if (conjunct.isTrue()) {
          continue;
        }
        if (!conjunct.isAST() || conjunct.argSize() < 2) {
          onlyBounds[0] = false;
          continue;
        }
        final boolean less = conjunct.isAST(S.Less) || conjunct.isAST(S.LessEqual);
        if (!less && !conjunct.isAST(S.Greater) && !conjunct.isAST(S.GreaterEqual)) {
          onlyBounds[0] = false;
          continue;
        }
        IAST relation = (IAST) conjunct;
        for (int j = 1; j < relation.argSize(); j++) {
          // smaller <= larger
          IExpr smaller = less ? relation.get(j) : relation.get(j + 1);
          IExpr larger = less ? relation.get(j + 1) : relation.get(j);
          boolean bound = false;
          int variable = variables.indexOf(larger);
          if (variable >= 0) {
            double lower = engine.evalN(smaller).evalfNaN();
            if (!Double.isNaN(lower)) {
              box[variable][0] = Math.max(box[variable][0], lower);
              bound = true;
            }
          }
          variable = variables.indexOf(smaller);
          if (variable >= 0) {
            double upper = engine.evalN(larger).evalfNaN();
            if (!Double.isNaN(upper)) {
              box[variable][1] = Math.min(box[variable][1], upper);
              bound = true;
            }
          }
          if (!bound) {
            onlyBounds[0] = false;
          }
        }
      }
      return box;
    }

    /** <code>true</code> if every variable has a finite interval which isn't empty. */
    private static boolean isFiniteBox(double[][] bounds) {
      for (double[] bound : bounds) {
        if (Double.isInfinite(bound[0]) || Double.isInfinite(bound[1]) || bound[0] > bound[1]) {
          return false;
        }
      }
      return true;
    }

    /**
     * Test a point against the conjunction <code>constraints</code>, with the tolerance a numerical
     * solution on the boundary needs.
     */
    private static boolean isFeasible(IExpr constraints, IAST rules, EvalEngine engine) {
      IAST conjuncts = constraints.isAnd() ? (IAST) constraints : F.And(constraints);
      for (int i = 1; i < conjuncts.size(); i++) {
        IExpr conjunct = conjuncts.get(i);
        if (!conjunct.isAST() || conjunct.argSize() < 2) {
          continue;
        }
        final boolean less = conjunct.isAST(S.Less) || conjunct.isAST(S.LessEqual);
        final boolean equal = conjunct.isAST(S.Equal);
        if (!less && !equal && !conjunct.isAST(S.Greater) && !conjunct.isAST(S.GreaterEqual)) {
          continue;
        }
        IAST relation = (IAST) conjunct;
        double previous = engine.evalN(F.subst(relation.arg1(), rules)).evalfNaN();
        for (int j = 2; j < relation.size(); j++) {
          double next = engine.evalN(F.subst(relation.get(j), rules)).evalfNaN();
          if (Double.isNaN(previous) || Double.isNaN(next)) {
            return false;
          }
          double tolerance =
              FEASIBILITY_TOLERANCE * Math.max(1.0, Math.max(Math.abs(previous), Math.abs(next)));
          double difference = next - previous;
          if (equal ? Math.abs(difference) > tolerance
              : less ? difference < -tolerance : difference > tolerance) {
            return false;
          }
          previous = next;
        }
      }
      return true;
    }

    /** <code>true</code> if a conjunct of <code>constraints</code> is <code>variable == n</code> */
    private static boolean isFixed(IExpr constraints, IExpr variable) {
      if (constraints.isAnd()) {
        return ((IAST) constraints).exists(c -> isFixed(c, variable));
      }
      return constraints.isAST(S.Equal, 3) && constraints.first().equals(variable)
          && constraints.second().isInteger();
    }

    /** <code>constraints && relation</code> as one flat conjunction */
    private static IExpr and(IExpr constraints, IExpr relation) {
      if (constraints.isTrue()) {
        return relation;
      }
      if (constraints.isAnd()) {
        return ((IAST) constraints).appendClone(relation);
      }
      return F.And(constraints, relation);
    }

    /** A problem of the branch and bound search and the optimum of the one it is a part of. */
    private static final class BranchNode {
      final IExpr constraints;
      final IAST parentPoint;

      BranchNode(IExpr constraints, IAST parentPoint) {
        this.constraints = constraints;
        this.parentPoint = parentPoint;
      }
    }

    /**
     * The optimum with integer values for the <code>integerVariables</code> by branch and bound:
     * solve the problem without the integer conditions, and where an integer variable comes out as
     * <code>v</code> with a fractional part, solve the two problems with <code>x <= Floor(v)</code>
     * and with <code>x >= Ceiling(v)</code>. The global search runs for the first problem only: the
     * parts of it start their local searches at its optimum as well.
     */
    private @AllowNIL IExpr branchAndBound(IExpr function, IExpr constraints, List<IExpr> integerVariables,
        Search search) {
      final boolean minimize = getGoalType() == GoalType.MINIMIZE;
      IExpr incumbent = F.NIL;
      java.util.ArrayDeque<BranchNode> open = new java.util.ArrayDeque<BranchNode>();
      open.push(new BranchNode(constraints, F.NIL));
      while (!open.isEmpty() && search.nodes < MAX_BRANCH_AND_BOUND_NODES) {
        search.engine.checkTimeLimit();
        search.nodes++;
        final BranchNode next = open.pop();
        final IExpr node = next.constraints;
        final IExpr relaxed;
        search.parentPoint = next.parentPoint;
        try {
          relaxed = optimum(function, node, search);
        } finally {
          search.parentPoint = F.NIL;
        }
        if (relaxed.isNIL()) {
          continue;
        }
        if (isUnboundedResult(relaxed)) {
          // a relaxation which runs away along a ray runs away on its integer points as well
          return relaxed;
        }
        if (incumbent.isPresent()) {
          double bound = relaxed.first().evalf();
          double value = incumbent.first().evalf();
          if (minimize ? bound >= value : bound <= value) {
            // no integer point of this node is better than the one which is known
            continue;
          }
        }
        IAST rules = (IAST) relaxed.second();
        IExpr fractional = F.NIL;
        double fractionalValue = 0.0;
        for (int i = 1; i < rules.size(); i++) {
          IExpr variable = rules.get(i).first();
          if (integerVariables.contains(variable)) {
            double v = rules.get(i).second().evalf();
            if (Math.abs(v - Math.rint(v)) > FEASIBILITY_TOLERANCE) {
              fractional = variable;
              fractionalValue = v;
              break;
            }
          }
        }
        if (fractional.isNIL()) {
          // an integer point: write the integer variables as integers
          IASTAppendable integerRules = F.ListAlloc(rules.argSize());
          for (int i = 1; i < rules.size(); i++) {
            IExpr variable = rules.get(i).first();
            integerRules.append(integerVariables.contains(variable)
                ? F.Rule(variable, F.ZZ(Math.round(rules.get(i).second().evalf())))
                : rules.get(i));
          }
          if (search.engine.evalQuiet(F.subst(node, integerRules)).isFalse()) {
            // the relaxed point is only next to the integer point, which violates a strict
            // inequality like x < 2: split an integer variable which is not fixed yet into
            // x <= r-1, x == r and x >= r+1 around its rounded value r. Every branch removes
            // the value r or fixes the variable, so the search cannot repeat a node.
            for (int i = 1; i < rules.size(); i++) {
              IExpr variable = rules.get(i).first();
              if (integerVariables.contains(variable) && !isFixed(node, variable)) {
                IInteger r = (IInteger) integerRules.get(i).second();
                open.push(
                    new BranchNode(and(node, F.LessEqual(variable, r.subtract(F.C1))), rules));
                open.push(
                    new BranchNode(and(node, F.GreaterEqual(variable, r.add(F.C1))), rules));
                open.push(new BranchNode(and(node, F.Equal(variable, r)), rules));
                break;
              }
            }
            continue;
          } else {
            IExpr value = search.engine.evalN(F.subst(function, integerRules));
            if (value.isReal()) {
              incumbent = better(incumbent, F.list(value, integerRules));
            }
            continue;
          }
        }
        IExpr upper = F.LessEqual(fractional, F.ZZ((long) Math.floor(fractionalValue)));
        IExpr lower = F.GreaterEqual(fractional, F.ZZ((long) Math.ceil(fractionalValue)));
        open.push(new BranchNode(and(node, upper), rules));
        open.push(new BranchNode(and(node, lower), rules));
      }
      if (incumbent.isPresent()) {
        // a branch without points is no failure once an integer point is known
        search.infeasible = false;
      }
      return incumbent;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  /**
   * <code>NMinValue</code>, <code>NMaxValue</code>, <code>NArgMin</code> and <code>NArgMax</code>:
   * the value or the position of the global extremum which <code>NMinimize</code> or
   * <code>NMaximize</code> finds with the same arguments and options. The constraints may also be
   * an argument of their own: <code>NArgMin(f, cons, vars)</code> is
   * <code>NArgMin({f, cons}, vars)</code>.
   */
  private static final class GlobalExtremum extends NMinimize {
    private final GoalType goal;
    private final boolean value;

    GlobalExtremum(GoalType goal, boolean value) {
      this.goal = goal;
      this.value = value;
    }

    @Override
    protected GoalType getGoalType() {
      return goal;
    }

    @Override
    protected int maximalArguments() {
      return 3;
    }

    @Override
    protected @AllowNIL IExpr result(IExpr optimum, IExpr variables) {
      if (value) {
        return optimum.isList2() && optimum.second().isListOfRules() ? optimum.first() : F.NIL;
      }
      return argumentValues(optimum, variables);
    }
  }

  /**
   * <code>FindMinValue</code>, <code>FindMaxValue</code>, <code>FindArgMin</code> and
   * <code>FindArgMax</code>: the value or the position of the local extremum which
   * <code>FindMinimum</code> or <code>FindMaximum</code> finds with the same arguments and options.
   */
  private static final class FindLocalExtremum
      extends org.matheclipse.core.reflection.system.FindMinimum {
    private final GoalType goal;
    private final boolean value;

    FindLocalExtremum(GoalType goal, boolean value) {
      this.goal = goal;
      this.value = value;
    }

    @Override
    protected GoalType goalType() {
      return goal;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr extremum = super.evaluate(ast, argSize, options, engine, originalAST);
      if (extremum.isList2() && extremum.second().isListOfRules()) {
        return value ? extremum.first() : argumentPart(extremum);
      }
      return F.NIL;
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  private MinMaxFunctions() {}
}
