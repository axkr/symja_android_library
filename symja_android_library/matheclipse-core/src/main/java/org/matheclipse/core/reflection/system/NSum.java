package org.matheclipse.core.reflection.system;

import java.util.function.Function;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.series.EulerProduct;
import org.matheclipse.core.numerics.series.dp.complex.DirectComplex;
import org.matheclipse.core.numerics.series.dp.complex.EnsembleComplex;
import org.matheclipse.core.numerics.series.dp.complex.SeriesAlgorithmComplex;
import org.matheclipse.core.numerics.series.dp.complex.SeriesAlgorithmComplex.SeriesSolutionComplex;
import org.matheclipse.core.numerics.utils.Sequences;
import org.matheclipse.core.numerics.series.PrecisionSum;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.core.eval.TimeLimits;
import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.matheclipse.core.numerics.series.IntegerSeriesSum;
import org.matheclipse.core.interfaces.IASTAppendable;

public class NSum extends Sum {

  public NSum() {}

  private static class LongDoubleFunction implements Function<Long, Double> {
    final IExpr unaryFunction;
    final IExpr variable;

    public LongDoubleFunction(final IExpr unaryFunction, final IExpr variable) {
      this.unaryFunction = unaryFunction;
      this.variable = variable;
    }

    @Override
    public Double apply(Long value) {
      return unaryFunction.evalfNaN(x -> x.equals(variable) ? F.ZZ(value) : F.NIL);
    }
  }

  private static class LongComplexFunction implements Function<Long, Complex> {
    final IExpr unaryFunction;
    final IExpr variable;

    public LongComplexFunction(final IExpr unaryFunction, final IExpr variable) {
      this.unaryFunction = unaryFunction;
      this.variable = variable;
    }

    @Override
    public Complex apply(Long value) {
      try {
        return unaryFunction.evalfc(x -> x.equals(variable) ? F.ZZ(value) : F.NIL);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return Complex.NaN;
      }
    }
  }

  @Override
  public IExpr evaluate(IAST ast, EvalEngine engine) {
    // the sums evaluate their terms with N(expr, digits), which sets the significant figures of
    // the output: 1/3.0 was printed with 26 digits after NSum(n^(-n), {n, 1, Infinity})
    final int significantFigures = engine.getSignificantFigures();
    try {
      // the iterator variables are local: k = 3; NSum(Exp(I*k/7.0), {k, 1, 20}) sums over k
      final IAST locals = iteratorVariables(ast);
      if (locals.argSize() > 0) {
        // the bounds too: k = 3; NSum(1/2^k, {k, 1, k}) has the bound k, which is no number
        return engine.evalBlock(() -> numericSum(ast, engine), locals);
      }
      return numericSum(ast, engine);
    } finally {
      engine.setSignificantFigures(significantFigures);
    }
  }

  /**
   * The variables <code>k</code> of the iterators <code>{k, ...}</code> of the held call which have
   * a value, without duplicates.
   */
  static IAST iteratorVariables(IAST ast) {
    IASTAppendable variables = F.ListAlloc();
    for (int i = 2; i < ast.size(); i++) {
      IExpr iterator = ast.get(i);
      if (iterator.isList() && iterator.argSize() >= 2 && iterator.first().isSymbol()) {
        ISymbol variable = (ISymbol) iterator.first();
        if (variable.hasAssignedSymbolValue() && !variables.contains(variable)) {
          variables.append(variable);
        }
      }
    }
    return variables;
  }

  /** The time budget of the symbolic evaluation of the summand. */
  private static final long SYMBOLIC_SUMMAND_MILLIS = 2000L;

  /** The options of every numerical sum or product. */
  private static final String[] NUMERICAL_SUM_OPTIONS = {"AccuracyGoal", "Compiled",
      "EvaluationMonitor", "Method", "PrecisionGoal", "VerifyConvergence", "WorkingPrecision"};

  /**
   * The name of an option: of its symbol, or the string which names it.
   *
   * @return <code>null</code> if <code>name</code> is no symbol or string
   */
  private static String optionName(IExpr name) {
    if (name.isSymbol()) {
      return ((ISymbol) name).getSymbolName();
    }
    return name.isString() ? name.toString() : null;
  }

  /** Test if <code>name</code> is the option <code>option</code>, as a symbol or a string. */
  static boolean isOption(IExpr name, ISymbol option) {
    return name == option || name.isStringIgnoreCase(option.getSymbolName());
  }

  /**
   * Test if the arguments of <code>ast</code> from <code>first</code> on are options of a numerical
   * sum or product: rules for an option of every numerical sum or for one of the
   * <code>names</code>. Else print a message for an unknown option.
   */
  static boolean isOptionSequence(IAST ast, int first, ISymbol head, String... names) {
    for (int i = first; i <= ast.argSize(); i++) {
      IExpr option = ast.get(i);
      if (!option.isRuleAST()) {
        return false;
      }
      final String name = optionName(option.first());
      boolean known = false;
      if (name != null) {
        for (String n : NUMERICAL_SUM_OPTIONS) {
          known |= n.equalsIgnoreCase(name);
        }
        for (String n : names) {
          known |= n.equalsIgnoreCase(name);
        }
      }
      if (!known) {
        // Unknown option `1` in `2`.
        Errors.printUnknownOption(head, option, ast, EvalEngine.get());
        return false;
      }
    }
    return true;
  }

  /**
   * The call with its iterators <code>ast.get(2), ..., ast.get(last)</code> as lists: an iterator
   * which is no list is evaluated once here and replaced by its value, a list stays as it is
   * written for the evaluation which uses it.
   *
   * @return {@link F#NIL} after a message if an iterator doesn't evaluate to a list
   */
  @org.matheclipse.core.annotation.AllowNIL
  static IAST listIterators(IAST ast, int last, ISymbol head, EvalEngine engine) {
    IASTMutable result = null;
    for (int i = 2; i <= last; i++) {
      if (ast.get(i).isList()) {
        IExpr normalized = fromOne(ast.get(i));
        if (normalized != ast.get(i)) {
          if (result == null) {
            result = ast.copy();
          }
          result.set(i, normalized);
        }
        continue;
      }
      final IExpr iterator = fromOne(engine.evaluate(ast.get(i)));
      if (!iterator.isList()) {
        if (iterator.isNumber()) {
          // Raw object `1` cannot be used as an iterator.
          return Errors.printMessage(head, "itraw", F.List(iterator));
        }
        // Non-list iterator `1` at position `2` does not evaluate to a real numeric value.
        return Errors.printMessage(head, "nliter", F.list(iterator, F.ZZ(i)));
      }
      if (result == null) {
        result = ast.copy();
      }
      result.set(i, iterator);
    }
    return result == null ? ast : result;
  }

  /**
   * The iterator <code>{i, max}</code> as <code>{i, 1, max}</code>; other iterators are returned
   * as they are.
   */
  static IExpr fromOne(IExpr iterator) {
    if (iterator.isList2() && iterator.first().isVariable()) {
      return F.list(iterator.first(), F.C1, iterator.second());
    }
    return iterator;
  }

  /** A limit of summation is a number, a numeric constant or an infinity. */
  static boolean isNumericLimit(IExpr limit) {
    return limit.isInfinity() || limit.isNegativeInfinity() || limit.isNumericFunction(true);
  }

  private IExpr numericSum(IAST ast, EvalEngine engine) {

    // NSum(f, {i, ...}, {j, ...}, ..., options)
    int iterators = 1;
    while (iterators + 1 < ast.size() && !ast.get(iterators + 1).isRuleAST()) {
      iterators++;
    }
    iterators--;
    if (iterators < 1) {
      return F.NIL;
    }
    final IAST checked = listIterators(ast, iterators + 1, S.NSum, engine);
    if (checked.isNIL() || !isOptionSequence(checked, iterators + 2, S.NSum, "NSumTerms",
        "NSumExtraTerms")) {
      return F.NIL;
    }
    ast = checked;
    IAST options = ast.subList(iterators + 2);
    long digits = ParserConfig.MACHINE_PRECISION;
    for (IExpr option : options) {
      if (isOption(option.first(), S.WorkingPrecision)) {
        int p = FindRoot.workingPrecision(engine.evaluate(option.second()));
        digits = p > 0 ? p : ParserConfig.MACHINE_PRECISION;
      }
    }
    if (iterators > 1) {
      IExpr lastIterator = engine.evaluate(ast.get(iterators + 1));
      if (lastIterator.isList1()) {
        // a count is an iterator of Sum, not of a numerical sum
        // Raw object `1` cannot be used as an iterator.
        return Errors.printMessage(S.NSum, "itraw", F.List(lastIterator.first()));
      }
      // the sum over the first iterator of the sums over the others
      IASTAppendable inner = F.ast(S.NSum);
      inner.append(ast.arg1());
      for (int i = 3; i < iterators + 2; i++) {
        inner.append(ast.get(i));
      }
      inner.appendArgs(options);
      IASTAppendable outer = F.ast(S.NSum);
      outer.append(inner);
      outer.append(ast.arg2());
      outer.appendArgs(options);
      IExpr result = engine.evaluate(outer);
      // without a value the call stays as it was written, not as the nested sums
      return result.isAST(S.NSum) && result.first().isAST(S.NSum) ? F.NIL : result;
    }
    // the summand is evaluated once with the index symbolic, and that is what is summed: with
    // f(n_) := If(EvenQ(n), 2, 1) the summand f(k) is already 1, as EvenQ(k) is False. A summand
    // which is Indeterminate for a symbolic index, like a function defined only for integers, is
    // summed as it was given. An inner numerical sum is evaluated only for each number of the outer
    // index: NSum(f(k)*f(j), {k, 1, 3}, {j, 1, 2}) evaluates f(k) with k = 1, 2, 3
    final IExpr heldSummand = ast.arg1();
    IExpr arg1 = heldSummand.isFree(S.NSum, true)
        ? TimeLimits.callOrNil(engine, () -> engine.evalQuiet(heldSummand),
            org.matheclipse.core.basic.MachineProfile.millis(SYMBOLIC_SUMMAND_MILLIS))
        : F.NIL;
    if (arg1.isNIL() || arg1.isIndeterminate()) {
      arg1 = heldSummand;
    }
    if (arg1.isAST() && arg1.isFree(S.NSum, true)) {
      arg1 = F.expand(arg1, false, false, false);
    }

    if (arg1.isPlus()) {
      IASTMutable sums = ((IAST) arg1).apply(S.Plus);
      for (int i = 1; i < sums.size(); i++) {
        sums.set(i, ast.setAtCopy(1, sums.get(i)));
      }
      return sums;
    }

    IExpr limitList = engine.evaluate(ast.arg2());
    if (limitList.isList1()) {
      // a count is an iterator of Sum, not of a numerical sum
      // Raw object `1` cannot be used as an iterator.
      return Errors.printMessage(S.NSum, "itraw", F.List(limitList.first()));
    }
    if (limitList.isList4()) {
      return steppedSum(ast, (IAST) limitList, engine);
    }
    if (limitList.isList3()) {
      IAST limits = (IAST) limitList;
      IExpr variable = limits.arg1();
      if (!variable.isVariable()) {
        // Raw object `1` cannot be used as an iterator.
        return Errors.printMessage(S.NSum, "itraw", F.List(variable));
      }
      IExpr lowerLimit = limits.arg2();
      IExpr upperLimit = limits.arg3();
      if (!isNumericLimit(lowerLimit)) {
        // Limit of summation `1` is not a number.
        return Errors.printMessage(S.NSum, "nslim", F.List(lowerLimit));
      }
      if (!isNumericLimit(upperLimit)) {
        // Limit of summation `1` is not a number.
        return Errors.printMessage(S.NSum, "nslim", F.List(upperLimit));
      }
      if (arg1.isZero()) {
        // all terms are zero, also of an infinite sum
        return digits > ParserConfig.MACHINE_PRECISION ? F.C0 : F.CD0;
      }
      long start = lowerLimit.toLongDefault();
      long end = upperLimit.toLongDefault();
      if (upperLimit.isInfinity() && F.isPresent(start) && variable.isSymbol()
          && vanishesAtIntegers(arg1, (ISymbol) variable, start, engine)) {
        // Sin(Pi*k): the terms are all zero, the numerical terms are only rounding residues
        return digits > ParserConfig.MACHINE_PRECISION ? F.C0 : F.CD0;
      }
      // a numerical sum of an infinite series: no search for a closed form, which may take long
      boolean preevaluateSymbolic = false;
      if (F.isPresent(start) && F.isPresent(end) && arg1.isFree(S.NSum, true)) {
        long range = end - start;
        preevaluateSymbolic = range <= 10000 && range >= -10000;
      }
      // an arithmetic function isn't smooth in the index: no extrapolation of the partial sums is
      // reliable, but its Dirichlet series may have a closed form. The summand is held: a function
      // g(k_) := MoebiusMu(k) shows the arithmetic function only when it is evaluated
      boolean arithmeticSummand = false;
      IExpr summand = arg1;
      if (upperLimit.isInfinity()) {
        if (hasArithmeticFunction(arg1)) {
          arithmeticSummand = true;
        } else {
          IExpr evaluated = engine.evalQuiet(arg1);
          if (hasArithmeticFunction(evaluated)) {
            arithmeticSummand = true;
            summand = evaluated;
          }
        }
      }
      if (arithmeticSummand) {
        preevaluateSymbolic = true;
      }
      if (preevaluateSymbolic) {
        IAST sum = F.Sum(summand, limits);
        IAST preevaledSum = engine.preevalForwardBackwardAST(sum, 1);

        IExpr temp = evaluateSum(preevaledSum, engine);
        if (temp.isPresent()) {
          if (temp.isNumericFunction(true) || (arithmeticSummand && temp.isFree(S.Sum, true))) {
            // Zeta'(s) of -Zeta'(s)/Zeta(s) isn't a numeric function, but has a value
            IExpr value = digits > ParserConfig.MACHINE_PRECISION ? engine.evalN(temp, digits)
                : engine.evalN(temp);
            if (value.isNumber() || temp.isNumericFunction(true)) {
              return value;
            }
          }
          if (!temp.isFree(S.Sum, true)) {
            temp = F.subst(temp, x -> x == S.Sum ? S.NSum : F.NIL);
          }
          return temp;
        }
      }

      if (arithmeticSummand) {
        // no closed form: any extrapolation would only give a wrong number. Terms bounded by a
        // geometrically decreasing majorant are added one by one
        IExpr summandValue = engine.evalQuiet(summand);
        if (variable.isSymbol() && F.isPresent(start)) {
          // a rational function of Prime(k): a sum of logarithms of zeta functions
          org.apfloat.Apfloat primeSum = EulerProduct.sum(summandValue, (ISymbol) variable,
              start, Math.max(digits, ParserConfig.MACHINE_PRECISION + 4), engine);
          if (primeSum != null) {
            return digits > ParserConfig.MACHINE_PRECISION ? F.num(primeSum)
                : F.num(primeSum.doubleValue());
          }
        }
        IExpr dominated = dominatedSum(summandValue, variable, lowerLimit, digits, engine);
        if (dominated.isPresent()) {
          return dominated;
        }
        // terms which are smooth between the ends of digit-length blocks
        return integerSeriesSum(summandValue, variable, lowerLimit, digits, engine);
      }
      if (variable.isSymbol() && upperLimit.isInfinity() && F.isPresent(start)
          && arg1.has(x -> x.isAST() && x.topHead().isSymbol() && !x.topHead().isBuiltInSymbol(),
              true)
          && IntegerSeriesSum.isIntegerOnly(arg1, (ISymbol) variable, start, engine)) {
        // a user function of the index which is only known at the integers (defined for integers,
        // or of Round(n)): no extrapolation of a smooth function. Built-in functions of an integer
        // index, like BesselJZero(0, k), aren't probed between the integers
        return integerSeriesSum(arg1, variable, lowerLimit, digits, engine);
      }
      if (variable.isSymbol() && upperLimit.isInfinity()) {
        IExpr closed = exponentialClosedForm(arg1, (ISymbol) variable, lowerLimit, digits, engine);
        if (closed.isPresent()) {
          return closed;
        }
        if (F.isPresent(start) && termsDontVanish(arg1, (ISymbol) variable, engine)) {
          // an extrapolation of the partial sums would give a finite number
          return F.CComplexInfinity;
        }
      }
      if (variable.isSymbol()) {
        IExpr precise = precisionSum(arg1, (ISymbol) variable, lowerLimit, upperLimit, digits,
            engine);
        if (precise.isPresent()) {
          return precise;
        }
      }
      if (F.isPresent(start) && F.isPresent(end)
          && (digits > ParserConfig.MACHINE_PRECISION || !arg1.isFree(S.NSum, true))) {
        // more digits than a machine number has, or inner numerical sums: term by term
        return finiteSumOfTerms(arg1, variable, start, end, digits, engine);
      }
      if (digits > ParserConfig.MACHINE_PRECISION || !arg1.isFree(S.NSum, true)) {
        // an extrapolation of the partial sums of inner numerical sums isn't reliable
        return F.NIL;
      }
      if (F.isPresent(start) && !(numericTerm(arg1, variable, start, engine)
          && numericTerm(arg1, variable, start + 1, engine))) {
        // the summand has no numeric value
        return F.NIL;
      }
      try {
        IExpr temp = nsum(arg1, variable, lowerLimit, upperLimit);
        if (temp.isPresent() && temp.isNumber()) {
          return temp;
        }
      } catch (RuntimeException rex) {
        // the extrapolation of the partial sums failed: no value
        Errors.rethrowsInterruptException(rex);
      }
    }
    return F.NIL;
  }

  /**
   * Whether a term with a trigonometric function of the index is exactly zero for every integer
   * index, like <code>Sin(Pi*k)/k</code>. The first terms are looked at: <code>Sin(Pi*k)/k</code>
   * has no term for <code>k == 0</code>.
   */
  private static boolean vanishesAtIntegers(IExpr summand, ISymbol k, long start,
      EvalEngine engine) {
    if (!summand.has(
        x -> (x.isAST(S.Sin, 2) || x.isAST(S.Cos, 2) || x.isAST(S.Tan, 2)) && !x.first().isFree(k),
        true)) {
      return false;
    }
    ISymbol j = F.Dummy("j");
    IExpr refined = engine.evalQuiet(
        F.Refine(F.subst(summand, x -> x.equals(k) ? j : F.NIL), F.Element(j, S.Integers)));
    if (!refined.isZero()) {
      return false;
    }
    for (long n = start; n < start + 10; n++) {
      final IExpr index = F.ZZ(n);
      if (!engine.evalQuiet(F.subst(summand, x -> x.equals(k) ? index : F.NIL)).isZero()) {
        return false;
      }
    }
    return true;
  }

  /** The time budget of {@link #exponentialClosedForm}. */
  private static final long CLOSED_FORM_MILLIS = 3000L;

  /**
   * The value of an infinite sum whose summand has a power with the index in its exponent,
   * <code>E^(-k/10^5)</code> or <code>k*0.999^k</code>, from the closed form of the exact sum. Such a
   * series converges like a geometric one with a ratio next to 1: its partial sums go on growing
   * far beyond the terms which an extrapolation looks at.
   *
   * @return <code>ComplexInfinity</code> if the exact sum is infinite, {@link F#NIL} if the
   *         summand has no such power or the sum no closed form in time
   */
  private static IExpr exponentialClosedForm(IExpr summand, ISymbol k, IExpr lowerLimit,
      long digits, EvalEngine engine) {
    if (!lowerLimit.isInteger() || !summand.isFree(S.NSum, true)
        || summand.isFree(x -> x.isPower() && !x.exponent().isFree(k) && x.base().isFree(k),
            true)) {
      // an inner numerical sum has no closed form, and its bound k is no number
      return F.NIL;
    }
    final IExpr exact =
        org.matheclipse.core.expression.AbstractFractionSym.rationalize(summand, false)
            .orElse(summand);
    IExpr closed = TimeLimits.evaluateOrNil(F.Sum(exact, F.List(k, lowerLimit, F.CInfinity)),
        org.matheclipse.core.basic.MachineProfile.millis(CLOSED_FORM_MILLIS));
    if (closed.isNIL() || !closed.isFreeAST(S.Sum)) {
      return F.NIL;
    }
    if (closed.isDirectedInfinity()) {
      // the exact sum diverges
      return F.CComplexInfinity;
    }
    if (!closed.isNumericFunction(true)) {
      return F.NIL;
    }
    // a closed form like 1/(E^(1/10^5)-1) cancels digits: evaluated with more of them
    final long working = Math.max(digits, ParserConfig.MACHINE_PRECISION) + 20;
    IExpr value = engine.evalN(closed, working);
    if (!value.isNumber()) {
      return F.NIL;
    }
    if (digits > ParserConfig.MACHINE_PRECISION) {
      return engine.evalN(value, digits);
    }
    // the machine number of the value with more digits
    return value.isReal() ? F.num(value.evalf()) : F.complexNum(value.evalfc());
  }

  /** The time budget of {@link #termsDontVanish}. */
  private static final long TERM_LIMIT_MILLIS = 2000L;

  /**
   * Whether the terms of the series don't tend to 0: the limit of the summand at infinity is a
   * number other than 0 or an infinity. A limit which doesn't exist comes back as
   * <code>Indeterminate</code> also for terms which tend to 0, like <code>(-1)^k/k</code>, and
   * decides nothing.
   */
  private static boolean termsDontVanish(IExpr summand, ISymbol k, EvalEngine engine) {
    if (!summand.isFree(S.NSum, true)) {
      return false;
    }
    IExpr limit = TimeLimits.evaluateOrNil(F.Limit(summand, F.Rule(k, F.CInfinity)),
        org.matheclipse.core.basic.MachineProfile.millis(TERM_LIMIT_MILLIS));
    if (limit.isNIL()) {
      return false;
    }
    if (limit.isDirectedInfinity()) {
      return !limit.isIndeterminate();
    }
    if (!limit.isNumericFunction(true)) {
      return false;
    }
    IExpr value = engine.evalN(limit);
    return value.isNumber() && !value.isZero();
  }

  /** The most terms which {@link #finiteSumOfTerms} adds one by one. */
  private static final long MAX_PRECISE_TERMS = 1000000L;

  /**
   * The terms from <code>start</code> to <code>end</code> added one by one: with
   * <code>digits</code> digits and ten guard digits, or as machine numbers.
   *
   * @return {@link F#NIL} if there are too many terms or a term has no numeric value
   */
  private static IExpr finiteSumOfTerms(IExpr function, IExpr variable, long start, long end,
      long digits, EvalEngine engine) {
    final boolean machine = digits <= ParserConfig.MACHINE_PRECISION;
    if (end < start) {
      return machine ? F.CD0 : F.C0;
    }
    if (end - start >= MAX_PRECISE_TERMS) {
      return F.NIL;
    }
    final long working = digits + 10;
    Apcomplex sum = Apcomplex.ZERO;
    IExpr machineSum = F.CD0;
    for (long k = start; k <= end; k++) {
      final IExpr index = F.ZZ(k);
      IExpr term = F.subst(function, x -> x.equals(variable) ? index : F.NIL);
      term = machine ? engine.evalN(term) : engine.evalN(term, working);
      if (!(term instanceof INumber)) {
        return F.NIL;
      }
      if (machine) {
        machineSum = machineSum.plus(term);
      } else {
        sum = sum.add(((INumber) term).apcomplexValue());
      }
      engine.checkTimeLimit();
    }
    return machine ? machineSum : toNumber(sum, digits);
  }

  /**
   * <code>NSum(f, {k, a, b, d})</code> as the sum over <code>j = 0, 1, ...</code> of
   * <code>f</code> at <code>k = a + d*j</code>, up to <code>Floor((b - a)/d)</code>.
   *
   * @return {@link F#NIL} if the step is no positive real number
   */
  private static IExpr steppedSum(IAST ast, IAST limits, EvalEngine engine) {
    IExpr variable = limits.arg1();
    IExpr step = limits.arg4();
    if (!variable.isVariable()) {
      // Raw object `1` cannot be used as an iterator.
      return Errors.printMessage(S.NSum, "itraw", F.List(variable));
    }
    if (!step.isRealResult() || !step.isPositiveResult()) {
      // a numerical sum runs upwards: no step of 0 or downwards
      return F.NIL;
    }
    IExpr last = engine.evaluate(F.Floor(F.Divide(F.Subtract(limits.arg3(), limits.arg2()), step)));
    if (last.isNegativeResult() || last.isNegativeInfinity()) {
      // no term
      return F.CD0;
    }
    if (!last.isInteger() && !last.isInfinity()) {
      return F.NIL;
    }
    ISymbol j = F.Dummy("j");
    IExpr term = F.subst(ast.arg1(), variable, F.Plus(limits.arg2(), F.Times(step, j)));
    IASTMutable unstepped = ast.setAtCopy(1, term);
    unstepped.set(2, F.List(j, F.C0, last));
    IExpr result = engine.evaluate(unstepped);
    return result.isFree(j) ? result : F.NIL;
  }

  /**
   * The sum of terms with arithmetic functions of the index, added one by one while a majorant
   * which decreases geometrically isn't negligible, see {@link PrecisionSum#sumDominated}.
   *
   * @return {@link F#NIL} if there is no such majorant
   */
  private static IExpr dominatedSum(IExpr function, IExpr variable, IExpr lowerLimit, long digits,
      EvalEngine engine) {
    long start = lowerLimit.toLongDefault();
    if (!variable.isSymbol() || F.isNotPresent(start)) {
      return F.NIL;
    }
    IExpr majorant = majorant(function, (ISymbol) variable);
    if (majorant.isNIL()) {
      return F.NIL;
    }
    Apcomplex value = PrecisionSum.sumDominated(function, F.Abs(majorant), (ISymbol) variable,
        start, digits, engine);
    if (value == null) {
      return F.NIL;
    }
    return toNumber(value, digits);
  }

  /**
   * The sum of terms which are only known at the integers, see {@link IntegerSeriesSum}.
   *
   * @return {@link F#NIL} if the series is none of the kinds summed there
   */
  private static IExpr integerSeriesSum(IExpr function, IExpr variable, IExpr lowerLimit,
      long digits, EvalEngine engine) {
    long start = lowerLimit.toLongDefault();
    if (!variable.isSymbol() || F.isNotPresent(start)) {
      return F.NIL;
    }
    Apfloat value =
        IntegerSeriesSum.sum(function, (ISymbol) variable, start, digits, engine);
    if (value == null) {
      return F.NIL;
    }
    return toNumber(new Apcomplex(value), digits);
  }

  /**
   * <code>function</code> with each arithmetic function of the index <code>k</code> replaced by an
   * upper bound of its size: <code>k^(Max(0,Re(a))+1)</code> for <code>DivisorSigma(a, k)</code>,
   * <code>k</code> for <code>EulerPhi(k)</code>, <code>1</code> for <code>MoebiusMu</code> and
   * <code>LiouvilleLambda</code>, <code>2*Log(k)+1</code> for <code>MangoldtLambda</code>,
   * <code>PrimeNu</code> and <code>PrimeOmega</code>.
   *
   * @return {@link F#NIL} if an arithmetic function is not a factor or a positive integer power of
   *         one, where a bound of it is no bound of the term
   */
  static IExpr majorant(IExpr function, ISymbol k) {
    IAST factors = function.isTimes() ? (IAST) function : F.Times(function);
    IASTAppendable result = F.TimesAlloc(factors.argSize());
    for (IExpr factor : factors) {
      IExpr base = factor;
      IExpr exponent = F.C1;
      if (factor.isPower() && factor.exponent().isInteger() && factor.exponent().isPositive()) {
        base = factor.base();
        exponent = factor.exponent();
      }
      // the size of Abs(f) is the size of f
      IExpr bound = arithmeticBound(base.isAST(S.Abs, 2) ? base.first() : base, k);
      if (bound.isPresent()) {
        result.append(F.Power(bound, exponent));
      } else if (hasArithmeticFunction(factor)) {
        return F.NIL;
      } else {
        result.append(factor);
      }
    }
    return result.oneIdentity1();
  }

  /** An upper bound of the size of an arithmetic function of <code>k</code>, else NIL. */
  private static IExpr arithmeticBound(IExpr f, ISymbol k) {
    if (!f.isAST()) {
      return F.NIL;
    }
    if (f.isAST(S.Boole, 2) || f.isAST(S.FractionalPart, 2)) {
      return F.C1;
    }
    if (f.isAST(S.Mod, 3) && f.second().isNumber()) {
      return F.Abs(f.second());
    }
    if ((f.isAST(S.Floor, 2) || f.isAST(S.Ceiling, 2) || f.isAST(S.Round, 2)
        || f.isAST(S.IntegerPart, 2)) && f.first().isPolynomial(k)) {
      return F.Plus(F.Abs(f.first()), F.C1);
    }
    if (!f.last().equals(k)) {
      return F.NIL;
    }
    if (f.isAST(S.PrimePi, 2)) {
      return k;
    }
    if (f.isAST(S.Prime, 2)) {
      // p(k) < k^2 + 2
      return F.Plus(F.Sqr(k), F.C2);
    }
    if (f.isAST(S.DivisorSigma, 3) && f.first().isNumber()) {
      return F.Power(k, F.Plus(F.Max(F.C0, F.Re(f.first())), F.C1));
    }
    if (f.isAST(S.EulerPhi, 2)) {
      return k;
    }
    if (f.isAST(S.MoebiusMu, 2) || f.isAST(S.LiouvilleLambda, 2)) {
      return F.C1;
    }
    if (f.isAST(S.MangoldtLambda, 2) || f.isAST(S.PrimeNu, 2) || f.isAST(S.PrimeOmega, 2)) {
      return F.Plus(F.Times(F.C2, F.Log(k)), F.C1);
    }
    return F.NIL;
  }

  /** The value of a sum as a machine number, or as a number of <code>digits</code> digits. */
  private static IExpr toNumber(Apcomplex value, long digits) {
    if (digits <= ParserConfig.MACHINE_PRECISION) {
      if (value.imag().signum() == 0) {
        return F.num(value.real().doubleValue());
      }
      return F.complexNum(value.real().doubleValue(), value.imag().doubleValue());
    }
    if (value.imag().signum() == 0) {
      return F.num(value.real().precision(digits));
    }
    return F.complexNum(value.precision(digits));
  }

  /**
   * The functions of an integer index which follow no smooth law: the arithmetic functions of
   * number theory and the integer and digit functions. {@link #arithmeticBound} knows the size of
   * most of them.
   */
  private static final java.util.Set<IExpr> ARITHMETIC_HEADS =
      java.util.Set.of(S.DivisorSigma, S.EulerPhi, S.MoebiusMu, S.LiouvilleLambda,
          S.MangoldtLambda, S.PrimeNu, S.PrimeOmega, S.PrimePi, S.Prime, S.PrimeQ, S.Mod,
          S.Floor, S.Ceiling, S.Round, S.IntegerPart, S.FractionalPart, S.DigitCount,
          S.IntegerExponent, S.BitLength, S.IntegerLength);

  /** Test if <code>expr</code> contains a function of the index which isn't smooth. */
  static boolean hasArithmeticFunction(IExpr expr) {
    return expr.has(x -> x.isAST() && ARITHMETIC_HEADS.contains(x.head()), true);
  }

  /** Test if the term with index <code>n</code> has a numeric value. */
  private static boolean numericTerm(IExpr function, IExpr variable, long n, EvalEngine engine) {
    return engine.evalN(F.subst(function, x -> x.equals(variable) ? F.ZZ(n) : F.NIL)).isNumber();
  }

  /**
   * The sum of an infinite series with <code>digits</code> digits, see {@link PrecisionSum}: from
   * <code>-Infinity</code> it is the sum of the two halves.
   *
   * @return {@link F#NIL} if the series isn't summed there
   */
  private static IExpr precisionSum(IExpr function, ISymbol variable, IExpr lowerLimit,
      IExpr upperLimit, long digits, EvalEngine engine) {
    if (!upperLimit.isInfinity()) {
      return F.NIL;
    }
    Apcomplex value;
    if (lowerLimit.isNegativeInfinity()) {
      Apcomplex right = PrecisionSum.sum(function, variable, 0L, digits, engine);
      if (right == null) {
        return F.NIL;
      }
      IExpr mirrored = F.subst(function, x -> x.equals(variable) ? F.Negate(variable) : F.NIL);
      Apcomplex left = PrecisionSum.sum(mirrored, variable, 1L, digits, engine);
      if (left == null) {
        return F.NIL;
      }
      value = right.add(left);
    } else {
      long start = lowerLimit.toLongDefault();
      if (F.isNotPresent(start)) {
        return F.NIL;
      }
      value = PrecisionSum.sum(function, variable, start, digits, engine);
      if (value == null) {
        return F.NIL;
      }
    }
    return toNumber(value, digits);
  }

  /**
   * Evaluate the sum of a function numerically with respect to a variable from a lower limit to an
   * upper limit.
   * 
   * @param function the function to sum
   * @param variable the variable with respect to which the sum is taken
   * @param lowerLimit the lower limit of the sum
   * @param upperLimit the upper limit of the sum
   * @return
   */
  public static IExpr nsum(IExpr function, IExpr variable, IExpr lowerLimit, IExpr upperLimit) {
    IExpr temp = sumMinusInfinityToInfinity(function, variable, lowerLimit, upperLimit);
    if (temp.isPresent()) {
      return temp;
    }
    return sumStartToInfinity(function, variable, lowerLimit, upperLimit);
  }

  /**
   * Evaluate the sum of a function numerically with respect to a variable from minus infinity to
   * plus infinity.
   * 
   * @param function the function to sum
   * @param variable the variable with respect to which the sum is taken
   * @param lowerLimit the lower limit of the sum, which must be minus infinity
   * @param upperLimit the upper limit of the sum, which must be plus infinity
   * @return {@link F#NIL} if the sum cannot be evaluated or the limits are not infinities,
   *         otherwise the result of the sum.
   */
  private static IExpr sumMinusInfinityToInfinity(IExpr function, IExpr variable, IExpr lowerLimit,
      IExpr upperLimit) {
    // transform sym -> -sym and swap the upper_limit = F.CInfinity
    // and lower_limit = - upper_limit
    if (lowerLimit.isNegativeInfinity()) {
      if (upperLimit.isInfinity()) {
        lowerLimit = F.C0;
        IExpr sum1 = sumStartToInfinity(function, variable, lowerLimit, upperLimit);
        final IExpr variableNegate = EvalEngine.get().evaluate(F.Negate(variable));
        function = F.subst(function, x -> (x.equals(variable) ? variableNegate : F.NIL));
        lowerLimit = F.C1;
        upperLimit = F.CInfinity;
        IExpr sum2 = sumStartToInfinity(function, variable, lowerLimit, upperLimit);

        return F.Plus(sum1, sum2);
      }

      function = F.subst(function, x -> (x.equals(variable) ? variable.negate() : F.NIL));
      lowerLimit = upperLimit.negate();
      upperLimit = F.CInfinity;
      IExpr sum3 = sumStartToInfinity(function, variable, lowerLimit, upperLimit);
      return sum3;
    }
    return F.NIL;
  }

  /**
   * The sum without an imaginary part far below the accuracy of the series algorithms, which the
   * complex arithmetic leaves on a sum of real terms.
   */
  private static Complex chopImaginary(Complex sum) {
    if (sum.getImaginary() != 0.0
        && Math.abs(sum.getImaginary()) <= 1.0e-12 * Math.abs(sum.getReal())) {
      return new Complex(sum.getReal());
    }
    return sum;
  }

  private static IExpr sumStartToInfinity(IExpr function, IExpr variable, IExpr lowerLimit,
      IExpr upperLimit) {
    if (upperLimit.isInfinity()) {
      long start = lowerLimit.toLongDefault();
      if (F.isPresent(start)) {
        // if (Summations.isConvergent(ast)) {

        LongComplexFunction longComplexFunction = new LongComplexFunction(function, variable);
        Iterable<Complex> seq = Sequences.toIterable(longComplexFunction, start);
        SeriesAlgorithmComplex alg = new EnsembleComplex(1e-8, 1000, 5);
        SeriesSolutionComplex limit = alg.limit(seq, true);
        return F.inexactNum(chopImaginary(limit.limit));

        // LongDoubleFunction longDoubleFunction = new LongDoubleFunction(function, variable);
        //
        // Iterable<Double> seq = Sequences.toIterable(longDoubleFunction, start);
        // SeriesAlgorithm alg = new Ensemble(1e-8, 1000, 5);
        // SeriesSolution limit = alg.limit(seq, true);
        // return F.num(limit.limit);
      }
    } else {
      long start = lowerLimit.toLongDefault();
      long end = upperLimit.toLongDefault() + 1;
      if (F.isPresent(start) && F.isPresent(end) && start < end) {


        long range = end + 1 - start;
        if (range < Integer.MAX_VALUE) {
          LongComplexFunction longComplexFunction = new LongComplexFunction(function, variable);
          Iterable<Complex> seq = Sequences.toIterable(longComplexFunction, start, end);
          SeriesAlgorithmComplex alg = new DirectComplex(1e-8, (int) range, (int) range);
          SeriesSolutionComplex limit = alg.limit(seq, true);
          Complex result = limit.limit;
          if (result.isNaN()) {
            alg = new EnsembleComplex(1e-8, 1000, 5);
            limit = alg.limit(seq, true);
            return F.inexactNum(chopImaginary(limit.limit));
          }
          return F.inexactNum(chopImaginary(result));
          // Complex result = Complex.ZERO;
          // for (final Complex e : seq) {
          // result = result.add(e);
          // }
          // return F.complexNum(result);

          // LongDoubleFunction longDoubleFunction = new LongDoubleFunction(function, variable);
          // Iterable<Double> seq = Sequences.toIterable(longDoubleFunction, start, end);
          // double result = 0.0;
          // for (final double e : seq) {
          // result += e;
          // }
          // return F.num(result);
        } else {
          LongComplexFunction longComplexFunction = new LongComplexFunction(function, variable);
          Iterable<Complex> seq = Sequences.toIterable(longComplexFunction, start, end);
          SeriesAlgorithmComplex alg = new EnsembleComplex(1e-8, 1000, 5);
          SeriesSolutionComplex limit = alg.limit(seq, true);
          return F.inexactNum(limit.limit);

          // LongDoubleFunction longDoubleFunction = new LongDoubleFunction(function, variable);
          // Iterable<Double> seq = Sequences.toIterable(longDoubleFunction, start, end);
          // SeriesAlgorithm alg = new Ensemble(1e-8, 1000, 5);
          // SeriesSolution limit = alg.limit(seq, true);
          // return F.num(limit.limit);
        }
      }
    }
    return F.NIL;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  /** Evaluate built-in rules and define Attributes for a function. */
  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.HOLDALL);
  }
}
