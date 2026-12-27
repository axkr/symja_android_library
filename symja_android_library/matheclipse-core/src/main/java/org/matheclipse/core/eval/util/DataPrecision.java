package org.matheclipse.core.eval.util;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.NumStr;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.parser.client.ParserConfig;

/**
 * The precision of the numbers a solver works on. The precision of the engine is the one of the
 * numbers written in the input, but the equations can have numbers of variables which were set
 * before: after <code>x=N(1/3,30)</code> the equation <code>t^2==x</code> has 30 digits.
 */
public final class DataPrecision {

  /** No inexact number, or one whose digits are not the ones of a precision of its own. */
  private static final long NONE = 0L;

  /** The largest number of equations which are refined together. */
  private static final int MAX_EQUATIONS = 8;

  /** The largest number of inexact numbers whose errors are followed. */
  private static final int MAX_NUMBERS = 100;

  /**
   * A simple root needs about 5 steps from a machine number to 500 digits. Next to another root the
   * first steps only halve the distance, and at a multiple root all of them do.
   */
  private static final int MAX_NEWTON_STEPS = 40;

  /** The largest exponent of a factor whose roots are repeated. */
  private static final int MAX_MULTIPLICITY = 1000;

  /** The digits of the calculation beyond the ones of the data. */
  private static final int GUARD_DIGITS = 15;

  /** The largest relative distance of a refined value from the one it starts with. */
  private static final double MAX_CORRECTION = 1.0e-5;

  private static final long REFINEMENT_MILLIS = 5000;

  private DataPrecision() {}

  /**
   * The precision of <code>expr</code>: the lowest one of its numbers with more than machine
   * precision.
   *
   * @return {@link ParserConfig#MACHINE_PRECISION} if one of the numbers is a machine number,
   *         <code>0</code> if there is no inexact number, or one with a precision of its own below
   *         the machine precision
   */
  public static long of(IExpr expr) {
    final long precision = lowest(expr);
    return precision < ParserConfig.MACHINE_PRECISION ? NONE : precision;
  }

  /**
   * Test if the inexact numbers of <code>expr</code> have a precision of their own, higher or lower
   * than the one of machine numbers, and no machine number is among them.
   */
  public static boolean isOwn(IExpr expr) {
    final long precision = lowest(expr);
    return precision != NONE && precision != ParserConfig.MACHINE_PRECISION;
  }

  /**
   * The lowest precision of the inexact numbers of <code>expr</code>:
   * {@link ParserConfig#MACHINE_PRECISION} if one of them is a machine number, <code>0</code> if
   * there is none.
   */
  private static long lowest(IExpr expr) {
    long precision = Long.MAX_VALUE;
    for (INumber number : inexactNumbers(expr)) {
      final double digits;
      if (number instanceof ApfloatNum && !((ApfloatNum) number).isMachineValue()) {
        final ApfloatNum real = (ApfloatNum) number;
        if (real.isZero()) {
          continue;
        }
        digits = real.precision10();
      } else if (number instanceof ApcomplexNum && !((ApcomplexNum) number).isMachineValue()) {
        final ApcomplexNum complex = (ApcomplexNum) number;
        if (complex.isZero()) {
          continue;
        }
        digits = complex.precision10();
      } else if (isLongLiteral(number)) {
        digits = number.determinePrecision(false);
      } else {
        return ParserConfig.MACHINE_PRECISION;
      }
      if (Double.isInfinite(digits)) {
        continue;
      }
      precision = Math.min(precision, Math.max(NONE, Math.round(digits)));
    }
    return precision == Long.MAX_VALUE ? NONE : precision;
  }

  /** Test if <code>number</code> is written in the input with more digits than a machine number. */
  private static boolean isLongLiteral(INumber number) {
    return number instanceof NumStr
        && number.determinePrecision(false) > ParserConfig.MACHINE_PRECISION;
  }

  private static List<INumber> inexactNumbers(IExpr expr) {
    final List<INumber> numbers = new ArrayList<>();
    expr.isFree(x -> {
      if (x.isInexactNumber()) {
        numbers.add((INumber) x);
      }
      return false;
    }, true);
    return numbers;
  }

  /**
   * Run <code>work</code> with the precision of the numbers in <code>data</code>, if they have more
   * digits than machine numbers. The precision of the engine is set back afterwards.
   */
  public static IExpr with(IExpr data, EvalEngine engine, Supplier<IExpr> work) {
    final long precision = of(data);
    return precision <= ParserConfig.MACHINE_PRECISION ? work.get()
        : with(precision, engine, work);
  }

  /**
   * Solve <code>equations</code> whose numbers have a precision of their own. The steps for
   * polynomial and rational equations expect the rounding errors of machine numbers, so these are
   * solved with machine precision, and the numeric solutions are refined afterwards. Other
   * equations are solved with the precision of their numbers, if it is the higher one. With a lower
   * precision the refinement leaves the digits which the numbers determine.
   *
   * @param variables a variable or a list of variables
   * @param work gives the list of solution lists
   */
  public static IExpr solve(IExpr equations, IExpr variables, EvalEngine engine,
      Supplier<IExpr> work) {
    if (!isOwn(equations)) {
      return withMachineNumbers(equations, engine, work);
    }
    final IAST unknowns = variables.makeList();
    final boolean rational = relations(equations).forAll(relation -> relation.isAST2()
        && relation.isRelationalBinary() && ((IAST) relation).forAll(side -> side
            .isRationalFunctionShape(x -> x.isNumber() || unknowns.contains(x))));
    return refineSolutions(equations, variables,
        rational || of(equations) == NONE ? withMachineNumbers(equations, engine, work)
            : with(equations, engine, work),
        engine);
  }

  /**
   * The solutions of <code>product == 0</code> for one variable, factor by factor, if the numbers
   * of the polynomial factors have a precision of their own: an exact factor has exact roots, and a
   * power of a factor repeats the roots of the factor, whose digits a multiple root of the expanded
   * polynomial would lose.
   *
   * @param solver gives the list of solution lists of one equation
   * @return {@link F#NIL} if the equation has another form or a factor isn't solved
   */
  public static @AllowNIL IExpr solveFactors(IExpr equations, IExpr variables, EvalEngine engine,
      UnaryOperator<IExpr> solver) {
    final IExpr equation = equations.isList1() ? equations.first() : equations;
    final IAST unknowns = variables.makeList();
    if (unknowns.argSize() != 1 || !equation.isEqual() || equation.argSize() != 2
        || !equation.second().isZero() || equation.second().isInexactNumber()
        || !(equation.first().isTimes() || equation.first().isPower()) || !isOwn(equation)) {
      return F.NIL;
    }
    final IExpr variable = unknowns.arg1();
    final IExpr product = equation.first();
    if (!product.isPolynomialShape(x -> x.isNumber() || x.equals(variable))) {
      return F.NIL;
    }
    final IASTAppendable solutions = F.ListAlloc();
    for (IExpr factor : product.isTimes() ? (IAST) product : F.list(product)) {
      if (factor.isNumber()) {
        if (factor.isZero()) {
          return F.NIL;
        }
        continue;
      }
      final boolean power = factor.isPower();
      final int multiplicity = power ? factor.exponent().toIntDefault() : 1;
      if (multiplicity < 1 || multiplicity > MAX_MULTIPLICITY) {
        return F.NIL;
      }
      final IExpr roots = solver.apply(F.Equal(power ? factor.base() : factor, F.C0));
      if (!roots.isList() || !((IAST) roots).forAll(x -> x.isList1() && x.first().isRuleAST()
          && x.first().second().isNumericFunction(true))) {
        return F.NIL;
      }
      for (int i = 0; i < multiplicity; i++) {
        solutions.appendArgs((IAST) roots);
      }
    }
    EvalAttributes.sort(solutions);
    return solutions;
  }

  /**
   * Run <code>work</code> with machine precision, if there is an inexact number in
   * <code>data</code>, also if another number of the input raised the precision: for steps which
   * round these numbers, so that their results don't show digits which were not calculated. The
   * numeric results can be refined afterwards.
   */
  public static IExpr withMachineNumbers(IExpr data, EvalEngine engine, Supplier<IExpr> work) {
    final long precision = lowest(data);
    if (precision == NONE || (precision == ParserConfig.MACHINE_PRECISION
        && engine.getRequestedPrecision() != 0L)) {
      return work.get();
    }
    return with(Math.min(engine.getNumericPrecision(), ParserConfig.MACHINE_PRECISION - 1L), engine,
        work);
  }

  /**
   * The expression with machine numbers for the numbers which have a precision of their own; a
   * number outside the range of the machine numbers stays.
   */
  public static IExpr toMachineNumbers(IExpr expr) {
    return F.subst(expr, x -> {
      if (!x.isInexactNumber() || !isOwn(x)) {
        return F.NIL;
      }
      final Apcomplex value = ((INumber) x).apcomplexValue();
      final double re = value.real().doubleValue();
      final double im = value.imag().doubleValue();
      if (Double.isInfinite(re) || Double.isInfinite(im)
          || (re == 0.0 && im == 0.0 && !value.equals(Apcomplex.ZERO))) {
        return F.NIL;
      }
      return x.isReal() ? F.num(re) : F.complexNum(re, im);
    });
  }

  /**
   * Test if the digits of the numeric solutions of <code>equations</code> can be found by
   * {@link #refineSolutions(IExpr, IExpr, IExpr, EvalEngine)}: every symbol is one of the
   * <code>variables</code>. A solution with another symbol is no number, so its digits are the ones
   * the solver calculates with.
   */
  public static boolean isRefinable(IExpr equations, IExpr variables) {
    final IAST unknowns = variables.makeList();
    return F.subst(equations, x -> unknowns.contains(x) ? F.C0 : F.NIL)
        .isFree(x -> x.isVariable() && !x.isBuiltInSymbol(), false);
  }

  private static IAST relations(IExpr equations) {
    return equations.isList() || equations.isAnd() ? (IAST) equations : F.list(equations);
  }

  private static IExpr with(long precision, EvalEngine engine, Supplier<IExpr> work) {
    final long old = engine.getNumericPrecision();
    if (precision == old) {
      return work.get();
    }
    engine.setNumericPrecision(precision);
    try {
      return work.get();
    } finally {
      engine.setNumericPrecision(old);
    }
  }

  /**
   * The precision for a calculation with <code>data</code>: the one of its numbers, or the one of
   * the engine if they are exact.
   *
   * @return at most {@link ParserConfig#MACHINE_PRECISION} for a calculation with machine numbers
   */
  public static long forCalculation(IExpr data, EvalEngine engine) {
    final long precision = of(data);
    return precision == NONE && inexactNumbers(data).isEmpty() ? engine.getNumericPrecision()
        : precision;
  }

  /**
   * The numeric <code>roots</code> of an equation with the digits which its numbers determine.
   *
   * @param roots the list of the roots, {@link F#NIL} is given back
   * @see #refineSolutions(IExpr, IExpr, IExpr, EvalEngine)
   */
  public static @AllowNIL IAST refineRoots(IExpr equation, IExpr variable, IAST roots,
      EvalEngine engine) {
    if (roots.isNIL() || roots.argSize() == 0) {
      return roots;
    }
    final IAST solutions = roots.map(root -> F.list(F.Rule(variable, root)), 1);
    return ((IAST) refineSolutions(equation, variable, solutions, engine))
        .map(solution -> solution.first().second(), 1);
  }

  /**
   * The machine numbers <code>roots</code> of <code>function</code> with <code>precision</code>
   * digits, or with the ones which the numbers of <code>function</code> determine.
   *
   * @param roots the list of the roots, {@link F#NIL} is given back
   */
  public static @AllowNIL IAST refineRoots(IExpr function, IExpr variable, IAST roots,
      long precision, EvalEngine engine) {
    if (roots.isNIL() || roots.argSize() == 0) {
      return roots;
    }
    final IAST solutions = roots.map(root -> F.list(F.Rule(variable, root)), 1);
    final IAST refined = refineSolutions(F.list(function), F.list(variable), solutions,
        precision, engine);
    return refined.map(solution -> solution.first().second(), 1);
  }

  /**
   * The numeric solutions of equations whose inexact numbers have a precision of their own, with
   * the digits which the data determine: the solvers find some roots with machine numbers.
   * Every solution is the start of Newton steps on the equations with the exact values of their
   * numbers. The number and the order of the solutions stay; a solution which is no simple root of
   * the equations, or has a value which is no number, stays as it is.
   *
   * @param equations an equation, or a list or conjunction of relations
   * @param variables a variable or a list of variables
   * @param solutions the list of solution lists
   */
  public static IExpr refineSolutions(IExpr equations, IExpr variables, IExpr solutions,
      EvalEngine engine) {
    if (!solutions.isListOfLists() || solutions.argSize() == 0) {
      return solutions;
    }
    final long precision = lowest(equations);
    if (precision == NONE || precision == ParserConfig.MACHINE_PRECISION) {
      return solutions;
    }
    return refineSolutions(equations, variables, solutions, precision, engine);
  }

  /**
   * The numeric solutions of equations with the digits <code>precision</code>, see
   * {@link #refineSolutions(IExpr, IExpr, IExpr, EvalEngine)}.
   */
  public static IExpr refineSolutions(IExpr equations, IExpr variables, IExpr solutions,
      long precision, EvalEngine engine) {
    if (!solutions.isListOfLists() || solutions.argSize() == 0) {
      return solutions;
    }
    // a literal as a number of its digits, which the arithmetic would round to a machine number
    final IAST relations = relations(F.subst(equations,
        x -> x.isNumber() && isLongLiteral((INumber) x) ? ((NumStr) x).numericValue() : F.NIL));
    final IASTAppendable functions = F.ListAlloc(relations.argSize());
    for (IExpr relation : relations) {
      if (relation.isEqual() && relation.argSize() == 2) {
        functions.append(F.Subtract(relation.first(), relation.second()));
      } else if (!relation.isRelational() && !relation.isBooleanFunction()
          && !relation.isBooleanResult() && !relation.isAST(S.Element)) {
        // an expression f is the equation f == 0
        functions.append(relation);
      }
    }
    return refineSolutions(functions, variables.makeList(), (IAST) solutions, precision, engine);
  }

  private static IAST refineSolutions(IAST functions, IAST unknowns, IAST solutions,
      long precision, EvalEngine engine) {
    final int n = unknowns.argSize();
    if (n == 0 || n > MAX_EQUATIONS || (functions.argSize() != n && n != 1)
        || functions.isEmpty() || inexactNumbers(functions).size() > MAX_NUMBERS) {
      return solutions;
    }
    final IExpr refined = TimeLimits.callOrNil(engine, () -> {
      final long old = engine.getNumericPrecision();
      engine.setNumericPrecision(precision + GUARD_DIGITS);
      // the rounding errors of the calculation are not errors of the data
      engine.suspendSignificance();
      final boolean quiet = engine.isQuietMode();
      engine.setQuietMode(true);
      try {
        if (n > 1) {
          return new Refinement(functions, unknowns, precision, engine).refine(solutions);
        }
        IAST result = solutions;
        for (IExpr function : functions) {
          // a system of several equations for one variable: each of them determines it
          result = new Refinement(F.list(function), unknowns, precision, engine)
              .refine(result);
        }
        return result;
      } catch (LimitException le) {
        throw le;
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return F.NIL;
      } finally {
        engine.setQuietMode(quiet);
        engine.resumeSignificance();
        engine.setNumericPrecision(old);
      }
    }, REFINEMENT_MILLIS);
    return refined.isPresent() ? (IAST) refined : solutions;
  }

  /** Newton steps for one system of <code>n</code> equations with <code>n</code> variables. */
  private static final class Refinement {
    private final EvalEngine engine;
    private final long digits;
    private final FixedPrecisionApcomplexHelper h;
    private final IAST variables;
    private final int n;
    /** The functions with the exact values of the numbers of the equations. */
    private final IAST functions;
    private final IExpr[][] derivatives;
    /**
     * For each inexact number the functions with this number changed by its error, and
     * <code>null</code> for a function without it.
     */
    private final List<IExpr[]> disturbed = new ArrayList<>();

    Refinement(IAST inexactFunctions, IAST variables, long precision, EvalEngine engine) {
      this.engine = engine;
      this.variables = variables;
      this.n = variables.argSize();
      this.digits = precision + GUARD_DIGITS;
      this.h = new FixedPrecisionApcomplexHelper(digits);
      this.functions = exact(inexactFunctions);
      this.derivatives = new IExpr[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          derivatives[i][j] =
              engine.evaluate(F.D(functions.get(i + 1), variables.get(j + 1)));
        }
      }
      // a number which occurs more than once has one error
      for (INumber number : new LinkedHashSet<>(inexactNumbers(inexactFunctions))) {
        final IExpr changed = changed(number);
        final IExpr[] row = new IExpr[n];
        for (int i = 0; i < n; i++) {
          final IExpr function = inexactFunctions.get(i + 1);
          row[i] = function.isFree(number, true) ? null
              : exact(F.subst(function, x -> x.equals(number) ? changed : F.NIL));
        }
        disturbed.add(row);
      }
    }

    @SuppressWarnings("unchecked")
    private <T extends IExpr> T exact(T expr) {
      return (T) F.subst(expr, x -> x.isInexactNumber() ? exactNumber(x) : F.NIL);
    }

    /** The exact value of <code>number</code> plus its error. */
    private IExpr changed(INumber number) {
      final Apcomplex value = number.apcomplexValue();
      final double error;
      if (number instanceof ApfloatNum) {
        final ApfloatNum real = (ApfloatNum) number;
        error = Double.isNaN(real.zeroAccuracy10()) ? log10Abs(value) - real.precision10()
            : -real.zeroAccuracy10();
      } else {
        error = -((ApcomplexNum) number).accuracy10();
      }
      final IExpr exact = exactNumber(number);
      return Double.isInfinite(error) ? exact
          : engine.evaluate(F.Plus(exact, exactNumber(ApfloatNum.valueOf(powerOf10(error)))));
    }

    /** The rational number, or complex rational number, which the digits of a number stand for. */
    private IExpr exactNumber(IExpr number) {
      return engine.evaluate(F.binaryAST2(S.SetPrecision, number, F.CInfinity));
    }

    IAST refine(IAST solutions) {
      return solutions.map(solution -> {
        final IExpr refined = solution.isList() ? refineSolution((IAST) solution) : F.NIL;
        return refined.orElse(solution);
      }, 1);
    }

    private @AllowNIL IExpr refineSolution(IAST rules) {
      final Apcomplex[] start = new Apcomplex[n];
      final int[] position = new int[n];
      for (int j = 0; j < n; j++) {
        final IExpr variable = variables.get(j + 1);
        position[j] = rules.indexOf(rule -> rule.isRuleAST() && rule.first().equals(variable));
        if (position[j] <= 0 || !rules.get(position[j]).second().isNumber()) {
          return F.NIL;
        }
        start[j] = ((INumber) rules.get(position[j]).second()).apcomplexValue().precision(digits);
      }
      final Apcomplex[] z = start.clone();
      Apcomplex[][] inverse = null;
      final double tolerance = -(digits - GUARD_DIGITS / 2.0);
      boolean converged = false;
      double previous = Double.POSITIVE_INFINITY;
      for (int k = 0; k < MAX_NEWTON_STEPS && !converged; k++) {
        engine.checkTimeLimit();
        final Apcomplex[] f = values(functions, z);
        inverse = f == null ? null : inverseJacobian(z);
        if (inverse == null) {
          return F.NIL;
        }
        double largest = Double.NEGATIVE_INFINITY;
        for (int j = 0; j < n; j++) {
          Apcomplex step = Apcomplex.ZERO;
          for (int i = 0; i < n; i++) {
            step = h.add(step, h.multiply(inverse[j][i], f[i]));
          }
          z[j] = h.subtract(z[j], step);
          largest = Math.max(largest, log10Abs(step) - Math.max(0.0, log10Abs(z[j])));
        }
        // next to another root the rounding errors keep the steps from getting smaller
        converged = largest <= tolerance || (largest >= previous && largest <= -digits / 2.0);
        previous = largest;
      }
      if (!converged) {
        return F.NIL;
      }
      final double[] errors = errors(z, inverse);
      if (errors == null) {
        return F.NIL;
      }
      final IASTAppendable result = rules.copyAppendable();
      for (int j = 0; j < n; j++) {
        final IExpr old = rules.get(position[j]).second();
        final double size = log10Abs(z[j]);
        if (h.abs(h.subtract(z[j], start[j])).doubleValue() > MAX_CORRECTION
            * Math.max(1.0, h.abs(start[j]).doubleValue())) {
          return F.NIL;
        }
        if (!old.isInexactNumber()) {
          continue;
        }
        if (!(size - errors[j] >= 1.0)) {
          // the data don't determine a digit, or the value is a zero
          return F.NIL;
        }
        result.set(position[j],
            F.Rule(rules.get(position[j]).first(), number(z[j], size, errors[j])));
      }
      return result;
    }

    /** The value of the absolute error <code>10^error</code>. */
    private IExpr number(Apcomplex z, double size, double error) {
      if (Double.isInfinite(error)) {
        // the value doesn't depend on the inexact numbers: the digits of the calculation
        error = size - (digits - GUARD_DIGITS);
      }
      return log10Abs(z.imag()) <= error ? ApfloatNum.valueOf(z.real(), size - error)
          : ApcomplexNum.valueOf(z, -error);
    }

    /**
     * The decimal logarithms of the absolute errors which the errors of the numbers of the
     * equations cause in the solution.
     */
    private double[] errors(Apcomplex[] z, Apcomplex[][] inverse) {
      final Apfloat[] sums = new Apfloat[n];
      java.util.Arrays.fill(sums, Apfloat.ZERO);
      for (IExpr[] row : disturbed) {
        for (int i = 0; i < n; i++) {
          if (row[i] == null) {
            continue;
          }
          final Apcomplex changed = value(row[i], z);
          final Apcomplex original = value(functions.get(i + 1), z);
          if (changed == null || original == null) {
            return null;
          }
          final Apcomplex change = h.subtract(changed, original);
          for (int j = 0; j < n; j++) {
            sums[j] = h.add(sums[j], h.abs(h.multiply(inverse[j][i], change))).real();
          }
        }
      }
      final double[] errors = new double[n];
      for (int j = 0; j < n; j++) {
        errors[j] = log10Abs(sums[j]);
      }
      return errors;
    }

    private Apcomplex[] values(IAST list, Apcomplex[] z) {
      final Apcomplex[] result = new Apcomplex[n];
      for (int i = 0; i < n; i++) {
        result[i] = value(list.get(i + 1), z);
        if (result[i] == null) {
          return null;
        }
      }
      return result;
    }

    /** The value of <code>expr</code> at <code>z</code>, or <code>null</code> if it has none. */
    private Apcomplex value(IExpr expr, Apcomplex[] z) {
      final IExpr value = engine.evalN(F.subst(expr, x -> {
        for (int j = 0; j < n; j++) {
          if (x.equals(variables.get(j + 1))) {
            return z[j].imag().signum() == 0 ? ApfloatNum.valueOf(z[j].real())
                : ApcomplexNum.valueOf(z[j]);
          }
        }
        return F.NIL;
      }));
      return value.isNumber() ? ((INumber) value).apcomplexValue() : null;
    }

    /** The inverse of the Jacobian by Gauss-Jordan elimination, <code>null</code> if singular. */
    private Apcomplex[][] inverseJacobian(Apcomplex[] z) {
      final Apcomplex[][] a = new Apcomplex[n][2 * n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          a[i][j] = value(derivatives[i][j], z);
          if (a[i][j] == null) {
            return null;
          }
          a[i][n + j] = i == j ? Apcomplex.ONE : Apcomplex.ZERO;
        }
      }
      for (int k = 0; k < n; k++) {
        int pivot = k;
        for (int i = k + 1; i < n; i++) {
          if (h.abs(a[i][k]).compareTo(h.abs(a[pivot][k])) > 0) {
            pivot = i;
          }
        }
        if (log10Abs(a[pivot][k]) <= -digits) {
          return null;
        }
        final Apcomplex[] row = a[pivot];
        a[pivot] = a[k];
        a[k] = row;
        final Apcomplex divisor = row[k];
        for (int j = 0; j < 2 * n; j++) {
          row[j] = h.divide(row[j], divisor);
        }
        for (int i = 0; i < n; i++) {
          if (i != k) {
            final Apcomplex factor = a[i][k];
            for (int j = 0; j < 2 * n; j++) {
              a[i][j] = h.subtract(a[i][j], h.multiply(factor, row[j]));
            }
          }
        }
      }
      final Apcomplex[][] result = new Apcomplex[n][];
      for (int i = 0; i < n; i++) {
        result[i] = java.util.Arrays.copyOfRange(a[i], n, 2 * n);
      }
      return result;
    }

    private Apfloat powerOf10(double exponent) {
      final long floor = (long) Math.floor(exponent);
      return h.multiply(new Apfloat(Math.pow(10.0, exponent - floor), digits),
          new Apfloat("1e" + floor, digits)).real();
    }

    /** <code>-Infinity</code> for a zero. */
    private double log10Abs(Apcomplex z) {
      if (z.real().signum() == 0 && z.imag().signum() == 0) {
        return Double.NEGATIVE_INFINITY;
      }
      final Apfloat abs = h.abs(z);
      final long scale = abs.scale();
      return scale + Math.log10(h.multiply(abs, new Apfloat("1e" + -scale, digits)).doubleValue());
    }
  }
}
