package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.BooleanFunctions;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 *
 *
 * <pre>
 * FindInstance(equations, vars)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * attempts to find one instance which solves the <code>equations</code> for the variables <code>
 * vars</code>.
 *
 * </blockquote>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * &gt;&gt; FindInstance({x^2==4,x+y^2==6}, {x,y})
 * {{x-&gt;-2,y-&gt;-2*Sqrt(2)}}
 * </pre>
 *
 * <h3>Related terms</h3>
 *
 * <p>
 * <a href="Solve.md">Solve</a>
 */
public class FindInstance extends Solve {

  public FindInstance() {
    // empty constructor
  }

  /**
   * Try to find at least one solution for a set of equations (i.e. <code>Equal[...]</code>
   * expressions).
   */
  @Override
  public IExpr evaluate(IAST ast, final int argSize, final IExpr[] options, final EvalEngine engine,
      IAST originalAST) {
    IAST vars = Validate.checkIsVariableOrVariableList(ast, 2, ast.topHead(), engine);
    if (vars.isNIL()) {
      return F.NIL;
    }
    if (argSize >= 3 && !(argSize == 3 && ast.arg3().isInteger() && ast.arg3().isPositive())
        && !isInstanceDomain(ast.arg3())) {
      // Value `1` of the domain argument should be `2` or `3`.
      return Errors.printMessage(ast.topHead(), "bddom", F.list(ast.arg3(),
          F.stringx("Complexes, Reals, Algebraics, Rationals, Integers, Primes, Booleans"),
          S.Automatic), engine);
    }
    if (argSize >= 4 && ast.arg4().toIntDefault() <= 0) {
      // Positive machine-sized integer expected at position `2` in `1`.
      return Errors.printMessage(ast.topHead(), "intpm", F.list(ast.topHead(), F.C4), engine);
    }
    try {
      boolean formula = false;
      int maxChoices = 1;
      if (argSize > 0 && argSize < ast.argSize()) {
        ast = ast.copyUntil(argSize + 1);
      }
      if (argSize >= 4) {
        maxChoices = ast.arg4().toMachineInt();
        if (maxChoices < 0) {
          maxChoices = 1;
        }
      } else if (argSize >= 3) {
        maxChoices = ast.arg3().toMachineInt();
        if (maxChoices < 0) {
          maxChoices = 1;
        }
      }

      if (ast.arg1().isTrue() && (argSize == 2 || argSize == 3 && ast.arg3().isInteger())
          && vars.forAll(v -> v.isVariable())) {
        // no condition: the domain are the complex numbers
        return F.mapRange(0, maxChoices, i -> vars.map(v -> F.Rule(v, freeValue(i))));
      }
      try {
        if (ast.arg1().isBooleanFormula()) {
          formula = ast.arg1().isBooleanFormula();
          if (ast.isAST2()) {
            return BooleanFunctions.solveInstances(ast.arg1(), vars, maxChoices);
          }
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }

      final SolveOptions solveOptions = SolveOptions.of(SolveOptions.FIND_INSTANCE_KEYS, options);
      if (!solveOptions.modulus().isZero()) {
        final IExpr residues = engine.evaluate(F.ternaryAST3(S.Solve, ast.arg1(), vars,
            F.Rule(S.Modulus, solveOptions.modulus())));
        return residues.isListOfLists() || residues.isEmptyList()
            ? firstInstances((IAST) residues, maxChoices)
            : F.NIL;
      }
      ISymbol domain = S.Complexes;
      // FindInstance(expr, vars, n) is FindInstance(expr, vars, Complexes, n)
      if (argSize >= 3 && !(argSize == 3 && ast.arg3().isInteger())) {
        if (!ast.arg3().isSymbol()) {
          // Warning: `1` is not a valid domain specification.
          Errors.printMessage(ast.topHead(), "bdomv", F.List(ast.arg3()), engine);
        } else {
          if (ast.arg1().isTrue() && isNumberDomain(ast.arg3())
              && vars.forAll(v -> v.isVariable())) {
            // no condition besides the domain
            final boolean primes = ast.arg3() == S.Primes;
            return F.mapRange(0, maxChoices, i -> vars
                .map(v -> F.Rule(v, primes ? F.Prime(F.ZZ(i + 1)) : freeValue(i))));
          }
          if (ast.arg3() == S.Booleans || formula) {
            return BooleanFunctions.solveInstances(ast.arg1(), vars, maxChoices);
          } else if (ast.arg3() == S.Integers || ast.arg3() == S.Primes) {
            domain = (ISymbol) ast.arg3();
            if (ast.arg1().has(IExpr::isInexactNumber, false)) {
              // the bounds of the integers as exact numbers
              ast = ast.setAtCopy(1, engine.evalQuiet(F.Rationalize(ast.arg1(), F.C0)));
            }
            // options[1] is the Method option
            final IExpr instances = Solve.solveIntegers(ast, vars, vars, maxChoices, domain, false,
                options.length > 1 && options[1] != null ? options[1] : S.Automatic, engine);
            if (instances.isPresent()) {
              return instances;
            }
            final IExpr condition =
                ast.arg1().isList() ? ((IAST) ast.arg1()).apply(S.And) : ast.arg1();
            final IExpr reduced = engine.evalQuiet(F.Reduce(condition, vars, domain));
            return reduced.isFalse() ? F.CEmptyList
                : familyInstances(reduced, condition, vars, maxChoices, domain, engine);
          }
          domain = (ISymbol) ast.arg3();
          if (domain == S.Rationals) {
            return rationalInstances(ast.arg1(), vars, maxChoices, engine);
          }
          if (domain == S.Algebraics || domain == S.Automatic) {
            domain = S.Complexes;
          }
          if (domain != S.Reals && domain != S.Complexes) {
            // Warning: `1` is not a valid domain specification.
            Errors.printMessage(ast.topHead(), "bdomv", F.List(ast.arg3()), engine);
          }
        }
      }

      if (formula && argSize == 3) {
        IAST instances = BooleanFunctions.solveInstances(ast.arg1(), vars, maxChoices);
        if (instances.isPresent()) {
          return instances;
        }
      }
      if (domain == S.Reals || domain == S.Complexes) {
        // inequalities in one variable, wherever their solution set lies, or linear systems
        IExpr instances = inequalityInstances(ast.arg1(), vars, maxChoices, domain, engine);
        if (instances.isPresent()) {
          return instances;
        }
      }
      if (domain == S.Reals) {
        // try to find one feasible instance of a real constrained (inequality) system by
        // delegating to the symbolic optimizers Maximize/Minimize.
        IExpr instance = findInstanceViaOptimizer(ast.arg1(), vars, engine);
        if (instance.isPresent()) {
          return instance;
        }
        if (VariablesSet.getVariables(ast.arg1()).forAll(v -> vars.contains(v))) {
          // the solutions ignore an equation between parameters
          instance = realInstances(ast.arg1(), vars, maxChoices, engine);
          if (instance.isPresent()) {
            return instance;
          }
        }
      }

      final IExpr alternatives = alternativeInstances(ast.arg1(), vars, maxChoices, domain, engine);
      if (alternatives.isPresent()) {
        return alternatives;
      }
      if (domain != S.Reals && ast.arg1().isOr()) {
        final IExpr solutions = engine.evalQuiet(F.Solve(ast.arg1(), vars, domain));
        return solutions.isListOfLists() ? firstInstances((IAST) solutions, maxChoices) : F.NIL;
      }
      if (domain == S.Reals
          && VariablesSet.getVariables(ast.arg1()).forAll(v -> vars.contains(v))) {
        // the generic solutions ignore an equation between parameters
        final IExpr solutions = engine.evalQuiet(F.Solve(ast.arg1(), vars, S.Reals));
        if (solutions.isEmptyList() || isNumericInstances(solutions, vars)) {
          return firstInstances((IAST) solutions, maxChoices);
        }
        if (!solutions.isList() && vars.argSize() == 1
            && !ast.arg1().isFree(IExpr::isInexactNumber, true)) {
          final IExpr nearest = nearestRoots(ast.arg1(), vars, maxChoices, engine);
          if (nearest.isPresent()) {
            return nearest;
          }
        }
      }
      IASTMutable termsEqualZeroList = Validate.checkEquations(ast, 1);
      if (termsEqualZeroList.argSize() > 0 && termsEqualZeroList.forAll(x -> x.isZero())) {
        // every point is a solution
        return F.mapRange(0, maxChoices,
            i -> F.mapList(vars, v -> F.Rule(v, v.equals(vars.first()) ? F.ZZ(i) : F.C0)));
      }
      SolveData solveData = new Solve.SolveData(solveOptions);
      IExpr instances;
      if (domain == S.Reals) {
        // some of the solutions may be complex numbers
        instances = solveData.solveEquations(termsEqualZeroList, F.List(), vars,
            Integer.MAX_VALUE, false, engine);
        if (instances.isListOfLists() && !instances.isEmptyList()) {
          final IAST real = ((IAST) instances).select(x -> !hasNonRealValue(x, engine));
          instances = real.isEmpty() ? F.NIL : firstInstances(real, maxChoices);
        }
      } else {
        instances = solveData.solveEquations(termsEqualZeroList, F.List(), vars, maxChoices, false,
            engine);
      }
      if (vars.argSize() > 1 && (instances.isNIL() || !instances.isFree(S.C, true)
          || !isNumericInstances(instances, vars)) && VariablesSet
              .getVariables(termsEqualZeroList).forAll(v -> vars.contains(v))) {
        // fewer equations than variables: a point of the real curve or surface
        final IExpr points =
            formulaInstances(ast.arg1(), vars, maxChoices, domain, new boolean[] {true}, engine);
        if (points.isPresent() && !points.isEmptyList()) {
          return points;
        }
      }
      if (instances.isNIL()) {
        parameterMessage(ast, vars, engine);
      }
      return instances;
    } catch (final ValidateException ve) {
      return parameterMessage(ast, vars, engine) ? F.NIL
          : Errors.printMessage(ast.topHead(), ve, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return Errors.printMessage(S.FindInstance, rex, engine);
    }
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_4;
  }

  /** Print a message if the system contains a parameter. */
  private static boolean parameterMessage(IAST ast, IAST vars, EvalEngine engine) {
    final IAST parameters =
        VariablesSet.getVariables(ast.arg1()).select(v -> !vars.contains(v));
    if (parameters.isEmpty()) {
      return false;
    }
    // The system contains a nonconstant expression `1` independent of variables `2`.
    Errors.printMessage(ast.topHead(), "exvar", F.list(parameters.arg1(), vars), engine);
    return true;
  }

  /**
   * Real solutions near 0 of an equation with inexact numbers which has too many of them for a
   * list, as <code>x*Tan(x)==2.0</code>. The interval grows until it contains enough solutions.
   */
  private static @AllowNIL IExpr nearestRoots(IExpr system, IAST vars, int maxChoices,
      EvalEngine engine) {
    final IExpr x = vars.arg1();
    final IASTAppendable relations = F.ListAlloc();
    relations.appendArgs(system.isList() || system.isAnd() ? (IAST) system : F.list(system));
    IExpr found = F.NIL;
    for (int bound = 10; bound <= 1000; bound *= 10) {
      final IASTAppendable bounded = relations.copyAppendable();
      bounded.append(F.LessEqual(F.ZZ(-bound), x));
      bounded.append(F.LessEqual(x, F.ZZ(bound)));
      final IExpr roots = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.ternaryAST3(S.NSolve, bounded, vars, S.Reals)),
          NEAREST_MILLIS);
      if (isNumericInstances(roots, vars)) {
        found = roots;
        if (roots.argSize() >= maxChoices) {
          break;
        }
      }
    }
    if (found.isNIL()) {
      return F.NIL;
    }
    final List<IExpr> sorted = new ArrayList<IExpr>();
    ((IAST) found).forEach(solution -> sorted.add(solution));
    sorted.sort(Comparator
        .comparingDouble(solution -> Math.abs(solution.first().second().evalfNaN())));
    final IASTAppendable result = F.ListAlloc(maxChoices);
    sorted.stream().limit(maxChoices).forEach(result::append);
    return result;
  }

  /** The first search of a cold JVM on a busy machine takes several seconds. */
  private static final int NEAREST_MILLIS = 10000;

  /** The largest parameter of the members which {@link #familyInstances} looks at. */
  private static final int MAX_FAMILY_PARAMETER = 100;

  /**
   * Members of the families of integer solutions with one parameter <code>C(1)</code> in a reduced
   * condition, such as the solutions of a Pell equation with inequalities: those with the smallest
   * parameters which fulfill the <code>condition</code>.
   */
  private static @AllowNIL IExpr familyInstances(IExpr reduced, IExpr condition, IAST vars,
      int maxChoices, ISymbol domain, EvalEngine engine) {
    final IExpr parameter = F.C(1);
    final IAST families = reduced.isOr() ? (IAST) reduced : F.Or(reduced);
    if (!families.forAll(family -> family.isAnd() && !family.isFree(parameter, true)
        && family.isFree(x -> x.isAST(S.C) && !x.equals(parameter), false))) {
      return F.NIL;
    }
    final IASTAppendable instances = F.ListAlloc(maxChoices);
    for (int i = 0; i <= 2 * MAX_FAMILY_PARAMETER; i++) {
      engine.checkTimeLimit();
      // 0, 1, -1, 2, -2, ...
      final IExpr member = F.ZZ((i & 1) == 1 ? (i + 1) / 2 : -i / 2);
      for (IExpr family : families) {
        final IASTAppendable instance = F.ListAlloc(vars.argSize());
        for (IExpr v : vars) {
          final int position =
              ((IAST) family).indexOf(x -> x.isAST(S.Equal, 3) && x.first().equals(v));
          if (position > 0) {
            final IExpr value = engine.evalQuiet(
                F.Expand(F.subst(((IAST) family).get(position).second(), parameter, member)));
            if (value.isInteger() && (domain != S.Primes || engine.evalTrue(F.PrimeQ(value)))) {
              instance.append(F.Rule(v, value));
            }
          }
        }
        if (instance.argSize() == vars.argSize() && !instances.contains(instance)
            && engine.evalQuiet(F.subst(condition, instance)).isTrue()) {
          instances.append(instance);
          if (instances.argSize() >= maxChoices) {
            return instances;
          }
        }
      }
    }
    return F.NIL;
  }

  private static IAST firstInstances(IAST instances, int maxChoices) {
    return instances.argSize() > maxChoices ? instances.copyUntil(maxChoices + 1) : instances;
  }

  /** Whether every variable has a numeric value in every instance. */
  private static boolean isNumericInstances(IExpr instances, IAST vars) {
    return instances.isListOfLists() && !instances.isEmptyList()
        && ((IAST) instances).forAll(instance -> instance.argSize() == vars.argSize()
            && ((IAST) instance).forAll(r -> r.isRuleAST() && r.second().isNumericFunction()));
  }

  /**
   * Instances of a combination of equations with <code>Or</code> or with <code>x != c</code>: the
   * cases are solved one after the other, and the solutions which contradict an inequation are left
   * out.
   *
   * @return {@link F#NIL} if the formula has no such part, if a case can't be solved completely or
   *         if too few instances are left without the ones that depend on a parameter
   */
  private static @AllowNIL IExpr alternativeInstances(IExpr arg1, IAST vars, int maxChoices,
      ISymbol domain, EvalEngine engine) {
    final IExpr formula = arg1.isList() ? ((IAST) arg1).apply(S.And) : arg1;
    if (formula.isFree(x -> x.isOr() || x.isNot() || x.isAST(S.Unequal), false)) {
      return F.NIL;
    }
    final IExpr expanded = engine.evalQuiet(F.unaryAST1(S.LogicalExpand, formula));
    if (expanded.isTrue() || expanded.isFalse()) {
      return F.NIL;
    }
    final IAST cases = expanded.isOr() ? (IAST) expanded : F.list(expanded);
    final IASTAppendable instances = F.ListAlloc(maxChoices);
    boolean undecided = false;
    for (IExpr part : cases) {
      final IAST relations = part.isAnd() ? (IAST) part : F.list(part);
      final IAST equations = relations.select(x -> x.isEqual());
      if (equations.isEmpty()
          || !relations.forAll(x -> x.isEqual() || x.isAST(S.Unequal, 3))) {
        return F.NIL;
      }
      final IAST restrictions = relations.select(
          x -> !x.isEqual() || !VariablesSet.getVariables(x).forAll(v -> vars.contains(v)));
      final IExpr solutions = engine.evalQuiet(F.Solve(equations, vars, domain));
      if (solutions.isEmptyList() && restrictions.exists(x -> x.isEqual())) {
        undecided = true;
      }
      if (!solutions.isEmptyList() && !isNumericInstances(solutions, vars)) {
        return F.NIL;
      }
      for (IExpr solution : (IAST) solutions) {
        if (instances.contains(solution)) {
          continue;
        }
        final IAST values =
            restrictions.map(x -> valueAt(x, (IAST) solution, engine));
        if (values.exists(x -> x.isFalse())) {
          continue;
        }
        if (!values.forAll(x -> x.isTrue())) {
          undecided = true;
          continue;
        }
        instances.append(solution);
        if (instances.argSize() >= maxChoices) {
          return instances;
        }
      }
    }
    return undecided ? F.NIL : instances;
  }

  /**
   * The truth value of an equation or inequation for the <code>solution</code>.
   *
   * @return the relation without a value if it depends on a parameter
   */
  private static IExpr valueAt(IExpr relation, IAST solution, EvalEngine engine) {
    final IExpr difference = engine.evalQuiet(
        F.Together(F.subst(F.Subtract(relation.first(), relation.second()), solution)));
    if (difference.isZero() || difference.isNumericFunction()) {
      return F.booleSymbol(
          engine.evalTrue(F.PossibleZeroQ(difference)) != relation.isAST(S.Unequal));
    }
    return relation;
  }

  /**
   * Instances with rational values. The real instances of a system with inequalities are tried
   * first, then the rational ones among the finitely many real solutions of equations.
   *
   * @return {@link F#NIL} if it is undecided whether there are rational values
   */
  private static @AllowNIL IExpr rationalInstances(IExpr condition, IAST vars, int maxChoices,
      EvalEngine engine) {
    final IExpr instances = inequalityInstances(condition, vars, maxChoices, S.Reals, engine);
    if (instances.isEmptyList() || (instances.isPresent() && hasRationalValues(instances))) {
      return instances;
    }
    if (instances.isListOfLists() && vars.isList1()) {
      // irrational values: a rational number next to each one, the simplest ones first
      final IASTAppendable rationals = F.ListAlloc(instances.argSize());
      for (IExpr instance : (IAST) instances) {
        final IExpr rational = instance.isList1() && instance.first().isRuleAST()
            ? rationalNextTo(instance.first().second(), condition, vars.arg1(), rationals, engine)
            : F.NIL;
        if (rational.isPresent()) {
          rationals.append(F.list(F.Rule(vars.arg1(), rational)));
        }
      }
      if (rationals.argSize() == instances.argSize()) {
        return rationals;
      }
    }
    final IExpr solutions = engine.evalQuiet(F.Solve(condition, vars, S.Reals));
    if (!solutions.isList()) {
      return F.NIL;
    }
    final IASTAppendable result = F.ListAlloc();
    for (IExpr solution : (IAST) solutions) {
      if (!solution.isList() || solution.argSize() != vars.argSize()
          || !((IAST) solution).forAll(r -> r.isRuleAST() && r.second().isNumericFunction())) {
        // a solution with parameters
        return F.NIL;
      }
      if (((IAST) solution).forAll(r -> r.second().isRational())) {
        result.append(solution);
      }
    }
    // positive values first
    final IASTAppendable sorted = F.ListAlloc(result.argSize());
    result.forEach(x -> {
      if (((IAST) x).forAll(r -> !r.second().isNegative())) {
        sorted.append(x);
      }
    });
    result.forEach(x -> {
      if (((IAST) x).exists(r -> r.second().isNegative())) {
        sorted.append(x);
      }
    });
    return sorted.argSize() > maxChoices ? sorted.copyUntil(maxChoices + 1) : sorted;
  }

  /**
   * A rational number close to <code>value</code> which fulfills the condition for <code>x</code>
   * and isn't one of the <code>known</code> instances.
   */
  private static @AllowNIL IExpr rationalNextTo(IExpr value, IExpr condition, IExpr x, IAST known,
      EvalEngine engine) {
    final double number = value.evalfNaN();
    if (Double.isNaN(number) || Double.isInfinite(number)) {
      return F.NIL;
    }
    for (double tolerance = 1.0; tolerance > 1.0e-9; tolerance /= 8.0) {
      final IExpr candidate = engine.evaluate(F.Rationalize(F.num(number), F.num(tolerance)));
      if (candidate.isRational() && !known.contains(F.list(F.Rule(x, candidate)))
          && engine.evalTrue(F.subst(condition, x, candidate))) {
        return candidate;
      }
    }
    return F.NIL;
  }

  private static boolean isNumberDomain(IExpr domain) {
    return domain == S.Integers || domain == S.Primes || domain == S.Rationals || domain == S.Reals
        || domain == S.Algebraics || domain == S.Complexes;
  }

  /** The value number <code>i</code> of a variable without a condition: 0, 1, -1, 2, -2, ... */
  private static IExpr freeValue(int i) {
    return F.ZZ((i % 2 == 0 ? -1 : 1) * ((i + 1) / 2));
  }

  /** Whether a value of the solution is a number with an imaginary part. */
  private static boolean hasNonRealValue(IExpr solution, EvalEngine engine) {
    return solution.isList() && ((IAST) solution).exists(rule -> {
      if (!rule.isRuleAST() || !rule.second().isNumericFunction() || rule.second().isRealResult()) {
        return false;
      }
      final IExpr value = engine.evalN(rule.second());
      return value.isComplexNumeric() && Math.abs(value.im().evalf()) > 1.0e-8
          * (1.0 + Math.abs(value.re().evalf()));
    });
  }

  /**
   * Instances with real values from the real solutions. A condition on the variables without a
   * value, as <code>-1 &lt;= x &lt;= 1</code> for <code>y -&gt; Sqrt(1-x^2)</code>, is fulfilled by
   * one of its own instances, and the constants of a periodic solution are <code>0</code>.
   *
   * @return the empty list if there are no real solutions, {@link F#NIL} if no instance is found
   */
  private static @AllowNIL IExpr realInstances(IExpr arg1, IAST vars, int maxChoices,
      EvalEngine engine) {
    if (engine.getOptimizeExpressionDepth() != 0 || !vars.forAll(v -> v.isVariable())) {
      return F.NIL;
    }
    final IExpr condition = arg1.isList() ? ((IAST) arg1).apply(S.And) : arg1;
    final IExpr solutions = engine.evalQuiet(F.Solve(condition, vars, S.Reals));
    if (solutions.isEmptyList()) {
      return solutions;
    }
    if (!solutions.isListOfLists()) {
      return F.NIL;
    }
    final IASTAppendable instances = F.ListAlloc(((IAST) solutions).argSize());
    for (IExpr solution : (IAST) solutions) {
      if (!((IAST) solution).forAll(rule -> rule.isRuleAST())) {
        return F.NIL;
      }
      appendInstances((IAST) solution, condition, vars, maxChoices, instances, engine);
      if (instances.argSize() >= maxChoices) {
        break;
      }
    }
    return instances.isEmpty() ? F.NIL : instances;
  }

  /**
   * Append the instances of one real solution, see {@link #realInstances}.
   */
  private static void appendInstances(IAST solution, IExpr condition, IAST vars, int maxChoices,
      IASTAppendable instances, EvalEngine engine) {
    final IASTAppendable conditions = F.ast(S.And);
    final IASTAppendable values = F.ListAlloc(solution.argSize());
    for (IExpr rule : solution) {
      IExpr value = F.subst(rule.second(), x -> x.isAST(S.C, 2) ? F.C0 : F.NIL);
      if (value.isAST(S.ConditionalExpression, 3)) {
        conditions.append(value.second());
        value = value.first();
      }
      values.append(F.Rule(rule.first(), value));
    }
    final IAST free = vars.select(v -> !solution.exists(rule -> rule.first().equals(v)));
    final IExpr restriction = engine.evalQuiet(conditions);
    if (!restriction.isTrue() && (free.isEmpty()
        || !VariablesSet.getVariables(restriction).forAll(v -> free.contains(v)))) {
      return;
    }
    if (free.isEmpty()) {
      instances.append(engine.evalQuiet(values));
      return;
    }
    IExpr points;
    if (restriction.isTrue()) {
      // no restriction: 0, 1, -1, 2, ... for all of the free variables; a few of them may be a pole
      points = F.mapRange(0, maxChoices + 4,
          i -> free.map(v -> F.Rule(v, freeValue(i))));
    } else {
      points = engine
          .evalQuiet(F.quaternary(S.FindInstance, restriction, free, S.Reals, F.ZZ(maxChoices)));
    }
    if (!points.isListOfLists()) {
      return;
    }
    for (IExpr point : (IAST) points) {
      final IExpr instance = engine.evalQuiet(vars.map(v -> F.Rule(v,
          F.subst(F.subst(v, values), (IAST) point))));
      if (instance.isList() && ((IAST) instance).forAll(rule -> rule.isRuleAST())
          && engine.evalQuiet(F.subst(condition, (IAST) instance)).isTrue()) {
        instances.append(instance);
        if (instances.argSize() >= maxChoices) {
          return;
        }
      }
    }
  }

  private static boolean hasRationalValues(IExpr instances) {
    return instances.isList() && ((IAST) instances).forAll(instance -> instance.isList()
        && ((IAST) instance).forAll(r -> r.isRuleAST() && r.second().isRational()));
  }

  private static boolean isInstanceDomain(IExpr domain) {
    return domain == S.Complexes || domain == S.Reals || domain == S.Algebraics
        || domain == S.Rationals || domain == S.Integers || domain == S.Primes
        || domain == S.Booleans || domain == S.Automatic
        || domain.isRuleAST() || domain.isListOfRules();
  }

  /**
   * Instances of a condition with inequalities in a single variable or of a polynomial system
   * with inequalities. The condition is reduced to a cylindrical form, the first variable takes a value
   * of its solution set, the condition with this value substituted is reduced for the remaining
   * variables, and so on. A value of a bounded interval is <code>0</code> if the interval contains
   * it, else its midpoint; several values are spread over the interval. A closed bound with an
   * inexact value is taken itself, else the integer next to the bound inside the set. Each
   * instance is verified by substitution into the condition.
   *
   * @param arg1 the condition or the list of conditions
   * @param vars the variables
   * @param maxChoices the number of instances
   * @param domain the domain of the variables which don't occur in an inequality,
   *        {@link S#Reals} or {@link S#Complexes}
   * @return the list of instances or {@link F#NIL} if the condition can't be handled this way
   */
  private static @AllowNIL IExpr inequalityInstances(IExpr arg1, IAST vars, int maxChoices,
      ISymbol domain, EvalEngine engine) {
    return formulaInstances(arg1, vars, maxChoices, domain, new boolean[] {false}, engine);
  }

  /**
   * See {@link #inequalityInstances(IExpr, IAST, int, ISymbol, EvalEngine)}.
   *
   * @param hasInequality <code>{true}</code> to treat a system of equations in the same way
   */
  private static @AllowNIL IExpr formulaInstances(IExpr arg1, IAST vars, int maxChoices,
      ISymbol domain, boolean[] hasInequality, EvalEngine engine) {
    if (engine.getOptimizeExpressionDepth() != 0
        || !vars.forAll(v -> v.isSymbol() && v.isVariable())) {
      return F.NIL;
    }
    IAST conditions = arg1.isAnd() || arg1.isList() ? (IAST) arg1 : arg1.makeList();
    for (IExpr condition : conditions) {
      if (!isComparisonFormula(condition, vars, hasInequality, engine)) {
        return F.NIL;
      }
    }
    if (!hasInequality[0]) {
      return F.NIL;
    }
    final IExpr condition =
        conditions.argSize() == 1 ? conditions.arg1() : conditions.setAtCopy(0, S.And);
    IExpr reduced = reduceOrNil(condition, vars, engine);
    IExpr exactCondition = condition;
    boolean inexact = false;
    if (reduced.isAST(S.Reduce) && condition.has(IExpr::isInexactNumber, false)) {
      // solve the system with rationalized coefficients
      exactCondition = engine.evalQuiet(F.Rationalize(condition, F.C0));
      reduced = reduceOrNil(exactCondition, vars, engine);
      inexact = true;
    }
    if (reduced.isNIL()) {
      return F.NIL;
    }
    if (reduced.isFalse()) {
      if (domain == S.Complexes) {
        final java.util.Set<IExpr> reals = realVariables(condition, false);
        if (reals.size() < vars.argSize()) {
          return complexInstances(conditions, vars, reals, maxChoices, engine);
        }
      }
      return F.CEmptyList;
    }
    final boolean isReduced = !reduced.isAST(S.Reduce);
    if (!isReduced) {
      // the condition may be a cylindrical form already: 0 < x < 1 && 0 < y < Sqrt(1-x^2)
      reduced = reduced.first();
    }
    IASTAppendable instances = F.ListAlloc(maxChoices);
    collectInstances(condition, exactCondition, reduced, vars, 1, F.CEmptyList, maxChoices,
        inexact, instances, engine);
    if (instances.isEmpty() || (!isReduced && instances.argSize() < maxChoices)) {
      return F.NIL;
    }
    return instances;
  }

  /**
   * The variables which are real numbers in every solution of <code>formula</code>, because they
   * occur in an inequality.
   *
   * @param negated whether the formula is negated
   */
  private static java.util.Set<IExpr> realVariables(IExpr formula, boolean negated) {
    if (formula.isNot()) {
      return realVariables(formula.first(), !negated);
    }
    final java.util.Set<IExpr> result = new java.util.HashSet<IExpr>();
    if (formula.isAnd() || formula.isOr()) {
      final boolean all = formula.isAnd() != negated;
      boolean first = true;
      for (IExpr arg : (IAST) formula) {
        final java.util.Set<IExpr> variables = realVariables(arg, negated);
        if (all || first) {
          result.addAll(variables);
        } else {
          result.retainAll(variables);
        }
        first = false;
      }
    } else if (!formula.isAST(S.Equal) && !formula.isAST(S.Unequal)) {
      VariablesSet.getVariables(formula).forEach(v -> result.add(v));
    }
    return result;
  }

  /**
   * Instances of a system without real solutions, in which the variables <code>reals</code> are
   * real and the others are complex numbers, if no condition connects the two kinds.
   *
   * @return {@link F#NIL} if a condition contains variables of both kinds, or if a part can't be
   *         solved
   */
  private static @AllowNIL IExpr complexInstances(IAST conditions, IAST vars,
      java.util.Set<IExpr> reals, int maxChoices, EvalEngine engine) {
    final IAST realVars = vars.select(v -> reals.contains(v));
    final IAST complexVars = vars.select(v -> !reals.contains(v));
    final IASTAppendable realConditions = F.ListAlloc(conditions.argSize());
    final IASTAppendable complexConditions = F.ListAlloc(conditions.argSize());
    for (IExpr condition : conditions) {
      final IAST variables = VariablesSet.getVariables(condition);
      if (variables.forAll(v -> reals.contains(v))) {
        realConditions.append(condition);
      } else if (variables.exists(v -> reals.contains(v))) {
        return F.NIL;
      } else {
        complexConditions.append(condition);
      }
    }
    final IExpr realInstances = realVars.isEmpty() ? F.list(F.CEmptyList)
        : inequalityInstances(realConditions, realVars, maxChoices, S.Reals, engine);
    if (!realInstances.isListOfLists() || realInstances.isEmptyList()) {
      return realInstances.isEmptyList() ? realInstances : F.NIL;
    }
    final IExpr complexInstances = complexConditions.isEmpty() ? F.NIL
        : engine.evalQuiet(F.quaternary(S.FindInstance, complexConditions,
            complexVars, S.Complexes, F.ZZ(maxChoices)));
    if (!complexInstances.isListOfLists() || complexInstances.isEmptyList()) {
      return complexInstances.isEmptyList() ? complexInstances : F.NIL;
    }
    final IASTAppendable instances = F.ListAlloc(maxChoices);
    for (IExpr complexInstance : (IAST) complexInstances) {
      for (IExpr realInstance : (IAST) realInstances) {
        if (instances.argSize() < maxChoices) {
          instances.append(vars.map(v -> F.Rule(v,
              F.subst(F.subst(v, (IAST) realInstance), (IAST) complexInstance))));
        }
      }
    }
    return instances;
  }

  /** The time limit of the cylindrical decomposition of a polynomial system, in milliseconds. */
  private static final long REDUCE_MILLIS = 10_000L;

  /**
   * <code>Reduce(condition, vars, Reals)</code>; a nonlinear system with several variables may
   * need a cylindrical decomposition of high cost, so the step runs under a time limit.
   *
   * @return {@link F#NIL} if the time limit runs out
   */
  private static @AllowNIL IExpr reduceOrNil(IExpr condition, IAST vars, EvalEngine engine) {
    return TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Reduce(condition, vars, S.Reals)), REDUCE_MILLIS);
  }

  /**
   * Whether <code>formula</code> combines comparisons of the variables with <code>And</code>,
   * <code>Or</code> and <code>Not</code>; with several variables every compared expression has to
   * be built from them with sums, products and rational powers, like the bounds of a cylindrical
   * decomposition.
   *
   * @param hasInequality set to <code>true</code> if a comparison is an inequality
   */
  private static boolean isComparisonFormula(IExpr formula, IAST vars, boolean[] hasInequality,
      EvalEngine engine) {
    if (formula.isAnd() || formula.isOr() || formula.isNot()) {
      for (IExpr arg : (IAST) formula) {
        if (!isComparisonFormula(arg, vars, hasInequality, engine)) {
          return false;
        }
      }
      return true;
    }
    if ((formula.isAST(S.LessEqual) || formula.isAST(S.Less) || formula.isAST(S.GreaterEqual)
        || formula.isAST(S.Greater)) && formula.argSize() >= 2) {
      // also a chain a < b < c
      hasInequality[0] = true;
      if (vars.argSize() > 1 && !isAlgebraic((IAST) formula, 1, vars, engine)) {
        return false;
      }
    } else if (formula.isAST(S.Inequality) && (formula.argSize() & 1) != 0) {
      // a chain a < b <= c
      hasInequality[0] = true;
      if (vars.argSize() > 1 && !isAlgebraic((IAST) formula, 2, vars, engine)) {
        return false;
      }
    } else if (formula.isAST(S.Equal, 3) || formula.isAST(S.Unequal, 3)) {
      if (vars.argSize() > 1 && !isAlgebraic((IAST) formula, 1, vars, engine)) {
        return false;
      }
    } else {
      return false;
    }
    return VariablesSet.getVariables(formula).forAll(v -> vars.indexOf(v) > 0);
  }

  /**
   * Test if the compared expressions, which are every <code>step</code>-th argument of the
   * comparison, are algebraic functions of the variables.
   */
  private static boolean isAlgebraic(IAST comparison, int step, IAST vars, EvalEngine engine) {
    for (int i = 1; i < comparison.size(); i += step) {
      if (!isAlgebraic(engine.evalQuiet(comparison.get(i)), vars)) {
        return false;
      }
    }
    return true;
  }

  /** Whether <code>expr</code> is built with sums, products and rational powers of the variables. */
  private static boolean isAlgebraic(IExpr expr, IAST vars) {
    if (expr.isPolynomial(vars)) {
      return true;
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(x -> isAlgebraic(x, vars));
    }
    return expr.isPower() && expr.exponent().isRational() && isAlgebraic(expr.base(), vars);
  }

  /**
   * Choose values for the variable <code>vars[k]</code> from its conditions in the cylindrical form
   * <code>reduced</code> and recurse for the remaining variables.
   *
   * @param original the condition to verify an instance
   * @param exactCondition the condition with rationalized coefficients if <code>inexact</code>
   * @param reduced the reduced <code>exactCondition</code> with the values of the previous
   *        variables substituted
   * @param rules the values of the previous variables
   * @param maxChoices the number of instances to collect in <code>instances</code>
   * @return <code>false</code> if the reduced form couldn't be handled
   */
  private static boolean collectInstances(IExpr original, IExpr exactCondition, IExpr reduced,
      IAST vars, int k, IAST rules, int maxChoices, boolean inexact, IASTAppendable instances,
      EvalEngine engine) {
    if (k >= vars.size()) {
      IAST instance = rules;
      if (inexact) {
        instance = (IAST) engine.evalQuiet(F.N(rules));
      }
      if (instances.indexOf(instance) <= 0 && engine.evalTrue(F.subst(original, instance))) {
        instances.append(instance);
      }
      return true;
    }
    final IExpr x = vars.get(k);
    final IAST laterVars = vars.subList(k + 1);
    IAST cells = reduced.isOr() ? (IAST) reduced : F.list(reduced);
    // cells where x ranges over an interval first, the single points of the boundary last
    java.util.List<IExpr> branches = new java.util.ArrayList<IExpr>();
    for (IExpr cell : cells) {
      branches.add(cell);
    }
    branches.sort(java.util.Comparator.comparing(branch -> isPointCell(branch, x)));
    for (IExpr branch : branches) {
      if (branch.isFalse()) {
        continue;
      }
      // the parts of the cylindrical form, which only contain x
      IAST parts = branch.isAnd() ? (IAST) branch : F.list(branch);
      IASTAppendable xParts = F.ListAlloc(parts.argSize());
      for (IExpr part : parts) {
        if (!part.isTrue() && part.isFree(v -> laterVars.indexOf(v) > 0, false)) {
          xParts.append(part);
        }
      }
      int need = maxChoices - instances.argSize();
      java.util.List<IExpr> values = values(xParts, x, need, engine);
      if (values == null) {
        return false;
      }
      int spread = Math.min(need, values.size());
      for (int i = 0; i < values.size() && instances.argSize() < maxChoices; i++) {
        // spread the remaining instances over the remaining values
        int remainingValues = Math.max(1, spread - i);
        int share = (maxChoices - instances.argSize() + remainingValues - 1) / remainingValues;
        IASTAppendable newRules = rules.copyAppendable();
        newRules.append(F.Rule(x, values.get(i)));
        IExpr next = S.True;
        if (laterVars.argSize() > 0) {
          next = engine.evalQuiet(F.Reduce(F.subst(exactCondition, newRules), laterVars, S.Reals));
          if (next.isFalse()) {
            continue;
          }
          if (next.isAST(S.Reduce)) {
            return false;
          }
        }
        int target = Math.min(maxChoices, instances.argSize() + share);
        if (!collectInstances(original, exactCondition, next, vars, k + 1, newRules, target,
            inexact, instances, engine)) {
          return false;
        }
      }
      if (instances.argSize() >= maxChoices) {
        break;
      }
    }
    return true;
  }

  /** Whether the cell of a cylindrical form fixes <code>x</code> to a single value. */
  private static boolean isPointCell(IExpr cell, IExpr x) {
    IAST parts = cell.isAnd() ? (IAST) cell : F.list(cell);
    return parts.exists(part -> part.isAST(S.Equal, 3) && part.first().equals(x));
  }

  /**
   * The values to try for the variable <code>x</code> restricted by the conditions
   * <code>xParts</code> (comparisons of <code>x</code> with numbers). The first <code>need</code>
   * values are distinct points of the solution set, if it isn't a single point; further values
   * are alternatives if a value fails the verification. Points excluded by <code>x != c</code>
   * are left out.
   *
   * @return <code>null</code> if a condition isn't a comparison of <code>x</code> with a number
   */
  private static java.util.List<IExpr> values(IAST xParts, IExpr x, int need,
      EvalEngine engine) {
    IExpr lower = F.NIL;
    IExpr upper = F.NIL;
    boolean lowerClosed = false;
    boolean upperClosed = false;
    // points x != c taken out of the solution set
    java.util.List<IExpr> excluded = new java.util.ArrayList<IExpr>();
    for (IExpr part : xParts) {
      if (part.isAST(S.Unequal, 3) && part.first().equals(x)) {
        IExpr value = engine.evalQuiet(part.second());
        if (!value.isRealResult()) {
          return null;
        }
        excluded.add(value);
      }
    }
    java.util.List<IExpr> values = candidates(xParts, x, need + excluded.size(), engine);
    if (values != null && !excluded.isEmpty()) {
      values.removeIf(
          v -> excluded.stream().anyMatch(c -> engine.evalTrue(F.Equal(v, c))));
    }
    return values;
  }

  /**
   * The values to try for the variable <code>x</code> restricted by the bounds and equations in
   * <code>xParts</code>, see {@link #values(IAST, IExpr, int, EvalEngine)}; conditions
   * <code>x != c</code> are skipped here.
   */
  private static java.util.List<IExpr> candidates(IAST xParts, IExpr x, int need,
      EvalEngine engine) {
    IExpr lower = F.NIL;
    IExpr upper = F.NIL;
    boolean lowerClosed = false;
    boolean upperClosed = false;
    java.util.List<IExpr> values = new java.util.ArrayList<IExpr>();
    for (IExpr part : xParts) {
      if (part.isAST(S.Unequal, 3) && part.first().equals(x)) {
        continue;
      }
      if (part.isAST(S.Inequality, 6) && ((IAST) part).arg3().equals(x)) {
        IAST inequality = (IAST) part;
        lower = inequality.arg1();
        lowerClosed = inequality.arg2() == S.LessEqual;
        upper = inequality.arg5();
        upperClosed = inequality.arg4() == S.LessEqual;
      } else if ((part.isAST(S.Less, 4) || part.isAST(S.LessEqual, 4)) && part.second().equals(x)) {
        // the chain a < x < b
        lower = part.first();
        upper = ((IAST) part).arg3();
        lowerClosed = upperClosed = part.isAST(S.LessEqual);
      } else if ((part.isAST(S.Greater, 4) || part.isAST(S.GreaterEqual, 4))
          && part.second().equals(x)) {
        // the chain b > x > a
        lower = ((IAST) part).arg3();
        upper = part.first();
        lowerClosed = upperClosed = part.isAST(S.GreaterEqual);
      } else if (part.isAST(S.Equal, 3) && part.first().equals(x)) {
        IExpr value = engine.evalQuiet(part.second());
        if (!value.isRealResult()) {
          return null;
        }
        values.add(value);
        return values;
      } else if ((part.isAST(S.Greater, 3) || part.isAST(S.GreaterEqual, 3))
          && part.first().equals(x)) {
        lower = part.second();
        lowerClosed = part.isAST(S.GreaterEqual);
      } else if ((part.isAST(S.Less, 3) || part.isAST(S.LessEqual, 3))
          && part.first().equals(x)) {
        upper = part.second();
        upperClosed = part.isAST(S.LessEqual);
      } else {
        return null;
      }
    }
    if ((lower.isPresent() && !lower.isRealResult())
        || (upper.isPresent() && !upper.isRealResult())) {
      return null;
    }
    final boolean containsZero = (lower.isNIL() || (lowerClosed //
        ? engine.evalTrue(F.LessEqual(lower, F.C0))
        : engine.evalTrue(F.Less(lower, F.C0)))) //
        && (upper.isNIL() || (upperClosed //
            ? engine.evalTrue(F.GreaterEqual(upper, F.C0))
            : engine.evalTrue(F.Greater(upper, F.C0))));
    if (lower.isPresent() && upper.isPresent()) {
      IExpr midpoint = engine.evalQuiet(F.Times(F.C1D2, F.Plus(lower, upper)));
      if (need <= 1) {
        values.add(containsZero ? F.C0 : midpoint);
      } else {
        for (int j = 1; j <= need; j++) {
          values.add(engine.evalQuiet(
              F.Plus(lower, F.Times(F.QQ(j, need + 1), F.Subtract(upper, lower)))));
        }
      }
      values.add(midpoint);
      return values;
    }
    IExpr start;
    int step = 1;
    if (containsZero) {
      start = F.C0;
      step = upper.isPresent() ? -1 : 1;
    } else if (lower.isPresent()) {
      if (lowerClosed && lower.isInexactNumber()) {
        values.add(lower);
      }
      start = lowerClosed ? engine.evalQuiet(F.Ceiling(lower))
          : engine.evalQuiet(F.Plus(F.Floor(lower), F.C1));
    } else {
      if (upperClosed && upper.isInexactNumber()) {
        values.add(upper);
      }
      start = upperClosed ? engine.evalQuiet(F.Floor(upper))
          : engine.evalQuiet(F.Plus(F.Ceiling(upper), F.CN1));
      step = -1;
    }
    if (!start.isInteger()) {
      return null;
    }
    for (int j = 0; j <= Math.max(need, 1); j++) {
      values.add(engine.evalQuiet(F.Plus(start, F.ZZ(step * j))));
    }
    return values;
  }

  /**
   * Try to find one feasible instance for a real constrained system (containing at least one
   * inequality) by delegating to the symbolic optimizers {@code Maximize}/{@code Minimize}. A
   * trivial linear objective (the first variable) is optimized over the constraint region; if the
   * region is compact the returned extremum point is a feasible instance.
   *
   * <p>
   * To avoid deep mutual recursion (the optimizers internally call {@code Solve}, which can call
   * {@code FindInstance} again) the delegation only happens at optimizer reentrancy depth
   * <code>0</code>, guarded by {@link EvalEngine#incOptimizeExpressionDepth()}.
   *
   * @param arg1 the equations/inequalities (a single condition or a list of conditions)
   * @param vars the list of variables (all must be symbols)
   * @param engine the evaluation engine
   * @return a list containing one instance <code>{{v_i -> p_i}}</code> or {@link F#NIL} if no
   *         instance could be derived this way
   */
  private static IExpr findInstanceViaOptimizer(IExpr arg1, IAST vars, EvalEngine engine) {
    if (engine.getOptimizeExpressionDepth() != 0) {
      return F.NIL;
    }
    for (int i = 1; i < vars.size(); i++) {
      if (!vars.get(i).isSymbol()) {
        return F.NIL;
      }
    }
    IAST conditions = arg1.makeList();
    if (conditions.argSize() < 1) {
      return F.NIL;
    }
    boolean hasInequality = false;
    IASTAppendable andParts = F.ast(S.And, conditions.argSize());
    for (int i = 1; i < conditions.size(); i++) {
      IExpr c = conditions.get(i);
      if (c.isAST(S.LessEqual, 3) || c.isAST(S.Less, 3) || c.isAST(S.GreaterEqual, 3)
          || c.isAST(S.Greater, 3)) {
        hasInequality = true;
      } else if (!c.isAST(S.Equal, 3)) {
        return F.NIL;
      }
      andParts.append(c);
    }
    if (!hasInequality) {
      // pure equation systems are handled by the regular Solve based path
      return F.NIL;
    }
    IExpr constraint = andParts.isAST1() ? andParts.arg1() : andParts;
    IExpr objective = vars.arg1();
    IExpr function = F.List(objective, constraint);

    engine.incOptimizeExpressionDepth();
    try {
      IExpr result = Maximize.multivariateExtremum(S.FindInstance, function, vars, true, engine);
      IExpr point = extractFeasiblePoint(result, vars);
      if (point.isPresent() && engine.evalTrue(F.subst(constraint, (IAST) point))) {
        return F.list(point);
      }
      result = Maximize.multivariateExtremum(S.FindInstance, function, vars, false, engine);
      point = extractFeasiblePoint(result, vars);
      if (point.isPresent() && engine.evalTrue(F.subst(constraint, (IAST) point))) {
        return F.list(point);
      }
    } finally {
      engine.decOptimizeExpressionDepth();
    }
    return F.NIL;
  }

  /**
   * Extract a fully determined feasible point from an optimizer result
   * <code>{value, {v_i -> p_i}}</code>. Returns {@link F#NIL} if the value is infinite /
   * indeterminate or some variable isn't determined to a value free of the variables.
   *
   * @param result the optimizer result
   * @param vars the list of variables
   * @return the rule list <code>{v_i -> p_i}</code> or {@link F#NIL}
   */
  private static IAST extractFeasiblePoint(IExpr result, IAST vars) {
    if (!result.isList2()) {
      return F.NIL;
    }
    IExpr value = ((IAST) result).first();
    if (value.isIndeterminate() || value.isInfinity() || value.isNegativeInfinity()
        || value.isDirectedInfinity() || value.isAST(S.Piecewise)) {
      return F.NIL;
    }
    IExpr rulesExpr = ((IAST) result).second();
    if (!rulesExpr.isListOfRules(false)) {
      return F.NIL;
    }
    IAST rules = (IAST) rulesExpr;
    for (int i = 1; i < rules.size(); i++) {
      IExpr rhs = ((IAST) rules.get(i)).second();
      if (rhs.isIndeterminate() || rhs.isDirectedInfinity()) {
        return F.NIL;
      }
      for (int j = 1; j < vars.size(); j++) {
        if (!rhs.isFree(vars.get(j))) {
          return F.NIL;
        }
      }
    }
    return rules;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, SolveOptions.FIND_INSTANCE_KEYS, SolveOptions.FIND_INSTANCE_DEFAULTS);
  }
}
