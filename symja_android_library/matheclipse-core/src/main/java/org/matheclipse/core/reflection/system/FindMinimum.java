package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.hipparchus.linear.LUDecomposition;
import org.hipparchus.analysis.MultivariateFunction;
import org.hipparchus.analysis.UnivariateFunction;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalArgumentException;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.ArrayRealVector;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.RealVector;
import org.hipparchus.optim.ConvergenceChecker;
import org.hipparchus.optim.InitialGuess;
import org.hipparchus.optim.MaxEval;
import org.hipparchus.optim.MaxIter;
import org.hipparchus.optim.OptimizationData;
import org.hipparchus.optim.PointValuePair;
import org.hipparchus.optim.SimpleBounds;
import org.hipparchus.optim.SimpleValueChecker;
import org.hipparchus.optim.nonlinear.scalar.GoalType;
import org.hipparchus.optim.nonlinear.scalar.ObjectiveFunction;
import org.hipparchus.optim.nonlinear.scalar.ObjectiveFunctionGradient;
import org.hipparchus.optim.nonlinear.scalar.gradient.NonLinearConjugateGradientOptimizer;
import org.hipparchus.optim.nonlinear.scalar.gradient.NonLinearConjugateGradientOptimizer.Formula;
import org.hipparchus.optim.nonlinear.scalar.noderiv.BOBYQAOptimizer;
import org.hipparchus.optim.nonlinear.scalar.noderiv.CMAESOptimizer;
import org.hipparchus.optim.nonlinear.scalar.noderiv.CMAESOptimizer.PopulationSize;
import org.hipparchus.optim.nonlinear.scalar.noderiv.CMAESOptimizer.Sigma;
import org.hipparchus.optim.nonlinear.vector.constrained.ConstraintOptimizer;
import org.hipparchus.optim.nonlinear.vector.constrained.EqualityConstraint;
import org.hipparchus.optim.nonlinear.vector.constrained.InequalityConstraint;
import org.hipparchus.optim.nonlinear.vector.constrained.LagrangeSolution;
import org.hipparchus.optim.nonlinear.vector.constrained.LinearEqualityConstraint;
import org.hipparchus.optim.nonlinear.vector.constrained.LinearInequalityConstraint;
import org.hipparchus.optim.nonlinear.vector.constrained.SQPOptimizerS2;
import org.hipparchus.optim.nonlinear.vector.constrained.SQPOption;
import org.hipparchus.optim.univariate.BrentOptimizer;
import org.hipparchus.optim.univariate.SearchInterval;
import org.hipparchus.optim.univariate.UnivariateObjectiveFunction;
import org.hipparchus.optim.univariate.UnivariatePointValuePair;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.RandomFunctions;
import org.matheclipse.core.convert.Convert;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.AssignedSymbols;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.MultiVariateNumerical;
import org.matheclipse.core.generic.MultiVariateVectorGradient;
import org.matheclipse.core.generic.Predicates;
import org.matheclipse.core.generic.TwiceDifferentiableMultiVariateNumerical;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.optim.PowellSearch;
import org.matheclipse.core.numerics.optim.ConvexQuadraticProgram;
import org.matheclipse.core.numerics.optim.LocalConstrainedMinimizer;
import org.matheclipse.core.optimization.ProblemPrecision;

/**
 * <pre>
 * <code>FindMinimum(f, {x, xstart})
 * </code>
 * </pre>
 * 
 * <p>
 * searches for a local numerical minimum of <code>f</code> for the variable <code>x</code> and the
 * start value <code>xstart</code>.
 * </p>
 * 
 * <pre>
 * <code>FindMinimum(f, {x, xstart}, Method-&gt;methodName)
 * </code>
 * </pre>
 * 
 * <p>
 * searches for a local numerical minimum of <code>f</code> for the variable <code>x</code> and the
 * start value <code>xstart</code>, with one of the following method names:
 * </p>
 * 
 * <pre>
 * <code>FindMinimum(f, {{x, xstart},{y, ystart},...})
 * </code>
 * </pre>
 * 
 * <p>
 * searches for a local numerical minimum of the multivariate function <code>f</code> for the
 * variables <code>x, y,...</code> and the corresponding start values
 * <code>xstart, ystart,...</code>.
 * </p>
 *
 * <pre>
 * <code>FindMinimum(f, {x, xstart}, {y, ystart}, ...)
 * </code>
 * </pre>
 *
 * <p>
 * is the same search with one search specification per argument.
 * </p>
 *
 * <pre>
 * <code>FindMinimum({f, constraints}, {{x, xstart},{y, ystart},...})
 * </code>
 * </pre>
 *
 * <p>
 * searches for a local numerical minimum subject to the <code>constraints</code>. Without a
 * <code>Method</code> the search starts at the start values: the linear equations are solved for
 * some of the variables, every other equation determines one more variable implicitly, and the
 * search over the remaining variables stays strictly inside the inequalities; an inequality the
 * search ends up at is then imposed as an equation. With a <code>Method</code>, bounds of a single
 * variable like <code>x&gt;=1</code> are taken by the methods &quot;CMAES&quot; and
 * &quot;BOBYQA&quot;; other equations and inequalities like <code>x+y&gt;=4</code> or
 * <code>x^2+y^2&lt;3</code> need the &quot;SequentialQuadratic&quot; method and must be
 * symbolically differentiable. <code>&lt;</code> and <code>&gt;</code> are read as
 * <code>&lt;=</code> and <code>&gt;=</code>. A constraint can also be
 * <code>Element({x,y,...}, region)</code> (the inequalities of <code>RegionMember</code>),
 * <code>Element(x, Interval({a,b}))</code>,
 * <code>Element(x, IntervalData({a,Less,LessEqual,b}))</code>,
 * <code>Element(x, Reals)</code> or a vector inequality like
 * <code>VectorGreaterEqual({{x,y},{a,b}})</code>. With a disjunction (<code>Or</code>,
 * <code>Not</code> of a conjunction, <code>x != a</code>, a union of intervals) the result is the
 * best extremum of its branches; an extremum on the excluded point of <code>x != a</code> is
 * reported next to it. With integer variables <code>Element(x, Integers)</code> the result is the
 * integer optimum of <code>NMinimize</code>.
 * </p>
 *
 * <pre>
 * <code>FindMinimum(f, Element(x, domain))
 * </code>
 * </pre>
 *
 * <p>
 * is the search for a local minimum of one variable in the <code>domain</code>, the same as
 * <code>FindMinimum({f, Element(x, domain)}, x)</code>.
 * </p>
 * <p>
 * A search specification can be <code>x</code> or <code>{x}</code> (start value chosen
 * automatically), <code>{x, xstart}</code>, <code>{x, xstart, xstart2}</code> or
 * <code>{x, xstart, xmin, xmax}</code> (the search stays in <code>xmin&lt;=x&lt;=xmax</code>). The
 * variables are localized like in <code>Block</code>.
 * </p>
 * <p>
 * The option <code>MaxIterations</code> (default <code>100</code>) limits the iterations of a
 * method; <code>Automatic</code> and <code>Infinity</code> are possible values.
 * </p>
 * 
 * <p>
 * See
 * </p>
 * <ul>
 * <li><a href="https://en.wikipedia.org/wiki/Mathematical_optimization">Wikipedia - Mathematical
 * optimization</a></li>
 * <li><a href="https://en.wikipedia.org/wiki/Rosenbrock_function">Wikipedia - Rosenbrock
 * function</a></li>
 * </ul>
 * <h4>&quot;Powell&quot;</h4>
 * <p>
 * Implements <a href="https://en.wikipedia.org/wiki/Powell%27s_method">Powell's method</a>: line
 * searches along a set of directions, without derivatives.
 * </p>
 * <p>
 * This is the default method, if no <code>Method</code> is set.
 * </p>
 * <h4>&quot;ConjugateGradient&quot;</h4>
 * <p>
 * Implements the <a href=
 * "https://github.com/Hipparchus-Math/hipparchus/blob/main/hipparchus-optim/src/main/java/org/hipparchus/optim/nonlinear/scalar/gradient/NonLinearConjugateGradientOptimizer.java">Non-linear
 * conjugate gradient</a> optimizer.<br />
 * This is a derivative based method and the functions must be symbolically differentiable.
 * </p>
 * <h4>&quot;SequentialQuadratic&quot;</h4>
 * <p>
 * Implements the <a href=
 * "https://github.com/Hipparchus-Math/hipparchus/blob/main/hipparchus-optim/src/main/java/org/hipparchus/optim/nonlinear/vector/constrained/SQPOptimizerS2.java">Sequential
 * Quadratic Programming</a> optimizer.
 * </p>
 * <p>
 * This is a derivative, multivariate based method and the functions must be symbolically
 * differentiable.
 * </p>
 * <h4>&quot;BOBYQA&quot;</h4>
 * <p>
 * Implements <a href=
 * "https://github.com/Hipparchus-Math/hipparchus/blob/master/hipparchus-optim/src/main/java/org/hipparchus/optim/nonlinear/scalar/noderiv/BOBYQAOptimizer.java">Powell's
 * BOBYQA</a> optimizer (Bound Optimization BY Quadratic Approximation).
 * </p>
 * <p>
 * The &quot;BOBYQA&quot; method falls back to &quot;CMAES&quot; if the objective function has
 * dimension 1.
 * </p>
 * <h4>&quot;CMAES&quot;</h4>
 * <p>
 * Implements the <a href=
 * "https://github.com/Hipparchus-Math/hipparchus/blob/master/hipparchus-optim/src/main/java/org/hipparchus/optim/nonlinear/scalar/noderiv/CMAESOptimizer.java">Covariance
 * Matrix Adaptation Evolution Strategy (CMA-ES)</a> optimizer.
 * </p>
 * <h3>Examples</h3>
 * 
 * <pre>
 * <code>&gt;&gt; FindMinimum(Sin(x), {x, 0.5}) 
 * {-1.0,{x-&gt;-1.5708}}
 * 
 * &gt;&gt; FindMinimum(Sin(x)*Sin(2*y), {{x, 2}, {y, 2}}, Method -&gt; &quot;ConjugateGradient&quot;) 
 * {-1.0,{x-&gt;1.5708,y-&gt;2.35619}}        
 * </code>
 * </pre>
 */
public class FindMinimum extends AbstractFunctionOptionEvaluator {

  public static final String BOBYQA_METHOD = "BOBYQA";
  public static final String CMAES_METHOD = "CMAES";
  public static final String CONJUGATEGRADIENT_METHOD = "ConjugateGradient";

  /** The conjugate gradient method followed by Newton steps, for a sum of squares only. */
  private static final String LEVENBERG_MARQUARDT_METHOD = "LevenbergMarquardt";
  public static final String POWELL_METHOD = "Powell";
  public static final String SEQUENTIAL_QUADRATIC_METHOD = "SequentialQuadratic";

  private static final String[] METHODS = {POWELL_METHOD, CONJUGATEGRADIENT_METHOD,
      SEQUENTIAL_QUADRATIC_METHOD, BOBYQA_METHOD, CMAES_METHOD};

  /** Start value of a variable which has none in its search specification. */
  private static final double DEFAULT_START_VALUE = 1.999999999999999;

  /** Lower limit of the ceiling for the number of function evaluations. */
  private static final int MIN_EVALUATIONS = 10000;

  private static final int EVALUATIONS_PER_ITERATION = 100;

  /** A search which reaches a function value of this size ran away on an unbounded function. */
  private static final double DIVERGED = 1e300;

  /** The position of the inner point of a golden section search. */
  private static final double GOLDEN_SECTION = 0.5 * (3.0 - Math.sqrt(5.0));

  /**
   * The distance kept from the excluded points of <code>a != b</code>: an extremum which would be
   * there is reported next to them.
   */
  private static final double UNEQUAL_GAP = 1.0e-4;

  /** The most conjunctions of relations which the disjunctions among the constraints expand to. */
  private static final int MAX_BRANCHES = 64;

  /** The best value of a search stopped by MaxIterations which went off towards infinity. */
  private static final double RAN_AWAY = 1e100;

  /** The options which are accepted and have no influence on the result. */
  private static final String[] IGNORED_OPTIONS = {"Compiled", "PerformanceGoal"};

  @Override
  public IAST withoutIgnoredOptions(IAST ast) {
    return ProblemPrecision.withoutOptions(ast, 3, IGNORED_OPTIONS);
  }

  /** Report a <code>PerformanceGoal</code> which isn't known; the search goes on without it. */
  private static void checkPerformanceGoal(IAST ast, EvalEngine engine) {
    for (int i = 3; i < ast.size(); i++) {
      final IExpr option = ast.get(i);
      if (option.isRuleAST() && "PerformanceGoal".equalsIgnoreCase(option.first().toString())) {
        final IExpr goal = option.second();
        if (!goal.isAutomatic() && goal != S.$PerformanceGoal && !goal.isString("Speed")
            && !goal.isString("Quality")) {
          // The PerformanceGoal option specification `1` is not supported.
          Errors.printMessage(ast.topHead(), "nprf", F.list(goal), engine);
        }
        return;
      }
    }
  }

  @Override
  public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    if (argSize > 0 && argSize < ast.size()) {
      ast = ast.copyUntil(argSize + 1);
    }
    if (options.length > 3
        && !ProblemPrecision.isValidWorkingPrecision(ast.topHead(), options[3], engine)) {
      return F.NIL;
    }
    checkPerformanceGoal(originalAST, engine);
    ast = domainSpecification(ast, engine);
    if (ast == null) {
      return F.NIL;
    }
    int startKind = -1;
    for (int i = 2; i < ast.size(); i++) {
      IExpr start = ast.get(i);
      if (start.isList() && start.argSize() >= 2 && start.first().isSymbol()) {
        // {x, x0} and {x, x0, xmin, xmax} give one starting value, {x, x0, x1} two
        int kind = start.argSize() == 4 ? 2 : start.argSize();
        if (startKind < 0) {
          startKind = kind;
        } else if (kind != startKind) {
          // The form of start specification `1` in `2` is inconsistent with other start
          // specifications.
          return Errors.printMessage(ast.topHead(), "fdin", F.list(start, ast), engine);
        }
      }
    }
    try {
      IExpr result = findExtremum(ast, goalType(), engine, options);
      int precision =
          FindRoot.workingPrecision(options.length > 3 ? options[3] : S.MachinePrecision);
      if (precision > 0 && result.isList2() && result.second().isListOfRules()
          && ast.arg1().isList() && ast.arg1().argSize() >= 2) {
        // with constraints: Newton's method on the conditions of a constrained extremum
        IExpr problem = engine.evaluate(ast.arg1());
        ProblemPrecision.warn(ast.topHead(), problem, precision, engine);
        problem = ProblemPrecision.exact(problem, precision, engine);
        IExpr refined = refineConstrained(problem.first(),
            ((IAST) problem).rest().setAtCopy(0, S.List), (IAST) result.second(), precision,
            goalType() == GoalType.MAXIMIZE, engine);
        if (refined.isPresent()) {
          return refined;
        }
      }
      if (precision > 0 && result.isList2() && result.second().isListOfRules()
          && !ast.arg1().isList()) {
        // WorkingPrecision -> p for a search without constraints: the machine optimum is the start
        // of a Newton iteration with p digits for the stationary point
        IAST rules = (IAST) result.second();
        IExpr problem = engine.evaluate(ast.arg1());
        ProblemPrecision.warn(ast.topHead(), problem, precision, engine);
        IExpr function = ProblemPrecision.exact(problem, precision, engine);
        IAST gradient = F.mapRange(1, rules.size(), i -> F.D(function, rules.get(i).first()));
        IExpr exact =
            FindRoot.refineExact((IAST) engine.evaluate(gradient), rules, precision, engine);
        if (exact.isPresent()) {
          IAST exactRules = (IAST) exact;
          return F.list(
              ProblemPrecision.numeric(F.subst(function, exactRules), precision, engine),
              F.mapRange(1, exactRules.size(), i -> F.Rule(exactRules.get(i).first(),
                  ProblemPrecision.numeric(exactRules.get(i).second(), precision, engine))));
        }
      }
      return result;
    } catch (MathIllegalStateException mise) {
      if (mise.getSpecifier().equals(LocalizedCoreFormats.MAX_COUNT_EXCEEDED)) {
        Object[] parts = mise.getParts();
        if (parts != null && parts.length >= 1) {
          // Failed to converge to the requested accuracy or precision within `1` iterations.
          return Errors.printMessage(ast.topHead(), "cvmit", F.list(F.$str(parts[0].toString())),
              engine);
        }
      }
      // `1`.
      return Errors.printMessage(ast.topHead(), "error", F.list(F.$str(mise.getMessage())), engine);
    } catch (MathRuntimeException mre) {
      // `1`.
      return Errors.printMessage(ast.topHead(), "error", F.list(F.$str(mre.getMessage())), engine);
    }
  }

  /**
   * The search specification <code>Element(x, domain)</code> of one variable as the variable
   * <code>x</code> with the constraint <code>Element(x, domain)</code>:
   * <code>FindMinimum(f, Element(x, Interval({a, b})))</code> is
   * <code>FindMinimum({f, Element(x, Interval({a, b}))}, x)</code>. A list of variables
   * <code>Element({x, y}, region)</code> is no search specification.
   *
   * @return <code>ast</code> itself if its second argument has not this form, <code>null</code>
   *         after the message <code>ivar</code> for a list of variables
   */
  private static IAST domainSpecification(IAST ast, EvalEngine engine) {
    if (ast.argSize() < 2 || !ast.arg2().isAST(S.Element, 3)) {
      return ast;
    }
    IAST element = (IAST) ast.arg2();
    if (element.first().isList() || element.first().isAlternatives()) {
      // `1` is not a valid variable.
      Errors.printMessage(ast.topHead(), "ivar", F.List(element.first()), engine);
      return null;
    }
    if (!element.first().isVariable()) {
      return ast;
    }
    IExpr problem = ast.arg1().isList() ? ((IAST) ast.arg1()).appendClone(element)
        : F.list(ast.arg1(), element);
    return ast.setAtCopy(1, problem).setAtCopy(2, element.first());
  }

  /**
   * A machine extremum <code>rules</code> of <code>function</code> under <code>constraints</code>
   * refined to <code>precision</code> digits: Newton's method on the Lagrange conditions
   * <code>grad(f) + Sum(lambda_i*grad(g_i)) == 0</code>, <code>g_i == 0</code> of the equations
   * and of the inequalities which are active at the machine point, started there with the least
   * squares multipliers.
   *
   * @param constraints a list of relations, possibly joined by <code>And</code>
   * @param maximize the sign of the multipliers of the active inequalities
   * @return <code>{value, {x -> x1, ...}}</code>, or {@link F#NIL} if a constraint isn't a
   *         relation, the functions have no symbolic derivatives, the iteration doesn't settle, the
   *         refined point violates a constraint or a multiplier has the wrong sign
   */
  public static IExpr refineConstrained(IExpr function, IAST constraints, IAST rules, int precision,
      boolean maximize, EvalEngine engine) {
    final int n = rules.argSize();
    IAST variables = F.mapRange(1, n + 1, i -> rules.get(i).first());
    IASTAppendable conjunction = F.ast(S.And);
    for (IExpr constraint : constraints) {
      appendConstraints(engine.evaluate(constraint), conjunction, engine);
    }
    // with disjunctions: the conjunction of relations which holds at the machine point
    List<IAST> branches = disjunctiveBranches(conjunction, engine);
    if (branches == null) {
      return F.NIL;
    }
    IAST branch = branches.stream()
        .filter(b -> b.forAll(relation -> holdsAt(relation, rules, engine))).findFirst()
        .orElse(null);
    if (branch == null) {
      return F.NIL;
    }
    java.util.List<IExpr> relations = new java.util.ArrayList<IExpr>();
    for (IExpr constraint : branch) {
      if (!collectRelations(constraint, relations, engine)) {
        return F.NIL;
      }
    }
    // g == 0 for an equation, g <= 0 for an inequality
    IASTAppendable active = F.ListAlloc();
    java.util.List<Boolean> inequality = new java.util.ArrayList<Boolean>();
    for (IExpr relation : relations) {
      IExpr g = relation.isAST(S.GreaterEqual) || relation.isAST(S.Greater)
          ? F.Subtract(relation.second(), relation.first())
          : F.Subtract(relation.first(), relation.second());
      g = engine.evaluate(g);
      if (g.isFree(x -> variables.contains(x), true)) {
        continue;
      }
      double value = engine.evalN(F.subst(g, rules)).evalfNaN();
      // the size of the two sides: an active constraint is zero relative to it
      double scale = Math.abs(engine.evalN(F.subst(relation.first(), rules)).evalfNaN())
          + Math.abs(engine.evalN(F.subst(relation.second(), rules)).evalfNaN());
      if (!Double.isFinite(value) || !Double.isFinite(scale)) {
        return F.NIL;
      }
      boolean isEquation = relation.isEqual();
      if (isEquation || Math.abs(value) <= 1.0e-7 * (1.0 + scale)) {
        // a strict inequality is read as the non-strict one, like the machine search does, so its
        // boundary is where the extremum is refined
        active.append(g);
        inequality.add(!isEquation);
      }
    }
    final int m = active.argSize();
    IExpr gradient = engine.evaluate(F.mapRange(1, n + 1, i -> F.D(function, variables.get(i))));
    IExpr jacobian = engine.evaluate(F.mapRange(1, m + 1,
        k -> F.mapRange(1, n + 1, i -> F.D(active.get(k), variables.get(i)))));
    if (!gradient.isFree(S.Derivative) || !jacobian.isFree(S.Derivative)) {
      return F.NIL;
    }
    IASTAppendable unknowns = F.ListAlloc(n + m);
    unknowns.appendArgs(rules);
    IASTAppendable equations = F.ListAlloc(n + m);
    if (m == 0) {
      equations.appendArgs((IAST) gradient);
    } else {
      // the multipliers at the machine point: grad(f) + J^T.lambda == 0 in the least squares sense
      IExpr start = engine.evalQuiet(F.binaryAST2(S.LeastSquares, engine.evalN(F.subst(F.Transpose(jacobian),
          rules)), engine.evalN(F.subst(F.Negate(gradient), rules))));
      if (!start.isList() || start.argSize() != m || !((IAST) start).forAll(IExpr::isReal)) {
        return F.NIL;
      }
      IAST multipliers = F.mapRange(1, m + 1, k -> F.Dummy("$lambda" + k));
      for (int k = 1; k <= m; k++) {
        unknowns.append(F.Rule(multipliers.get(k), ((IAST) start).get(k)));
      }
      for (int i = 1; i <= n; i++) {
        final int column = i;
        equations.append(engine.evaluate(F.Plus(((IAST) gradient).get(i), F.mapRange(S.Plus, 1,
            m + 1, k -> F.Times(multipliers.get(k), ((IAST) jacobian).get(k).get(column))))));
      }
      equations.appendArgs(active);
    }
    IExpr exact = FindRoot.refineExact(equations, unknowns, precision, engine);
    if (!exact.isList()) {
      return F.NIL;
    }
    IAST solution = (IAST) exact;
    IAST point = F.mapRange(1, n + 1, i -> solution.get(i));
    // the multipliers of active inequalities g <= 0: non-negative at a minimum
    for (int k = 1; k <= m; k++) {
      if (inequality.get(k - 1)) {
        double lambda = solution.get(n + k).second().evalfNaN();
        if (maximize ? lambda > 1.0e-10 : lambda < -1.0e-10) {
          return F.NIL;
        }
      }
    }
    for (IExpr relation : relations) {
      if (!relation.isEqual()) {
        IExpr slack = relation.isAST(S.GreaterEqual) || relation.isAST(S.Greater)
            ? F.Subtract(relation.first(), relation.second())
            : F.Subtract(relation.second(), relation.first());
        if (engine.evalN(F.subst(slack, point), precision).evalfNaN() < -1.0e-10) {
          return F.NIL;
        }
      }
    }
    return F.list(ProblemPrecision.numeric(F.subst(function, point), precision, engine),
        F.mapRange(1, n + 1, i -> F.Rule(point.get(i).first(),
            ProblemPrecision.numeric(point.get(i).second(), precision, engine))));
  }

  /**
   * Add the relations of <code>constraint</code>: the parts of a conjunction, a chain
   * <code>a <= x <= b</code> as two relations.
   *
   * @return <code>false</code> if a part isn't a relation of two sides
   */
  private static boolean collectRelations(IExpr constraint, java.util.List<IExpr> relations,
      EvalEngine engine) {
    if (constraint.isTrue()) {
      return true;
    }
    IExpr expanded = expandConstraint(constraint, engine);
    if (expanded != constraint) {
      return collectRelations(expanded, relations, engine);
    }
    if (constraint.isAnd() || constraint.isList()) {
      for (IExpr part : (IAST) constraint) {
        if (!collectRelations(part, relations, engine)) {
          return false;
        }
      }
      return true;
    }
    if (constraint.isAST(S.Equal) || constraint.isAST(S.LessEqual) || constraint.isAST(S.Less)
        || constraint.isAST(S.GreaterEqual) || constraint.isAST(S.Greater)) {
      IAST chain = (IAST) constraint;
      if (chain.argSize() < 2) {
        return false;
      }
      for (IExpr link : chain.chainToAnd()) {
        relations.add(link);
      }
      return true;
    }
    return false;
  }

  /**
   * The point of a result <code>{value, {x -> x0, y -> y0, ...}}</code> as the list
   * <code>{x0, y0, ...}</code> of its coordinates, for <code>FindArgMin</code> and
   * <code>FindArgMax</code>.
   *
   * @return {@link F#NIL} if <code>result</code> has not this form
   */
  protected static IExpr argumentPart(IExpr result) {
    if (result.isList2() && result.second().isListOfRules()) {
      IAST rules = (IAST) result.second();
      return F.mapRange(1, rules.size(), i -> rules.get(i).second());
    }
    return F.NIL;
  }

  /**
   * The direction of the search; {@link FindMaximum} overrides this method.
   */
  protected GoalType goalType() {
    return GoalType.MINIMIZE;
  }

  /**
   * One search specification <code>x</code>, <code>{x}</code>, <code>{x, x0}</code>,
   * <code>{x, x0, x1}</code> or <code>{x, x0, xmin, xmax}</code>.
   */
  private static final class VariableSpec {
    final IExpr variable;
    final double start;
    final double lower;
    final double upper;
    /** The second start value of <code>{x, x0, x1}</code>, otherwise {@link Double#NaN}. */
    final double secondStart;
    /** True if the specification gives a start value, false for <code>x</code> or <code>{x}</code>. */
    final boolean explicitStart;

    VariableSpec(IExpr variable, double start, double lower, double upper, double secondStart,
        boolean explicitStart) {
      this.variable = variable;
      this.start = start;
      this.lower = lower;
      this.upper = upper;
      this.secondStart = secondStart;
      this.explicitStart = explicitStart;
    }
  }

  /**
   * Minimize <code>objective</code> from the start values <code>{{p, p0}, {q, q0}, ...}</code> on
   * behalf of another function <code>head</code>, which owns the messages: <code>FindFit</code>
   * minimizes the sum of the squared residuals by the method which its option names.
   *
   * @param objective the function, or <code>{function, constraints}</code>
   * @return <code>{minimum, {p -> value, ...}}</code>, or {@link F#NIL}
   */
  public static @AllowNIL IExpr minimizeFor(ISymbol head, IExpr objective, IAST startValues,
      IExpr maxIterations, IExpr method, IExpr stepMonitor, EvalEngine engine) {
    final IExpr[] options =
        {maxIterations, method, S.None, S.MachinePrecision, stepMonitor};
    return findExtremum(F.binaryAST2(head, objective, startValues), GoalType.MINIMIZE, engine,
        options);
  }

  protected static IExpr findExtremum(IAST ast, GoalType goalType, EvalEngine engine,
      IExpr[] options) {
    // FindMinimum, FindMaximum, FindArgMin or FindArgMax
    final ISymbol head = ast.topHead();
    IAST relationList = ast.arg1().makeList();
    if (relationList.argSize() == 0) {
      return F.NIL;
    }
    IExpr function = relationList.arg1();

    // The search specifications are the leading run of list arguments behind the function. Several
    // of them are the form FindMinimum(f, {x,x0}, {y,y0}), which is the same as the nested
    // FindMinimum(f, {{x,x0},{y,y0}}).
    int lastSpecPosition = 1;
    for (int i = 2; i < ast.size(); i++) {
      IExpr spec = ast.get(i);
      // a bare variable is a specification too, FindMinimum(f, x, {y, y0}), also a trailing one
      // which the problem doesn't contain; only a known method name ends the specifications
      if (!spec.isList() && !(spec.isVariable() && !spec.isBuiltInSymbol()
          && canonicalMethod(spec.toString()) == null)) {
        break;
      }
      lastSpecPosition = i;
    }
    if (lastSpecPosition < 2) {
      // FindMinimum(f, x) or a symbol which holds the specifications
      lastSpecPosition = 2;
    }
    List<VariableSpec> specs = variableSpecs(ast, lastSpecPosition, head, engine);
    if (specs == null) {
      return F.NIL;
    }

    int maxIterations = FindRoot.optionMaxIterations(options[0], head, engine);
    if (maxIterations < 0) {
      return F.NIL;
    }
    String method = POWELL_METHOD;
    boolean automaticMethod = true;
    if (options[1] != S.Automatic) {
      if (options[1].isString("Automatic")) {
        // the name of the symbol Automatic
      } else if (options[1].isSymbol() || options[1].isString()) {
        // determine option S.Method
        method = options[1].toString();
        automaticMethod = false;
      }
    } else if (lastSpecPosition < ast.argSize() && ast.last().isSymbol()) {
      // FindMinimum(f, {x, x0}, methodName) - the bare method name behind the specifications
      method = ast.last().toString();
      automaticMethod = false;
    }
    final String methodName = method;
    final boolean leastSquares = LEVENBERG_MARQUARDT_METHOD.equalsIgnoreCase(methodName);
    if (leastSquares) {
      if (!isSumOfSquares(function)) {
        // The objective function for the method LevenbergMarquardt must be in a least-squares form.
        return Errors.printMessage(head, "notlm", F.CEmptyList, engine);
      }
      method = CONJUGATEGRADIENT_METHOD;
    }
    method = canonicalMethod(method);
    if (method == null) {
      // The value of the option `1` is not Automatic, ... or ...
      return Errors.printMessage(head, "bdmtd", F.list(F.Rule(S.Method, F.$str(methodName))),
          engine);
    }
    if (leastSquares) {
      method = LEVENBERG_MARQUARDT_METHOD;
    }

    // FindMinimum has attribute HoldAll and localizes its variables like Block does
    final int n = specs.size();
    ISymbol[] blockedSymbols = new ISymbol[n];
    IExpr[] blockedValues = new IExpr[n];
    boolean[] blockedDelayed = new boolean[n];
    for (int i = 0; i < n; i++) {
      IExpr variable = specs.get(i).variable;
      if (variable.isSymbol() && ((ISymbol) variable).hasAssignedSymbolValue()) {
        ISymbol symbol = (ISymbol) variable;
        blockedSymbols[i] = symbol;
        blockedValues[i] = symbol.assignedValue();
        blockedDelayed[i] = symbol.isEvalFlagOn(ISymbol.SETDELAYED_FLAG_ASSIGNED_VALUE);
        symbol.clearValue();
      }
    }
    try {
      // The objective is held, so a symbol which stands for it - rosen = (1-x)^2+100*(y-x^2)^2;
      // FindMinimum(rosen, {{x,-1.2},{y,1}}) - is only replaced by its value here, with the
      // variables localized. Substituting the start values into the symbol itself found no
      // variable.
      IASTAppendable variables = F.ListAlloc(n);
      specs.forEach(spec -> variables.append(spec.variable));
      final IExpr evaluatedFunction =
          AssignedSymbols.replaceIn(engine.evaluate(function), variables);
      IExpr result = findExtremum(head, evaluatedFunction, relationList, specs, goalType,
          maxIterations, !options[0].isAutomatic(), method, automaticMethod,
          options.length > 2 ? options[2] : S.None,
          options.length > 4 ? options[4] : S.None, engine);
      // the problem is held: a symbol like g = (x-3)^2 or a Sum stands for the expression in the
      // variables
      return keepFreeVariablesAtStart(result, evaluatedFunction, relationList, specs, engine);
    } finally {
      for (int i = 0; i < n; i++) {
        if (blockedSymbols[i] != null) {
          blockedSymbols[i].assignValue(blockedValues[i], blockedDelayed[i]);
        }
      }
    }
  }

  /**
   * A variable which neither the objective nor a constraint contains has no influence on the
   * extremum, so the result gives it its start value instead of the point where the search happened
   * to leave it.
   *
   * @param result <code>{value, {x -> x1, ...}}</code> or anything else, which is returned as is
   * @param function the evaluated objective
   * @param relationList the held objective and constraints
   */
  private static @AllowNIL IExpr keepFreeVariablesAtStart(IExpr result, IExpr function,
      IAST relationList, List<VariableSpec> specs, EvalEngine engine) {
    if (!result.isList2() || !result.second().isListOfRules()
        || specs.stream().allMatch(spec -> !relationList.isFree(spec.variable, true))) {
      return result;
    }
    // the objective is evaluated already; the constraints are cheap to evaluate
    IExpr problem = relationList.argSize() > 1
        ? F.list(function, engine.evaluate(relationList.rest()))
        : function;
    IAST rules = (IAST) result.second();
    IASTMutable kept = F.NIL;
    for (int i = 1; i < rules.size() && i <= specs.size(); i++) {
      VariableSpec spec = specs.get(i - 1);
      IExpr variable = rules.get(i).first();
      if (variable.equals(spec.variable) && problem.isFree(variable, true)
          && Double.isFinite(spec.start)) {
        // without a start value the variable stays at the documented default start 1
        double start = spec.explicitStart ? spec.start : 1.0;
        if (start < spec.lower || start > spec.upper) {
          // the search moves a start value outside of {x, x0, xmin, xmax} into the range
          continue;
        }
        if (kept.isNIL()) {
          kept = rules.copy();
        }
        IExpr value = rules.get(i).second();
        if (value.isMachineNumber()) {
          value = F.num(start);
        } else if (value.isReal() && value.isInexactNumber()) {
          // the start value at the precision of the result
          value = F.num(new org.apfloat.Apfloat(new java.math.BigDecimal(start),
              ((INum) value).precision()));
        }
        kept.set(i, F.Rule(variable, value));
      }
    }
    return kept.isPresent() ? F.list(result.first(), kept) : result;
  }

  private static IExpr findExtremum(ISymbol head, IExpr function, IAST relationList,
      List<VariableSpec> specs, GoalType goalType, int maxIterations, boolean explicitIterations,
      String method, boolean automaticMethod, IExpr evaluationMonitor, IExpr stepMonitor,
      EvalEngine engine) {
    final int n = specs.size();
    // the one and only order of the variables: the order of the search specifications
    IASTAppendable varsList = F.ListAlloc(n);
    double[] initialValues = new double[n];
    double[] lowerBounds = new double[n];
    double[] upperBounds = new double[n];
    boolean specBounds = false;
    for (int i = 0; i < n; i++) {
      VariableSpec spec = specs.get(i);
      varsList.append(spec.variable);
      initialValues[i] = spec.start;
      lowerBounds[i] = spec.lower;
      upperBounds[i] = spec.upper;
      specBounds |= !Double.isInfinite(spec.lower) || !Double.isInfinite(spec.upper);
    }

    SimpleBounds simpleBounds = specBounds ? new SimpleBounds(lowerBounds, upperBounds) : null;
    OptimizationData[] optimizationData = new OptimizationData[2];
    IASTAppendable constraints = F.ast(S.And, relationList.argSize());
    for (int i = 2; i < relationList.size(); i++) {
      // the constraints are held: Thread(vars >= 0) is a list of constraints
      appendConstraints(engine.evaluate(relationList.get(i)), constraints, engine);
    }
    if (constraints.exists(FindMinimum::isIntegerDomain)) {
      // integer variables: the integer optimum which NMinimize / NMaximize find
      return engine.evaluate(F.binaryAST2(
          goalType == GoalType.MINIMIZE ? S.NMinimize : S.NMaximize,
          F.list(function, constraints), varsList));
    }
    List<IAST> branches = disjunctiveBranches(constraints, engine);
    if (branches == null) {
      IAST unreadable = constraints.filter(F.ListAlloc(),
          c -> !isRelations(c) && disjuncts(c, engine) == null);
      // Constraints in `1` are not all equality or inequality constraints. Constraints with
      // Unequal(!=) are not supported.
      return Errors.printMessage(head, "eqineq",
          F.List(unreadable.argSize() > 0 ? unreadable : constraints), engine);
    }
    if (branches.size() > 1) {
      // Or, Unequal, the negation of a conjunction or a union of intervals: the best extremum of
      // the conjunctions of relations they are made of
      return bestBranch(head, function, branches, specs, goalType, maxIterations,
          explicitIterations, method, automaticMethod, evaluationMonitor, stepMonitor, engine);
    }
    if (automaticMethod && !specBounds && constraints.argSize() > 0) {
      // a linear objective with linear constraints is a linear program
      IExpr linear = linearProgram(function, constraints, varsList, goalType, engine);
      if (linear.isPresent()) {
        return linear;
      }
    }
    if (automaticMethod && !explicitIterations && evaluationMonitor == S.None
        && stepMonitor == S.None && (specBounds || constraints.argSize() > 0)) {
      // the search steps, which are counted or monitored, are those of the local search
      IExpr quadratic = quadraticProgram(function, constraints, varsList, lowerBounds, upperBounds,
          goalType, engine);
      if (quadratic.isPresent()) {
        return quadratic;
      }
    }
    if (automaticMethod && (specBounds || constraints.argSize() > 0)) {
      IExpr local = localConstrainedSearch(head, function, constraints, varsList, initialValues,
          lowerBounds, upperBounds, goalType, maxIterations, explicitIterations,
          evaluationMonitor, stepMonitor, engine);
      if (local.isPresent()) {
        return local;
      }
    }
    if (constraints.argSize() > 0 && !method.equals(SEQUENTIAL_QUADRATIC_METHOD)) {
      IASTAppendable remaining = constraints.copyAppendable();
      SimpleBounds relationBounds = createSimpleBounds(remaining, varsList, engine);
      if (relationBounds != null && remaining.argSize() == 0) {
        simpleBounds = intersect(simpleBounds, relationBounds);
      } else if (automaticMethod) {
        // constraints which are no bounds of a single variable need a constrained optimizer
        method = SEQUENTIAL_QUADRATIC_METHOD;
      } else {
        // `1`.
        return Errors
            .printMessage(head, "error",
                F.list(F.$str("Method " + method + " only takes bounds of a single variable, not "
                    + remaining + "; use Method -> \"" + SEQUENTIAL_QUADRATIC_METHOD + "\"")),
                engine);
      }
    }
    // the constraints an extremum found by the search has to satisfy
    IASTAppendable feasibility = constraints;
    if (method.equals(SEQUENTIAL_QUADRATIC_METHOD)) {
      // SQPOptimizerS2 takes the bounds {x, x0, xmin, xmax} as SimpleBounds
      if (specBounds) {
        feasibility = constraints.copyAppendable();
        for (int i = 0; i < n; i++) {
          if (!Double.isInfinite(lowerBounds[i])) {
            feasibility.append(F.GreaterEqual(varsList.get(i + 1), F.num(lowerBounds[i])));
          }
          if (!Double.isInfinite(upperBounds[i])) {
            feasibility.append(F.LessEqual(varsList.get(i + 1), F.num(upperBounds[i])));
          }
        }
      }
    } else if (simpleBounds != null && method.equals(POWELL_METHOD)) {
      // Powell is unbounded
      method = CMAES_METHOD;
    }
    // a constrained search evaluates points outside the feasible region, so neither its best point
    // nor the unconstrained methods are an answer
    final boolean constrained = feasibility.argSize() > 0;
    if (constraints.argSize() > 0 && method.equals(SEQUENTIAL_QUADRATIC_METHOD)
        && !createLinearConstraints(constraints, varsList, engine, optimizationData)
        && !createNonlinearConstraints(constraints, varsList, initialValues, engine,
            optimizationData)) {
      IAST unreadable = constraints.filter(F.ListAlloc(), c -> !isRelations(c));
      if (unreadable.argSize() > 0) {
        // Constraints in `1` are not all equality or inequality constraints. Constraints with
        // Unequal(!=) are not supported.
        return Errors.printMessage(head, "eqineq", F.List(unreadable), engine);
      }
      return nonNumericConstraints(head, constraints, varsList, initialValues, engine);
    }

    if (simpleBounds != null) {
      moveIntoBounds(initialValues, simpleBounds);
    }
    IExpr initialValue = testInitialValue(head, function, varsList, initialValues, engine);
    if (initialValue.isNIL()) {
      return F.NIL;
    }
    if (Double.isInfinite(initialValue.evalf())) {
      moveToFiniteValue(function, varsList, initialValues, simpleBounds);
    }
    if (n == 1 && method.equals(SEQUENTIAL_QUADRATIC_METHOD) && !constrained) {
      method = POWELL_METHOD;
    }
    OptimizeSupplier optimizeSupplier = new OptimizeSupplier(head, goalType, function, varsList,
        initialValues, maxIterations, method, simpleBounds, optimizationData, constrained, engine);
    optimizeSupplier.evaluationMonitor = evaluationMonitor;
    optimizeSupplier.stepMonitor = stepMonitor;
    optimizeSupplier.newtonSteps = automaticMethod && (stepMonitor != S.None || explicitIterations);
    if (n == 1 && automaticMethod && simpleBounds == null && !constrained
        && !optimizeSupplier.newtonSteps && evaluationMonitor == S.None) {
      optimizeSupplier.secondStart = specs.get(0).secondStart;
    }
    IExpr result = optimizeSupplier.get();
    if ((constrained || (automaticMethod && simpleBounds == null)) && result.isList2()
        && result.second().isListOfRules()) {
      IExpr polished =
          polishInteriorExtremum(function, feasibility, (IAST) result, goalType, engine);
      if (polished.isPresent()) {
        return polished;
      }
    }
    return result;
  }

  /**
   * The constrained search only comes close to an extremum which satisfies all constraints as
   * strict inequalities; there the gradient vanishes, and a root search of the gradient from the
   * point found gives the extremum to machine precision.
   *
   * <p>
   * The searches stop when the value of the function changes by less than a relative
   * <code>1e-10</code>; next to an extremum the value changes with the square of the distance, so
   * the point is only known to about the square root of that. The root of the gradient is taken
   * within a relative distance of <code>1e-3</code>, if it is the extremum of the basin the search
   * ended in: its value isn't worse, and on the segment between the two points the function stays
   * within the values at its ends, so that no other extremum of a periodic or flat function lies
   * between them.
   *
   * @param result <code>{value, {x -> x0, ...}}</code> of the constrained search
   * @return {@link F#NIL} if a constraint is an equation or is active at the point, or the root
   *         search does not end close to the point or ends at a worse value
   */
  private static IExpr polishInteriorExtremum(IExpr function, IAST constraints, IAST result,
      GoalType goalType, EvalEngine engine) {
    IAST rules = (IAST) result.second();
    for (IExpr constraint : constraints) {
      if (!(constraint.isAST(S.Greater, 3) || constraint.isAST(S.GreaterEqual, 3)
          || constraint.isAST(S.Less, 3) || constraint.isAST(S.LessEqual, 3))) {
        return F.NIL;
      }
      double margin = engine
          .evalQuiet(F.subst(F.Abs(F.Subtract(constraint.first(), constraint.second())), rules))
          .evalfNaN();
      if (!(margin > 1.0e-6)) {
        return F.NIL;
      }
    }
    IASTAppendable gradient = F.ListAlloc(rules.argSize());
    IASTAppendable start = F.ListAlloc(rules.argSize());
    for (IExpr rule : rules) {
      gradient.append(F.Equal(F.D(function, rule.first()), F.C0));
      start.append(F.list(rule.first(), rule.second()));
    }
    IExpr root = FindRoot.rootsOnly(() -> engine.evalQuiet(F.FindRoot(gradient, start)));
    if (!root.isListOfRules() || root.argSize() != rules.argSize()) {
      return F.NIL;
    }
    for (int i = 1; i <= rules.argSize(); i++) {
      double before = rules.get(i).second().evalfNaN();
      double after = root.getAt(i).second().evalfNaN();
      if (!(Math.abs(after - before) <= 1.0e-3 * Math.max(1.0, Math.abs(before)))) {
        return F.NIL;
      }
    }
    for (IExpr constraint : constraints) {
      if (!engine.evalQuiet(F.subst(constraint, (IAST) root)).isTrue()) {
        return F.NIL;
      }
    }
    IExpr value = engine.evalN(F.subst(function, (IAST) root));
    if (!value.isReal()) {
      return F.NIL;
    }
    // a stationary point which is no better is a saddle point or the other kind of extremum
    final double sign = goalType == GoalType.MAXIMIZE ? -1.0 : 1.0;
    // the value at the point of the search, which may differ from the value the search reports
    final double found =
        sign * engine.evalQuiet(F.N(F.subst(function, rules))).evalfNaN();
    final double polished = sign * value.evalfNaN();
    // the rounding errors of the function values
    final double slack = 1.0e-12 * (1.0 + Math.abs(found));
    if (!(polished <= found + slack)) {
      return F.NIL;
    }
    // no barrier between the two points: the polished point is in the basin of the search
    final double ceiling = Math.max(found, polished) + slack;
    final int samples = 8;
    for (int k = 1; k < samples; k++) {
      final double t = (double) k / samples;
      IASTAppendable between = F.ListAlloc(rules.argSize());
      for (int i = 1; i <= rules.argSize(); i++) {
        double before = rules.get(i).second().evalfNaN();
        double after = root.getAt(i).second().evalfNaN();
        between.append(F.Rule(rules.get(i).first(), F.num(before + t * (after - before))));
      }
      final double inner = sign * engine.evalQuiet(F.N(F.subst(function, between))).evalfNaN();
      if (!(inner <= ceiling)) {
        return F.NIL;
      }
    }
    return F.list(value, root);
  }

  /**
   * Evaluate the <code>EvaluationMonitor</code> or <code>StepMonitor</code> expression with the
   * variables set to the point the function was just evaluated at or the step reached. The
   * variables are localized by <code>FindMinimum</code>, so their values are free to be set and
   * cleared here.
   */
  private static void monitorAt(IAST variableList, double[] point, IExpr monitorExpr,
      EvalEngine engine) {
    for (int i = 1; i < variableList.size(); i++) {
      if (variableList.get(i).isSymbol()) {
        ((ISymbol) variableList.get(i)).assignValue(F.num(point[i - 1]), false);
      }
    }
    try {
      engine.evaluate(monitorExpr);
    } finally {
      for (int i = 1; i < variableList.size(); i++) {
        if (variableList.get(i).isSymbol()) {
          ((ISymbol) variableList.get(i)).clearValue();
        }
      }
    }
  }

  /**
   * An expression of the variables of the search as a function of the point, with the gradient
   * from the symbolic partial derivatives if they have numeric values at the start point.
   */
  private static final class SymbolicFunction implements LocalConstrainedMinimizer.Function {
    final MultiVariateNumerical function;
    MultiVariateNumerical[] partials;

    SymbolicFunction(IExpr expr, IAST varsList, double[] start, EvalEngine engine) {
      function = new MultiVariateNumerical(expr, varsList);
      partials = new MultiVariateNumerical[varsList.argSize()];
      for (int i = 0; i < partials.length; i++) {
        IExpr derivative = engine.evalQuiet(F.D(expr, varsList.get(i + 1)));
        partials[i] = new MultiVariateNumerical(derivative, varsList);
        if (!Double.isFinite(partials[i].value(start))) {
          partials = null;
          break;
        }
      }
    }

    @Override
    public double value(double[] x) {
      return function.value(x);
    }

    @Override
    public double[] gradient(double[] x) {
      if (partials == null) {
        return null;
      }
      double[] result = new double[partials.length];
      for (int i = 0; i < result.length; i++) {
        result[i] = partials[i].value(x);
      }
      return result;
    }
  }

  /**
   * A local search from the start values which keeps the equations and stays strictly inside the
   * inequalities, see {@link LocalConstrainedMinimizer}.
   * <p>
   * The search reports its steps to a <code>StepMonitor</code> only if the problem has no
   * equations, is no quadratic objective with linear inequalities, and the search ran to a
   * stationary point without an inequality becoming active; otherwise the monitor stays silent
   * and the message <code>noopmon</code> is printed.
   *
   * @return {@link F#NIL} if a constraint is no equation or inequality, has no real value at the
   *         start values or the search fails
   */
  private static IExpr localConstrainedSearch(ISymbol head, IExpr function, IAST constraints,
      IAST varsList, double[] initialValues, double[] lowerBounds, double[] upperBounds,
      GoalType goalType, int maxIterations, boolean explicitIterations, IExpr evaluationMonitor,
      IExpr stepMonitor, EvalEngine engine) {
    final int n = varsList.argSize();
    List<double[]> linearRows = new ArrayList<double[]>();
    List<LocalConstrainedMinimizer.Function> equations =
        new ArrayList<LocalConstrainedMinimizer.Function>();
    List<LocalConstrainedMinimizer.Inequality> inequalities =
        new ArrayList<LocalConstrainedMinimizer.Inequality>();
    boolean[] bounded = new boolean[n];
    double[] start = initialValues.clone();
    for (int i = 0; i < n; i++) {
      if (!Double.isInfinite(lowerBounds[i]) || !Double.isInfinite(upperBounds[i])) {
        bounded[i] = true;
        start[i] = Math.min(Math.max(start[i], lowerBounds[i]), upperBounds[i]);
      }
      for (int j = 0; j < 2; j++) {
        double bound = j == 0 ? lowerBounds[i] : upperBounds[i];
        if (!Double.isInfinite(bound)) {
          double[] coefficients = new double[n];
          coefficients[i] = j == 0 ? 1.0 : -1.0;
          final int index = i;
          final double sign = coefficients[i];
          LocalConstrainedMinimizer.Function g = new LocalConstrainedMinimizer.Function() {
            @Override
            public double value(double[] x) {
              return sign * (x[index] - bound);
            }

            @Override
            public double[] gradient(double[] x) {
              return coefficients.clone();
            }
          };
          inequalities.add(new LocalConstrainedMinimizer.Inequality(g, false, coefficients,
              -sign * bound));
        }
      }
    }
    boolean hasEquations = false;
    boolean linearInequalities = true;
    for (IExpr constraint : constraints) {
      if (!constraint.isAST() || constraint.argSize() < 2) {
        return F.NIL;
      }
      final boolean equal = constraint.isAST(S.Equal);
      final boolean less = constraint.isAST(S.Less) || constraint.isAST(S.LessEqual);
      final boolean strict = constraint.isAST(S.Less) || constraint.isAST(S.Greater);
      if (!equal && !less && !constraint.isAST(S.Greater) && !constraint.isAST(S.GreaterEqual)) {
        return F.NIL;
      }
      for (int j = 1; j < constraint.argSize(); j++) {
        // a < b < c are two inequalities
        IExpr lhs = ((IAST) constraint).get(j);
        IExpr rhs = ((IAST) constraint).get(j + 1);
        IExpr difference = engine.evaluate(less ? F.Subtract(rhs, lhs) : F.Subtract(lhs, rhs));
        SymbolicFunction g = new SymbolicFunction(difference, varsList, start, engine);
        if (!Double.isFinite(g.value(start))) {
          return F.NIL;
        }
        double[] coefficients = null;
        double constant = 0.0;
        double[] linear = linearCoefficients(difference, varsList, engine);
        if (linear != null) {
          coefficients = Arrays.copyOf(linear, n);
          constant = linear[n];
          int nonzero = 0;
          int variable = -1;
          for (int i = 0; i < n; i++) {
            if (coefficients[i] != 0.0) {
              nonzero++;
              variable = i;
            }
          }
          if (!equal && nonzero == 1) {
            bounded[variable] = true;
          }
        }
        if (equal) {
          hasEquations = true;
          if (coefficients != null) {
            double[] row = Arrays.copyOf(coefficients, n + 1);
            row[n] = -constant;
            linearRows.add(row);
          } else {
            equations.add(g);
          }
        } else {
          linearInequalities &= coefficients != null;
          inequalities.add(
              new LocalConstrainedMinimizer.Inequality(g, strict, coefficients, constant));
        }
      }
    }
    final boolean maximize = goalType == GoalType.MAXIMIZE;
    final SymbolicFunction objective = new SymbolicFunction(function, varsList, start, engine);
    LocalConstrainedMinimizer.Function signedObjective = new LocalConstrainedMinimizer.Function() {
      @Override
      public double value(double[] x) {
        if (evaluationMonitor != S.None) {
          monitorAt(varsList, x, evaluationMonitor, engine);
        }
        double value = objective.value(x);
        return maximize ? -value : value;
      }

      @Override
      public double[] gradient(double[] x) {
        double[] gradient = objective.gradient(x);
        if (gradient != null && maximize) {
          for (int i = 0; i < gradient.length; i++) {
            gradient[i] = -gradient[i];
          }
        }
        return gradient;
      }
    };
    LocalConstrainedMinimizer.Result result;
    try {
      result = new LocalConstrainedMinimizer(n, signedObjective, linearRows, equations,
          inequalities, bounded, explicitIterations ? maxIterations : Math.max(500, maxIterations),
          engine::checkTimeLimit).minimize(start);
    } catch (MathRuntimeException | ArithmeticException e) {
      return F.NIL;
    }
    if (result == null) {
      return F.NIL;
    }
    if (stepMonitor != S.None) {
      boolean quadratic = false;
      if (linearInequalities && function.isPolynomial(varsList)) {
        ISymbol t = F.Dummy("t");
        IExpr degree = engine.evalQuiet(F.Exponent(
            F.subst(function, F.mapList(varsList, v -> F.Rule(v, F.Times(t, v)))), t));
        quadratic = degree.isInteger() && degree.toIntDefault() <= 2;
      }
      if (!hasEquations && !quadratic && result.stationary) {
        for (double[] point : result.steps) {
          monitorAt(varsList, point, stepMonitor, engine);
        }
      } else {
        // The optimization was solved by an algorithm that does not provide monitoring
        // information. Choose a specific iterative method if this information is necessary.
        Errors.printMessage(head, "noopmon", F.CEmptyList, engine);
      }
    }
    if (!result.converged) {
      // Failed to converge to the requested accuracy or precision within `1` iterations.
      Errors.printMessage(head, "cvmit", F.list(F.ZZ(maxIterations)), engine);
    }
    final double[] point = result.point;
    IASTAppendable ruleList =
        F.mapRange(1, varsList.size(), j -> F.Rule(varsList.get(j), F.num(point[j - 1])));
    return F.list(F.num(maximize ? -result.value : result.value), ruleList);
  }

  /**
   * Append the conditions of a conjunction or a list of constraints, with the constraints which
   * {@link #expandConstraint(IExpr, EvalEngine)} rewrites as relations replaced by these relations.
   */
  private static void appendConstraints(IExpr relation, IASTAppendable constraints,
      EvalEngine engine) {
    if (relation.isAnd() || relation.isList()) {
      for (IExpr arg : (IAST) relation) {
        appendConstraints(arg, constraints, engine);
      }
    } else if (!relation.isTrue()) {
      IExpr expanded = expandConstraint(relation, engine);
      if (expanded != relation) {
        appendConstraints(expanded, constraints, engine);
      } else {
        constraints.append(relation);
      }
    }
  }

  /**
   * The message for relations which the constrained search can't take at the start point: the
   * values <code>g(x0)</code> of the constraints <code>g(x) &gt;= 0</code>,
   * <code>h(x) == 0</code> if one of them is no real number (a symbol which is no variable of the
   * search, a point outside the real domain of a function), otherwise the Jacobian matrix of the
   * constraints.
   *
   * @return {@link F#NIL}
   */
  private static IExpr nonNumericConstraints(ISymbol head, IAST constraints, IAST varsList,
      double[] initialValues, EvalEngine engine) {
    IAST startPoint = F.mapRange(1, varsList.size(), i -> F.num(initialValues[i - 1]));
    IAST startRules = F.mapRange(1, varsList.size(),
        i -> F.Rule(varsList.get(i), F.num(initialValues[i - 1])));
    IASTAppendable values = F.ListAlloc(constraints.argSize());
    boolean real = true;
    for (IExpr constraint : constraints) {
      IAST relation = (IAST) constraint;
      final boolean less = relation.isAST(S.Less) || relation.isAST(S.LessEqual);
      for (int j = 1; j < relation.argSize(); j++) {
        IExpr difference = less ? F.Subtract(relation.get(j + 1), relation.get(j))
            : F.Subtract(relation.get(j), relation.get(j + 1));
        IExpr value = engine.evalN(F.subst(difference, startRules));
        real &= value.isReal();
        values.append(value);
      }
    }
    if (!real) {
      // The Function value `1` is not a real number at `2`=`3`.
      return Errors.printMessage(head, "nrnum", F.List(values, varsList, startPoint), engine);
    }
    // The Jacobian is not a matrix of numbers at `1` = `2`.
    return Errors.printMessage(head, "njnum", F.List(varsList, startPoint), engine);
  }

  /**
   * A constraint which is no relation, rewritten as relations:
   * <ul>
   * <li>a chain of different relations <code>Inequality(a, LessEqual, x, Less, b)</code>, the form
   * of <code>a &lt;= x &lt; b</code>, is <code>a &lt;= x &amp;&amp; x &lt; b</code>,</li>
   * <li><code>Element(x, Reals)</code> (also for a list or alternatives of variables) is
   * <code>True</code>,</li>
   * <li><code>Element(x, Interval({a, b}))</code> is <code>a &lt;= x &lt;= b</code>, and
   * <code>Element(x, IntervalData({a, Less, LessEqual, b}))</code> is
   * <code>a &lt; x &lt;= b</code> with the ends of the interval,</li>
   * <li><code>Element({x, y, ...}, region)</code> is the condition
   * <code>RegionMember(region, {x, y, ...})</code> if that is a conjunction of relations,</li>
   * <li>the vector inequalities <code>VectorGreaterEqual({u, v})</code>,
   * <code>VectorGreater({u, v})</code>, <code>VectorLessEqual({u, v})</code> and
   * <code>VectorLess({u, v})</code>, also with the cone <code>"NonNegativeCone"</code> or
   * <code>Automatic</code> as second argument, are the inequalities of the components; a scalar
   * side is compared with every component of the other side.</li>
   * </ul>
   *
   * @return <code>constraint</code> itself (the same reference) if it has none of these forms
   */
  private static IExpr expandConstraint(IExpr constraint, EvalEngine engine) {
    if (constraint.isAST(S.Inequality) && constraint.argSize() >= 3
        && (constraint.argSize() & 1) != 0) {
      // Inequality(a, op1, b, op2, c, ...) is op1(a, b) && op2(b, c) && ...
      IASTAppendable and = F.ast(S.And, constraint.argSize() / 2);
      for (int i = 2; i < constraint.argSize(); i += 2) {
        IExpr operator = constraint.get(i);
        if (operator != S.Equal && operator != S.Less && operator != S.LessEqual
            && operator != S.Greater && operator != S.GreaterEqual) {
          return constraint;
        }
        and.append(F.binaryAST2(operator, constraint.get(i - 1), constraint.get(i + 1)));
      }
      return conjunction(and);
    }
    if (constraint.isAST(S.Element, 3)) {
      IExpr variables = constraint.first();
      IExpr domain = constraint.second();
      if (domain == S.Reals && isVariables(variables)) {
        return S.True;
      }
      if (domain.isAST(S.Interval, 2) && domain.first().isList2() && variables.isVariable()) {
        IExpr lower = domain.first().first();
        IExpr upper = domain.first().second();
        IASTAppendable and = F.ast(S.And, 2);
        if (!lower.isNegativeInfinity()) {
          and.append(F.LessEqual(lower, variables));
        }
        if (!upper.isInfinity()) {
          and.append(F.LessEqual(variables, upper));
        }
        return conjunction(and);
      }
      if (domain.isAST(S.IntervalData, 2) && domain.first().isList()
          && domain.first().argSize() == 4
          && variables.isVariable()) {
        // IntervalData({a, Less|LessEqual, Less|LessEqual, b}): a single piece, open or closed ends
        IAST piece = (IAST) domain.first();
        IExpr lowerEnd = piece.arg2();
        IExpr upperEnd = piece.arg3();
        if ((lowerEnd == S.Less || lowerEnd == S.LessEqual)
            && (upperEnd == S.Less || upperEnd == S.LessEqual)) {
          IASTAppendable and = F.ast(S.And, 2);
          if (!piece.arg1().isNegativeInfinity()) {
            and.append(F.binaryAST2(lowerEnd, piece.arg1(), variables));
          }
          if (!piece.arg4().isInfinity()) {
            and.append(F.binaryAST2(upperEnd, variables, piece.arg4()));
          }
          return conjunction(and);
        }
      }
      if (variables.isList() && variables.argSize() > 0
          && ((IAST) variables).forAll(x -> x.isVariable())
          && domain.isAST() && !domain.isList()) {
        IExpr member = engine.evaluate(F.RegionMember(domain, variables));
        if (member.isTrue() || isRelations(member)) {
          return member;
        }
      }
      return constraint;
    }
    IBuiltInSymbol relation = null;
    if (constraint.isAST(S.VectorGreaterEqual)) {
      relation = S.GreaterEqual;
    } else if (constraint.isAST(S.VectorGreater)) {
      relation = S.Greater;
    } else if (constraint.isAST(S.VectorLessEqual)) {
      relation = S.LessEqual;
    } else if (constraint.isAST(S.VectorLess)) {
      relation = S.Less;
    }
    if (relation != null) {
      IExpr u;
      IExpr v;
      // VectorGreaterEqual({u, v}) or VectorGreaterEqual({u, v}, cone): only the componentwise
      // order of the non-negative orthant is a list of inequalities
      if (!constraint.first().isList2() || (constraint.argSize() != 1
          && !(constraint.argSize() == 2 && (constraint.second().isString("NonNegativeCone")
              || constraint.second() == S.Automatic)))) {
        return constraint;
      }
      u = constraint.first().first();
      v = constraint.first().second();
      if (u.isList() && v.isList() && u.argSize() != v.argSize()) {
        return constraint;
      }
      if (!u.isList() && !v.isList()) {
        return F.binaryAST2(relation, u, v);
      }
      int size = u.isList() ? u.argSize() : v.argSize();
      IASTAppendable and = F.ast(S.And, size);
      for (int i = 1; i <= size; i++) {
        IExpr ui = u.isList() ? ((IAST) u).get(i) : u;
        IExpr vi = v.isList() ? ((IAST) v).get(i) : v;
        if (ui.isList() || vi.isList()) {
          return constraint;
        }
        and.append(F.binaryAST2(relation, ui, vi));
      }
      return conjunction(and);
    }
    return constraint;
  }

  /**
   * The conjunction of the relations in <code>and</code>: <code>True</code> or the single
   * relation if there are fewer than two.
   */
  private static IExpr conjunction(IASTAppendable and) {
    return and.argSize() == 0 ? S.True : and.argSize() == 1 ? and.arg1() : and;
  }

  /** A variable, or a list or alternatives of variables. */
  private static boolean isVariables(IExpr expr) {
    if (expr.isList() || expr.isAlternatives()) {
      return expr.argSize() > 0 && ((IAST) expr).forAll(x -> x.isVariable());
    }
    return expr.isVariable();
  }

  /**
   * <code>Element(x, Integers)</code>, also for a list or alternatives of variables.
   */
  private static boolean isIntegerDomain(IExpr constraint) {
    return constraint.isAST(S.Element, 3) && constraint.second() == S.Integers
        && isVariables(constraint.first());
  }

  /**
   * The ways a constraint which is a disjunction can hold, or <code>null</code> if it is none:
   * <ul>
   * <li>the parts of <code>Or(c1, c2, ...)</code>,</li>
   * <li><code>a != b</code> as <code>a - b &lt;= -d || a - b &gt;= d</code> with the gap
   * {@link #UNEQUAL_GAP}, so that an extremum on the excluded points is one next to them,</li>
   * <li>the negation <code>Not(c)</code> of a conjunction or chain of relations as the negations of
   * the relations, and of a disjunction as the conjunction of the negations,</li>
   * <li><code>Element(x, Interval({a, b}, {c, d}, ...))</code> and the same with
   * <code>IntervalData</code> as one interval each.</li>
   * </ul>
   */
  private static IAST disjuncts(IExpr constraint, EvalEngine engine) {
    if (constraint.isOr()) {
      return (IAST) constraint;
    }
    if (constraint.isAST(S.Unequal, 3)) {
      IExpr difference = F.Subtract(constraint.first(), constraint.second());
      return F.Or(F.LessEqual(difference, F.num(-UNEQUAL_GAP)),
          F.GreaterEqual(difference, F.num(UNEQUAL_GAP)));
    }
    if (constraint.isAST(S.Not, 2)) {
      IExpr negated = constraint.first();
      if (negated.isOr()) {
        IAST negations = ((IAST) negated).mapThread(c -> F.Not(c));
        return F.Or(engine.evaluate(negations.setAtCopy(0, S.And)));
      }
      IASTAppendable relations = F.ast(S.And);
      appendConstraints(negated, relations, engine);
      if (relations.argSize() == 0 || !relations.forAll(FindMinimum::isRelations)) {
        return null;
      }
      // the links of a chain a < x < b one by one: Not of a chain stays unevaluated
      IASTAppendable negations = F.ast(S.Or);
      for (IExpr relation : relations) {
        for (IExpr link : ((IAST) relation).chainToAnd()) {
          IExpr negation = engine.evaluate(F.Not(link));
          if (negation.isAST(S.Not)) {
            return null;
          }
          negations.append(negation);
        }
      }
      return negations;
    }
    if (constraint.isAST(S.Element, 3) && constraint.first().isVariable()
        && (constraint.second().isAST(S.Interval) || constraint.second().isAST(S.IntervalData))
        && constraint.second().argSize() > 1) {
      IAST domain = (IAST) constraint.second();
      return F.mapRange(S.Or, 1, domain.size(),
          i -> F.Element(constraint.first(), F.unaryAST1(domain.head(), domain.get(i))));
    }
    return null;
  }

  /**
   * The conjunctions of relations the constraints are made of, one per combination of the ways the
   * disjunctions among them can hold: a single conjunction if there is no disjunction.
   *
   * @return <code>null</code> if a constraint is no relation and no disjunction, or there would be
   *         more than {@link #MAX_BRANCHES} conjunctions
   */
  private static List<IAST> disjunctiveBranches(IAST constraints, EvalEngine engine) {
    List<IAST> branches = new ArrayList<IAST>();
    if (!collectBranches(constraints, engine, branches)) {
      return null;
    }
    return branches;
  }

  private static boolean collectBranches(IAST conjunction, EvalEngine engine,
      List<IAST> branches) {
    for (int i = 1; i < conjunction.size(); i++) {
      IExpr constraint = conjunction.get(i);
      if (isRelations(constraint)) {
        continue;
      }
      IAST alternatives = disjuncts(constraint, engine);
      if (alternatives == null) {
        return false;
      }
      for (IExpr alternative : alternatives) {
        IASTAppendable branch = conjunction.copyAppendable();
        branch.remove(i);
        appendConstraints(alternative, branch, engine);
        if (!collectBranches(branch, engine, branches) || branches.size() > MAX_BRANCHES) {
          return false;
        }
      }
      return true;
    }
    branches.add(conjunction);
    return true;
  }

  /**
   * The best of the extrema under each conjunction of relations, the first of equal ones. The
   * searches are quiet, so that a conjunction without an extremum prints nothing; if no conjunction
   * has one, the first is searched again to print why.
   */
  private static IExpr bestBranch(ISymbol head, IExpr function, List<IAST> branches,
      List<VariableSpec> specs, GoalType goalType, int maxIterations, boolean explicitIterations,
      String method, boolean automaticMethod, IExpr evaluationMonitor, IExpr stepMonitor,
      EvalEngine engine) {
    IExpr best = F.NIL;
    double bestValue = Double.NaN;
    for (IAST branch : branches) {
      IExpr result;
      boolean quiet = engine.isQuietMode();
      try {
        engine.setQuietMode(true);
        result = findExtremum(head, function, F.list(function, branch), specs, goalType,
            maxIterations, explicitIterations, method, automaticMethod, evaluationMonitor,
            stepMonitor, engine);
      } catch (MathRuntimeException mre) {
        continue;
      } finally {
        engine.setQuietMode(quiet);
      }
      if (!result.isList2() || !result.second().isListOfRules()) {
        continue;
      }
      double value = result.first().evalfNaN();
      if (Double.isNaN(value)) {
        continue;
      }
      if (best.isNIL()
          || (goalType == GoalType.MINIMIZE ? value < bestValue : value > bestValue)) {
        best = result;
        bestValue = value;
      }
    }
    if (best.isPresent()) {
      return best;
    }
    return findExtremum(head, function, F.list(function, branches.get(0)), specs, goalType,
        maxIterations, explicitIterations, method, automaticMethod, evaluationMonitor, stepMonitor,
        engine);
  }

  /**
   * The relation holds at the point <code>rules</code> up to the rounding of a machine search.
   */
  private static boolean holdsAt(IExpr relation, IAST rules, EvalEngine engine) {
    if (!(relation instanceof IAST) || relation.argSize() < 2) {
      return false;
    }
    IAST chain = (IAST) relation;
    for (IExpr link : chain.chainToAnd()) {
      double lhs = engine.evalN(F.subst(link.first(), rules)).evalfNaN();
      double rhs = engine.evalN(F.subst(link.second(), rules)).evalfNaN();
      double tolerance = 1.0e-7 * (1.0 + Math.abs(lhs) + Math.abs(rhs));
      boolean holds;
      if (link.isAST(S.Equal)) {
        holds = Math.abs(lhs - rhs) <= tolerance;
      } else if (link.isAST(S.Less) || link.isAST(S.LessEqual)) {
        holds = lhs <= rhs + tolerance;
      } else {
        holds = lhs + tolerance >= rhs;
      }
      if (!holds) {
        return false;
      }
    }
    return true;
  }

  /** A relation (a chain of <code>==, &lt;, &lt;=, &gt;, &gt;=</code>) or a conjunction of them. */
  private static boolean isRelations(IExpr expr) {
    if (expr.isAnd()) {
      return ((IAST) expr).forAll(FindMinimum::isRelations);
    }
    return expr.argSize() >= 2 && (expr.isAST(S.Equal) || expr.isAST(S.Less)
        || expr.isAST(S.LessEqual) || expr.isAST(S.Greater) || expr.isAST(S.GreaterEqual));
  }

  /**
   * The optimum of a linear objective under linear equations and inequalities, from the simplex
   * algorithm: its vertex is exact to machine precision, where the constrained local search only
   * comes close to it.
   *
   * @return <code>{value, {x -&gt; x0, ...}}</code> or {@link F#NIL} if the problem isn't linear,
   *         is unbounded or has no feasible point
   */
  private static IExpr linearProgram(IExpr function, IAST constraints, IAST varsList,
      GoalType goalType, EvalEngine engine) {
    if (!isLinear(function, varsList, engine)) {
      return F.NIL;
    }
    for (IExpr constraint : constraints) {
      if (!(constraint.isAST(S.Equal, 3) || constraint.isAST(S.LessEqual, 3)
          || constraint.isAST(S.GreaterEqual, 3) || constraint.isAST(S.Less, 3)
          || constraint.isAST(S.Greater, 3))
          || !isLinear(F.Subtract(constraint.first(), constraint.second()), varsList, engine)) {
        return F.NIL;
      }
    }
    // a variable like c(1) is a symbol for the conversion to the linear program
    IASTAppendable symbols = F.ListAlloc(varsList.argSize());
    java.util.Map<IExpr, IExpr> renamed = new java.util.HashMap<IExpr, IExpr>();
    for (IExpr variable : varsList) {
      ISymbol symbol = F.Dummy("x" + (symbols.argSize() + 1));
      symbols.append(symbol);
      renamed.put(variable, symbol);
    }
    VariablesSet variables = new VariablesSet(symbols);
    List<IExpr> variableList = variables.getArrayList();
    if (variableList.size() != varsList.argSize()) {
      return F.NIL;
    }
    try {
      org.hipparchus.optim.linear.LinearObjectiveFunction objective =
          new org.matheclipse.core.convert.Expr2LP(F.subst(function, renamed), variables)
              .expr2ObjectiveFunction();
      List<org.hipparchus.optim.linear.LinearConstraint> linearConstraints =
          new ArrayList<org.hipparchus.optim.linear.LinearConstraint>(constraints.argSize());
      for (IExpr constraint : constraints) {
        linearConstraints.add(new org.matheclipse.core.convert.Expr2LP(
            engine.evaluate(F.subst(constraint, renamed)), variables).expr2Constraint());
      }
      PointValuePair solution = new org.hipparchus.optim.linear.SimplexSolver().optimize(objective,
          new org.hipparchus.optim.linear.LinearConstraintSet(linearConstraints), goalType,
          new org.hipparchus.optim.linear.NonNegativeConstraint(false),
          org.hipparchus.optim.linear.PivotSelectionRule.BLAND);
      double[] values = solution.getPointRef();
      IASTAppendable rules = F.ListAlloc(varsList.argSize());
      for (int i = 1; i < varsList.size(); i++) {
        rules.append(
            F.Rule(varsList.get(i), F.num(values[variableList.indexOf(symbols.get(i))])));
      }
      return F.list(F.num(objective.value(values)), rules);
    } catch (MathRuntimeException | ArithmeticException | ClassCastException
        | org.matheclipse.core.eval.exception.ArgumentTypeException e) {
      // unbounded or infeasible: the local search reports it
      return F.NIL;
    }
  }

  /**
   * The minimum of a strictly convex quadratic objective, or the maximum of a strictly concave one,
   * under linear equations and inequalities. It is the only local extremum, so the start values
   * don't matter.
   *
   * @return <code>{value, {x -&gt; x0, ...}}</code> or {@link F#NIL} if the problem has another
   *         form, no feasible point, or its extremum lies on the boundary of a strict inequality
   */
  private static @AllowNIL IExpr quadraticProgram(IExpr function, IAST constraints, IAST varsList,
      double[] lowerBounds, double[] upperBounds, GoalType goalType, EvalEngine engine) {
    final int n = varsList.argSize();
    List<double[]> equations = new ArrayList<double[]>();
    List<double[]> inequalities = new ArrayList<double[]>();
    List<Boolean> strict = new ArrayList<Boolean>();
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < 2; j++) {
        final double bound = j == 0 ? lowerBounds[i] : upperBounds[i];
        if (!Double.isInfinite(bound)) {
          double[] row = new double[n + 1];
          row[i] = j == 0 ? 1.0 : -1.0;
          row[n] = row[i] * bound;
          inequalities.add(row);
          strict.add(false);
        }
      }
    }
    for (IExpr constraint : constraints) {
      final boolean equal = constraint.isAST(S.Equal);
      final boolean less = constraint.isAST(S.Less) || constraint.isAST(S.LessEqual);
      if ((!equal && !less && !constraint.isAST(S.Greater) && !constraint.isAST(S.GreaterEqual))
          || constraint.argSize() < 2) {
        return F.NIL;
      }
      for (int j = 1; j < constraint.argSize(); j++) {
        IExpr lhs = ((IAST) constraint).get(j);
        IExpr rhs = ((IAST) constraint).get(j + 1);
        double[] row = linearCoefficients(
            engine.evaluate(less ? F.Subtract(rhs, lhs) : F.Subtract(lhs, rhs)), varsList, engine);
        if (row == null) {
          return F.NIL;
        }
        row[n] = -row[n];
        if (equal) {
          equations.add(row);
        } else {
          inequalities.add(row);
          strict.add(constraint.isAST(S.Less) || constraint.isAST(S.Greater));
        }
      }
    }

    final double sign = goalType == GoalType.MAXIMIZE ? -1.0 : 1.0;
    double[][] q = new double[n][n];
    double[] c = new double[n];
    IAST origin = F.mapList(varsList, v -> F.Rule(v, F.C0));
    for (int i = 0; i < n; i++) {
      IExpr partial = engine.evalQuiet(F.D(function, varsList.get(i + 1)));
      for (int j = 0; j <= i; j++) {
        IExpr second = engine.evalQuiet(F.D(partial, varsList.get(j + 1)));
        if (!varsList.forAll(v -> second.isFree(v))) {
          return F.NIL;
        }
        q[i][j] = sign * realValue(second, engine);
        q[j][i] = q[i][j];
        if (!Double.isFinite(q[i][j])) {
          return F.NIL;
        }
      }
      c[i] = sign * realValue(F.subst(partial, origin), engine);
      if (!(q[i][i] > 0.0) || !Double.isFinite(c[i])) {
        return F.NIL;
      }
    }
    ConvexQuadraticProgram.Solution solution =
        ConvexQuadraticProgram.solve(q, c, equations, inequalities);
    if (solution == null) {
      return F.NIL;
    }
    final double[] point = solution.point;
    for (int k = 0; k < strict.size(); k++) {
      if (solution.multipliers[k] > 0.0) {
        if (strict.get(k)) {
          return F.NIL;
        }
        // an active bound of one variable is met exactly
        double[] row = inequalities.get(k);
        int variable = -1;
        int nonzero = 0;
        for (int i = 0; i < n; i++) {
          if (row[i] != 0.0) {
            nonzero++;
            variable = i;
          }
        }
        if (nonzero == 1) {
          point[variable] = row[n] / row[variable] + 0.0;
        }
      }
    }
    IAST rules = F.mapRange(1, varsList.size(), j -> F.Rule(varsList.get(j), F.num(point[j - 1])));
    for (int k = 0; k < strict.size(); k++) {
      if (strict.get(k)) {
        double slack = -inequalities.get(k)[n];
        for (int i = 0; i < n; i++) {
          slack += inequalities.get(k)[i] * point[i];
        }
        if (!(slack > 0.0)) {
          return F.NIL;
        }
      }
    }
    IExpr value = engine.evalQuiet(F.N(F.subst(function, rules)));
    return value.isReal() ? F.list(F.num(value.evalf()), rules) : F.NIL;
  }

  /** The value of a real expression, otherwise {@link Double#NaN}. */
  private static double realValue(IExpr expr, EvalEngine engine) {
    IExpr value = engine.evalQuiet(F.N(expr));
    return value.isReal() ? value.evalf() : Double.NaN;
  }

  /**
   * The numbers <code>{a_1, ..., a_n, c}</code> of the linear polynomial <code>a.x + c</code>, or
   * <code>null</code> if the expression is no linear polynomial with real coefficients.
   */
  private static double[] linearCoefficients(IExpr expr, IAST varsList, EvalEngine engine) {
    if (!isLinear(expr, varsList, engine)) {
      return null;
    }
    final int n = varsList.argSize();
    double[] coefficients = new double[n + 1];
    for (int i = 0; i < n; i++) {
      coefficients[i] = engine.evalN(F.D(expr, varsList.get(i + 1))).evalf();
    }
    coefficients[n] =
        engine.evalN(F.subst(expr, F.mapList(varsList, v -> F.Rule(v, F.C0)))).evalf();
    return coefficients;
  }

  /** Whether the expression is a linear polynomial of the variables with real coefficients. */
  private static boolean isLinear(IExpr expr, IAST varsList, EvalEngine engine) {
    if (!Solve.isAffine(engine.evaluate(expr), varsList)) {
      return false;
    }
    for (IExpr variable : varsList) {
      IExpr derivative = engine.evalN(F.D(expr, variable));
      if (!derivative.isReal()) {
        return false;
      }
    }
    return engine.evalN(F.subst(expr, F.mapList(varsList, v -> F.Rule(v, F.C0)))).isReal();
  }

  /**
   * Whether every term of the function is a square with a positive factor, or a number which isn't
   * negative.
   */
  private static boolean isSumOfSquares(IExpr function) {
    final IAST terms = function.isPlus() ? (IAST) function : F.Plus(function);
    return terms.forAll(term -> {
      if (term.isReal()) {
        return !term.isNegative();
      }
      if (term.isTimes()) {
        return ((IAST) term).forAll(factor -> factor.isPositiveResult() || isSquare(factor));
      }
      return isSquare(term);
    });
  }

  /** <code>x^4</code> is the square of <code>x^2</code>, and <code>E^x</code> the one of <code>E^(x/2)</code>. */
  private static boolean isSquare(IExpr expr) {
    if (!expr.isPower()) {
      return false;
    }
    final int exponent = expr.exponent().toIntDefault();
    return (exponent != Integer.MIN_VALUE && exponent != 0 && (exponent & 1) == 0)
        || (expr.base().isPositiveResult()
            && expr.exponent().isFree(x -> x.isComplex() || x.isComplexNumeric(), false));
  }

  /**
   * The method name in the spelling of the <code>*_METHOD</code> constants or <code>null</code> if
   * there is no such method.
   */
  private static String canonicalMethod(String method) {
    for (int i = 0; i < METHODS.length; i++) {
      if (METHODS[i].equalsIgnoreCase(method)) {
        return METHODS[i];
      }
    }
    // the method names of WMA, answered by the method here which is nearest to them
    if ("Newton".equalsIgnoreCase(method) || "QuasiNewton".equalsIgnoreCase(method)
        || "Gradient".equalsIgnoreCase(method)) {
      return CONJUGATEGRADIENT_METHOD;
    }
    if ("PrincipalAxis".equalsIgnoreCase(method)) {
      return POWELL_METHOD;
    }
    if ("InteriorPoint".equalsIgnoreCase(method)) {
      return SEQUENTIAL_QUADRATIC_METHOD;
    }
    return null;
  }

  private static SimpleBounds intersect(SimpleBounds first, SimpleBounds second) {
    if (first == null) {
      return second;
    }
    double[] lower = first.getLower();
    double[] upper = first.getUpper();
    double[] lower2 = second.getLower();
    double[] upper2 = second.getUpper();
    for (int i = 0; i < lower.length; i++) {
      lower[i] = Math.max(lower[i], lower2[i]);
      upper[i] = Math.min(upper[i], upper2[i]);
    }
    return new SimpleBounds(lower, upper);
  }

  /**
   * A start value outside of the bounds - the default one for <code>0 &lt;= x &lt;= 1</code>, for
   * example - is replaced by the middle of the box, or by the bound it violates if the box is open
   * on the other side. The bounded optimizers refuse a start point outside of the box.
   */
  private static void moveIntoBounds(double[] initialValues, SimpleBounds bounds) {
    double[] lower = bounds.getLower();
    double[] upper = bounds.getUpper();
    for (int i = 0; i < initialValues.length; i++) {
      if (initialValues[i] < lower[i] || initialValues[i] > upper[i]) {
        if (!Double.isInfinite(lower[i]) && !Double.isInfinite(upper[i])) {
          initialValues[i] = 0.5 * (lower[i] + upper[i]);
        } else {
          initialValues[i] = initialValues[i] < lower[i] ? lower[i] : upper[i];
        }
      }
    }
  }

  /**
   * Read the search specifications <code>ast.get(2) ... ast.get(lastSpecPosition)</code>.
   *
   * @return <code>null</code> if a specification isn't valid - the message was printed in that case
   */
  private static List<VariableSpec> variableSpecs(final IAST ast, int lastSpecPosition,
      ISymbol head, EvalEngine engine) {
    IAST entries;
    if (lastSpecPosition > 2) {
      entries = F.mapRange(2, lastSpecPosition + 1, i -> ast.get(i));
    } else {
      IExpr arg2 = ast.arg2();
      if (!arg2.isList()) {
        IExpr evaluated = engine.evaluate(arg2);
        if (evaluated.isList()) {
          arg2 = evaluated;
        }
      }
      if (!arg2.isList()) {
        entries = F.List(arg2);
      } else {
        IAST list = (IAST) arg2;
        if (list.argSize() >= 2 && list.argSize() <= 5 && !list.exists(x -> x.isList())
            && engine.evaluate(list.arg2()).isNumericFunction(true)) {
          // {x, x0}, {x, x0, x1}, {x, x0, xmin, xmax}, {x, x0, x1, xmin, xmax}
          entries = F.List(list);
        } else {
          // {{x, x0}, {y, y0}, ...} or the variables {x, y, ...}
          entries = list;
        }
      }
    }
    if (entries.argSize() == 0) {
      // Search specification `1` should be a list with 1 to 3 elements.
      Errors.printMessage(head, "fdss", F.List(entries), engine);
      return null;
    }
    List<VariableSpec> specs = new ArrayList<VariableSpec>(entries.argSize());
    for (int i = 1; i < entries.size(); i++) {
      IExpr entry = entries.get(i);
      IExpr variable = entry.isList() && entry.argSize() >= 1 ? entry.first() : entry;
      if (entry.isList() && (entry.argSize() < 1 || entry.argSize() > 5)) {
        // Search specification `1` should be a list with 1 to 3 elements.
        Errors.printMessage(head, "fdss", F.List(entry), engine);
        return null;
      }
      if (!entry.isList() && entry.isNumericFunction(true)) {
        // Search specification `1` without variables should be a list with 1 to 5 elements.
        Errors.printMessage(head, "fdssnv", F.List(entry), engine);
        return null;
      }
      if (!variable.isVariable() || variable.isBuiltInSymbol()) {
        // `1` is not a valid variable.
        Errors.printMessage(head, "ivar", F.List(variable), engine);
        return null;
      }
      double start = DEFAULT_START_VALUE;
      double lower = Double.NEGATIVE_INFINITY;
      double upper = Double.POSITIVE_INFINITY;
      double secondStart = Double.NaN;
      if (entry.isList()) {
        IAST spec = (IAST) entry;
        if (spec.argSize() >= 2) {
          start = engine.evaluate(spec.arg2()).evalfNaN();
        }
        if (spec.argSize() == 3) {
          secondStart = engine.evaluate(spec.arg3()).evalfNaN();
        }
        if (spec.argSize() == 4) {
          lower = engine.evaluate(spec.arg3()).evalfNaN();
          upper = engine.evaluate(spec.arg4()).evalfNaN();
        }
        if (spec.argSize() == 5) {
          // {x, x0, x1, xmin, xmax}: two start values and the search range; the bounded search
          // starts at x0 alone, x1 is only checked
          secondStart = engine.evaluate(spec.arg3()).evalfNaN();
          lower = engine.evaluate(spec.arg4()).evalfNaN();
          upper = engine.evaluate(spec.arg5()).evalfNaN();
        }
        for (int j = 2; j <= spec.argSize(); j++) {
          IExpr value = engine.evaluate(spec.get(j));
          if (!value.isNumericFunction(true) && !value.isInfinity()
              && !value.isNegativeInfinity()) {
            // Value `1` in search specification `2` is not a number or array of numbers.
            Errors.printMessage(head, "srect", F.List(spec.get(j), entry), engine);
            return null;
          }
        }
        if (Double.isNaN(start) || Double.isNaN(lower) || Double.isNaN(upper) || lower > upper
            || ((spec.argSize() == 3 || spec.argSize() == 5) && Double.isNaN(secondStart))) {
          // Search specification `1` should be a list with 1 to 3 elements.
          Errors.printMessage(head, "fdss", F.List(entry), engine);
          return null;
        }
      }
      for (VariableSpec previous : specs) {
        if (previous.variable.equals(variable)) {
          // Duplicate parameter `1` found in `2`.
          Errors.printMessage(head, "fdup", F.List(variable, entries), engine);
          return null;
        }
      }
      specs.add(new VariableSpec(variable, start, lower, upper, secondStart,
          entry.isList() && entry.argSize() >= 2));
    }
    return specs;
  }

  private static boolean createLinearConstraints(IAST andAST, IAST varsList, EvalEngine engine,
      OptimizationData[] optimizationData) {
    if (andAST.size() > 1) {
      int varsSize = varsList.argSize();
      double[] inequalitiesConstants = new double[andAST.argSize()];
      ArrayList<double[]> inequalitiesList = new ArrayList<double[]>();
      int[] inequalitiesConstantsIndex = new int[] {0};
      double[] equalitiesConstants = new double[andAST.argSize()];
      ArrayList<double[]> equalitiesList = new ArrayList<double[]>();
      int[] equalitiesConstantsIndex = new int[] {0};
      for (int i = 1; i < andAST.size(); i++) {
        IExpr temp = andAST.get(i);
        if (temp.isRelationalBinary()) {
          if (temp.isEqual()) {
            if (!createLinearRelation(F.Subtract(temp.first(), temp.second()), equalitiesList,
                equalitiesConstants, equalitiesConstantsIndex, varsList, engine)) {
              return false;
            }
          } else if (temp.isAST(S.LessEqual, 3)) {
            // see https://github.com/Hipparchus-Math/hipparchus/discussions/334
            if (!createLinearRelation(F.Subtract(temp.second(), temp.first()), inequalitiesList,
                inequalitiesConstants, inequalitiesConstantsIndex, varsList, engine)) {
              return false;
            }
          } else if (temp.isAST(S.GreaterEqual, 3)) {
            // https://github.com/Hipparchus-Math/hipparchus/discussions/334
            if (!createLinearRelation(F.Subtract(temp.first(), temp.second()), inequalitiesList,
                inequalitiesConstants, inequalitiesConstantsIndex, varsList, engine)) {
              return false;
            }
          } else {
            return false;
          }
        } else {
          return false;
        }
      }
      if (inequalitiesList.size() > 0) {
        LinearInequalityConstraint ineqc =
            createLinearInequalitiyConstraints(inequalitiesConstants, inequalitiesList, varsSize);
        optimizationData[0] = ineqc;
      }
      if (equalitiesList.size() > 0) {
        LinearEqualityConstraint eqc =
            createLinearEqualityConstraints(varsSize, equalitiesConstants, equalitiesList);
        optimizationData[1] = eqc;
      }
      return true;
    }
    return false;
  }

  /**
   * Read the relations as the vector valued constraints <code>g(x) &gt;= 0</code> and
   * <code>h(x) == 0</code> with symbolic Jacobian matrices. Strict inequalities are read as
   * <code>&gt;=</code>.
   *
   * @return <code>false</code> if a relation is no equation or inequality, or isn't a real number
   *         at the start values
   */
  private static boolean createNonlinearConstraints(IAST andAST, IAST varsList,
      double[] initialValues, EvalEngine engine, OptimizationData[] optimizationData) {
    List<IExpr> inequalities = new ArrayList<IExpr>();
    List<IExpr> equalities = new ArrayList<IExpr>();
    for (int i = 1; i < andAST.size(); i++) {
      IExpr temp = andAST.get(i);
      if (!temp.isAST() || temp.argSize() < 2) {
        return false;
      }
      IAST relation = (IAST) temp;
      final boolean less = relation.isAST(S.Less) || relation.isAST(S.LessEqual);
      if (!less && !relation.isAST(S.Greater) && !relation.isAST(S.GreaterEqual)
          && !relation.isAST(S.Equal)) {
        return false;
      }
      // a < b < c
      for (int j = 1; j < relation.argSize(); j++) {
        IExpr lhs = relation.get(j);
        IExpr rhs = relation.get(j + 1);
        IExpr difference = engine.evaluate(less ? F.Subtract(rhs, lhs) : F.Subtract(lhs, rhs));
        (relation.isAST(S.Equal) ? equalities : inequalities).add(F.substAbs(difference));
      }
    }
    SymbolicVectorFunction g = new SymbolicVectorFunction(inequalities, varsList, engine);
    SymbolicVectorFunction h = new SymbolicVectorFunction(equalities, varsList, engine);
    RealVector start = new ArrayRealVector(initialValues, false);
    if (!g.isNumeric(start) || !h.isNumeric(start)) {
      return false;
    }
    optimizationData[0] = null;
    optimizationData[1] = null;
    if (inequalities.size() > 0) {
      optimizationData[0] = new InequalityConstraint(new ArrayRealVector(inequalities.size())) {
        @Override
        public int dim() {
          return g.dim();
        }

        @Override
        public RealVector value(RealVector x) {
          return g.value(x);
        }

        @Override
        public RealMatrix jacobian(RealVector x) {
          return g.jacobian(x);
        }
      };
    }
    if (equalities.size() > 0) {
      optimizationData[1] = new EqualityConstraint(new ArrayRealVector(equalities.size())) {
        @Override
        public int dim() {
          return h.dim();
        }

        @Override
        public RealVector value(RealVector x) {
          return h.value(x);
        }

        @Override
        public RealMatrix jacobian(RealVector x) {
          return h.jacobian(x);
        }
      };
    }
    return true;
  }

  /**
   * Expressions in the variables of the search together with their symbolic derivatives.
   */
  private static final class SymbolicVectorFunction {
    final IExpr[] functions;
    final IExpr[][] jacobian;
    final IAST varsList;

    SymbolicVectorFunction(List<IExpr> functions, IAST varsList, EvalEngine engine) {
      this.varsList = varsList;
      this.functions = functions.toArray(new IExpr[0]);
      this.jacobian = new IExpr[this.functions.length][varsList.argSize()];
      for (int i = 0; i < this.functions.length; i++) {
        for (int j = 0; j < varsList.argSize(); j++) {
          jacobian[i][j] = engine.evaluate(F.D(this.functions[i], varsList.get(j + 1)));
        }
      }
    }

    int dim() {
      return varsList.argSize();
    }

    private Function<IExpr, IExpr> at(RealVector x) {
      return v -> {
        int index = varsList.indexOf(v);
        return index > 0 ? F.num(x.getEntry(index - 1)) : F.NIL;
      };
    }

    RealVector value(RealVector x) {
      Function<IExpr, IExpr> point = at(x);
      double[] result = new double[functions.length];
      for (int i = 0; i < functions.length; i++) {
        result[i] = functions[i].evalfNaN(point);
      }
      return new ArrayRealVector(result, false);
    }

    RealMatrix jacobian(RealVector x) {
      Function<IExpr, IExpr> point = at(x);
      double[][] result = new double[functions.length][varsList.argSize()];
      for (int i = 0; i < functions.length; i++) {
        for (int j = 0; j < result[i].length; j++) {
          result[i][j] = jacobian[i][j].evalfNaN(point);
        }
      }
      return new Array2DRowRealMatrix(result, false);
    }

    boolean isNumeric(RealVector x) {
      if (functions.length == 0) {
        return true;
      }
      return !value(x).isNaN() && Arrays.stream(jacobian(x).getData())
          .allMatch(row -> Arrays.stream(row).noneMatch(Double::isNaN));
    }
  }

  /**
   * Read the linear relation <code>difference &gt;= 0</code> or <code>difference == 0</code> as a
   * row of coefficients and a constant.
   *
   * @return <code>false</code> if <code>difference</code> is not linear in the variables
   */
  private static boolean createLinearRelation(IExpr difference, ArrayList<double[]> rowList,
      double[] constants, int[] constantsIndex, IAST varsList, EvalEngine engine) {
    double[] coefficients = new double[varsList.argSize()];
    IASTAppendable rhs = F.PlusAlloc(4);
    IAST plus = engine.evaluate(F.Expand(difference)).makeAST(S.Plus);
    for (int j = 1; j < plus.size(); j++) {
      IExpr addend = plus.get(j);
      if (addend.isFree(x -> varsList.contains(x), false)) {
        rhs.append(addend.negate());
        continue;
      }
      int offset = getVariableOffset(varsList, addend);
      double coefficient = 1.0;
      if (offset < 0 && addend.isTimes()) {
        IAST times = (IAST) addend;
        for (int k = 1; k < times.size(); k++) {
          offset = getVariableOffset(varsList, times.get(k));
          if (offset >= 0) {
            IASTMutable rest = times.removeAtCopy(k);
            if (!rest.isFree(x -> varsList.contains(x), false)) {
              return false;
            }
            coefficient = rest.evalfNaN();
            break;
          }
        }
      }
      if (offset < 0 || Double.isNaN(coefficient)) {
        return false;
      }
      coefficients[offset] += coefficient;
    }
    double constant = rhs.evalfNaN();
    if (Double.isNaN(constant)) {
      return false;
    }
    rowList.add(coefficients);
    constants[constantsIndex[0]++] = constant;
    return true;
  }


  private static LinearEqualityConstraint createLinearEqualityConstraints(int varsSize,
      double[] equalitiesConstants, ArrayList<double[]> equalitiesList) {
    double[][] coefficientMatrix = new double[equalitiesList.size()][varsSize];
    double[] constantVector = new double[equalitiesList.size()];
    System.arraycopy(equalitiesConstants, 0, constantVector, 0, equalitiesList.size());
    for (int i = 0; i < equalitiesList.size(); i++) {
      double[] ds = equalitiesList.get(i);
      System.arraycopy(ds, 0, coefficientMatrix[i], 0, ds.length);
    }
    LinearEqualityConstraint eqc = new LinearEqualityConstraint(coefficientMatrix, constantVector);
    return eqc;
  }

  /**
   * Creates the linear inequality constraints from the given list of inequalities.
   * 
   * @param inequalitiesConstants
   * @param inequalitiesList
   * @param varsSize
   * @return
   */
  private static LinearInequalityConstraint createLinearInequalitiyConstraints(
      double[] inequalitiesConstants, ArrayList<double[]> inequalitiesList, int varsSize) {
    double[][] coefficientMatrix = new double[inequalitiesList.size()][varsSize];
    double[] constantVector = new double[inequalitiesList.size()];
    System.arraycopy(inequalitiesConstants, 0, constantVector, 0, inequalitiesList.size());
    for (int i = 0; i < inequalitiesList.size(); i++) {
      double[] ds = inequalitiesList.get(i);
      System.arraycopy(ds, 0, coefficientMatrix[i], 0, ds.length);
    }
    LinearInequalityConstraint ineqc =
        new LinearInequalityConstraint(coefficientMatrix, constantVector);
    return ineqc;
  }

  /**
   * Creates the simple bounds for the variables. After processing, we have a reduced
   * <code>reducedAndAST</code> list containing only the entries which are not used to determine the
   * bounds.
   * 
   * @param reducedAndAST reduced list containing only the entries which are not used to determine
   *        the bounds
   * @param varsList
   * @param engine
   * @return the simple bounds for the variables extracted from the given <code>reducedAndAST</code>
   */
  private static SimpleBounds createSimpleBounds(IASTAppendable reducedAndAST, IAST varsList,
      EvalEngine engine) {
    int varsSize = varsList.argSize();
    if (varsSize <= 0) {
      return null;
    }
    double[] lowerBounds = new double[varsSize];
    double[] upperBounds = new double[varsSize];
    for (int i = 0; i < varsSize; i++) {
      lowerBounds[i] = Double.NEGATIVE_INFINITY;
      upperBounds[i] = Double.POSITIVE_INFINITY;
    }

    int j = 1;
    while (j < reducedAndAST.size()) {
      IExpr temp = reducedAndAST.get(j);
      VariablesSet vars = new VariablesSet(temp);
      if (vars.size() == 1
          && temp.isFunctionID(ID.Greater, ID.GreaterEqual, ID.Less, ID.LessEqual)) {
        final IAST relationAST = (IAST) temp;
        final IBuiltInSymbol relationHead = (IBuiltInSymbol) relationAST.head();
        IExpr variable = vars.firstVariable();
        if (relationAST.argSize() == 2) {
          IExpr[] value = extractVariable(relationHead, relationAST.arg1(), relationAST.arg2(),
              variable, engine);
          int offset = getVariableOffset(varsList, variable);
          if (value != null && offset >= 0) {
            double bound = value[0].evalfNaN();
            if (Double.isNaN(bound)) {
              return null;
            }
            if (value[1] == S.Less) {
              upperBounds[offset] = bound;
              double ulp = Math.ulp(upperBounds[offset]);
              if (ulp > 0.0) {
                upperBounds[offset] -= 2 * ulp;
              }
            } else if (value[1] == S.LessEqual) {
              upperBounds[offset] = bound;
            } else if (value[1] == S.Greater) {
              lowerBounds[offset] = bound;
              double ulp = Math.ulp(lowerBounds[offset]);
              if (ulp > 0.0) {
                lowerBounds[offset] += 2 * ulp;
              }
            } else if (value[1] == S.GreaterEqual) {
              lowerBounds[offset] = bound;
            }
            reducedAndAST.remove(j);
            continue;
          }
        } else if (relationAST.argSize() == 3 && relationAST.arg2().equals(variable)
            && getVariableOffset(varsList, variable) >= 0) {
          int offset = getVariableOffset(varsList, variable);
          double lowerBound = relationAST.arg1().evalfNaN();
          double upperBound = relationAST.arg3().evalfNaN();
          if (Double.isNaN(lowerBound) || Double.isNaN(upperBound)) {
            return null;
          }
          if (relationHead == S.Less) {
            lowerBounds[offset] = lowerBound;
            upperBounds[offset] = upperBound;
            double ulp = Math.ulp(lowerBounds[offset]);
            if (ulp > 0.0) {
              lowerBounds[offset] += 2 * ulp;
            }
            ulp = Math.ulp(upperBounds[offset]);
            if (ulp > 0.0) {
              upperBounds[offset] -= 2 * ulp;
            }
          } else if (relationHead == S.LessEqual) {
            lowerBounds[offset] = lowerBound;
            upperBounds[offset] = upperBound;

          } else if (relationHead == S.Greater) {
            lowerBounds[offset] = upperBound;
            upperBounds[offset] = lowerBound;
            double ulp = Math.ulp(lowerBounds[offset]);
            if (ulp > 0.0) {
              lowerBounds[offset] += 2 * ulp;
            }
            ulp = Math.ulp(upperBounds[offset]);
            if (ulp > 0.0) {
              upperBounds[offset] -= 2 * ulp;
            }
          } else if (relationHead == S.GreaterEqual) {
            lowerBounds[offset] = upperBound;
            upperBounds[offset] = lowerBound;
          }
          reducedAndAST.remove(j);
          continue;

        }
      }

      j++;
    }
    return new SimpleBounds(lowerBounds, upperBounds);
  }

  /**
   * Extracts the variable from the relation and returns the value of the variable and the relation.
   * 
   * @param relation {@link S#LessEqual} or {@link S#GreaterEqual}
   * @param lhs left hand side of the relation
   * @param rhs right hand side of the relation
   * @param variable the variable to be extracted
   * @param engine the evaluation engine
   * @return an array containing the value of the variable at index 0 and the relation
   *         {@link S#GreaterEqual} or {@link S#LessEqual} at index 1 or <code>null</code> if the
   *         variable bounds could not be found
   */
  private static IExpr[] extractVariable(IBuiltInSymbol relation, IExpr lhs, IExpr rhs,
      IExpr variable, EvalEngine engine) {
    Predicate<IExpr> predicate = Predicates.in(variable);
    boolean boolArg1 = lhs.isFree(predicate, true);
    boolean boolArg2 = rhs.isFree(predicate, true);
    if (!boolArg1 && boolArg2) {
      if (lhs.isVariable()) {
        return new IExpr[] {rhs, relation};
      }
    } else if (boolArg1 && !boolArg2) {
      if (rhs.isVariable()) {
        IBuiltInSymbol newRelation = relation;
        if (relation == S.GreaterEqual) {
          newRelation = S.LessEqual;
        } else if (relation == S.Greater) {
          newRelation = S.Less;
        } else if (relation == S.LessEqual) {
          newRelation = S.GreaterEqual;
        } else if (relation == S.Less) {
          newRelation = S.Greater;
        }
        return new IExpr[] {lhs, newRelation};
      }
    }
    return null;
  }

  /**
   * Returns the offset of the variable in the list of variables.
   * 
   * @param varsList list of variables
   * @param variable the variable to be searched
   * @return <code>-1</code> if the variable is not found in the list of variables
   */
  private static int getVariableOffset(IAST varsList, IExpr variable) {
    for (int k = 1; k < varsList.size(); k++) {
      if (variable.equals(varsList.get(k))) {
        return k - 1;
      }
    }
    return -1;
  }

  /**
   * Move a start point where the function has a value which is too large for a machine number, like
   * <code>E^x</code> at <code>1000</code>, to a point next to it with a machine value: in steps of
   * doubling size to both sides for one variable, towards the origin for more of them. The start
   * point stays as it is if no such point is found.
   */
  private static void moveToFiniteValue(IExpr function, IAST variables, double[] start,
      SimpleBounds bounds) {
    final MultiVariateNumerical numerical = new MultiVariateNumerical(function, variables);
    final double[] point = start.clone();
    double step = 0.05 * Math.max(1.0, Math.abs(start[0]));
    for (int i = 1; i <= 2 * MAX_START_SHIFTS; i++) {
      if (start.length == 1) {
        // to the smaller side first
        point[0] = start[0] + (i % 2 == 1 ? -Math.signum(start[0]) : Math.signum(start[0])) * step;
        if (i % 2 == 0) {
          step *= 2.0;
        }
      } else {
        for (int k = 0; k < point.length; k++) {
          point[k] = start[k] * Math.pow(0.75, i);
        }
      }
      if (bounds != null) {
        moveIntoBounds(point, bounds);
      }
      if (Double.isFinite(numerical.value(point))) {
        System.arraycopy(point, 0, start, 0, start.length);
        return;
      }
    }
  }

  /** The largest number of steps {@link #moveToFiniteValue} takes to each side. */
  private static final int MAX_START_SHIFTS = 20;

  /**
   * Print message &quot;nrnum&quot; if the function doesn't evaluate to a real number for the
   * initial values.
   * 
   * @param function
   * @param variableList
   * @param initialStartValues
   * @param rules
   * @param engine
   * 
   * @return
   */
  private static IExpr testInitialValue(ISymbol head, IExpr function, IAST variableList,
      double[] initialValues, EvalEngine engine) {
    IAST initialStartValues = Convert.toVector(initialValues);
    IASTAppendable rules = F.ListAlloc(initialStartValues.argSize());
    for (int i = 1; i < initialStartValues.size(); i++) {
      rules.append(F.Rule(variableList.get(i), initialStartValues.get(i)));
    }
    IExpr initialResult = F.NIL;
    try {
      initialResult = engine.evaluate(F.subst(function, rules));
      if (!initialResult.isNumericFunction(true)) {
        // The Function value `1` is not a real number at `2`=`3`.
        return Errors.printMessage(head, "nrnum", F.List(initialResult, variableList, initialStartValues), engine);
      }
      IReal realNumber = initialResult.evalReal();
      if (realNumber == null) {
        // a complex value with a vanishing imaginary part, as Sqrt(-2.0)*Sqrt(-0.5), is real
        double value = engine.evalDoubleNaN(initialResult);
        if (!Double.isNaN(value)) {
          return F.num(value);
        }
        // The Function value `1` is not a real number at `2`=`3`.
        return Errors.printMessage(head, "nrnum", F.List(initialResult, variableList, initialStartValues), engine);
      }
      return realNumber;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    // The Function value `1` is not a real number at `2`=`3`.
    return Errors.printMessage(head, "nrnum", F.List(function, variableList, initialStartValues), engine);
  }

  private static class OptimizeSupplier implements Supplier<IExpr> {
    final ISymbol head;
    final int maxIterations;
    final GoalType goalType;
    final IExpr originalFunction;
    final IAST variableList;
    final double[] initialValues;
    final SimpleBounds simpleBounds;
    final OptimizationData[] optimizationData;
    final boolean constrained;
    String method;
    final EvalEngine engine;
    /** the expression of the option <code>EvaluationMonitor :> expr</code>, or <code>None</code> */
    IExpr evaluationMonitor = S.None;

    /** the expression of the option <code>StepMonitor :> expr</code>, or <code>None</code> */
    IExpr stepMonitor = S.None;

    /**
     * Search a function of one variable with Newton steps, which are counted by
     * <code>MaxIterations</code> and shown by <code>StepMonitor</code> one by one.
     */
    boolean newtonSteps = false;

    /** The second start value of a search of one variable, otherwise {@link Double#NaN}. */
    double secondStart = Double.NaN;

    public OptimizeSupplier(ISymbol head, GoalType goalType, IExpr function, IAST variableList,
        double[] initialValues, int maxIterations, String method, SimpleBounds simpleBounds,
        OptimizationData[] optimizationData, boolean constrained, EvalEngine engine) {
      this.head = head;
      this.goalType = goalType;
      this.originalFunction = function;
      this.variableList = variableList;
      this.initialValues = initialValues;
      this.maxIterations = maxIterations;
      this.leastSquares = method.equals(LEVENBERG_MARQUARDT_METHOD);
      this.method = leastSquares ? CONJUGATEGRADIENT_METHOD : method;
      this.simpleBounds = simpleBounds;
      this.optimizationData = optimizationData;
      this.constrained = constrained;
      this.engine = engine;
    }

    /** Is the function a sum of squares, whose minimum is improved by Newton steps? */
    private final boolean leastSquares;

    /** The best point any method evaluated the function at, and its value. */
    private double[] bestPoint = null;

    private double bestValue = Double.NaN;

    /** Record an evaluated point, <code>value</code> being the value of the original function. */
    private void record(double[] point, double value) {
      if (evaluationMonitor != S.None) {
        monitor(point, evaluationMonitor);
      }
      if (Double.isNaN(value) || constrained) {
        // the methods also evaluate points which violate the constraints, and the best of those
        // is no answer - a constrained search stopped by MaxIterations stays unevaluated
        return;
      }
      if (bestPoint == null
          || (goalType == GoalType.MAXIMIZE ? value > bestValue : value < bestValue)) {
        bestPoint = point.clone();
        bestValue = value;
      }
    }

    /**
     * Evaluate the <code>EvaluationMonitor</code> or <code>StepMonitor</code> expression with the
     * variables set to the point the function was just evaluated at or the step reached. The
     * variables are localized by <code>FindMinimum</code>, so their values are free to be set and
     * cleared here.
     */
    private void monitor(double[] point, IExpr monitorExpr) {
      monitorAt(variableList, point, monitorExpr, engine);
    }

    /**
     * Answers with the point it reached when the iterations run out, and says so with
     * <code>cvmit</code>: <code>FindMinimum(x^2+3*x+2, {x,5}, MaxIterations->1)</code> gives a
     * message and a result, not the call unevaluated.
     */
    @Override
    public IExpr get() {
      try {
        IExpr result = optimize();
        return Double.isNaN(secondStart) ? result : betweenStartValues(result);
      } catch (MathIllegalStateException mise) {
        // a search which ran away on an unbounded function has no point worth giving
        if (bestPoint != null && isNumeric(bestPoint) && Math.abs(bestValue) < RAN_AWAY
            && mise.getSpecifier().equals(LocalizedCoreFormats.MAX_COUNT_EXCEEDED)) {
          // Failed to converge to the requested accuracy or precision within `1` iterations.
          Errors.printMessage(head, "cvmit", F.list(F.ZZ(maxIterations)), engine);
          final double[] point = bestPoint;
          IASTAppendable ruleList = F.mapRange(1, variableList.size(),
              j -> F.Rule(variableList.get(j), F.num(point[j - 1])));
          return F.list(F.num(bestValue), ruleList);
        }
        throw mise;
      }
    }

    /**
     * Two start values which enclose a point better than both of them bracket an extremum. A search
     * from the first start value alone can stay at a flat point or leave the bracket: then Brent's
     * method narrows the bracket down to a new start of the search.
     *
     * @param result the result of the search from the first start value
     */
    private IExpr betweenStartValues(IExpr result) {
      final IExpr function = engine.evaluate(originalFunction);
      final MultiVariateNumerical numerical = new MultiVariateNumerical(function, variableList);
      final boolean maximize = goalType == GoalType.MAXIMIZE;
      final double first = initialValues[0];
      final double inner = first + GOLDEN_SECTION * (secondStart - first);
      final double innerValue = numerical.value(new double[] {inner});
      if (maximize ? !(innerValue > numerical.value(new double[] {first})
          && innerValue > numerical.value(new double[] {secondStart}))
          : !(innerValue < numerical.value(new double[] {first})
              && innerValue < numerical.value(new double[] {secondStart}))) {
        return result;
      }
      final double left = Math.min(first, secondStart);
      final double right = Math.max(first, secondStart);
      if (result.isList2() && result.second().isListOfRules()) {
        final double found = result.second().first().second().evalfNaN();
        final double foundValue = result.first().evalfNaN();
        if (found > left && found < right
            && (maximize ? foundValue >= innerValue : foundValue <= innerValue)) {
          return result;
        }
      }
      PointValuePair narrowed = brent(numerical::value, maximize, new double[] {left, right},
          new MaxEval(MIN_EVALUATIONS), new MaxIter(maxIterations));
      initialValues[0] = narrowed.getPointRef()[0];
      return optimize();
    }

    private IExpr optimize() {
      PointValuePair optimum = null;
      InitialGuess initialGuess = new InitialGuess(initialValues);
      // MaxIterations counts the iterations of a method; the function evaluations only get a
      // ceiling which keeps a diverging search from running forever
      final MaxIter maxIter = new MaxIter(maxIterations);
      final int maxEvaluations = (int) Math.min(Integer.MAX_VALUE,
          Math.max(MIN_EVALUATIONS, EVALUATIONS_PER_ITERATION * (long) maxIterations));
      final MaxEval maxEval = new MaxEval(maxEvaluations);
      IExpr function = engine.evaluate(originalFunction);
      if (newtonSteps && initialValues.length == 1 && simpleBounds == null && !constrained
          && variableList.arg1().isSymbol()) {
        IExpr newton = univariateNewton(function);
        if (newton.isPresent()) {
          return newton;
        }
      }
      if (method.equals(SEQUENTIAL_QUADRATIC_METHOD)) {
        try {
          // https://github.com/Hipparchus-Math/hipparchus/pull/404
          // SQPOptimizerS2 doesn't read the GoalType and always minimizes
          final boolean maximize = goalType == GoalType.MAXIMIZE;
          ConstraintOptimizer optim = new SQPOptimizerS2();
          TwiceDifferentiableMultiVariateNumerical twiceDifferentiableFunction =
              new TwiceDifferentiableMultiVariateNumerical(
                  maximize ? engine.evaluate(F.Negate(function)) : function, variableList, true);
          twiceDifferentiableFunction.setMaxEval(maxEvaluations);
          twiceDifferentiableFunction
              .setObserver((point, value) -> record(point, maximize ? -value : value));
          List<OptimizationData> data = new ArrayList<OptimizationData>();
          data.add(maxEval);
          data.add(maxIter);
          data.add(new ObjectiveFunction(twiceDifferentiableFunction));
          data.add(GoalType.MINIMIZE);
          data.add(initialGuess);
          for (OptimizationData constraint : optimizationData) {
            if (constraint != null) {
              data.add(constraint);
            }
          }
          if (simpleBounds != null) {
            data.add(simpleBounds);
          }
          // the stopping tolerance of Hipparchus 4.0, Hipparchus 4.1 relaxed it to 1e-7
          SQPOption option = new SQPOption();
          option.setEps(1.0e-9);
          data.add(option);
          LagrangeSolution lagrangeSolution =
              optim.optimize(data.toArray(new OptimizationData[data.size()]));
          if ((lagrangeSolution != null)) {
            RealVector solutionVector = lagrangeSolution.getX();
            IASTAppendable ruleList = F.mapRange(1, variableList.size(),
                j -> F.Rule(variableList.get(j), F.num(solutionVector.getEntry(j - 1))));
            final double value = lagrangeSolution.getValue();
            return F.list(F.num(maximize ? -value : value), ruleList);
          }
          return F.NIL;
        } catch (MathIllegalStateException mise) {
          if (mise.getSpecifier().equals(LocalizedCoreFormats.MAX_COUNT_EXCEEDED)) {
            throw mise;
          }
          if (constrained) {
            // the other methods can't take the constraints
            throw mise;
          }
          method = POWELL_METHOD;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          if (constrained) {
            // `1`.
            return Errors.printMessage(head, "error",
                F.list(F.$str(String.valueOf(rex.getMessage()))), engine);
          }
          method = POWELL_METHOD;
        }
      }
      final MultiVariateNumerical numerical = new MultiVariateNumerical(function, variableList);
      final MultivariateFunction multiVariateNumerical = point -> {
        double value = numerical.value(point);
        record(point, value);
        return value;
      };
      if (method.equals(CONJUGATEGRADIENT_METHOD)) {
        MultiVariateVectorGradient multiVariateVectorGradient =
            new MultiVariateVectorGradient(function, variableList, true);
        if (isNumeric(multiVariateVectorGradient.value(initialValues))) {
          try {
            Formula formula = NonLinearConjugateGradientOptimizer.Formula.POLAK_RIBIERE;
            optimum = conjugateGradient(multiVariateVectorGradient, multiVariateNumerical, formula,
                initialGuess, maxEval, maxIter);
          } catch (RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            Formula formula = NonLinearConjugateGradientOptimizer.Formula.FLETCHER_REEVES;
            optimum = conjugateGradient(multiVariateVectorGradient, multiVariateNumerical, formula,
                initialGuess, maxEval, maxIter);
          }
          if (optimum != null && leastSquares) {
            optimum = polished(optimum, multiVariateVectorGradient, multiVariateNumerical);
          }
          if (optimum != null && simpleBounds != null && !inBounds(optimum.getPointRef())) {
            // the conjugate gradient method takes no bounds and left them
            optimum = null;
            method = CMAES_METHOD;
          }
        } else {
          // no symbolic gradient, for example f(x_?NumericQ):=... - use a derivative free method
          method = simpleBounds == null ? POWELL_METHOD : CMAES_METHOD;
        }
      }
      if (method.equals(BOBYQA_METHOD) && initialValues.length < 2) {
        method = CMAES_METHOD;
      }
      if (method.equals(CMAES_METHOD)) {
        final CMAESOptimizer optim = new CMAESOptimizer(Math.max(30000, maxIterations), // Max
                                                                                        // Iterations
            0.0, // Stop fitness
            true, // Is active CMA?
            10, //
            0, //
            // the engine's generator, so that SeedRandom makes the search reproducible
            RandomFunctions.randomDataGenerator(engine.getRandom()), //
            true, // Use Boundaries?
            null);
        PopulationSize populationSize = new PopulationSize(5);
        Sigma sigma = calculateCMAESSigma(initialValues.length, simpleBounds, initialValues);

        optimum = optim.optimize(//
            maxEval, //
            new ObjectiveFunction(multiVariateNumerical), //
            populationSize, //
            sigma, //
            goalType, //
            initialGuess, //
            simpleBounds == null ? SimpleBounds.unbounded(initialValues.length) : simpleBounds);
      } else if (method.equals(BOBYQA_METHOD)) {
        BOBYQAOptimizer optim = new BOBYQAOptimizer(2 * initialValues.length + 1);
        optimum = optim.optimize(//
            maxEval, //
            maxIter, //
            new ObjectiveFunction(multiVariateNumerical), //
            goalType, //
            initialGuess, //
            simpleBounds == null ? SimpleBounds.unbounded(initialValues.length) : simpleBounds);
      } else if (method.equals(POWELL_METHOD)) {
        final boolean maximize = goalType == GoalType.MAXIMIZE;
        final PowellSearch optim = stepMonitor == S.None
            ? new PowellSearch(1e-10, Math.ulp(1d), 1e-10, Math.ulp(1d))
            : new PowellSearch(1e-10, Math.ulp(1d), 1e-10, Math.ulp(1d), stepChecker(null));
        MathIllegalStateException unbounded = null;
        try {
          optimum = optim.optimize( //
              maxEval, //
              maxIter, //
              new ObjectiveFunction(multiVariateNumerical), //
              goalType, //
              initialGuess);
        } catch (MathIllegalStateException mise) {
          if (initialValues.length != 1) {
            throw mise;
          }
          unbounded = mise;
        }
        if (initialValues.length == 1) {
          // The line search of the Powell method brackets with large steps, which can carry it
          // across a pole: FindMinimum(Gamma(x), {x, 1.5}) crosses the pole x == 0 and follows the
          // unbounded branch on the other side without an end. The local minimum next to the
          // start value lies in the downhill bracket.
          double[] bracket = downhillBracket(multiVariateNumerical, maximize);
          if (bracket == null) {
            if (unbounded != null) {
              throw unbounded;
            }
          } else if (optimum == null || !(optimum.getPointRef()[0] >= bracket[0]
              && optimum.getPointRef()[0] <= bracket[1])) {
            optimum = brent(multiVariateNumerical, maximize, bracket, maxEval, maxIter);
          }
        }
      }

      if ((optimum != null)) {
        final double[] point = optimum.getPointRef();
        if (!isNumeric(point) || !(Math.abs(optimum.getValue()) < DIVERGED)) {
          // the function is unbounded in the direction of the search
          // Failed to converge to the requested accuracy or precision within `1` iterations.
          return Errors.printMessage(head, "cvmit", F.list(F.ZZ(maxIterations)), engine);
        }
        IASTAppendable ruleList = F.mapRange(1, variableList.size(),
            j -> F.Rule(variableList.get(j), F.num(point[j - 1])));
        final double value = optimum.getValue();
        return F.list(F.num(value), ruleList);
      }
      return F.NIL;
    }

    /**
     * Newton's method for a function of one variable, with the step halved until it decreases the
     * function, and a step against the gradient where the function isn't convex. Each step is one
     * iteration of <code>MaxIterations</code> and one evaluation of the <code>StepMonitor</code>;
     * if the iterations run out the point reached is the result, with the message
     * <code>cvmit</code>.
     *
     * @return {@link F#NIL} if the function or its derivatives have no real values on the way
     */
    private IExpr univariateNewton(IExpr function) {
      final IExpr x = variableList.arg1();
      final MultiVariateNumerical f = new MultiVariateNumerical(function, variableList);
      final MultiVariateNumerical d1 =
          new MultiVariateNumerical(engine.evaluate(F.D(function, x)), variableList);
      final MultiVariateNumerical d2 =
          new MultiVariateNumerical(engine.evaluate(F.D(function, F.list(x, F.C2))), variableList);
      // the maximum of the function is the minimum of its negative
      final double sign = goalType == GoalType.MAXIMIZE ? -1.0 : 1.0;
      double[] point = {initialValues[0]};
      double value = sign * f.value(point);
      for (int k = 0; k < maxIterations; k++) {
        double gradient = sign * d1.value(point);
        double curvature = sign * d2.value(point);
        if (!Double.isFinite(value) || !Double.isFinite(gradient)
            || !Double.isFinite(curvature)) {
          return F.NIL;
        }
        if (gradient == 0.0) {
          return extremum(point, sign * value);
        }
        double step = curvature > 0.0 ? -gradient / curvature : -gradient;
        double[] next = {point[0] + step};
        double nextValue = sign * f.value(next);
        for (int halvings = 0; !(nextValue <= value) && halvings < 60; halvings++) {
          step *= 0.5;
          next[0] = point[0] + step;
          nextValue = sign * f.value(next);
        }
        if (!(nextValue <= value) || next[0] == point[0]) {
          // no step decreases the function any more
          return extremum(point, sign * value);
        }
        point = next;
        value = nextValue;
        record(point, sign * value);
        if (stepMonitor != S.None) {
          monitor(point, stepMonitor);
        }
        if (Math.abs(step) <= 1.0e-10 * Math.max(1.0, Math.abs(point[0]))) {
          return extremum(point, sign * value);
        }
      }
      // Failed to converge to the requested accuracy or precision within `1` iterations.
      Errors.printMessage(head, "cvmit", F.list(F.ZZ(maxIterations)), engine);
      return extremum(point, sign * value);
    }

    /** The result <code>{value, {x -> x0, ...}}</code>. */
    private IAST extremum(double[] point, double value) {
      IASTAppendable ruleList = F.mapRange(1, variableList.size(),
          j -> F.Rule(variableList.get(j), F.num(point[j - 1])));
      return F.list(F.num(value), ruleList);
    }

    /**
     * The bracket of the local minimum of a function of one variable which is next to the start
     * value: walk downhill from the start value with doubling steps until the function rises again.
     *
     * @return <code>{left, right}</code>, or <code>null</code> if the function doesn't rise again
     *         or isn't a real number on the way
     */
    private double[] downhillBracket(MultivariateFunction function, boolean maximize) {
      final UnivariateFunction f = t -> {
        double value = function.value(new double[] {t});
        return maximize ? -value : value;
      };
      final double x0 = initialValues[0];
      final double h = 0.1 * Math.max(1.0, Math.abs(x0));
      final double f0 = f.value(x0);
      final double left = x0 - h;
      final double right = x0 + h;
      final double fLeft = f.value(left);
      final double fRight = f.value(right);
      if (Double.isNaN(f0) || Double.isNaN(fLeft) || Double.isNaN(fRight)) {
        return null;
      }
      if (fLeft >= f0 && fRight >= f0) {
        return new double[] {left, right};
      }
      final int direction = fRight < fLeft ? 1 : -1;
      double previous = x0;
      double current = direction > 0 ? right : left;
      double fCurrent = direction > 0 ? fRight : fLeft;
      double step = h;
      for (int i = 0; i < 60; i++) {
        step *= 2.0;
        double next = current + direction * step;
        double fNext = f.value(next);
        if (Double.isNaN(fNext)) {
          return null;
        }
        if (fNext >= fCurrent) {
          return new double[] {Math.min(previous, next), Math.max(previous, next)};
        }
        previous = current;
        current = next;
        fCurrent = fNext;
      }
      return null;
    }

    /** Brent's method on the bracket of {@link #downhillBracket}. */
    private PointValuePair brent(MultivariateFunction function, boolean maximize, double[] bracket,
        MaxEval maxEval, MaxIter maxIter) {
      final UnivariateFunction f = t -> {
        double value = function.value(new double[] {t});
        return maximize ? -value : value;
      };
      UnivariatePointValuePair result = new BrentOptimizer(1e-10, 1e-14).optimize(maxEval, maxIter,
          new UnivariateObjectiveFunction(f), GoalType.MINIMIZE,
          new SearchInterval(bracket[0], bracket[1]));
      return new PointValuePair(new double[] {result.getPoint()},
          maximize ? -result.getValue() : result.getValue(), false);
    }

    private boolean inBounds(double[] point) {
      double[] lower = simpleBounds.getLower();
      double[] upper = simpleBounds.getUpper();
      for (int i = 0; i < point.length; i++) {
        if (point[i] < lower[i] || point[i] > upper[i]) {
          return false;
        }
      }
      return true;
    }

    private static boolean isNumeric(double[] values) {
      for (int i = 0; i < values.length; i++) {
        if (Double.isNaN(values[i])) {
          return false;
        }
      }
      return true;
    }

    /**
     * A convergence checker which evaluates the <code>StepMonitor</code> at every iteration that
     * moved the point, and leaves the decision to <code>checker</code>, or to the optimizer's own
     * criterion if it is <code>null</code>.
     */
    private ConvergenceChecker<PointValuePair> stepChecker(
        ConvergenceChecker<PointValuePair> checker) {
      return (iteration, previous, current) -> {
        if (!Arrays.equals(previous.getPointRef(), current.getPointRef())) {
          monitor(current.getPointRef(), stepMonitor);
        }
        return checker != null && checker.converged(iteration, previous, current);
      };
    }

    /**
     * Newton steps for the zero of the gradient, as long as they shorten it and don't make the value
     * worse than its rounding errors.
     */
    private PointValuePair polished(PointValuePair optimum, MultiVariateVectorGradient gradient,
        MultivariateFunction function) {
      final int n = variableList.argSize();
      final MultiVariateNumerical[][] second = new MultiVariateNumerical[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          final IExpr derivative = engine.evaluate(
              F.D(F.D(originalFunction, variableList.get(i + 1)), variableList.get(j + 1)));
          second[i][j] = new MultiVariateNumerical(derivative, variableList);
        }
      }
      double[] point = optimum.getPoint();
      double value = optimum.getValue();
      double size = new ArrayRealVector(gradient.value(point), false).getNorm();
      try {
        for (int step = 0; step < 20 && size > 0.0; step++) {
          final double[][] hessian = new double[n][n];
          for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
              hessian[i][j] = second[i][j].value(point);
            }
          }
          final double[] next = new ArrayRealVector(point, false).subtract(
              new LUDecomposition(new Array2DRowRealMatrix(hessian, false)).getSolver()
                  .solve(new ArrayRealVector(gradient.value(point), false)))
              .toArray();
          final double nextValue = function.value(next);
          final double nextSize = new ArrayRealVector(gradient.value(next), false).getNorm();
          if (!(nextSize < size)
              || !(nextValue <= value + 1.0e-14 * Math.max(1.0, Math.abs(value)))) {
            break;
          }
          point = next;
          value = nextValue;
          size = nextSize;
        }
      } catch (MathRuntimeException mre) {
        // a singular matrix: the point stays as it is
      }
      return new PointValuePair(point, value);
    }

    private PointValuePair conjugateGradient(MultiVariateVectorGradient multiVariateVectorGradient,
        MultivariateFunction multiVariateNumerical, Formula formula, InitialGuess initialGuess,
        MaxEval maxEval, MaxIter maxIter) {
      // a local search from the start value: no MultiStartMultivariateOptimizer, which returns the
      // best of some random starts and with it a minimum far away from the start value
      final SimpleValueChecker valueChecker = new SimpleValueChecker(1e-10, 1e-10);
      NonLinearConjugateGradientOptimizer optimizer = new NonLinearConjugateGradientOptimizer(
          formula, stepMonitor == S.None ? valueChecker : stepChecker(valueChecker));
      return optimizer.optimize(//
          maxEval, //
          maxIter, //
          new ObjectiveFunction(multiVariateNumerical), //
          new ObjectiveFunctionGradient(multiVariateVectorGradient), //
          goalType, //
          initialGuess);
    }
  }

  /**
   * Calculates initial sigma values for the CMAES method based on bounds and start point.
   *
   * @param dimension The problem dimension.
   * @param bounds SimpleBounds object (can be null or have null/infinite entries).
   * @param startPoint The initial guess array.
   * @param defaultSigmaForInfinite Bounds A default sigma if both bounds are infinite and start
   *        point is 0.
   * @param rangeFraction The fraction of the finite range to use (e.g., 0.25 for 1/4).
   * @param startPointFraction The fraction of the start point magnitude to use when bounds are
   *        infinite.
   * @param distanceToBoundFraction The fraction of the distance to a finite bound when one bound is
   *        infinite.
   * @param minSigma A small minimum value for sigma to prevent zero sigma.
   * @return A double array containing the calculated initial sigma for each dimension.
   * @throws MathIllegalArgumentException if startPoint length doesn't match dimension.
   */
  private static double[] calculateCMAESSigma(int dimension, SimpleBounds bounds,
      double[] startPoint, double defaultSigmaForInfiniteBounds, double rangeFraction,
      double startPointFraction, double distanceToBoundFraction, double minSigma) {
    if (startPoint.length != dimension) {
      throw new MathIllegalArgumentException(
          org.hipparchus.exception.LocalizedCoreFormats.DIMENSIONS_MISMATCH, startPoint.length,
          dimension);
    }

    double[] sigma = new double[dimension];
    double[] lower = (bounds == null) ? null : bounds.getLower();
    double[] upper = (bounds == null) ? null : bounds.getUpper();

    for (int i = 0; i < dimension; i++) {
      double lowerValue =
          (lower == null || lower.length <= i) ? Double.NEGATIVE_INFINITY : lower[i];
      double upperValue =
          (upper == null || upper.length <= i) ? Double.POSITIVE_INFINITY : upper[i];
      double start = startPoint[i];

      boolean isLowerFinite = Double.isFinite(lowerValue);
      boolean isUpperFinite = Double.isFinite(upperValue);

      if (isLowerFinite && isUpperFinite) {
        // Case 1: Both bounds are finite
        double range = upperValue - lowerValue;
        sigma[i] = Math.max(minSigma, range * rangeFraction);
        // Handle potential zero range if L == U (though unlikely for optimization)
        if (sigma[i] <= minSigma && range == 0.0) {
          // If bounds are equal, maybe this variable is fixed?
          // Set a very small sigma or handle as per problem definition.
          // Using minSigma is usually safe enough.
          sigma[i] = minSigma;
        }

      } else if (isLowerFinite && !isUpperFinite) {
        // Case 2: Lower finite, Upper infinite
        double distToBounds = Math.abs(start - lowerValue);
        sigma[i] = Math.max(minSigma, distToBounds * distanceToBoundFraction);
        // If start is exactly at the bound, dist is 0. Rely on minSigma.

      } else if (!isLowerFinite && isUpperFinite) {
        // Case 3: Lower infinite, Upper finite
        double distToBounds = Math.abs(upperValue - start);
        sigma[i] = Math.max(minSigma, distToBounds * distanceToBoundFraction);
        // If start is exactly at the bound, dist is 0. Rely on minSigma.

      } else {
        // Case 4: Both bounds infinite
        if (start == 0.0) {
          sigma[i] = Math.max(minSigma, defaultSigmaForInfiniteBounds);
        } else {
          sigma[i] = Math.max(minSigma, Math.abs(start) * startPointFraction);
        }
      }
      // Final check to ensure sigma is positive
      if (sigma[i] <= 0) {
        sigma[i] = minSigma;
      }
    }
    return sigma;
  }

  /**
   * Simplified version with default heuristic parameters. Calculates initial sigma values CMAES
   * method based on bounds and start point. Uses range/4, dist/2, abs(start)/4, default 1.0, min
   * 1e-6.
   *
   * @param dimension The problem dimension.
   * @param bounds SimpleBounds object (can be null or have null/infinite entries).
   * @param startPoint The initial guess array.
   * @return a double array containing the calculated initial sigma for each dimension.
   */
  private static Sigma calculateCMAESSigma(int dimension, SimpleBounds bounds,
      double[] startPoint) {
    double[] calculatedSigma = calculateCMAESSigma(dimension, bounds, startPoint, 1.0, // defaultSigmaForInfiniteBounds
        0.25, // rangeFraction (1/4)
        0.25, // startPointFraction (1/4)
        0.50, // distanceToBoundFraction (1/2)
        1e-6); // minSigma
    return new Sigma(calculatedSigma);
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_INFINITY;
  }

  /** A rule behind the first search specification is an option. */
  @Override
  public int ruleOptionPosition() {
    return 3;
  }

  /**
   * The variables of the start specifications are local to the call, also for the refinement with
   * <code>WorkingPrecision</code>: <code>x = 7; FindMinimum(f, {x, 1.0})</code> searches in
   * <code>x</code> and not in its value.
   */
  @Override
  public boolean localIterators() {
    return true;
  }

  @Override
  protected IAST localVariables(IAST held) {
    return FindRoot.startVariables(held);
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.HOLDALL);
    setOptions(newSymbol, //
        new IBuiltInSymbol[] {//
            S.MaxIterations, S.Method, S.EvaluationMonitor, S.WorkingPrecision, S.StepMonitor,
            S.AccuracyGoal, S.PrecisionGoal, S.Gradient, S.PerformanceGoal}, //
        new IExpr[] {//
            S.Automatic, S.Automatic, S.None, S.MachinePrecision, S.None, S.Automatic, S.Automatic,
            S.Automatic, S.$PerformanceGoal});
    ProblemPrecision.putMethodMessage(newSymbol, METHODS);
  }

}
