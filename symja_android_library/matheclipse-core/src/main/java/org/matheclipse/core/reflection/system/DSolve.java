package org.matheclipse.core.reflection.system;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.dsolve.DSolveEngine;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.FormalSymbol;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <pre>
 * DSolve(equation, f(var), var)
 * </pre>
 *
 * <blockquote>
 * <p>
 * Attempts to solve a linear differential <code>equation</code> for the function
 * <code>f(var)</code> and variable <code>var</code>.
 * </p>
 * </blockquote>
 *
 * <p>
 * Solves ordinary differential equations, systems of them, differential algebraic equations, and
 * partial differential equations in two independent variables. The methods themselves are in
 * {@link org.matheclipse.core.dsolve}, behind {@link DSolveEngine}; this class reads the arguments,
 * separates the conditions from the equations, dispatches on the shape of the problem and puts the
 * answer together.
 * </p>
 *
 * <p>
 * Delay differential equations, integral and integro-differential equations, and hybrid systems
 * are not solved.
 * </p>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * &gt;&gt; DSolve({y'(x)==y(x)+2},y(x), x)
 * {{y(x)-&gt;-2+E^x*C(1)}}
 *
 * &gt;&gt; DSolve({y''(x) + y(x) == 0}, y(x), x)
 * {{y(x)-&gt;C(1)*Cos(x)+C(2)*Sin(x)}}
 * </pre>
 */
public class DSolve extends AbstractFunctionOptionEvaluator {

  /** The index of the GeneratedParameters option in the option array. */
  private static final int GENERATED_PARAMETERS = 0;

  private static boolean checkDSolveEquation(IAST equations, IExpr expr,
      IASTAppendable termsEqualNumberList) {
    if (expr.isASTSizeGE(S.Equal, 3)) {
      Validate.appendEqualDifferences((IAST) expr, termsEqualNumberList);
      return true;
    }
    // Equation or list of equations expected instead of `1` in the first argument `2`.
    Errors.printMessage("deqn", F.List(expr, equations));
    return false;
  }

  /**
   * Rewrite a list of equations <code>a==b</code> into the list of expanded expressions
   * <code>a-b</code> which should be equal to <code>0</code>.
   *
   * <p>
   * Also used by {@link NDSolve}, which needs the same normalization: the expansion is what lets a
   * system such as <code>u''(t)+v''(t)==-(u(t)+v(t))</code> be separated into terms and solved for
   * its highest derivatives.
   *
   * @param listOrAndAST a list of equations
   * @return the expressions which should be zero, or {@link F#NIL} if an argument is not an
   *         equation
   */
  public static IASTAppendable checkDSolveEquations(final IAST listOrAndAST) {
    IASTAppendable termsEqualNumberList = F.ListAlloc(listOrAndAST.argSize());
    for (int i = 1; i < listOrAndAST.size(); i++) {
      if (!checkDSolveEquation(listOrAndAST, listOrAndAST.get(i), termsEqualNumberList)) {
        return F.NIL;
      }
    }
    return termsEqualNumberList;
  }

  public DSolve() {}

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, //
        new IBuiltInSymbol[] {S.GeneratedParameters}, //
        new IExpr[] {S.C});
  }

  /** The nesting depth of DSolve calls of the current thread. */
  private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

  /**
   * The constants of a solution are numbered from <code>C(1)</code> on for every call which isn't
   * nested in another one, however long the session; a nested call continues the numbering of the
   * one around it.
   */
  @Override
  public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    final int[] depth = DEPTH.get();
    final int savedCounter = engine.getConstantCounter();
    if (depth[0] == 0) {
      engine.setConstantCounter(1);
      DSolveEngine.openFailedIntegrals();
    }
    depth[0]++;
    try {
      return depth[0] > 1 ? evaluateEquations(ast, argSize, options, engine, originalAST)
          : GeneratedConstants.solveWithGiven(ast, options[GENERATED_PARAMETERS], engine,
              x -> evaluateEquations(x, argSize, options, engine, originalAST));
    } finally {
      depth[0]--;
      if (depth[0] == 0) {
        engine.setConstantCounter(savedCounter);
        DSolveEngine.closeFailedIntegrals();
      }
    }
  }

  private IExpr evaluateEquations(final IAST ast, final int argSize, final IExpr[] options,
      final EvalEngine engine, IAST originalAST) {
    // an `And(...)` of equations is equivalent to a `List(...)` of equations
    IAST arg1 = SolveUtils.toEquationList(ast.arg1()).makeList();
    // nested lists, like {{equations}, {initial conditions}}, are one list of equations
    arg1 = EvalAttributes.flattenDeep(S.List, arg1).orElse(arg1);

    // The unknown and the variable it depends on can be read off the equations when they are not
    // given: DSolve(y'(x) == y(x)) asks about y and x, and there is nothing else it could mean.
    IExpr arg2 = argSize >= 2 ? ast.arg2() : F.NIL;
    IExpr arg3 = argSize >= 3 ? rangeVariables(ast, argSize) : F.NIL;
    if (argSize == 4 && arg3.isNIL()) {
      return F.NIL;
    }
    if (arg3.isNumber()) {
      // `1` cannot be used as a variable.
      return Errors.printMessage(S.DSolve, "dsvar", F.list(arg3), engine);
    }
    if (arg2.isNIL() || arg3.isNIL()) {
      IExpr[] inferred = inferUnknowns(arg1, arg2, engine);
      if (inferred == null) {
        return F.NIL;
      }
      arg2 = inferred[0];
      arg3 = inferred[1];
      if (inferred[2].isTrue()) {
        // The equation was written without arguments, as in DSolve(y' == y), so it has to be
        // rewritten with them before it can be solved, and the answer is a pure function.
        arg1 = (IAST) applyArguments(arg1, arg2, arg3, engine);
      }
    }
    IExpr result = F.NIL;
    if (!arg1.isFree(x -> x.isInexactNumber(), false)) {
      // Machine numbers are solved as the nearby rationals and the solution is converted back: the
      // roots of a characteristic polynomial and a resonance with the forcing are exact there,
      // while in machine numbers 0.4 and 0.39999999999999997 are different roots.
      IExpr exact = engine.evalQuiet(F.Rationalize(arg1));
      if (exact.isList() && exact.isFree(x -> x.isInexactNumber(), false)) {
        final int counter = engine.getConstantCounter();
        result = solve(ast, (IAST) exact, arg2, arg3, engine);
        if (result.isNIL()) {
          engine.setConstantCounter(counter);
          if (!isLinearInUnknowns((IAST) exact, arg2, engine)) {
            // only the roots of a characteristic polynomial, which may be Root objects in exact
            // numbers, make the machine numbers solvable where the rationals aren't
            return F.NIL;
          }
        }
      }
    }
    if (result.isNIL()) {
      result = solve(ast, arg1, arg2, arg3, engine);
    }
    if (result.isNIL()) {
      return F.NIL;
    }
    if (!arg1.isFree(x -> x.isInexactNumber(), false)) {
      // equations with machine numbers have a solution in machine numbers
      result = engine.evaluate(numericSolution(result));
    }
    if (DEPTH.get()[0] == 1 && ast.arg1().has(S.UnitStep, true)
        && !ast.arg1().has(x -> x == S.HeavisideTheta || x == S.DiracDelta, true)
        && result.has(S.HeavisideTheta, true)) {
      // the solver writes a step as HeavisideTheta; a solution of the user's equations with
      // UnitStep and without DiracDelta is written with UnitStep: a step of the forcing is
      // integrated, so the solution is continuous at it and the value 1 of UnitStep at 0 is right
      result = engine.evaluate(result.replaceAll(
          x -> x.isAST(S.HeavisideTheta) ? ((IAST) x).setAtCopy(0, S.UnitStep) : F.NIL)
          .orElse(result));
    }
    IExpr parameterHead = options[GENERATED_PARAMETERS];
    if (parameterHead.isPresent() && !parameterHead.equals(S.C)) {
      result = engine.evaluate(renameParameters(result, parameterHead));
    }
    return result;
  }

  /**
   * One equation in three or more variables with conditions: the equation is the one entry which
   * has the unknown and its derivatives at the point of the variables only, and the others are
   * the conditions.
   *
   * @return {@link F#NIL} if there isn't exactly one such entry or nothing solves the problem
   */
  @AllowNIL
  private static IExpr severalVariablesWithConditions(IAST entries, IExpr unknown, IAST vars,
      DSolveEngine solver, EvalEngine engine) {
    IExpr head = unknown.isAST() ? unknown.head() : unknown;
    IExpr equation = F.NIL;
    IASTAppendable conditions = F.ListAlloc(entries.argSize());
    for (IExpr entry : entries) {
      if (DSolveEngine.differentiates(entry, head) && atVariablesOnly(entry, head, vars)) {
        if (equation.isPresent()) {
          return F.NIL;
        }
        equation = entry;
      } else {
        conditions.append(entry);
      }
    }
    if (equation.isNIL() || conditions.argSize() == 0) {
      return F.NIL;
    }
    return solver.solvePDE(equation, unknown, vars, conditions);
  }

  /** Whether every call of <code>head</code> or of its derivatives has the variables as arguments. */
  private static boolean atVariablesOnly(IExpr expr, IExpr head, IAST vars) {
    return expr.isFree(e -> {
      if (!e.isAST()) {
        return false;
      }
      IExpr h = e.head();
      boolean call = h.equals(head)
          || (h.isAST1() && h.first().equals(head) && h.head().isAST(S.Derivative));
      if (!call) {
        return false;
      }
      if (e.argSize() != vars.argSize()) {
        return true;
      }
      for (int i = 1; i <= vars.argSize(); i++) {
        if (!e.getAt(i).equals(vars.get(i))) {
          return true;
        }
      }
      return false;
    }, true);
  }

  private static boolean isVariableRange(IExpr expr) {
    return expr.isList() && expr.argSize() == 3 && expr.first().isSymbol()
        && (expr.second().isNumericFunction() || expr.getAt(3).isNumericFunction());
  }

  /**
   * The variables of the variable arguments starting at the third, where a range
   * <code>{x, xmin, xmax}</code> stands for <code>x</code>.
   *
   * @param argSize <code>3</code> or <code>4</code>
   * @return the variable arguments or {@link F#NIL} if two of them aren't both ranges
   */
  static IExpr rangeVariables(IAST ast, int argSize) {
    IExpr arg3 = ast.arg3();
    if (argSize == 4) {
      return isVariableRange(arg3) && isVariableRange(ast.arg4())
          ? F.List(arg3.first(), ast.arg4().first())
          : F.NIL;
    }
    return isVariableRange(arg3) ? arg3.first() : arg3;
  }

  private IExpr solve(final IAST ast, IAST arg1, IExpr arg2, IExpr arg3, EvalEngine engine) {

    IASTAppendable listOfEquations = checkDSolveEquations(arg1);
    if (listOfEquations.isNIL()) {
      return F.NIL;
    }
    // Trying a method the equation does not belong to is a step of the algorithm, not something to
    // report, and those attempts are where the InverseFunction and Solve warnings came from.
    // DSolve's own messages are collected in the context and shown once the cascade has finished,
    // because the quiet mode would otherwise swallow them too.
    DSolveEngine solver = new DSolveEngine(engine);
    final boolean quietMode = engine.isQuietMode();
    try {
      engine.setQuietMode(true);
      // Intercept Partial Differential Equations (PDEs)
      if (arg3.isList()) {
        int savedCounter = engine.getConstantCounter();
        // one unknown in a list, {u(x,t)}, is the unknown u(x,t). Its equations are a system
        // if they aren't one equation with conditions
        final IExpr unknown = arg2.isList() && arg2.argSize() == 1 ? arg2.first() : arg2;
        final boolean system = arg2.isList() && arg1.isList() && arg1.argSize() > 1;
        try {
          IExpr equation = arg1;
          IAST pdeConditions = F.CEmptyList;
          if (arg1.isList()) {
            if (arg1.argSize() == 1) {
              equation = arg1.arg1();
            } else if (unknown.isList()) {
              // System of PDEs
              IExpr pdeResult = solver.solveSystemPDE(arg1, (IAST) arg2, (IAST) arg3);
              if (pdeResult.isPresent()) {
                return pdeResult;
              }
              return F.NIL;
            } else {
              // One equation together with the conditions it has to satisfy. The equation is the
              // one which differentiates the unknown; the others prescribe values.
              IExpr head = unknown.isAST() ? unknown.head() : unknown;
              IAST pdeVars = (IAST) arg3;
              if (pdeVars.argSize() > 2 && unknown.isAST()) {
                IExpr many = DSolveEngine.solveMany((IAST) arg1, unknown, pdeVars, engine);
                if (many.isPresent()) {
                  return F.list(F.list(F.Rule(unknown, many)));
                }
              }
              if (pdeVars.argSize() != 2) {
                IExpr cauchy = severalVariablesWithConditions((IAST) arg1, unknown, pdeVars,
                    solver, engine);
                if (cauchy.isPresent()) {
                  return cauchy;
                }
                return system ? solver.solveSystemPDE(arg1, (IAST) arg2, pdeVars) : F.NIL;
              }
              // A condition may prescribe a derivative as well as a value, so it is not the
              // derivatives which tell it from the equation but where it is asked for: a condition
              // holds one of the variables fixed, the equation holds neither.
              IExpr pdeApplied = unknown.isAST() //
                  ? unknown
                  : F.binaryAST2(unknown, pdeVars.arg1(), pdeVars.arg2());
              IASTAppendable conditions = F.ListAlloc(arg1.argSize());
              IExpr found = F.NIL;
              for (int i = 1; i <= arg1.argSize(); i++) {
                IExpr candidate = ((IAST) arg1).get(i);
                if (DSolveEngine.differentiates(candidate, head) && !DSolveEngine
                    .prescribesValue(candidate, pdeApplied, pdeVars.arg1(), pdeVars.arg2(),
                        engine)) {
                  if (found.isPresent()) {
                    return system ? solver.solveSystemPDE(arg1, (IAST) arg2, pdeVars) : F.NIL;
                  }
                  found = candidate;
                } else {
                  conditions.append(candidate);
                }
              }
              if (found.isNIL()) {
                return system ? solver.solveSystemPDE(arg1, (IAST) arg2, pdeVars) : F.NIL;
              }
              equation = found;
              pdeConditions = conditions;
            }
          }
          IExpr pdeResult = solver.solvePDE(equation, unknown, (IAST) arg3, pdeConditions);
          if (pdeResult.isPresent()) {
            return pdeResult;
          }
          return system ? solver.solveSystemPDE(arg1, (IAST) arg2, (IAST) arg3) : F.NIL;
        } finally {
          engine.setConstantCounter(savedCounter);
        }
      }


      IExpr xVar = arg3;

      IASTAppendable listOfVariables = F.ListAlloc();

      if (arg2.isList()) {
        listOfVariables = F.ListAlloc(((IAST) arg2).argSize());
        for (int i = 1; i <= ((IAST) arg2).argSize(); i++) {
          IExpr v = ((IAST) arg2).get(i);
          if (v.isAST1() && v.first().equals(xVar)) {
            listOfVariables.append(v);
          } else if (v.isSymbol() && xVar.isSymbol()) {
            listOfVariables.append(F.unaryAST1(v, xVar));
          } else {
            return F.NIL;
          }
        }
      } else if (arg2.isAST1() && arg2.first().equals(xVar)) {
        listOfVariables.append(arg2);
        if (arg1.isFree(arg2.head()) || arg1.isFree(xVar)) {
          return F.NIL;
        }
      } else if (arg2.isSymbol() && xVar.isSymbol()) {
        if (arg1.isFree(arg2) || arg1.isFree(xVar)) {
          return F.NIL;
        }
        listOfVariables.append(F.unaryAST1(arg2, xVar));
      }

      if (listOfVariables.isPresent()) {
        // Extract the bare symbols of the target functions (e.g., y(x) -> y)
        java.util.Set<IExpr> fHeads = new java.util.HashSet<>();
        for (int i = 1; i <= listOfVariables.argSize(); i++) {
          IExpr var = listOfVariables.get(i);
          fHeads.add(var.isAST() ? var.head() : var);
        }

        // Validate all equations for missing arguments on functions or derivatives
        for (int i = 1; i <= listOfEquations.argSize(); i++) {
          IExpr eq = listOfEquations.get(i);
          IExpr badVar = findMissingArgs(eq, fHeads);
          if (badVar.isPresent()) {
            // The function `1` appears with no arguments.
            return Errors.printMessage(S.DSolve, "dvnoarg", F.List(badVar));
          }
        }

        if (listOfVariables.argSize() == 1) {
          // Extract ALL boundary/initial conditions for unary ODEs
          // (equations free of the independent variable, e.g. y(0)==1, y'(0)==2)
          IASTAppendable boundaryConditions = F.ListAlloc();
          int i = 1;
          while (i <= listOfEquations.argSize()) {
            IExpr equation = listOfEquations.get(i);
            if (equation.isFree(xVar)) {
              boundaryConditions.append(equation);
              listOfEquations.remove(i);
            } else {
              i++;
            }
          }
          return solver.solveODE((IAST) listOfVariables.arg1(),
              arg2.isList() ? ((IAST) arg2).arg1() : arg2, xVar, listOfEquations,
              boundaryConditions);
        } else {
          // Extract boundary conditions for the system solver globally
          IASTAppendable bcs = F.ListAlloc();
          int i = 1;
          while (i <= listOfEquations.argSize()) {
            IExpr equation = listOfEquations.get(i);
            if (equation.isFree(xVar)) {
              bcs.append(equation);
              listOfEquations.remove(i);
            } else {
              i++;
            }
          }
          int nVars = listOfVariables.argSize();
          int nEqs = listOfEquations.argSize();

          if (nEqs < nVars) {
            // The system is underdetermined
            return Errors.printMessage(S.DSolve, "underdet", F.CEmptyList);
          } else if (nEqs > nVars) {
            // The system is overdetermined
            return Errors.printMessage(S.DSolve, "overdet", F.CEmptyList);
          }

          // Solve Linear System of ODEs / DAEs
          return solver.solveSystem(listOfEquations, listOfVariables, xVar, bcs, arg2);
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      engine.setQuietMode(quietMode);
      return Errors.printMessage(S.DSolve, rex);
    } finally {
      engine.setQuietMode(quietMode);
      solver.flushMessages();
    }
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_4;
  }

  /**
   * The unknown functions and the independent variable of an equation which does not name them.
   *
   * @param arg2 the unknown if it was given, {@link F#NIL} otherwise
   * @return <code>{unknown, variable, pureFunctionForm}</code>, or <code>null</code> if the
   *         equations do not determine them
   */
  private static IExpr[] inferUnknowns(IAST equations, IExpr arg2, EvalEngine engine) {
    IASTAppendable heads = F.ListAlloc();
    IASTAppendable variables = F.ListAlloc();
    collectUnknowns(equations, heads, variables);
    if (heads.argSize() == 0) {
      return null;
    }
    // Without arguments anywhere the equation cannot say what the variable is, and Wolfram uses x.
    boolean withoutArguments = variables.argSize() == 0;
    if (!withoutArguments && variables.argSize() != 1) {
      return null;
    }
    IExpr variable = withoutArguments ? F.x : variables.arg1();
    if (!variable.isSymbol()) {
      return null;
    }
    IExpr unknown;
    if (arg2.isPresent()) {
      unknown = arg2;
    } else if (heads.argSize() == 1) {
      // An equation which named its arguments is answered for y(x), one which did not for y.
      unknown = withoutArguments ? heads.arg1() : F.unaryAST1(heads.arg1(), variable);
    } else {
      IASTAppendable list = F.ListAlloc(heads.argSize());
      for (int i = 1; i <= heads.argSize(); i++) {
        list.append(withoutArguments ? heads.get(i) : F.unaryAST1(heads.get(i), variable));
      }
      unknown = list;
    }
    return new IExpr[] {unknown, variable, F.booleSymbol(withoutArguments)};
  }

  /** Collects the symbols which are differentiated, and the arguments they are applied to. */
  private static void collectUnknowns(IExpr expr, IASTAppendable heads,
      IASTAppendable variables) {
    if (!expr.isAST()) {
      return;
    }
    IAST ast = (IAST) expr;
    IAST[] derivative = ast.isDerivativeAST1();
    if (derivative != null && derivative[1].isAST1() && derivative[1].arg1().isSymbol()
        && !derivative[1].arg1().isBuiltInSymbol()) {
      IExpr head = derivative[1].arg1();
      if (!heads.contains(head)) {
        heads.append(head);
      }
      if (derivative[2] != null && derivative[2].isAST1() && derivative[2].first().isSymbol()
          && !variables.contains(derivative[2].first())) {
        variables.append(derivative[2].first());
      }
      return;
    }
    for (int i = 0; i < ast.size(); i++) {
      collectUnknowns(ast.get(i), heads, variables);
    }
  }

  /** Rewrites an equation written without arguments, as <code>y' == y</code>, to use them. */
  private static IExpr applyArguments(IExpr expr, IExpr unknown, IExpr variable,
      EvalEngine engine) {
    IAST unknowns = unknown.makeList();
    IExpr result = expr;
    for (int i = 1; i <= unknowns.argSize(); i++) {
      IExpr head = unknowns.get(i);
      if (!head.isSymbol()) {
        continue;
      }
      // The derivatives are parked under a name of their own first. Applying the variable to them
      // directly and only then to the function itself would reach the function inside the
      // derivative as well, turning Derivative(1)(y)(x) into Derivative(1)(y(x))(x).
      IExpr placeholder = F.Dummy("applied");
      for (int order = DSolveEngine.maxDerivativeOrder(); order >= 1; order--) {
        IExpr bare = F.unaryAST1(F.Derivative(F.ZZ(order)), head);
        result = F.subst(result, bare, F.unaryAST1(F.Derivative(F.ZZ(order)), placeholder));
      }
      result = F.subst(result, head, F.unaryAST1(head, variable));
      for (int order = DSolveEngine.maxDerivativeOrder(); order >= 1; order--) {
        IExpr parked = F.unaryAST1(F.Derivative(F.ZZ(order)), placeholder);
        result = F.subst(result, parked,
            F.unaryAST1(F.unaryAST1(F.Derivative(F.ZZ(order)), head), variable));
      }
    }
    return engine.evaluate(result);
  }

  /**
   * Test if the equations are polynomials of degree at most 1 in the unknown functions and their
   * derivatives.
   *
   * @param unknowns an unknown <code>y(x)</code> or <code>y</code>, or a list of them
   */
  private static boolean isLinearInUnknowns(IAST equations, IExpr unknowns, EvalEngine engine) {
    java.util.Set<IExpr> heads = new java.util.HashSet<IExpr>();
    IAST list = unknowns.isList() ? (IAST) unknowns : F.list(unknowns);
    for (IExpr unknown : list) {
      heads.add(unknown.isAST() ? unknown.head() : unknown);
    }
    // every application of an unknown or of its derivative scaled by t: degree 1 in t
    final ISymbol t = F.Dummy("t");
    IExpr scaled = equations.replaceAll(e -> {
      if (!e.isAST()) {
        return F.NIL;
      }
      IExpr head = e.head();
      if (heads.contains(head) || (head.isAST1() && heads.contains(head.first())
          && head.head().isAST(S.Derivative))) {
        return F.Times(t, e);
      }
      return F.NIL;
    }).orElse(equations);
    for (IExpr equation : (IAST) scaled) {
      IExpr difference =
          equation.isEqual() ? F.Subtract(equation.first(), equation.second()) : equation;
      IExpr expanded = engine.evalQuiet(F.Expand(difference));
      if (!expanded.isPolynomial(F.list(t))) {
        return false;
      }
      IExpr degree = engine.evalQuiet(F.Exponent(expanded, t));
      if (!degree.isInteger() || ((IInteger) degree).isGT(F.C1)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Replace the exact numbers of the right-hand sides of the solution rules by machine numbers.
   * Integer exponents, the indices of the constants <code>C(n)</code> and of the integration
   * variables <code>K(n)</code> stay exact, and the exponential keeps its base <code>E</code>.
   */
  private static IExpr numericSolution(IExpr expr) {
    if (expr.isRuleAST()) {
      IAST rule = (IAST) expr;
      return rule.setAtCopy(2, numericNumbers(rule.arg2()));
    }
    if (expr.isList()) {
      return ((IAST) expr).map(x -> numericSolution(x), 1);
    }
    return expr;
  }

  private static IExpr numericNumbers(IExpr expr) {
    if (expr.isNumber()) {
      return expr.isInexactNumber() ? expr : EvalEngine.get().evalN(expr);
    }
    if (expr.equals(S.Pi)) {
      return EvalEngine.get().evalN(expr);
    }
    if (!expr.isAST() || expr.isAST(S.C, 2)
        || (expr.argSize() == 1 && expr.head() instanceof FormalSymbol)) {
      return expr;
    }
    IAST ast = (IAST) expr;
    if (ast.isPower() && ast.exponent().isInteger()) {
      return F.Power(numericNumbers(ast.base()), ast.exponent());
    }
    return ast.map(x -> numericNumbers(x), 1);
  }

  /**
   * Renames the arbitrary constants and functions of a solution, for
   * <code>GeneratedParameters -&gt; f</code>.
   */
  private static IExpr renameParameters(IExpr expr, IExpr head) {
    if (expr.isAST(S.C, 2)) {
      return F.unaryAST1(head, expr.first());
    }
    if (!expr.isAST()) {
      return expr;
    }
    IAST ast = (IAST) expr;
    IASTAppendable result = F.ast(renameParameters(ast.head(), head), ast.argSize());
    for (int i = 1; i <= ast.argSize(); i++) {
      result.append(renameParameters(ast.get(i), head));
    }
    return result;
  }

  /**
   * Recursively scans an expression to find any target function or derivative that is missing its
   * independent variable arguments (e.g., 'y' or 'y^P' instead of 'y(x)').
   */
  private IExpr findMissingArgs(IExpr expr, java.util.Set<IExpr> fHeads) {
    // 1. Bare symbol check: e.g., 'y'
    if (expr.isSymbol() && fHeads.contains(expr)) {
      return expr;
    }

    // 2. Bare derivative check: e.g., 'Derivative(1)[y]'
    if (isDerivativeOf(expr, fHeads)) {
      return expr;
    }

    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      IExpr head = ast.head();

      if (ast.isAST() && head.head().isAST(S.Derivative)) {
        if (!ast.isAST1()) {
          return ast.head();
        }
      }

      // Check all arguments
      for (int i = 1; i <= ast.argSize(); i++) {
        IExpr bad = findMissingArgs(ast.get(i), fHeads);
        if (bad.isPresent()) {
          return bad;
        }
      }

      // Check the head, BUT skip if this AST is a valid application:
      // a) y(x) -> head is y
      // b) Derivative(n)[y][x] -> head is Derivative(n)[y]
      boolean isValidApplication = false;
      if (fHeads.contains(head) || isDerivativeOf(head, fHeads)) {
        isValidApplication = true;
      }

      if (!isValidApplication) {
        IExpr bad = findMissingArgs(head, fHeads);
        if (bad.isPresent()) {
          return bad;
        }
      }
    }
    return F.NIL;
  }

  /**
   * Checks if the given expression is structurally Derivative(...)[f] where f is one of the target
   * function symbols.
   */
  private boolean isDerivativeOf(IExpr expr, java.util.Set<IExpr> fHeads) {
    if (expr.isAST() && expr.head().isAST(S.Derivative)) {
      if (expr.isAST1() && fHeads.contains(((IAST) expr).arg1())) {
        return true;
      }
    }
    return false;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }
}
