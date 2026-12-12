package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.hipparchus.exception.MathIllegalArgumentException;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.fraction.BigFraction;
import org.hipparchus.linear.ArrayRealVector;
import org.hipparchus.optim.LocalizedOptimFormats;
import org.hipparchus.optim.PointValuePair;
import org.hipparchus.optim.linear.LinearConstraint;
import org.hipparchus.optim.linear.LinearConstraintSet;
import org.hipparchus.optim.linear.LinearObjectiveFunction;
import org.hipparchus.optim.linear.NonNegativeConstraint;
import org.hipparchus.optim.linear.PivotSelectionRule;
import org.hipparchus.optim.linear.Relationship;
import org.hipparchus.optim.linear.SimplexSolver;
import org.hipparchus.optim.nonlinear.scalar.GoalType;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.RationalSimplex;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.optimization.ILinearOptimizer;
import org.matheclipse.core.optimization.LinearExtremum;
import org.matheclipse.core.optimization.OptimizationMethod;

public class LinearOptimization extends LinearProgramming {

  public LinearOptimization() {
    super();
  }

  /**
   * The LinearProgramming provides an implementation of
   * <a href="http://en.wikipedia.org/wiki/Simplex_algorithm">George Dantzig's simplex algorithm</a>
   * for solving linear optimization problems with linear equality and inequality constraints.
   */
  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    // switch to numeric calculation
    return numericEval(ast, engine);
  }

  /**
   * The variables of the specification <code>{x, Element(y, Integers), ...}</code>,
   * <code>Element({x, y}, dom)</code> or <code>Element(x, dom)</code>. For each variable
   * <code>integer</code> gets <code>TRUE</code> for the domain <code>Integers</code>,
   * <code>FALSE</code> for <code>Reals</code> and <code>null</code> if the specification gives no
   * domain.
   *
   * @return {@link F#NIL} if <code>spec</code> has none of these forms
   */
  /** The variables <code>{x, y}</code>, <code>x | y</code> or <code>x</code> as a list. */
  private static IAST variableList(IExpr variables) {
    return variables.isAlternatives() ? ((IAST) variables).apply(S.List) : variables.makeList();
  }

  private static IAST variablesOfSpecification(IExpr spec, List<Boolean> integer,
      EvalEngine engine) {
    if (spec.isAST(S.Element, 3)) {
      IAST vars = variableList(spec.first());
      Boolean isInteger = integerDomain(spec.second(), engine);
      for (int i = 1; i < vars.size(); i++) {
        integer.add(isInteger);
      }
      return vars;
    }
    if (!spec.isList()) {
      return F.NIL;
    }
    IAST list = (IAST) spec;
    IASTAppendable vars = F.ListAlloc(list.argSize());
    for (IExpr v : list) {
      if (v.isAST(S.Element, 3)) {
        Boolean isInteger = integerDomain(v.second(), engine);
        IAST elements = variableList(v.first());
        for (int i = 1; i < elements.size(); i++) {
          vars.append(elements.get(i));
          integer.add(isInteger);
        }
      } else {
        // no domain given here
        vars.append(v);
        integer.add(null);
      }
    }
    return vars;
  }

  /**
   * Whether <code>domain</code> is <code>Integers</code>; <code>Reals</code> and, after a message,
   * any other domain are taken as the reals.
   */
  private static Boolean integerDomain(IExpr domain, EvalEngine engine) {
    if (domain == S.Integers) {
      return Boolean.TRUE;
    }
    if (domain != S.Reals) {
      // `1` is not a valid domain specification; Reals is used instead.
      Errors.printMessage(S.LinearOptimization, "lpdom", F.list(domain), engine);
    }
    return Boolean.FALSE;
  }

  /**
   * The rows of the constraints with exact rational coefficients, as long as every row has them.
   */
  private static final class ExactRows {
    final List<BigFraction[]> a = new ArrayList<BigFraction[]>();
    final List<Integer> relations = new ArrayList<Integer>();
    final List<BigFraction> b = new ArrayList<BigFraction>();
    /** whether each row is a strict inequality which is solved as a non-strict one */
    final List<Boolean> strict = new ArrayList<Boolean>();
    boolean valid = true;

    void add(BigFraction[] row, int relation, BigFraction bound, boolean isStrict) {
      a.add(row);
      relations.add(relation);
      b.add(bound);
      strict.add(isStrict);
    }

    /** Whether the exact <code>point</code> lies on the boundary of a strict row. */
    boolean onStrictBoundary(BigFraction[] point) {
      for (int i = 0; i < a.size(); i++) {
        if (strict.get(i)) {
          BigFraction value = BigFraction.ZERO;
          BigFraction[] row = a.get(i);
          for (int j = 0; j < row.length; j++) {
            value = value.add(row[j].multiply(point[j]));
          }
          if (value.equals(b.get(i))) {
            return true;
          }
        }
      }
      return false;
    }
  }

  /** The exact values of the affine form's first <code>n</code> entries, or <code>null</code>. */
  private static BigFraction[] rationalCoefficients(IExpr[] form, int n) {
    BigFraction[] result = new BigFraction[n];
    for (int i = 0; i < n; i++) {
      if (!form[i].isRational()) {
        return null;
      }
      result[i] = ((IRational) form[i]).toBigFraction();
    }
    return result;
  }

  /**
   * The rules for a problem without a minimum, after the message <code>messageKey</code>:
   * <code>"nsolc"</code> if no point satisfies the constraints, <code>"ubnd"</code> if the
   * objective is unbounded below.
   */
  private static IAST indeterminateRules(IAST variables, String messageKey, EvalEngine engine) {
    Errors.printMessage(S.LinearOptimization, messageKey, F.CEmptyList, engine);
    IASTAppendable result = F.ListAlloc(variables.argSize());
    for (int i = 1; i < variables.size(); i++) {
      result.append(F.Rule(variables.get(i), S.Indeterminate));
    }
    return result;
  }

  /**
   * <code>LinearOptimization(f, cons, vars)</code>, <code>LinearOptimization(f, cons, vars,
   * dom)</code> and both with a trailing property <code>"prop"</code> or list of properties, with
   * <code>vars</code> like <code>{x, Element(y, Integers)}</code> and <code>dom</code> the domain
   * <code>Integers</code> or <code>Reals</code> of all variables or a list of the domains of each
   * variable. The objective and both sides of each constraint are affine in the variables; the
   * constraints are a list or conjunction of equations and (chained) inequalities. The variables
   * are free: a bound is one of the constraints. A problem with integer variables is solved by
   * branch and bound, and their values are exact integers.
   */
  @Override
  public IExpr numericEval(IAST ast, EvalEngine engine) {
    IAST variables = F.NIL;
    IExpr property = F.NIL;
    IExpr objectiveFunction = F.NIL;
    try {
      if (ast.arg2().isList() || ast.argSize() >= 3) {
        if (ast.arg1().isList() && ast.arg2().isList()) {
          IAST matrixForm = denseArguments(ast);
          if (OptimizationMethod.trailingMethod(matrixForm, 2).isPresent()) {
            matrixForm = matrixForm.removeAtClone(matrixForm.argSize());
          }
          if (isAffineConstraints(matrixForm.arg2())
              && (matrixForm.argSize() == 2 || isAffineConstraints(matrixForm.arg3()))) {
            return matrixForm(matrixForm, engine);
          }
          // fall back to LinearProgramming
          return ast.argSize() >= 3 && ast.arg3().isList() ? super.numericEval(ast, engine)
              : F.NIL;
        }
        // LinearOptimization(f, cons, vars, [dom], Method -> "ORTools")
        final IExpr method = OptimizationMethod.trailingMethod(ast, 3);
        if (method.isPresent()) {
          ast = ast.removeAtClone(ast.argSize());
        }
        // a trailing property "prop" or {"prop1", "prop2", ...}
        if (ast.argSize() >= 4 && isPropertySpecification(ast.last())) {
          property = ast.last();
          ast = ast.removeAtClone(ast.argSize());
        }
        if (ast.argSize() > 4) {
          return F.NIL;
        }
        final boolean orTools = OptimizationMethod.useORTools(S.LinearOptimization, method,
            ILinearOptimizer.isAvailable(), engine);

        List<Boolean> integerList = new ArrayList<Boolean>();
        variables = variablesOfSpecification(ast.arg3(), integerList, engine);
        if (variables.isNIL()) {
          return F.NIL;
        }
        final int n = variables.argSize();
        // the domains of the 4th argument: the domain of all variables or the list of the
        // domains of the variables
        Boolean[] domainArgument = new Boolean[n];
        if (ast.argSize() == 4) {
          IExpr domains = ast.arg4();
          if (domains.isList()) {
            if (domains.argSize() != n) {
              return F.NIL;
            }
            for (int i = 0; i < n; i++) {
              domainArgument[i] = integerDomain(domains.getAt(i + 1), engine);
            }
          } else {
            java.util.Arrays.fill(domainArgument, integerDomain(domains, engine));
          }
        }
        boolean[] integer = new boolean[n];
        for (int i = 0; i < n; i++) {
          Boolean inSpecification = integerList.get(i);
          if (inSpecification != null && domainArgument[i] != null
              && !inSpecification.equals(domainArgument[i])) {
            // `1`.
            return Errors.printMessage(S.LinearOptimization, "error",
                F.list(F.stringx("The variable " + variables.get(i + 1)
                    + " is given in the domains Integers and Reals.")),
                engine);
          }
          integer[i] = inSpecification != null ? inSpecification
              : domainArgument[i] != null && domainArgument[i];
        }
        boolean anyInteger = false;
        for (boolean b : integer) {
          anyInteger |= b;
        }

        final IExpr[] vars = new IExpr[n];
        Map<IExpr, Integer> variablesMap = new HashMap<IExpr, Integer>();
        if (createVariablesMap(variables, variablesMap, engine).isNIL()) {
          return F.NIL;
        }
        for (int i = 0; i < n; i++) {
          vars[i] = variables.get(i + 1);
        }
        objectiveFunction = ast.arg1();
        IExpr[] objectiveForm = LinearExtremum.affineCoefficients(objectiveFunction, vars, engine);
        double[] objective = objectiveForm == null ? null : finiteValues(objectiveForm);
        if (objective == null) {
          // The objective function `1` is not a numeric valued linear function of the variables
          // `2`.
          return Errors.printMessage(S.LinearOptimization, "linobj",
              F.List(objectiveFunction, variables), engine);
        }
        objective = Arrays.copyOf(objective, n);

        Collection<LinearConstraint> constraints = new ArrayList<LinearConstraint>();
        // the rows of strict inequalities which were solved as non-strict ones
        Set<LinearConstraint> strictRows = Collections.newSetFromMap(new IdentityHashMap<>());
        ExactRows exactRows = new ExactRows();
        if (!createConstraints(ast.arg2(), vars, integer, constraints, strictRows, exactRows,
            engine)) {
          // a constraint which isn't linear was reported; solving without it would answer a
          // different problem
          return F.NIL;
        }
        BigFraction[] exactObjective =
            exactRows.valid ? rationalCoefficients(objectiveForm, n) : null;
        if (!orTools && exactObjective != null) {
          // rational numbers only: the exact simplex method gives exact values
          return exactSolution(exactObjective, exactRows, constraints, strictRows, integer,
              anyInteger, variables, property, objectiveFunction, engine);
        }

        double[] point;
        if (orTools) {
          ILinearOptimizer.Result solution =
              solveORTools(objective, constraints, false, anyInteger ? integer : null);
          switch (solution.status) {
            case OPTIMAL:
            case FEASIBLE:
              point = solution.values;
              break;
            case INFEASIBLE:
              point = null;
              break;
            case UNBOUNDED:
              return properties(property, objectiveFunction,
                  indeterminateRules(variables, "ubnd", engine), F.CNInfinity, engine);
            default:
              // a message and no result
              return resultList(S.LinearOptimization, solution, integer, engine);
          }
        } else {
          LinearObjectiveFunction f = new LinearObjectiveFunction(objective, 0);
          if (anyInteger) {
            point = integerMinimum(f, constraints, integer);
          } else {
            point = new SimplexSolver()
                .optimize(f, new LinearConstraintSet(constraints), GoalType.MINIMIZE,
                    new NonNegativeConstraint(false), PivotSelectionRule.BLAND)
                .getPointRef();
          }
        }
        if (point == INCOMPLETE) {
          // The search for an integer solution stopped after `1` subproblems.
          return Errors.printMessage(S.LinearOptimization, "lpbb", F.list(F.ZZ(MAX_NODES)),
              engine);
        }
        if (point != null && violatesStrictRow(point, strictRows)) {
          // the minimum of the non-strict problem lies on the boundary of a strict inequality
          double[] inside = strictlyFeasiblePoint(n, constraints, strictRows, integer, anyInteger);
          if (inside == INCOMPLETE) {
            // The search for an integer solution stopped after `1` subproblems.
            return Errors.printMessage(S.LinearOptimization, "lpbb", F.list(F.ZZ(MAX_NODES)),
                engine);
          }
          if (inside == null) {
            // the strict inequalities leave no point
            point = null;
          }
          // else the minimizer is the point of the closure of the feasible region
        }
        if (point == null) {
          return properties(property, objectiveFunction,
              indeterminateRules(variables, "nsolc", engine), F.CInfinity, engine);
        }
        IASTAppendable rules = F.ListAlloc(n);
        for (int i = 0; i < n; i++) {
          rules.append(F.Rule(variables.get(i + 1),
              integer[i] ? F.ZZ(Math.round(point[i])) : F.num(point[i])));
        }
        return properties(property, objectiveFunction, rules, F.NIL, engine);
      }
    } catch (MathIllegalStateException mise) {
      if (mise.getSpecifier() == LocalizedOptimFormats.NO_FEASIBLE_SOLUTION
          && variables.isPresent()) {
        // There are no points which satisfy the constraints
        return properties(property, objectiveFunction,
            indeterminateRules(variables, "nsolc", engine), F.CInfinity, engine);
      }
      if (mise.getSpecifier() == LocalizedOptimFormats.UNBOUNDED_SOLUTION
          && variables.isPresent()) {
        // The problem is unbounded.
        return properties(property, objectiveFunction,
            indeterminateRules(variables, "ubnd", engine), F.CNInfinity, engine);
      }
    } catch (MathIllegalArgumentException miae) {
      // `1`.
      return Errors.printMessage(ast.topHead(), "error", F.list(F.$str(miae.getMessage())), engine);
    } catch (MathRuntimeException mre) {
      return Errors.printMessage(S.LinearOptimization, mre, engine);
    }
    return F.NIL;
  }

  /**
   * Minimize the rational objective <code>c</code> over the rational rows of
   * <code>exactRows</code> with the exact simplex method, by branch and bound if there are integer
   * variables. If the problem without the integer conditions is unbounded, the problem is
   * unbounded if it has an integer point and infeasible otherwise. A minimizer on the boundary of a
   * strict inequality is returned if the strict inequalities leave points of the region.
   *
   * @param constraints the machine number rows, for the test of the strict inequalities
   * @param strictRows the strict rows among <code>constraints</code>
   */
  @AllowNIL
  private static IExpr exactSolution(BigFraction[] c, ExactRows exactRows,
      Collection<LinearConstraint> constraints, Set<LinearConstraint> strictRows,
      boolean[] integer, boolean anyInteger, IAST variables, IExpr property, IExpr objective,
      EvalEngine engine) {
    final int n = c.length;
    BigFraction[][] a = exactRows.a.toArray(new BigFraction[exactRows.a.size()][]);
    int[] rel = new int[a.length];
    for (int i = 0; i < rel.length; i++) {
      rel[i] = exactRows.relations.get(i);
    }
    BigFraction[] b = exactRows.b.toArray(new BigFraction[a.length]);
    RationalSimplex.Result result;
    if (anyInteger) {
      result = RationalSimplex.minimizeInteger(c, a, rel, b, integer, MAX_NODES);
      if (result.status == RationalSimplex.Status.UNBOUNDED) {
        BigFraction[] zero = new BigFraction[n];
        Arrays.fill(zero, BigFraction.ZERO);
        RationalSimplex.Result feasible =
            RationalSimplex.minimizeInteger(zero, a, rel, b, integer, MAX_NODES);
        if (feasible.status != RationalSimplex.Status.OPTIMAL) {
          // no integer point, or the search for one stopped early
          result = feasible;
        }
      }
    } else {
      result = RationalSimplex.minimize(c, a, rel, b);
    }
    switch (result.status) {
      case OPTIMAL:
        break;
      case INFEASIBLE:
        return properties(property, objective, indeterminateRules(variables, "nsolc", engine),
            F.CInfinity, engine);
      case UNBOUNDED:
        return properties(property, objective, indeterminateRules(variables, "ubnd", engine),
            F.CNInfinity, engine);
      default:
        // The search for an integer solution stopped after `1` subproblems.
        return Errors.printMessage(S.LinearOptimization, "lpbb", F.list(F.ZZ(MAX_NODES)),
            engine);
    }
    if (exactRows.onStrictBoundary(result.point)) {
      double[] inside = strictlyFeasiblePoint(n, constraints, strictRows, integer, anyInteger);
      if (inside == INCOMPLETE) {
        // The search for an integer solution stopped after `1` subproblems.
        return Errors.printMessage(S.LinearOptimization, "lpbb", F.list(F.ZZ(MAX_NODES)),
            engine);
      }
      if (inside == null) {
        // the strict inequalities leave no point
        return properties(property, objective, indeterminateRules(variables, "nsolc", engine),
            F.CInfinity, engine);
      }
      // else the minimizer is the point of the closure of the feasible region
    }
    IASTAppendable rules = F.ListAlloc(n);
    for (int i = 0; i < n; i++) {
      rules.append(F.Rule(variables.get(i + 1), rational(result.point[i])));
    }
    return properties(property, objective, rules, F.NIL, engine);
  }

  /**
   * Whether <code>constraints</code> is a pair <code>{a, b}</code> of a matrix <code>a</code> and
   * a vector <code>b</code> with one element for each row of <code>a</code>.
   */
  private static boolean isAffineConstraints(IExpr constraints) {
    if (!constraints.isList2()) {
      return false;
    }
    IExpr a = constraints.first().normal(false);
    IExpr b = constraints.second().normal(false);
    int[] dimensions = a.isMatrix(false);
    return dimensions != null && b.isList() && b.argSize() == dimensions[0]
        && b.isVector() == dimensions[0];
  }

  /** The rows <code>{a, b}</code> of the affine constraints, as dense lists. */
  private static IAST[] affineConstraints(IExpr constraints) {
    return new IAST[] {(IAST) constraints.first().normal(false),
        (IAST) constraints.second().normal(false)};
  }

  /** The vector of <code>n</code> times <code>Indeterminate</code>. */
  private static IAST indeterminateVector(int n) {
    return F.constantArray(S.Indeterminate, n);
  }

  /**
   * <code>LinearOptimization(c, {a, b})</code> and <code>LinearOptimization(c, {a, b}, {aeq,
   * beq})</code>: the vector <code>x</code> of free variables which minimizes <code>c.x</code>
   * subject to <code>a.x + b &gt;= 0</code> and <code>aeq.x + beq == 0</code>. Exact numbers are
   * solved by the exact simplex method, other numbers by the machine number simplex method.
   */
  private static IExpr matrixForm(IAST ast, EvalEngine engine) {
    IAST[] inequalities = affineConstraints(ast.arg2());
    IAST[] equations = ast.argSize() == 3 ? affineConstraints(ast.arg3()) : null;
    BigFraction[] c = rationalVector(ast.arg1());
    final int n = ast.arg1().argSize();
    if (n == 0) {
      return F.NIL;
    }
    // the rows of the inequalities, then of the equations
    List<IAST> rows = new ArrayList<IAST>();
    List<IExpr> offsets = new ArrayList<IExpr>();
    List<Integer> relations = new ArrayList<Integer>();
    for (int k = 0; k < 2; k++) {
      IAST[] part = k == 0 ? inequalities : equations;
      if (part == null) {
        continue;
      }
      for (int i = 1; i < part[0].size(); i++) {
        IExpr row = part[0].get(i);
        if (row.argSize() != n) {
          // `1`.
          return Errors.printMessage(S.LinearOptimization, "error",
              F.list(F.$str("The constraint matrices must have one column for each variable.")),
              engine);
        }
        rows.add((IAST) row);
        offsets.add(part[1].get(i));
        relations.add(k == 0 ? RationalSimplex.GEQ : RationalSimplex.EQ);
      }
    }
    final int m = rows.size();
    if (c != null) {
      BigFraction[][] a = new BigFraction[m][];
      BigFraction[] b = new BigFraction[m];
      int[] rel = new int[m];
      boolean exact = true;
      for (int i = 0; i < m && exact; i++) {
        a[i] = rationalVector(rows.get(i));
        exact = a[i] != null && offsets.get(i).isRational();
        if (exact) {
          // a.x + b >= 0 is a.x >= -b
          b[i] = ((IRational) offsets.get(i)).toBigFraction().negate();
          rel[i] = relations.get(i);
        }
      }
      if (exact) {
        RationalSimplex.Result result = RationalSimplex.minimize(c, a, rel, b);
        switch (result.status) {
          case OPTIMAL:
            return rationalList(result.point);
          case INFEASIBLE:
            // There are no points which satisfy the constraints.
            Errors.printMessage(S.LinearOptimization, "nsolc", F.CEmptyList, engine);
            return indeterminateVector(n);
          case UNBOUNDED:
            // The problem is unbounded.
            Errors.printMessage(S.LinearOptimization, "ubnd", F.CEmptyList, engine);
            return indeterminateVector(n);
          default:
            return F.NIL;
        }
      }
    }
    double[] cD = ast.arg1().toDoubleVector();
    if (cD == null) {
      return F.NIL;
    }
    Collection<LinearConstraint> constraints = new ArrayList<LinearConstraint>();
    for (int i = 0; i < m; i++) {
      double[] row = rows.get(i).toDoubleVector();
      double offset = offsets.get(i).evalfNaN();
      if (row == null || Double.isNaN(offset)) {
        return F.NIL;
      }
      constraints.add(new LinearConstraint(row,
          relations.get(i) == RationalSimplex.EQ ? Relationship.EQ : Relationship.GEQ, -offset));
    }
    try {
      PointValuePair solution = new SimplexSolver().optimize(new LinearObjectiveFunction(cD, 0),
          new LinearConstraintSet(constraints), GoalType.MINIMIZE,
          new NonNegativeConstraint(false), PivotSelectionRule.BLAND);
      return F.List(solution.getPointRef());
    } catch (MathIllegalStateException mise) {
      if (mise.getSpecifier() == LocalizedOptimFormats.NO_FEASIBLE_SOLUTION) {
        // There are no points which satisfy the constraints.
        Errors.printMessage(S.LinearOptimization, "nsolc", F.CEmptyList, engine);
        return indeterminateVector(n);
      }
      if (mise.getSpecifier() == LocalizedOptimFormats.UNBOUNDED_SOLUTION) {
        // The problem is unbounded.
        Errors.printMessage(S.LinearOptimization, "ubnd", F.CEmptyList, engine);
        return indeterminateVector(n);
      }
      throw mise;
    }
  }

  /**
   * Add the rows of <code>cons</code>: a list or conjunction of equations and inequalities, also
   * chained ones like <code>-4 &lt;= y &lt;= 1</code> or <code>Inequality(a, Less, y, LessEqual,
   * b)</code>, whose sides are affine in <code>vars</code>. A strict inequality between integer
   * valued sides is tightened by one, <code>a &lt; b</code> to <code>a &lt;= b - 1</code>; any
   * other strict inequality gives the non-strict row, which is also added to
   * <code>strictRows</code>.
   *
   * @param integer whether each variable is an integer
   * @param exactRows gets the same rows with rational numbers, or is marked invalid
   * @return <code>false</code> after a message if a constraint has another form
   */
  private static boolean createConstraints(IExpr cons, IExpr[] vars, boolean[] integer,
      Collection<LinearConstraint> constraints, Set<LinearConstraint> strictRows,
      ExactRows exactRows, EvalEngine engine) {
    List<IExpr> conjuncts = new ArrayList<IExpr>();
    LinearExtremum.flatten(cons, conjuncts);
    for (IExpr c : conjuncts) {
      if (c.isFalse()) {
        // 0 >= 1
        constraints.add(
            new LinearConstraint(new double[vars.length], Relationship.GEQ, 1.0));
        BigFraction[] zero = new BigFraction[vars.length];
        Arrays.fill(zero, BigFraction.ZERO);
        exactRows.add(zero, RationalSimplex.GEQ, BigFraction.ONE, false);
        continue;
      }
      if (!c.isAST() || c.argSize() < 2) {
        messageConstraintIsNotConvex(c, engine);
        return false;
      }
      IAST relation = (IAST) c;
      if (relation.isAST(S.Inequality)) {
        // Inequality(a, op1, b, op2, c, ...)
        if (relation.argSize() < 3 || (relation.argSize() & 1) == 0) {
          messageConstraintIsNotConvex(c, engine);
          return false;
        }
        for (int k = 1; k + 2 < relation.size(); k += 2) {
          IExpr op = relation.get(k + 1);
          int opID = op instanceof IBuiltInSymbol ? ((IBuiltInSymbol) op).ordinal() : -1;
          if (!addRow(c, relation.get(k), opID, relation.get(k + 2), vars, integer, constraints,
              strictRows, exactRows, engine)) {
            return false;
          }
        }
        continue;
      }
      final int headID = relation.headID();
      for (int k = 1; k < relation.argSize(); k++) {
        if (!addRow(c, relation.get(k), headID, relation.get(k + 1), vars, integer, constraints,
            strictRows, exactRows, engine)) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * Add the row of <code>lhs op rhs</code> for the relation <code>op</code> given by its symbol
   * id.
   */
  private static boolean addRow(IExpr constraint, IExpr lhs, int op, IExpr rhs, IExpr[] vars,
      boolean[] integer, Collection<LinearConstraint> constraints,
      Set<LinearConstraint> strictRows, ExactRows exactRows, EvalEngine engine) {
    final Relationship relationship;
    final boolean strict = op == ID.Less || op == ID.Greater;
    switch (op) {
      case ID.Equal:
        relationship = Relationship.EQ;
        break;
      case ID.Greater:
      case ID.GreaterEqual:
        relationship = Relationship.GEQ;
        break;
      case ID.Less:
      case ID.LessEqual:
        relationship = Relationship.LEQ;
        break;
      default:
        messageConstraintIsNotConvex(constraint, engine);
        return false;
    }
    // lhs - rhs  op  0
    final int n = vars.length;
    IExpr[] form = LinearExtremum.affineCoefficients(engine.evaluate(F.Subtract(lhs, rhs)), vars,
        engine);
    double[] values = form == null ? null : finiteValues(form);
    if (values == null) {
      messageConstraintIsNotConvex(constraint, engine);
      return false;
    }
    double[] coefficients = Arrays.copyOf(values, n);
    double bound = -values[n];
    IExpr exactBound = engine.evaluate(F.Negate(form[n]));
    final boolean tightened = strict && isIntegerValued(form, integer);
    if (tightened) {
      // coefficients . x  <  -constant  is  coefficients . x <= Ceiling(-constant) - 1
      exactBound = relationship == Relationship.LEQ
          ? engine.evaluate(F.Subtract(F.Ceiling(exactBound), F.C1))
          : engine.evaluate(F.Plus(F.Floor(exactBound), F.C1));
      bound = exactBound.evalf();
    }
    LinearConstraint row = new LinearConstraint(coefficients, relationship, bound);
    constraints.add(row);
    if (strict && !tightened) {
      strictRows.add(row);
    }
    if (exactRows.valid) {
      BigFraction[] exactRow = rationalCoefficients(form, n);
      if (exactRow == null || !exactBound.isRational()) {
        exactRows.valid = false;
      } else {
        int relation = relationship == Relationship.EQ ? RationalSimplex.EQ
            : relationship == Relationship.GEQ ? RationalSimplex.GEQ : RationalSimplex.LEQ;
        exactRows.add(exactRow, relation, ((IRational) exactBound).toBigFraction(),
            strict && !tightened);
      }
    }
    return true;
  }

  /**
   * Whether the affine form <code>form</code> (coefficients, then the constant term) only takes
   * integer values: integer coefficients of integer variables and a rational constant.
   */
  private static boolean isIntegerValued(IExpr[] form, boolean[] integer) {
    for (int i = 0; i < integer.length; i++) {
      if (!form[i].isZero() && (!integer[i] || !form[i].isInteger())) {
        return false;
      }
    }
    return form[integer.length].isRational();
  }

  /**
   * The values of <code>exprs</code> as machine numbers, or <code>null</code> if one of them isn't
   * a finite real number.
   */
  private static double[] finiteValues(IExpr[] exprs) {
    double[] result = new double[exprs.length];
    for (int i = 0; i < exprs.length; i++) {
      result[i] = exprs[i].evalfNaN();
      if (!Double.isFinite(result[i])) {
        return null;
      }
    }
    return result;
  }

  /** Whether <code>point</code> lies on (or beyond) the boundary of one of the strict rows. */
  private static boolean violatesStrictRow(double[] point, Set<LinearConstraint> strictRows) {
    for (LinearConstraint row : strictRows) {
      double value = row.getCoefficients().dotProduct(new ArrayRealVector(point, false));
      double bound = row.getValue();
      double tolerance = STRICT_TOLERANCE * Math.max(1.0, Math.abs(bound));
      if (row.getRelationship() == Relationship.LEQ ? value >= bound - tolerance
          : value <= bound + tolerance) {
        return true;
      }
    }
    return false;
  }

  /**
   * A point which satisfies all <code>constraints</code> and the <code>strictRows</code> among
   * them strictly: the maximum of <code>t &lt;= 1</code> with <code>a.x + t &lt;= b</code> for each
   * strict row <code>a.x &lt; b</code> must be positive.
   *
   * @return <code>null</code> if there is no such point, {@link #INCOMPLETE} if the branch and bound
   *         stopped early
   */
  private static double[] strictlyFeasiblePoint(int n, Collection<LinearConstraint> constraints,
      Set<LinearConstraint> strictRows, boolean[] integer, boolean anyInteger) {
    Collection<LinearConstraint> rows = new ArrayList<LinearConstraint>(constraints.size() + 1);
    for (LinearConstraint row : constraints) {
      double[] coefficients = Arrays.copyOf(row.getCoefficients().toArray(), n + 1);
      if (strictRows.contains(row)) {
        coefficients[n] = row.getRelationship() == Relationship.LEQ ? 1.0 : -1.0;
      }
      rows.add(new LinearConstraint(coefficients, row.getRelationship(), row.getValue()));
    }
    double[] t = new double[n + 1];
    t[n] = 1.0;
    rows.add(new LinearConstraint(t, Relationship.LEQ, 1.0));
    double[] minusT = new double[n + 1];
    minusT[n] = -1.0;
    LinearObjectiveFunction f = new LinearObjectiveFunction(minusT, 0);
    double[] point;
    if (anyInteger) {
      point = branchAndBound(f, rows, false, Arrays.copyOf(integer, n + 1));
      if (point == INCOMPLETE || point == null) {
        return point;
      }
    } else {
      try {
        point = new SimplexSolver().optimize(f, new LinearConstraintSet(rows), GoalType.MINIMIZE,
            new NonNegativeConstraint(false), PivotSelectionRule.BLAND).getPointRef();
      } catch (MathIllegalStateException mise) {
        if (mise.getSpecifier() == LocalizedOptimFormats.NO_FEASIBLE_SOLUTION) {
          return null;
        }
        throw mise;
      }
    }
    return point[n] > STRICT_TOLERANCE ? point : null;
  }

  /**
   * The minimum of <code>f</code> over the integer points of <code>constraints</code> by branch
   * and bound. If the problem without the integer conditions is unbounded, the problem is
   * unbounded if it has an integer point and infeasible otherwise.
   *
   * @return <code>null</code> if there is no integer point, {@link #INCOMPLETE} if the search
   *         stopped early
   */
  private static double[] integerMinimum(LinearObjectiveFunction f,
      Collection<LinearConstraint> constraints, boolean[] integer) {
    try {
      return branchAndBound(f, constraints, false, integer);
    } catch (MathIllegalStateException mise) {
      if (mise.getSpecifier() != LocalizedOptimFormats.UNBOUNDED_SOLUTION) {
        throw mise;
      }
      // with a constant objective there is no unbounded subproblem
      double[] point = branchAndBound(new LinearObjectiveFunction(new double[integer.length], 0),
          constraints, false, integer);
      if (point == null || point == INCOMPLETE) {
        return point;
      }
      throw mise;
    }
  }

  /** The relative distance below which a strict inequality counts as an equation. */
  private static final double STRICT_TOLERANCE = 1.0e-9;

  private static IAST messageConstraintIsNotConvex(IExpr temp, EvalEngine engine) {
    // The constraint `1` is not convex.
    return Errors.printMessage(S.LinearOptimization, "ctnc", F.List(temp), engine);
  }

  /** Whether <code>expr</code> is a string or a non-empty list of strings. */
  private static boolean isPropertySpecification(IExpr expr) {
    if (expr.isString()) {
      return true;
    }
    if (!expr.isList() || expr.argSize() == 0) {
      return false;
    }
    for (IExpr e : (IAST) expr) {
      if (!e.isString()) {
        return false;
      }
    }
    return true;
  }

  /**
   * The <code>property</code> (a string or a list of strings) of the solution <code>rules</code>,
   * or the rules themselves if <code>property</code> is {@link F#NIL}.
   *
   * @param minimum the minimum value of a problem without a minimizer (<code>Infinity</code> if
   *        it is infeasible, <code>-Infinity</code> if it is unbounded), else {@link F#NIL}
   */
  @AllowNIL
  private static IExpr properties(IExpr property, IExpr objective, IAST rules, IExpr minimum,
      EvalEngine engine) {
    if (property.isNIL()) {
      return rules;
    }
    if (property.isList()) {
      IASTAppendable result = F.ListAlloc(property.argSize());
      for (IExpr p : (IAST) property) {
        IExpr value = property(p.toString(), objective, rules, minimum, engine);
        if (value.isNIL()) {
          return F.NIL;
        }
        result.append(value);
      }
      return result;
    }
    return property(property.toString(), objective, rules, minimum, engine);
  }

  @AllowNIL
  private static IExpr property(String name, IExpr objective, IAST rules, IExpr minimum,
      EvalEngine engine) {
    switch (name) {
      case "PrimalMinimizer":
      case "PrimalMinimizerVector":
        return rules.map(S.List, x -> x.second());
      case "PrimalMinimizerRules":
        return rules;
      case "PrimalMinimumValue":
        if (minimum.isPresent()) {
          // no minimizer: Infinity over no points, -Infinity for an unbounded objective
          return minimum;
        }
        return engine.evaluate(F.ReplaceAll(objective, rules));
      default:
        // `1` is not a valid property.
        return Errors.printMessage(S.LinearOptimization, "noprop", F.List(F.stringx(name)),
            engine);
    }
  }

  private static IExpr createVariablesMap(IAST variables, Map<IExpr, Integer> variablesMap,
      EvalEngine engine) {
    int counter = 1;
    for (int i = 1; i < variables.size(); i++) {
      IExpr variable = variables.get(i);
      if (!variable.isVariable()) {
        return Errors.printMessage(S.LinearOptimization, "ivar", F.List(variable), engine);
      }
      Integer index = variablesMap.get(variable);
      if (index != null) {
        // The variable `1` has been specified more than once.
        return Errors.printMessage(S.LinearOptimization, "dpvar", F.List(variable), engine);
      }
      variablesMap.put(variable, counter++);
    }
    return S.True;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    // LinearOptimization(f, cons, vars, [dom]); a trailing Method -> ... rule is not counted. The
    // matrix form LinearOptimization({c...}, ...) takes no domain argument.
    if (ast.argSize() >= 1 && ast.arg1().isList()) {
      // LinearOptimization(c, {a, b}, [{aeq, beq}]) or LinearOptimization(c, m, b)
      return OptimizationMethod.trailingMethod(ast, 2).isPresent() ? ARGS_3_4
          : IFunctionEvaluator.ARGS_2_3;
    }
    // LinearOptimization(f, cons, vars, [dom], [prop], [Method -> ...])
    final boolean method = OptimizationMethod.trailingMethod(ast, 3).isPresent();
    final int last = method ? ast.argSize() - 1 : ast.argSize();
    final boolean property = last >= 4 && isPropertySpecification(ast.get(last));
    if (method && property) {
      return ARGS_5_6;
    }
    return method || property ? ARGS_4_5 : IFunctionEvaluator.ARGS_3_4;
  }

  private static final int[] ARGS_5_6 = new int[] {5, 6};

  private static final int[] ARGS_4_5 = new int[] {4, 5};

  private static final int[] ARGS_3_4 = new int[] {3, 4};
}
