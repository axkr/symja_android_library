package org.matheclipse.core.reflection.system;

import java.util.function.LongFunction;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.matheclipse.core.interfaces.INumber;
import org.apfloat.ApfloatMath;
import org.apfloat.Apfloat;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apcomplex;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.builtin.NumberSequenceFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.SignificanceArithmetic;
import org.matheclipse.core.eval.PrecisionLoss;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.BigIntegerLimitExceeded;
import org.matheclipse.core.eval.exception.IterationLimitExceeded;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.expression.ApcomplexNum;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.B1;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.RulesData;
import org.matheclipse.external.apfloat.ApfloatAccuracy;
import org.matheclipse.external.apfloat.ApfloatNumbers;
import org.matheclipse.parser.client.ParserConfig;


/**
 *
 *
 * <pre>
 * N(expr)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * gives the numerical value of <code>expr</code>.<br>
 *
 * </blockquote>
 *
 * <pre>
 * N(expr, precision)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * evaluates <code>expr</code> numerically with a precision of <code>prec</code> digits.<br>
 *
 * </blockquote>
 *
 * <p>
 * <strong>Note</strong>: the upper case identifier <code>N</code> is different from the lower case
 * identifier <code>n</code>.
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * &gt;&gt; N(Pi)
 * 3.141592653589793
 *
 * &gt;&gt; N(Pi, 50)
 * 3.1415926535897932384626433832795028841971693993751
 *
 * &gt;&gt; N(1/7)
 * 0.14285714285714285
 *
 * &gt;&gt; N(1/7, 5)
 * 1.4285714285714285714e-1
 * </pre>
 */
public final class N extends AbstractCoreFunctionEvaluator {

  public N() {}

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (ast.isAST2() && ast.arg2().isInfinity()) {
      // no number of digits is asked for
      return arg1;
    }
    if (RulesData.isUpRulesDefined() && !arg1.isListOrAssociation() && !arg1.isRuleAST()) {
      // an N-value of the argument; a rule sees the precision as a machine real
      IAST call = nValueCall(ast);
      if (call.isPresent()) {
        IExpr nValue = engine.evalUpRules(call);
        if (nValue.isPresent()) {
          // the value of an N-value is numericized with the same precision: N(f(1)) = {1, 2}
          // gives {1., 2.}
          return numericEval(ast.setAtCopy(1, nValue), engine);
        }
      }
    }
    final IExpr[] exact = new IExpr[] {F.NIL};
    IExpr result = numericEval(ast, exact, engine);
    if (result.isSequence() && !arg1.isSequence()) {
      // the argument stands for several ones: N(x) for x = Sequence(1, 2) is N(1, 2). The result
      // is the exact value, see evalN1() and evalN2(); the argument isn't evaluated once more
      return ast.setAtCopy(1, result);
    }
    if (result.isPresent() && exact[0].isPresent()
        && !result.isFree(N::isNumericalSumHead, true)) {
      // the definite sums, products and integrals which stayed unevaluated are numerical ones
      IExpr numerical = numericalSums(ast, exact[0], result, engine);
      if (numerical.isPresent()) {
        return numerical;
      }
    }
    if (ast.isAST2() && ast.arg2() != S.MachinePrecision) {
      // with a precision of its own a value below the range stays Underflow()
      return result;
    }
    return underflowAsZero(result, engine);
  }

  /**
   * The machine value of <code>Underflow()</code> is <code>0.0</code>: a numeric evaluation inside
   * another one, of a power with numeric arguments, keeps the object, only <code>N</code> with
   * machine precision replaces it.
   */
  private static IExpr underflowAsZero(IExpr result, EvalEngine engine) {
    if (result.isNIL() || result.isFree(x -> x.isUnderflow(), true)) {
      return result;
    }
    return engine.evaluate(result.replaceAll(x -> x.isUnderflow() ? F.CD0 : F.NIL));
  }

  /** Test if <code>x</code> is a head of a sum, product or integral. */
  private static boolean isNumericalSumHead(IExpr x) {
    return x == S.Sum || x == S.Product || x == S.Integrate || x == S.ContinuedFractionK;
  }

  /**
   * Test if <code>x</code> is <code>Sum(f, {k, a, b}, ...)</code> or <code>Product(...)</code> with
   * numeric limits, an infinite <code>ContinuedFractionK</code>, or <code>Integrate(...)</code> with numeric limits and an integrand which is a
   * numeric function of the integration variables.
   */
  static boolean isDefiniteSum(IExpr x) {
    if (NumberSequenceFunctions.isInfiniteContinuedFraction(x)) {
      return true;
    }
    if (!(x.isAST(S.Sum) || x.isAST(S.Product) || x.isAST(S.Integrate)) || x.argSize() < 2) {
      return false;
    }
    IAST sum = (IAST) x;
    java.util.Set<IExpr> variables = new java.util.HashSet<>();
    for (int i = 2; i < sum.size(); i++) {
      IExpr iterator = sum.get(i);
      if (!iterator.isList3() || !iterator.first().isSymbol()) {
        return false;
      }
      IExpr lower = iterator.second();
      IExpr upper = iterator.last();
      if (!(lower.isNumericFunction(true) || lower.isNegativeInfinity())
          || !(upper.isNumericFunction(true) || upper.isInfinity())) {
        return false;
      }
      variables.add(iterator.first());
    }
    if (!sum.isAST(S.Integrate)) {
      return true;
    }
    return sum.arg1().isFree(y -> y.isSymbol() && !variables.contains(y)
        && !((org.matheclipse.core.interfaces.ISymbol) y).isConstantAttribute()
        && !y.isBuiltInSymbol(), true);
  }

  /**
   * The precision of the inexact number with the fewest digits in <code>expr</code>,
   * <code>Infinity</code> for an exact expression.
   */
  private static double lowestPrecision(IExpr expr) {
    final double[] lowest = new double[] {Double.POSITIVE_INFINITY};
    expr.isFree(x -> {
      if (x.isInexactNumber()) {
        final double digits = x instanceof ApfloatNum ? ((ApfloatNum) x).precision10()
            : x instanceof ApcomplexNum ? ((ApcomplexNum) x).precision10()
                : ParserConfig.MACHINE_PRECISION;
        lowest[0] = Math.min(lowest[0], digits);
      }
      return false;
    }, true);
    return lowest[0];
  }

  /**
   * The value of <code>N(expr)</code> with the definite sums, products and integrals which have no
   * closed form replaced by <code>NSum, NProduct, NIntegrate</code>, with the working precision of
   * <code>N(expr, p)</code>, but not more digits than the numbers in them have. A numerical sum or
   * product without a value stays as it is.
   *
   * @param exactValue the value of <code>expr</code> before its numbers became numeric; the
   *        argument of <code>ast</code> isn't evaluated once more
   * @param numericResult the numeric value of <code>exactValue</code>
   * @return {@link F#NIL} if the result isn't numeric or a numerical sum or product
   */
  private IExpr numericalSums(final IAST ast, final IExpr exactValue, final IExpr numericResult,
      EvalEngine engine) {
    // the numbers of the numeric value are inexact, but the numerical sum or product starts from the
    // exact summand: the coefficients of a rational function of the primes, the zeros of its terms
    final IExpr source = !exactValue.isFree(N::isDefiniteSum, true) ? exactValue : numericResult;
    if (source.isFree(N::isDefiniteSum, true)) {
      return F.NIL;
    }
    IExpr spec = ast.isAST2() ? engine.evaluate(ast.arg2()) : F.ZZ(ParserConfig.MACHINE_PRECISION);
    if (spec.isList() && spec.argSize() == 2) {
      // N(expr, {precision, accuracy})
      spec = spec.first();
    }
    final IExpr precision = spec;
    final boolean machine = !ast.isAST2() || !precision.isReal()
        || precision.evalf() <= ParserConfig.MACHINE_PRECISION;
    IExpr replaced = source.replaceAll(x -> {
      if (!isDefiniteSum(x)) {
        return F.NIL;
      }
      IAST sum = (IAST) x;
      if (sum.isAST(S.ContinuedFractionK)) {
        final double digits = Math.min(lowestPrecision(sum), precision.evalf());
        return NumberSequenceFunctions.numericContinuedFraction(sum,
            machine ? ParserConfig.MACHINE_PRECISION : (long) digits, engine);
      }
      IASTAppendable numerical = F.ast(sum.isAST(S.Sum) ? S.NSum
          : sum.isAST(S.Product) ? S.NProduct : S.NIntegrate, sum.size() + 1);
      numerical.appendArgs(sum);
      if (!machine) {
        final double digits = lowestPrecision(sum);
        if (digits >= precision.evalf()) {
          numerical.append(F.Rule(S.WorkingPrecision, precision));
        } else if (digits > ParserConfig.MACHINE_PRECISION) {
          numerical.append(F.Rule(S.WorkingPrecision, F.ZZ((long) digits)));
        }
      }
      return numerical;
    });
    if (replaced.isNIL()) {
      return F.NIL;
    }
    IExpr result = engine.evaluate(ast.setAtCopy(1, replaced));
    if (result.isFree(x -> x == S.NSum || x == S.NProduct || x == S.NIntegrate, true)
        && (result.isNumber() || result.isList() && ((IAST) result).forAll(IExpr::isNumber))) {
      return result;
    }
    if (result.isFree(x -> x == S.NIntegrate || x == S.Integrate, true)) {
      // NSum(f(k), {k, 1, Infinity}) of a symbolic summand
      return result;
    }
    return F.NIL;
  }

  /**
   * Replace the exact numbers and the constants of <code>expr</code> by their numeric values
   * without evaluating anything else. The arguments which the <code>NHold...</code> attributes of
   * their head protect are skipped, as in <code>Slot(1)</code> or the indices of <code>Part</code>.
   *
   * @param expr a held expression
   * @param numeric the numeric value of a number or constant
   */
  private static IExpr heldNumbers(IExpr expr, UnaryOperator<IExpr> numeric) {
    return heldNumbers(expr,
        x -> x.isNumber() ? !x.isInexactNumber() : x.isConstantAttribute(), numeric);
  }

  /** An exact number which isn't the imaginary unit, a constant, or a power of such ones. */
  private static boolean isHeldNumber(IExpr x) {
    if (x.isNumber()) {
      return !x.isInexactNumber() && !x.isImaginaryUnit();
    }
    if (x.isPower()) {
      return x.isNumericFunction(true) && x.isFree(y -> y.isInexactNumber() || y == S.I, true);
    }
    return x.isConstantAttribute() && x != S.I;
  }

  private static IExpr heldNumbers(IExpr expr, Predicate<IExpr> test,
      UnaryOperator<IExpr> numeric) {
    if (test.test(expr)) {
      return numeric.apply(expr);
    }
    if (expr.isAssociation()) {
      // the values, the keys stay
      return ((IAST) expr).map(x -> heldNumbers(x, test, numeric), 1);
    }
    if (!expr.isAST()) {
      return expr;
    }
    final IAST ast = (IAST) expr;
    final int attributes =
        ast.head().isSymbol() ? ((ISymbol) ast.head()).getAttributes() : ISymbol.NOATTRIBUTE;
    if (Attribute.NHOLDALL.isSetIn(attributes)) {
      return expr;
    }
    final IASTMutable result = ast.copy();
    // an integer exponent stays exact, as in the numeric value of an expression
    final int size = ast.isPower() && ast.exponent().isInteger() ? 2 : ast.size();
    for (int i = 1; i < size; i++) {
      if (!Attribute.NHOLDFIRST.isAnySetIn(attributes) && i == 1
          || !Attribute.NHOLDREST.isAnySetIn(attributes) && i > 1) {
        result.set(i, heldNumbers(ast.get(i), test, numeric));
      }
    }
    return result;
  }

  /**
   * The value of <code>N(x)</code> with machine numbers: also a number with a precision of its own
   * becomes one, whether it has more or fewer digits, <code>N(N(1/3, 30))</code> and
   * <code>N(N(1/3, 5))</code> are <code>0.3333333333333333</code>. The <code>N(x)</code> which a
   * built-in function creates for its own calculation keeps the digits, see {@link B1.N}.
   */
  private static IExpr machineNumbers(IAST ast, IExpr result, EvalEngine engine) {
    if (ast instanceof B1.N || result.isFree(N::hasOwnPrecision, true)) {
      return result;
    }
    return heldNumbers(result, N::hasOwnPrecision, x -> {
      if (x instanceof ApfloatNum) {
        return machineNumber((ApfloatNum) x, engine);
      }
      final Apcomplex z = ((ApcomplexNum) x).apcomplexValue();
      final INum re = ApfloatNum.machineOrPromoted(z.real());
      final INum im = ApfloatNum.machineOrPromoted(z.imag());
      if (re instanceof ApfloatNum || im instanceof ApfloatNum) {
        return ((ApcomplexNum) x).precision10() < ParserConfig.MACHINE_PRECISION_DOUBLE ? x
            : ApcomplexNum.valueOf(new Apcomplex(re.apfloatValue(), im.apfloatValue())
                .precision(ParserConfig.MACHINE_PRECISION));
      }
      return F.complexNum(re.doubleValue(), im.doubleValue());
    });
  }

  /**
   * The machine number of <code>x</code>: above the range of the machine numbers a number with
   * their precision, or with the lower one of <code>x</code>, below it <code>0.0</code>.
   */
  private static IExpr machineNumber(ApfloatNum x, EvalEngine engine) {
    final INum machine = ApfloatNum.machineOrPromoted(x.apfloatValue());
    if (!(machine instanceof ApfloatNum)) {
      return machine;
    }
    if (x.apfloatValue().scale() < 0) {
      engine.machineUnderflow().report(x, true);
      return F.CD0;
    }
    return x.precision10() < ParserConfig.MACHINE_PRECISION_DOUBLE ? x : machine;
  }

  /** Test if <code>x</code> is a number with a precision or accuracy of its own. */
  private static boolean hasOwnPrecision(IExpr x) {
    return x instanceof ApfloatNum && ((ApfloatNum) x).isSignificanceTracked()
        || x instanceof ApcomplexNum && ((ApcomplexNum) x).isSignificanceTracked();
  }

  /**
   * The call an N-value of <code>N(x, precision)</code> is looked up with: <code>N(x)</code> for
   * machine precision, <code>N(x, p.)</code> for a precision <code>p</code>, <code>N(x, {p.,
   * a.})</code> for a precision and an accuracy.
   *
   * @return {@link F#NIL} if the precision has none of these forms
   */
  private static IAST nValueCall(IAST ast) {
    if (ast.isAST1()) {
      return ast;
    }
    IExpr precision = ast.arg2();
    IExpr accuracy = F.CInfinity;
    if (precision.isList() && precision.argSize() == 2) {
      accuracy = precision.second();
      precision = precision.first();
    }
    if (precision == S.MachinePrecision && (accuracy.isInfinity() || accuracy == S.Infinity
        || accuracy == S.MachinePrecision)) {
      return F.unaryAST1(S.N, ast.arg1());
    }
    IExpr p = precisionValue(precision);
    IExpr a = precisionValue(accuracy);
    if (p.isNIL() || a.isNIL()) {
      return F.NIL;
    }
    return F.binaryAST2(S.N, ast.arg1(), a.isInfinity() ? p : F.list(p, a));
  }

  /** A real number as a machine real, <code>Infinity</code> as itself, otherwise {@link F#NIL}. */
  private static IExpr precisionValue(IExpr value) {
    if (value.isInfinity() || value == S.Infinity) {
      return F.CInfinity;
    }
    if (value.isReal()) {
      double d = value.evalf();
      return Double.isFinite(d) ? F.num(d) : F.NIL;
    }
    return F.NIL;
  }

  @Override
  public IExpr numericEval(final IAST ast, EvalEngine engine) {
    return numericEval(ast, new IExpr[1], engine);
  }

  /**
   * The numeric value of <code>N(expr)</code> or <code>N(expr, p)</code>.
   *
   * @param exact gets the value of <code>expr</code> before its numbers become numeric; it isn't
   *        changed for a list, a function or a held expression, whose parts are numericized one by
   *        one
   */
  private IExpr numericEval(final IAST ast, IExpr[] exact, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (arg1.isListOrAssociation() || arg1.isRuleAST()) {
      return ((IAST) arg1).mapThread(ast, 1);
    }
    if (arg1.isFunction() && arg1.argSize() >= 1) {
      // the body of a pure function is held: only its numbers are reached
      final IAST function = (IAST) arg1;
      final int body = function.isAST1() ? 1 : 2;
      final UnaryOperator<IExpr> numeric = x -> engine.evaluate(ast.setAtCopy(1, x));
      return function.setAtCopy(body, heldNumbers(function.get(body), numeric));
    }
    if (arg1.isAST(S.Hold) || arg1.isAST(S.HoldForm) || arg1.isAST(S.HoldComplete)
        || arg1.isAST(S.HoldPattern)) {
      // the numbers, the constants and the numeric powers of a held expression, the other
      // functions of numbers stay: N(Hold(1+2^3)) is Hold(1.0+8.0)
      final UnaryOperator<IExpr> numeric = x -> engine.evaluate(ast.setAtCopy(1, x));
      final IAST held = (IAST) arg1;
      return held.map(x -> heldNumbers(x, N::isHeldNumber, numeric), 1);
    }
    final boolean machinePrecision = ast.isAST2() && ast.arg2() == S.MachinePrecision;
    if (ast.isAST1() || machinePrecision) {
      final long machine = machinePrecision ? ParserConfig.MACHINE_PRECISION - 1L
          : engine.inputMachineNPrecision(ast);
      if (machine > 0) {
        // a machine N(x) of the input, which an N(y, p) beside it or around it doesn't concern
        final long oldPrecision = engine.getNumericPrecision();
        final long oldRequested = engine.setRequestedPrecision(0);
        engine.setNumericPrecision(machine);
        try {
          return machineNumbers(ast,
              evalN1(arg1, Config.USE_EXTENDED_PRECISION_IN_N, exact, engine), engine);
        } finally {
          engine.setNumericPrecision(oldPrecision);
          engine.setRequestedPrecision(oldRequested);
        }
      }
      return machineNumbers(ast,
          evalN1(arg1, Config.USE_EXTENDED_PRECISION_IN_N, exact, engine), engine);
    }
    IExpr arg2 = ast.arg2();
    final boolean oldNumericMode = engine.isNumericMode();
    final long oldDigitPrecision = engine.getNumericPrecision();
    try {
      if (arg2.isList() && arg2.argSize() == 2) {
        return evalPrecisionAccuracy(arg1, (IAST) arg2, exact, engine);
      }
      long nDigitPrecision = oldDigitPrecision;
      // the precision asked for, a real number: N(Pi, 20.3) has the precision 20.3
      // the precision argument evaluated once, also for the messages: a copy, an Orderless argument
      // such as 1+I would be sorted in place, which changes the call that is given back when the
      // precision is refused
      final IExpr arg2Value = engine.evaluate(arg2.isAST() ? ((IAST) arg2).copy() : arg2);
      final IExpr requested =
          engine.evalN(arg2Value.isAST() ? ((IAST) arg2Value).copy() : arg2Value);
      double requestedPrecision =
          requested.isReal() ? requested.evalf() : Double.NaN;
      arg2 = engine.evalN(F.Ceiling(arg2Value.isAST() ? ((IAST) arg2Value).copy() : arg2Value));
      nDigitPrecision = arg2.toIntDefault();
      if (nDigitPrecision <= 0 && Double.isNaN(requestedPrecision)) {
        // Requested precision `1` is not a machine-sized real number.
        return Errors.printMessage(S.N, "precbd", F.list(arg2Value), engine);
      }
      if (!Double.isNaN(requestedPrecision)) {
        // the requested precision within $MinPrecision and $MaxPrecision
        final double bounded = engine.boundedPrecision(requestedPrecision);
        if (bounded != requestedPrecision) {
          if (bounded < requestedPrecision) {
            // Requested precision `1` is larger than $MaxPrecision. Using current $MaxPrecision of
            // `2` instead. ...
            Errors.printMessage(S.N, "preclg",
                F.list(arg2Value, engine.precisionBoundValue(false).orElse(S.$MaxPrecision)), engine);
          } else {
            // Requested precision `1` is smaller than `2`.
            Errors.printMessage(S.N, "precsm", F.list(arg2Value, S.$MinPrecision), engine);
          }
          requestedPrecision = bounded;
          nDigitPrecision = (long) Math.ceil(bounded);
        }
      }
      if (nDigitPrecision > Config.MAX_PRECISION_APFLOAT) {
        if (!Config.TRUNCATE_PRECISION_IN_N) {
          // Requested precision `1` is greater than `2`.
          return Errors.printMessage(S.N, "precgt",
              F.list(arg2, F.ZZ(Config.MAX_PRECISION_APFLOAT)), engine);
        }
        // truncate the requested precision to the maximum precision Symja supports
        nDigitPrecision = Config.MAX_PRECISION_APFLOAT;
        requestedPrecision = nDigitPrecision;
      }
      if (requestedPrecision <= 0.0) {
        if (requestedPrecision < 0.0) {
          // a negative precision is the lower bound 0 of $MinPrecision
          // Requested precision `1` is smaller than `2`.
          Errors.printMessage(S.N, "precsm", F.list(arg2Value, S.$MinPrecision), engine);
        }
        // N(x, 0): every number becomes a zero whose accuracy is -Log10(Abs(x)), worked out with
        // the digits of a machine number and guard digits. Machine numbers keep their values.
        final IExpr value;
        engine.suspendSignificance();
        try {
          value = org.matheclipse.core.reflection.system.N.evalN2(arg1,
              FRACTIONAL_PRECISION_DIGITS, exact, engine);
        } finally {
          engine.resumeSignificance();
        }
        return withZeroPrecision(value);
      }
      if (nDigitPrecision <= 0) {
        // Requested precision `1` is smaller than `2`.
        return Errors.printMessage(S.N, "precsm", F.list(arg2, F.C1), engine);
      }
      // an exact expression: lost working digits are calculated again, they are no errors of the
      // input
      final boolean exactInput = arg1.isFree(IExpr::isInexactNumber, false);
      if (exactInput && requestedPrecision > 0.0 && requestedPrecision < 1.0) {
        // a precision below one digit: an arbitrary precision number which says so, computed with
        // the digits of a machine number and guard digits
        nDigitPrecision = FRACTIONAL_PRECISION_DIGITS;
      }
      IExpr result;
      if (exactInput) {
        engine.suspendSignificance();
        try {
          result = org.matheclipse.core.reflection.system.N.evalN2(arg1, nDigitPrecision, exact,
              engine);
        } finally {
          engine.resumeSignificance();
        }
      } else {
        result = org.matheclipse.core.reflection.system.N.evalN2(arg1, nDigitPrecision, exact,
            engine);
      }
      if (!Double.isNaN(requestedPrecision) && (nDigitPrecision > ParserConfig.MACHINE_PRECISION
          || (exactInput
              && result.has(x -> x instanceof ApfloatNum || x instanceof ApcomplexNum, true)))) {
        // below the machine precision: the arbitrary precision numbers of a cancellation
        result = withPrecision(result, requestedPrecision);
      }
      return result;
    } finally {
      engine.setNumericMode(oldNumericMode);
      engine.setNumericPrecision(oldDigitPrecision);
    }
  }


  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }

  /**
   * <code>N(expr, {precision, accuracy})</code>: every number of the result gets the precision
   * <code>Min(precision, accuracy + Log10(Abs(x)))</code>, rounded down, and a number below the
   * accuracy becomes a zero. Either bound can be <code>Infinity</code>, and the precision can be
   * <code>MachinePrecision</code>.
   *
   * @param spec the list <code>{precision, accuracy}</code>
   */
  private static IExpr evalPrecisionAccuracy(IExpr expr, IAST spec, IExpr[] exact,
      EvalEngine engine) {
    final boolean machine = spec.arg1() == S.MachinePrecision;
    final double precision = machine ? Double.NaN : bound(spec.arg1());
    // {MachinePrecision, MachinePrecision} is machine precision
    final double accuracy = machine && spec.arg2() == S.MachinePrecision ? Double.POSITIVE_INFINITY
        : bound(spec.arg2());
    if ((!machine && !(precision > 0.0)) || Double.isNaN(accuracy)) {
      // Requested precision `1` is not a machine-sized real number.
      return Errors.printMessage(S.N, "precbd", F.list(spec), engine);
    }
    if (Double.isInfinite(accuracy)) {
      if (machine) {
        return evalN1(expr, Config.USE_EXTENDED_PRECISION_IN_N, exact, engine);
      }
      if (Double.isInfinite(precision)) {
        return engine.evaluate(expr);
      }
      return evalN2(expr, digits(precision), exact, engine);
    }
    if (machine) {
      // machine numbers; those below the accuracy become zeros
      final double smallest = Math.pow(10.0, -accuracy);
      IExpr result = evalN1(expr, Config.USE_EXTENDED_PRECISION_IN_N, exact, engine);
      if (result.isNumber()) {
        return belowAccuracy(result, smallest) ? F.CD0 : result;
      }
      return result.replaceAll(x -> x.isNumber() && belowAccuracy(x, smallest) ? F.CD0 : F.NIL)
          .orElse(result);
    }
    final long workingPrecision;
    if (Double.isInfinite(precision)) {
      // enough digits for the largest number of the result
      double largest = largestMagnitude(evalN1(expr, engine));
      double scale = largest > 0.0 ? Math.floor(Math.log10(largest)) + 1.0 : 0.0;
      workingPrecision = Math.max(1L, digits(accuracy + scale));
    } else {
      workingPrecision = digits(precision);
    }
    IExpr result = evalN2(expr, workingPrecision, exact, engine);
    // a value <= 0 leaves no digit; SetPrecision.convert() reserves negative values
    return SetPrecision.convert(result, workingPrecision,
        scale -> Math.max(0L, (long) Math.floor(Math.min(precision, accuracy + scale - 1))),
        engine);
  }

  /** A bound of <code>{precision, accuracy}</code>: a real number or Infinity, else NaN. */
  private static double bound(IExpr value) {
    if (value.isInfinity()) {
      return Double.POSITIVE_INFINITY;
    }
    if (value.isReal()) {
      double d = value.evalf();
      return Double.isFinite(d) ? d : Double.NaN;
    }
    return Double.NaN;
  }

  /** A precision in whole digits, at most the precision Symja supports. */
  private static long digits(double precision) {
    return (long) Math.min(Math.ceil(precision), Config.MAX_PRECISION_APFLOAT);
  }

  private static boolean belowAccuracy(IExpr number, double smallest) {
    double magnitude = number.isReal() ? Math.abs(number.evalf()) : number.evalfc().norm();
    return magnitude < smallest;
  }

  /** The largest absolute value of the numbers in <code>expr</code>. */
  private static double largestMagnitude(IExpr expr) {
    if (expr.isNumber()) {
      double magnitude = expr.isReal() ? Math.abs(expr.evalf()) : expr.evalfc().norm();
      return Double.isFinite(magnitude) ? magnitude : 0.0;
    }
    double largest = 0.0;
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      for (int i = 0; i < ast.size(); i++) {
        largest = Math.max(largest, largestMagnitude(ast.get(i)));
      }
    }
    return largest;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {}


  public static IExpr evalN1(IExpr expr, EvalEngine engine) {
    return N.evalN1(expr, Config.USE_EXTENDED_PRECISION_IN_N, engine);
  }

  public static IExpr evalN1(IExpr expr, boolean useExtendedPrecision, EvalEngine engine) {
    return evalN1(expr, useExtendedPrecision, new IExpr[1], engine);
  }

  private static IExpr evalN1(IExpr expr, boolean useExtendedPrecision, IExpr[] exact,
      EvalEngine engine) {
    final boolean oldNumericMode = engine.isNumericMode();
    final long oldDigitPrecision = engine.getNumericPrecision();
    final int oldSignificantFigures = engine.getSignificantFigures();
    try {
      long numericPrecision = oldDigitPrecision; // Config.MACHINE_PRECISION;
      // if (expr.isNumericFunction(true)) {
      // engine.setNumericMode(true, numericPrecision, oldSignificantFigures);
      // IExpr temp = engine.evalWithoutNumericReset(expr);
      // if (temp.isListOrAssociation() || temp.isRuleAST()) {
      // return ((IAST) temp).mapThread(F.N(F.Slot1), 1);
      // }
      // return temp;
      // }
      expr = evaluateExact(expr, engine);
      exact[0] = expr;
      if (expr.isInexactNumber() || expr.isSequence()) {
        // a Sequence(...) stands for several arguments, none of which is numericized here
        return expr;
      }
      if (expr.isListOrAssociation() || expr.isRuleAST()) {
        return ((IAST) expr).mapThread(F.N(F.Slot1), 1);
      }
      if (isGraphicsComplex(expr)) {
        return ((IAST) expr).setAtCopy(1, evalN1(expr.first(), useExtendedPrecision, engine));
      }
      if (useExtendedPrecision) {
        engine.setDeterminePrecision(expr, false);
        engine.setNumericMode(true);
      } else {
        engine.setNumericMode(true, numericPrecision, oldSignificantFigures);
      }
      IExpr result = evalNumeric(expr, engine);
      if (result instanceof ApfloatNum) {
        final ApfloatNum number = (ApfloatNum) result;
        if (number.isSignificanceTracked()
            && number.precision10() < ParserConfig.MACHINE_PRECISION_DOUBLE) {
          // a machine computation beyond the double range which lost digits, like
          // N(Exp(812)) = Exp(812.0) with 13.05 digits
          return number;
        }
        // out of the double range an arbitrary precision number of machine precision: also
        // below it, N((10^800+1)^(-1/2)) is no 0.0
        return ApfloatNum.machineOrPromoted(number.apfloatValue());
      }
      if (result instanceof ApcomplexNum) {
        org.hipparchus.complex.Complex c = result.evalfc();
        if (Double.isInfinite(c.getReal()) || Double.isInfinite(c.getImaginary())) {
          return F.complexNum(ApfloatNumbers.precisionOfParts(
              ((ApcomplexNum) result).apcomplexValue(), ParserConfig.MACHINE_PRECISION));
        }
        return F.complexNum(c);
      }
      return result;
    } finally {
      engine.setNumericMode(oldNumericMode);
      engine.setNumericPrecision(oldDigitPrecision);
    }
  }

  /**
   * The numeric evaluation of an evaluated expression in the numeric mode of the engine. The
   * numbers on every level which isn't held become numeric, also inside a call of a symbol without
   * rules: the engine evaluates the arguments of a head which is no numeric function exactly, and
   * an evaluated call isn't evaluated again.
   */
  private static IExpr evalNumeric(IExpr expr, EvalEngine engine) {
    return engine.evalWithoutNumericReset(numericArgs(expr, engine));
  }

  /** The numeric value of an expression, whose messages are neither printed nor kept. */
  private static IExpr evalQuiet(IExpr expr, EvalEngine engine) {
    final boolean quiet = engine.isQuietMode();
    final String shortcut = engine.getMessageShortcut();
    engine.setQuietMode(true);
    try {
      return evalNumeric(expr, engine);
    } finally {
      engine.setQuietMode(quiet);
      engine.setMessageShortcut(shortcut);
    }
  }

  /** The side of the complex plane on which the branch cut of a function lies. */
  private enum CutAxis {
    /** a cut on the real axis: the imaginary part decides the side */
    REAL,
    /** a cut on the imaginary axis: the real part decides the side */
    IMAGINARY
  }

  /**
   * The axis of the branch cut of the call, or <code>null</code> if it has no cut in its first
   * argument.
   */
  private static CutAxis cutAxis(IAST ast) {
    if (ast.isPower()) {
      final IExpr exponent = ast.exponent();
      return exponent.isInteger() || !exponent.isNumericFunction(true) ? null : CutAxis.REAL;
    }
    if (!ast.isAST1() || !ast.head().isBuiltInSymbol()) {
      return null;
    }
    switch (((ISymbol) ast.head()).ordinal()) {
      case org.matheclipse.core.expression.ID.Log:
      case org.matheclipse.core.expression.ID.ArcSin:
      case org.matheclipse.core.expression.ID.ArcCos:
      case org.matheclipse.core.expression.ID.ArcSec:
      case org.matheclipse.core.expression.ID.ArcCsc:
      case org.matheclipse.core.expression.ID.ArcCosh:
      case org.matheclipse.core.expression.ID.ArcTanh:
      case org.matheclipse.core.expression.ID.ArcCoth:
      case org.matheclipse.core.expression.ID.ArcSech:
        return CutAxis.REAL;
      case org.matheclipse.core.expression.ID.ArcTan:
      case org.matheclipse.core.expression.ID.ArcCot:
      case org.matheclipse.core.expression.ID.ArcSinh:
      case org.matheclipse.core.expression.ID.ArcCsch:
        return CutAxis.IMAGINARY;
      default:
        return null;
    }
  }

  /**
   * An exact argument of a function with a branch cut whose value lies on the cut can get a
   * numerical value with a tiny imaginary (or real) part of either sign from rounding:
   * <code>(-1)^(1/7)+(-1)^(13/7)-3</code> is a negative real number, and the sign of the rounding
   * residue in the imaginary part of its numerical value picks the side of the cut of
   * <code>Sqrt</code> or <code>Log</code>. The function then has the value of the other side, not
   * the principal value.
   *
   * <p>
   * Such an argument is evaluated again at a higher precision. If the cut component shrinks with
   * the precision, it is a rounding residue and is dropped: the function is evaluated at the real
   * (or imaginary) number, as at an exact real argument. A component which stays is the value's
   * own.
   *
   * @param call the call of a function with a branch cut on the <code>axis</code>
   * @param numeric the numerical value of its first argument
   * @return the value without the residue, or <code>numeric</code>
   */
  private static IExpr withoutCutResidue(IAST call, CutAxis axis, IExpr numeric,
      EvalEngine engine) {
    if (!(numeric instanceof org.matheclipse.core.interfaces.IComplexNum)) {
      return numeric;
    }
    final double residue = relativeCutComponent((INumber) numeric, axis);
    final long precision = Math.max(engine.getNumericPrecision(), ParserConfig.MACHINE_PRECISION);
    if (!(residue > 0.0) || residue > Math.pow(10.0, -precision / 2.0)
        || !isResidueCandidate(call.arg1())) {
      // no residue, or a component of the value
      return numeric;
    }
    final long higher = 2 * precision + 20;
    final double higherResidue = relativeCutComponent(call.arg1(), axis, higher, engine);
    if (higherResidue == 0.0
        || (higherResidue > 0.0 && higherResidue < residue * Math.pow(10.0, -precision / 2.0))) {
      return engine.evaluate(axis == CutAxis.REAL ? F.Re(numeric) : F.Times(F.CI, F.Im(numeric)));
    }
    return numeric;
  }

  /** Whether an exact argument can have a numerical value with a rounding residue. */
  private static boolean isResidueCandidate(IExpr arg) {
    // only complex numbers and fractional powers give a complex value with residues
    return arg.isAST() && arg.isFree(IExpr::isInexactNumber, true)
        && !arg.isFree(x -> x.isComplex() || x == S.I || x.isPower() && !x.exponent().isInteger(),
            true);
  }

  /** The cut component of a number relative to its absolute value. */
  private static double relativeCutComponent(INumber number, CutAxis axis) {
    final Apcomplex z = number.apcomplexValue();
    final Apfloat absolute = ApcomplexMath.abs(z);
    if (absolute.signum() == 0) {
      return -1.0;
    }
    final Apfloat component = axis == CutAxis.REAL ? z.imag() : z.real();
    return ApfloatMath.abs(component).divide(absolute).doubleValue();
  }

  /**
   * The cut component of the numerical value of <code>arg</code> relative to its absolute value.
   *
   * @return <code>-1.0</code> if the value is no inexact number
   */
  private static double relativeCutComponent(IExpr arg, CutAxis axis, long precision,
      EvalEngine engine) {
    final boolean oldNumericMode = engine.isNumericMode();
    final long oldPrecision = engine.getNumericPrecision();
    final int oldSignificantFigures = engine.getSignificantFigures();
    final boolean oldQuiet = engine.isQuietMode();
    try {
      engine.setQuietMode(true);
      engine.setNumericMode(true, precision, (int) Math.min(precision, Short.MAX_VALUE));
      final IExpr value = evalNumeric(arg, engine);
      if (value instanceof org.matheclipse.core.interfaces.IComplexNum) {
        return relativeCutComponent((INumber) value, axis);
      }
      if (value.isReal() && value.isInexactNumber()) {
        // the imaginary part has cancelled completely
        return axis == CutAxis.REAL ? 0.0 : (value.isZero() ? -1.0 : 1.0);
      }
      return -1.0;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return -1.0;
    } finally {
      engine.setQuietMode(oldQuiet);
      engine.setNumericMode(oldNumericMode, oldPrecision, oldSignificantFigures);
    }
  }

  /** The call <code>expr</code> with numerically evaluated arguments, innermost first. */
  private static IExpr numericArgs(IExpr expr, EvalEngine engine) {
    if (!expr.isAST()) {
      return expr;
    }
    final IAST ast = (IAST) expr;
    // the attributes of a symbol head; a call like Derivative(2)[f][x] has none, its
    // arguments become numbers even if Derivative holds its own ones. And, Or hold their arguments
    // only to stop at the first one which decides the value: they are evaluated already
    final int attributes = ast.head().isSymbol() && !ast.isAnd() && !ast.isOr()
        ? ((ISymbol) ast.head()).getAttributes()
        : ISymbol.NOATTRIBUTE;
    IASTMutable inner = null;
    if (ast.head().isAST()) {
      // the head of a curried call: g(1/2)[1/3] is g(0.5)[0.333...]; the head keeps its own
      // attributes, the order of Derivative(3)[f] stays exact
      final IExpr head = ast.head();
      final IExpr numeric = evalNumeric(head, engine);
      if (numeric != head && numeric.isPresent()) {
        inner = ast.copy();
        inner.set(0, numeric);
      }
    }
    for (int i = 1; i < ast.size(); i++) {
      final IExpr arg = ast.get(i);
      if (arg.isAST() && !isHeld(attributes, i)) {
        IExpr numeric = evalNumeric(arg, engine);
        if (i == 1) {
          final CutAxis axis = cutAxis(ast);
          if (axis != null) {
            numeric = withoutCutResidue(ast, axis, numeric, engine);
          }
        }
        if (numeric != arg) {
          if (inner == null) {
            inner = ast.copy();
          }
          inner.set(i, numeric);
        }
      }
    }
    final IAST current = inner == null ? ast : inner;
    return engine.evalArgs(current, attributes, true).orElse(current);
  }

  /** Test if the attributes hold the <code>i</code>-th argument from evaluation or from N. */
  private static boolean isHeld(int attributes, int i) {
    final int held = i == 1 ? ISymbol.HOLDFIRST | ISymbol.NHOLDFIRST
        : ISymbol.HOLDREST | ISymbol.NHOLDREST;
    return (attributes & held) != 0;
  }

  /**
   * <code>GraphicsComplex(points, primitives)</code>: only the points become numbers, the
   * primitives refer to them by their integer indices.
   */
  private static boolean isGraphicsComplex(IExpr expr) {
    return expr.isAST(S.GraphicsComplex) && expr.argSize() >= 2 && expr.first().isList();
  }

  /**
   * The exact evaluation which comes before the numeric one. An exact value beyond a limit of the
   * engine - the integer <code>(10^6)!</code> - is not needed for the numeric one: the expression
   * stays as it is then, and its arguments become numbers first.
   */
  private static IExpr evaluateExact(IExpr expr, EvalEngine engine) {
    try {
      return engine.evaluate(expr);
    } catch (IterationLimitExceeded | BigIntegerLimitExceeded | ASTElementLimitExceeded le) {
      if (expr.isAST() && expr.topHead().hasNumericFunctionAttribute()) {
        // the arguments are still evaluated exactly, where that is possible
        return ((IAST) expr).map(x -> evaluateExact(x, engine), 1);
      }
      return expr;
    }
  }

  /**
   * Evaluates an expression numerically with a specified precision.
   * <p>
   * This method first attempts to evaluate the given expression symbolically. If the expression is
   * a list, association, or rule, it applies the numeric evaluation to each element using the
   * specified precision. After symbolic evaluation, it performs numeric evaluation with the given
   * precision, ensuring that the precision is within valid bounds.
   *
   * @param expr the expression to be evaluated
   * @param nDigitPrecision the number of digits of precision for numeric evaluation
   * @param engine the evaluation engine used for processing the expression
   */
  public static IExpr evalN2(IExpr expr, final long nDigitPrecision, EvalEngine engine) {
    return evalN2(expr, nDigitPrecision, new IExpr[1], engine);
  }

  private static IExpr evalN2(IExpr expr, final long nDigitPrecision, IExpr[] exact,
      EvalEngine engine) {
    // the numbers of a higher precision of their own are lowered to the precision asked for
    final long oldRequested = engine.setRequestedPrecision(nDigitPrecision);
    try {
      return convertedNumbers(evalN2Requested(expr, nDigitPrecision, exact, engine));
    } finally {
      engine.setRequestedPrecision(oldRequested);
    }
  }

  /**
   * The numbers of a result which an arbitrary precision calculation took over from machine or
   * exact numbers, as the numbers they were: a machine value stays a machine number (beyond the
   * double range an arbitrary precision number of machine precision), and a zero without precision
   * or accuracy is <code>0.0</code> or the exact <code>0</code>.
   */
  private static IExpr convertedNumbers(IExpr result) {
    if (result.isNumber()) {
      return convertedNumber(result).orElse(result);
    }
    if (result.isAST()) {
      return result.replaceAll(x -> x.isNumber() ? convertedNumber(x) : F.NIL).orElse(result);
    }
    return result;
  }

  /**
   * The machine or exact number of an arbitrary precision number which stands for one, else NIL. A
   * complex zero comes from a machine complex number: the exact complex zero is the integer zero.
   */
  private static IExpr convertedNumber(IExpr x) {
    if (x instanceof ApfloatNum) {
      final ApfloatNum real = (ApfloatNum) x;
      if (real.isMachineValue()) {
        return ApfloatNum.machineOrPromoted(real.apfloatValue());
      }
      if (real.isZero() && Double.isInfinite(real.precision10())) {
        return F.C0;
      }
    } else if (x instanceof ApcomplexNum) {
      final ApcomplexNum complex = (ApcomplexNum) x;
      if (complex.isMachineValue() && complex.isZero()) {
        return F.CD0;
      }
      if (complex.isMachineValue()) {
        return ApcomplexNum.machineOrPromoted(complex.apcomplexValue());
      }
      if (complex.isZero() && Double.isInfinite(complex.precision10())) {
        return F.CD0;
      }
    }
    return F.NIL;
  }

  private static IExpr evalN2Requested(IExpr expr, final long nDigitPrecision,
      IExpr[] exactValue, EvalEngine engine) {
    // first try symbolic evaluation
    final IExpr original = expr;
    // the digits which numbers lose in it, see below
    final long lostExactly;
    final long tracked = PrecisionLoss.start(engine);
    try {
      expr = evaluateExact(expr, engine);
      exactValue[0] = expr;
      lostExactly = PrecisionLoss.lost(engine);
    } finally {
      PrecisionLoss.stop(engine, tracked);
    }
    if (expr.isSequence()) {
      // see evalN1()
      return expr;
    }
    if (expr.isListOrAssociation() || expr.isRuleAST()) {
      return ((IAST) expr).mapThread(x -> evalN2(x, nDigitPrecision, engine));
    }
    if (isGraphicsComplex(expr)) {
      return ((IAST) expr).setAtCopy(1, evalN2(expr.first(), nDigitPrecision, engine));
    }

    // after symbolic evaluation do numeric evaluation with n-digit precision
    long nPrecision = nDigitPrecision;
    final int maxSize =
        (Config.MAX_OUTPUT_SIZE > Short.MAX_VALUE) ? Short.MAX_VALUE : Config.MAX_OUTPUT_SIZE;
    int significantFigures = (nDigitPrecision > maxSize) ? maxSize : (int) nDigitPrecision;
    if (nDigitPrecision < ParserConfig.MACHINE_PRECISION) {
      nPrecision = ParserConfig.MACHINE_PRECISION;
    }
    engine.setNumericMode(true, nPrecision, significantFigures);
    // also without extra digits: what was lost is seen, and a zero gets the accuracy reached
    final boolean adaptive = original.isAST() ? !original.has(x -> x.isInexactNumber(), true)
        // a variable is as exact as its value
        : original.isVariable() && expr.isAST() && !expr.has(x -> x.isInexactNumber(), true);
    if (expr.isNumber() && !(adaptive && expr.isInexactNumber()
        && lostExactly >= PrecisionLoss.THRESHOLD)) {
      if (nPrecision > ParserConfig.MACHINE_PRECISION && !expr.isInexactNumber()) {
        // an exact number like -3/7*I: converted with guard digits, which the result keeps
        engine.setNumericMode(true, nPrecision + GUARD_DIGITS, significantFigures);
        try {
          return toPrecision(expr.evaluate(engine).orElse(expr), nPrecision);
        } finally {
          engine.setNumericMode(true, nPrecision, significantFigures);
        }
      }
      return expr.evaluate(engine).orElse(expr);
    }
    if (!adaptive || !(expr.isAST() || expr.isNumber())) {
      if (nPrecision > ParserConfig.MACHINE_PRECISION && expr.isSymbol()
          && !original.has(x -> x.isInexactNumber(), true)) {
        // a constant like Pi: with guard digits, as in evalExact()
        engine.setNumericMode(true, nPrecision + GUARD_DIGITS, significantFigures);
        try {
          return toPrecision(evalNumeric(expr, engine), nPrecision);
        } finally {
          engine.setNumericMode(true, nPrecision, significantFigures);
        }
      }
      // an inexact number in the input has the digits it has: more working digits add none
      return evalNumeric(expr, engine);
    }
    if (expr.isNumber() || expr.has(x -> x.isInexactNumber(), true)) {
      // The exact evaluation has left numbers of the precision: the engine has the precision of
      // the input from its start, and some functions are numeric with that alone - BernoulliB
      // in Zeta(60), the elliptic integrals of exact numbers. More digits of the result need
      // more digits of these, which is the exact evaluation once more.
      final IExpr first = expr;
      final long firstPrecision = nPrecision;
      return evalExact(original, working -> {
        if (working == firstPrecision) {
          return first;
        }
        engine.setNumericMode(false);
        engine.setNumericPrecision(working);
        try {
          return evaluateExact(original, engine);
        } finally {
          engine.setNumericMode(true, working, significantFigures);
        }
      }, lostExactly, nPrecision, nDigitPrecision, significantFigures, engine);
    }
    final IExpr exact = expr;
    return evalExact(expr, working -> exact, 0L, nPrecision, nDigitPrecision, significantFigures,
        engine);
  }

  /**
   * The result of <code>N(expr, p)</code>: every arbitrary-precision number gets the precision
   * <code>p</code>, a real number. A number of lower precision keeps its own: more working digits
   * add none to a number of the input.
   *
   * @param result the numeric value
   * @param precision the requested precision <code>p</code>
   */
  private static IExpr withPrecision(IExpr result, double precision) {
    return SignificanceArithmetic.mapNumbers(result, x -> numberWithPrecision(x, precision));
  }

  private static @AllowNIL IExpr numberWithPrecision(IExpr x, double precision) {
    if (x instanceof ApfloatNum) {
      return ((ApfloatNum) x).withRequestedPrecision(precision);
    }
    return x instanceof ApcomplexNum ? ((ApcomplexNum) x).withRequestedPrecision(precision)
        : F.NIL;
  }

  /**
   * The result of <code>N(expr, 0)</code>: every arbitrary-precision real or complex number
   * <code>x</code> becomes a zero whose accuracy is <code>-Log10(Abs(x))</code>.
   *
   * @param result the numeric value
   */
  private static IExpr withZeroPrecision(IExpr result) {
    final IExpr zero = zeroPrecisionNumber(result);
    if (zero.isPresent()) {
      return zero;
    }
    if (result.isAST()) {
      return result.replaceAll(N::zeroPrecisionNumber).orElse(result);
    }
    return result;
  }

  /** The zero of an arbitrary-precision number, see {@link #withZeroPrecision(IExpr)}. */
  @AllowNIL
  private static IExpr zeroPrecisionNumber(IExpr x) {
    if (x instanceof ApfloatNum) {
      return ((ApfloatNum) x).withZeroPrecision();
    }
    if (x instanceof ApcomplexNum) {
      final Apcomplex z = ((ApcomplexNum) x).apcomplexValue();
      if (z.real().signum() == 0 && z.imag().signum() == 0) {
        return F.NIL;
      }
      return ApfloatNum.zero(-ApfloatAccuracy.roundedLog10Abs(ApcomplexMath.abs(z)));
    }
    return F.NIL;
  }

  /** The working digits of <code>N(x, p)</code> for a precision <code>0 &lt; p &lt; 1</code>. */
  private static final long FRACTIONAL_PRECISION_DIGITS = 20;

  /** Working digits beyond the ones a reported loss asks for. */
  private static final long GUARD_DIGITS = PrecisionLoss.GUARD_DIGITS;

  /**
   * The largest number of decimal digits which an arbitrary-precision number stores in one word.
   * Working precisions which differ by no more can do the same calculation, whose results agree
   * also in wrong digits.
   */
  private static final long WORD_DIGITS = 18;

  /**
   * The decimal exponent of the size of the terms of <code>expr</code>: of its largest term for a
   * sum, the sum of the exponents of the factors for a product, so that the zero which a cancelling
   * sum leaves gets the error of its terms also inside a product or a power. The size is taken
   * from an evaluation with a few digits, which has no upper bound like a machine number.
   *
   * @return <code>0</code> if the size can't be told
   */
  private static double termScale(IExpr expr, EvalEngine engine) {
    if (expr.isPlus()) {
      double largest = Double.NEGATIVE_INFINITY;
      for (IExpr term : (IAST) expr) {
        largest = Math.max(largest, termScale(term, engine));
      }
      return largest == Double.NEGATIVE_INFINITY ? 0.0 : largest;
    }
    if (expr.isTimes()) {
      double sum = 0.0;
      for (IExpr factor : (IAST) expr) {
        sum += termScale(factor, engine);
      }
      return sum;
    }
    if (expr.isPower() && expr.exponent().isReal() && expr.exponent().isPositive()) {
      return expr.exponent().evalf() * termScale(expr.base(), engine);
    }
    if (expr.isAST(S.Abs, 2)) {
      // the absolute value has the size of its argument
      return termScale(expr.first(), engine);
    }
    if (expr.isNumber() && expr.isZero()) {
      return 0.0;
    }
    // a numeric function of a cancelling sum, Sin(z) of a z near 0 from terms near 10^20, keeps
    // the error of its arguments, which its value of nearly 0 doesn't show. Only an argument which
    // cancels counts: the size of Log(10^100)'s argument isn't the size of its error, Log shrinks
    // it. The arguments of other functions, such as the digits of N(x, 1001), aren't values
    double arguments = Double.NEGATIVE_INFINITY;
    if (expr.isAST() && !expr.isPower() && expr.head().isSymbol()
        && ((ISymbol) expr.head()).hasNumericFunctionAttribute()) {
      for (IExpr argument : (IAST) expr) {
        if (argument.isAST()) {
          // an atom has the size of its terms
          final double scale = termScale(argument, engine);
          if (scale > leafScale(argument, engine) + CANCELLED_DIGITS) {
            arguments = Math.max(arguments, scale);
          }
        }
      }
    }
    final double leaf = leafScale(expr, engine);
    return arguments == Double.NEGATIVE_INFINITY ? leaf : Math.max(leaf, arguments);
  }

  /**
   * The digits by which the terms of an argument must exceed its value for the argument to count as
   * a cancelling sum in {@link #termScale(IExpr, EvalEngine)}.
   */
  private static final double CANCELLED_DIGITS = 1.0;

  /**
   * The decimal exponent of the size of <code>expr</code> from an evaluation with a few digits.
   *
   * @return <code>0</code> if the size can't be told
   */
  private static double leafScale(IExpr expr, EvalEngine engine) {
    final int[] depth = TERM_SCALE_DEPTH.get();
    final boolean quiet = engine.isQuietMode();
    try {
      engine.setQuietMode(true);
      depth[0]++;
      // the absolute value of the number: Abs of an exact complex expression would be rewritten with
      // the real and imaginary parts of all its terms first
      final IExpr value = engine.evaluate(F.N(expr, F.ZZ(20)));
      if (value.isNumber() && !value.isZero()) {
        return ApfloatAccuracy.log10AbsOfLeadingDigits(((INumber) value).apcomplexValue());
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    } finally {
      depth[0]--;
      engine.setQuietMode(quiet);
    }
    return 0.0;
  }

  /**
   * The number of evaluations of a term's size by {@link #termScale(IExpr, EvalEngine)} which run
   * on this thread. A zero which such an evaluation leaves isn't sized again: the size of a term
   * which is itself a cancelling sum, inside a function, would otherwise be asked for the same
   * expression once more on every level.
   */
  private static final ThreadLocal<int[]> TERM_SCALE_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

  /**
   * The numeric value of an exact expression. Every operation is calculated with the digits of the
   * working precision and no more, so that a difference of nearly equal numbers, or a periodic
   * function of a large argument, has fewer right digits than was asked for. The operations
   * report that to {@link PrecisionLoss}; the expression is evaluated again then, with as many
   * digits more as were lost, up to {@link EvalEngine#maxExtraPrecision()} of them.
   *
   * <p>
   * A reported loss need not reach the result: a function may subtract equal numbers on its way
   * and bring its own working digits. So the result of the second evaluation is compared with the
   * first one, which is returned as it is if both agree.
   *
   * <p>
   * A precision below the machine precision is calculated with machine numbers. If their sums
   * cancel more digits than leave the precision asked for, the expression is evaluated again with
   * arbitrary precision as for a larger precision, and the result has the precision asked for:
   * <code>N(E-271828182845904523536/10^20, 10)</code> is <code>2.874713527*10^-22</code>.
   *
   * @param expr an expression without inexact numbers
   * @param exactAt the expression which is evaluated with a working precision: <code>expr</code>,
   *        or the exact evaluation of the input with that precision of the engine
   * @param lostExactly the digits which the exact evaluation of the input has lost already
   * @param machinePrecision the precision of the result, at least the machine precision
   * @param requested the precision asked for, which may be below the machine precision
   * @param significantFigures the digits which output forms display
   */
  private static IExpr evalExact(IExpr expr, LongFunction<IExpr> exactAt, final long lostExactly,
      final long machinePrecision, final long requested, int significantFigures,
      EvalEngine engine) {
    long precision = machinePrecision;
    final long extraPrecision = EvalEngine.maxExtraPrecision();
    long maxPrecision = precision + extraPrecision;
    // A function calculated with the digits of the precision has no digits beyond them to round
    // its last digit with: the first evaluation has guard digits, which the result keeps beyond
    // its precision. At machine precision the evaluation stays one with doubles.
    long working =
        precision > ParserConfig.MACHINE_PRECISION ? precision + GUARD_DIGITS : precision;
    // the cancellations of machine sums are tracked in the first evaluation
    boolean machine = working == ParserConfig.MACHINE_PRECISION
        && requested < ParserConfig.MACHINE_PRECISION;
    // the machine numbers had too few right digits: arbitrary precision for a lower precision
    boolean belowMachine = false;
    boolean first = true;
    if (working > precision) {
      engine.setNumericMode(true, working, significantFigures);
    }
    // the result of the evaluation before, in the digits of the precision
    IExpr previous = null;
    // the arguments of the functions are exact also as numbers: Cos(10^90) or E^(I*7^90)
    final boolean exactArguments = hasExactArguments(expr);
    // the evaluation before with all its digits, and their number
    IExpr evaluatedBefore = null;
    long workingBefore = 0L;
    // a result which was zero, because every digit was lost
    IExpr zero = null;
    // a nested evaluation resets the periodic losses of the enclosing one
    final long periodicBefore = PrecisionLoss.periodicLost(engine);
    final long roundedBefore = PrecisionLoss.periodicRounded(engine);
    final long lostInAllBefore = PrecisionLoss.lostInAll(engine);
    final boolean vanishedBefore = PrecisionLoss.isPartVanished(engine);
    final long before = PrecisionLoss.start(engine);
    final long beforeMachine = machine ? PrecisionLoss.startMachine(engine) : 0L;
    try {
      while (true) {
        PrecisionLoss.reset(engine);
        // Quiet: an evaluation which loses digits reports what the next one does not, the 1/0 of
        // a difference which is zero. The messages of the last evaluation are printed below.
        final boolean quiet = engine.isQuietMode();
        final String shortcut = engine.getMessageShortcut();
        boolean messages;
        IExpr result;
        engine.setMessageShortcut(null);
        engine.setQuietMode(true);
        try {
          result = evalNumeric(exactAt.apply(working), engine);
          messages = engine.getMessageShortcut() != null;
        } finally {
          engine.setQuietMode(quiet);
          if (engine.getMessageShortcut() == null) {
            engine.setMessageShortcut(shortcut);
          }
        }
        long lost =
            first ? Math.max(PrecisionLoss.lost(engine), lostExactly) : PrecisionLoss.lost(engine);
        first = false;
        if (machine) {
          machine = false;
          final long machineLost = PrecisionLoss.machineLost(engine);
          // the losses of operations which use the result of each other add up
          final long machineLostInAll = PrecisionLoss.machineLostInAll(engine);
          PrecisionLoss.stopMachine(engine, beforeMachine);
          if (machineLost >= PrecisionLoss.THRESHOLD
              && ParserConfig.MACHINE_PRECISION - machineLostInAll < requested) {
            // fewer right digits than asked for
            belowMachine = true;
            precision = requested;
            maxPrecision = precision + extraPrecision;
            lost = Math.max(lost, machineLost);
          }
        }
        long needed = working;
        if (lost >= PrecisionLoss.THRESHOLD) {
          // every digit lost: twice the digits; else the digits which were lost in addition
          needed =
              lost >= working ? 2 * working + GUARD_DIGITS : precision + lost + GUARD_DIGITS;
        }
        final IExpr evaluated = result;
        final IExpr rounded = working > precision ? toPrecision(result, precision) : result;
        if (zero == null && lost >= working && rounded.isZero()) {
          zero = rounded;
        }
        // a periodic function's argument kept no digit after its radix point: evaluations which
        // agree may have rounded it to the same integer, Cos(10^90+1/3) to Cos(10^90)
        final boolean noFraction =
            !exactArguments && PrecisionLoss.periodicRounded(engine) >= working;
        boolean limit = false;
        if (needed > working) {
          if (previous != null && !noFraction && !rounded.isZero()
              && agree(previous, rounded, precision)) {
            // the loss did not reach the result: the one of the evaluation before is as good
            result = previous;
          } else if (working < maxPrecision) {
            // a machine number is no result for a precision whose digits it lost
            previous = belowMachine && working <= ParserConfig.MACHINE_PRECISION ? null : rounded;
            evaluatedBefore = previous == null ? null : evaluated;
            workingBefore = working;
            working = Math.min(needed, maxPrecision);
            engine.setNumericMode(true, working, significantFigures);
            continue;
          } else {
            limit = true;
            // Still no digit which is right: what is left of a difference that was zero is the
            // noise of its operands, and the difference is zero as far as can be seen
            result = zero != null && lost >= working - GUARD_DIGITS ? zero : rounded;
            if (noFraction && result.isNumber() && !result.isZero()) {
              // no digit is known: a zero of the size of the value, which a bounded function
              // keeps below 1
              result = zeroOfSize(((INumber) result).apcomplexValue());
            } else if (PrecisionLoss.periodicLost(engine) >= PrecisionLoss.THRESHOLD
                && previous instanceof INumber && result.isInexactNumber() && !result.isZero()) {
              // a periodic function lost digits: those in which the last two evaluations agree
              result = agreedDigits((INumber) previous, (INumber) result, precision);
            } else if (result.isNumber() && (result.isZero() || lost >= working)) {
              // zero to the accuracy which was reached: the digits of the precision on terms near
              // 10^20 leave an error near 10^(20-precision). An operand which lost every digit,
              // Log(1 + 3^-256) with 76 digits, leaves a result with the digits above that error,
              // none if it is no larger than the error.
              final double accuracy = TERM_SCALE_DEPTH.get()[0] > 0 ? maxPrecision
                  : maxPrecision - termScale(expr, engine);
              result = result.isZero() ? ApfloatNum.zero(accuracy)
                  : toAccuracy((INumber) result, accuracy, precision);
            }
          }
        } else {
          result = rounded;
          if (working > precision && working < maxPrecision
              && PrecisionLoss.isPartVanished(engine)) {
            // a part is zero, or too small for the digits of its number: (5+3*10^-40*I)^(1/3)
            final long digits = vanishedPartPrecision(expr, precision, maxPrecision);
            if (working < digits) {
              working = digits / 4 <= working ? digits : 4 * working;
              engine.setNumericMode(true, working, significantFigures);
              continue;
            }
          }
          final long inAll = PrecisionLoss.lostInAll(engine);
          if (inAll > lost && working - GUARD_DIGITS - precision < inAll && !rounded.isZero()) {
            // several operations lost digits. The losses of those which use the result of each
            // other add up: more digits than the largest loss may be missing
            final long more = working - workingBefore - WORD_DIGITS;
            final double right = evaluatedBefore == null || more <= 0L ? Double.NaN
                : rightDigits(evaluatedBefore, evaluated, more);
            if (Double.isNaN(right) || right < precision) {
              if (working < maxPrecision) {
                final long missing = Double.isNaN(right)
                    ? Math.min(inAll, 2 * (working - precision)) + precision - working
                    : (long) Math.ceil(precision - right);
                previous = rounded;
                evaluatedBefore = evaluated;
                workingBefore = working;
                working = Math.min(maxPrecision,
                    working + Math.max(missing, 0L) + WORD_DIGITS + GUARD_DIGITS);
                engine.setNumericMode(true, working, significantFigures);
                continue;
              }
              // no more digits for the result: those which an evaluation with more digits confirms
              engine.setNumericMode(true, working + 2 * WORD_DIGITS, significantFigures);
              result = agreedDigitsOf(
                  evalQuiet(exactAt.apply(working + 2 * WORD_DIGITS), engine), result, precision);
            }
          }
        }
        if (working > precision && !belowMachine) {
          engine.setNumericMode(true, precision, significantFigures);
        }
        if (messages && !quiet) {
          // the messages of the last evaluation are wanted: once more, aloud
          evalNumeric(exactAt.apply(belowMachine ? working : precision), engine);
        }
        if (belowMachine) {
          engine.setNumericMode(true, machinePrecision, significantFigures);
        }
        if (limit && extraPrecision > 0 && !PrecisionLoss.isLimitQuiet(engine)) {
          // Internal precision limit `1` reached while evaluating `2`.
          Errors.printMessage(S.N, "meprec",
              F.list(EvalEngine.maxExtraPrecisionText(), expr),
              engine);
        }
        return result;
      }
    } finally {
      if (machine) {
        PrecisionLoss.stopMachine(engine, beforeMachine);
      }
      PrecisionLoss.stop(engine, before);
      PrecisionLoss.restorePeriodic(engine, periodicBefore, roundedBefore);
      PrecisionLoss.restoreLostInAll(engine, lostInAllBefore);
      PrecisionLoss.restorePartVanished(engine, vanishedBefore);
    }
  }

  /**
   * The working precision up to which a part of a complex number is searched that is zero with
   * fewer digits. A part which is zero doesn't get any other value with more digits, so that
   * {@link EvalEngine#maxExtraPrecision()} alone, which can be any number, is no limit: beyond its
   * default the search goes on only as far as the numbers in the expression differ in size.
   */
  private static long vanishedPartPrecision(IExpr expr, long precision, long maxPrecision) {
    final long extra = Math.max(Config.MAX_EXTRA_PRECISION,
        PrecisionLoss.spreadOfNumbers(expr) + GUARD_DIGITS);
    return Math.min(maxPrecision, precision + extra);
  }

  /**
   * The numbers of a result which was calculated with more digits, with the precision. The digits
   * beyond the precision stay stored: the next operation uses them, and the printed number is
   * rounded with them.
   */
  private static IExpr toPrecision(IExpr result, final long precision) {
    if (result instanceof ApfloatNum) {
      if (((ApfloatNum) result).isMachineValue()) {
        // a machine number of the expression, N(N(x) + y, p) for example: it stays one
        return result;
      }
      return ApfloatNum.valueOf(ApfloatNumbers.cutToPrecision(((ApfloatNum) result).apfloatValue(), precision));
    }
    if (result instanceof ApcomplexNum) {
      final Apcomplex z = ((ApcomplexNum) result).apcomplexValue();
      // each part has the digits of the precision
      return ApcomplexNum
          .valueOf(new Apcomplex(ApfloatNumbers.cutToPrecision(z.real(), precision), ApfloatNumbers.cutToPrecision(z.imag(), precision)));
    }
    if (result.isAST()) {
      return result.replaceAll(x -> x.isArbitraryPrecisionNumber()
          ? toPrecision(x, precision)
          : F.NIL).orElse(result);
    }
    return result;
  }

  /**
   * Test if every argument of a function in the expression is a Gaussian integer of sums,
   * products and powers with non-negative integer exponents: its numeric value has no digit
   * after the radix point which a working precision could round away.
   */
  private static boolean hasExactArguments(IExpr expr) {
    if (!expr.isAST()) {
      return true;
    }
    final IAST ast = (IAST) expr;
    if (ast.isPower() && ast.base().isE()) {
      return isGaussianIntegerArithmetic(ast.exponent());
    }
    if (ast.isPlusTimesPower()) {
      return ast.forAll(N::hasExactArguments);
    }
    return ast.forAll(N::isGaussianIntegerArithmetic);
  }

  private static boolean isGaussianIntegerArithmetic(IExpr expr) {
    if (expr.isInteger()) {
      return true;
    }
    if (expr.isComplex()) {
      return ((IComplex) expr).re().isInteger() && ((IComplex) expr).im().isInteger();
    }
    if (expr.isPower()) {
      return expr.exponent().isInteger() && !expr.exponent().isNegative()
          && isGaussianIntegerArithmetic(expr.base());
    }
    if (expr.isPlus() || expr.isTimes()) {
      return ((IAST) expr).forAll(N::isGaussianIntegerArithmetic);
    }
    return false;
  }

  /**
   * A result with the digits above an absolute error of <code>10^-accuracy</code>, at most the
   * precision; a zero of that accuracy if it has none.
   */
  private static IExpr toAccuracy(INumber result, final double accuracy, final long precision) {
    final Apcomplex y = result.apcomplexValue();
    if (accuracy + ApfloatAccuracy.log10AbsOfLeadingDigits(y) < 1.0) {
      return ApfloatNum.zero(accuracy);
    }
    if (y.imag().signum() == 0) {
      final long digits = (long) Math.floor(accuracy + ApfloatAccuracy.log10AbsOfLeadingDigits(y));
      return digits >= precision ? result : ApfloatNum.valueOf(y.real().precision(digits));
    }
    return ApcomplexNum.valueOf(new Apcomplex(ApfloatAccuracy.agreedPart(y.real(), accuracy, precision),
        ApfloatAccuracy.agreedPart(y.imag(), accuracy, precision)));
  }

  /** A zero of the size of a number of which no digit is known; below 1 for a bounded function. */
  private static IExpr zeroOfSize(Apcomplex value) {
    return ApfloatNum.zero(Math.min(0.0, -(double) value.scale()));
  }

  /**
   * The digits of a result in which the evaluation with fewer working digits before agrees with
   * it, at most the precision. The difference of the two is an error of each part of a complex
   * result: a part much smaller than the other one has fewer of these digits.
   */
  private static IExpr agreedDigits(INumber before, INumber result, final long precision) {
    final Apcomplex y = result.apcomplexValue();
    final Apcomplex difference = y.subtract(before.apcomplexValue());
    if (difference.isZero()) {
      return result;
    }
    final double accuracy = Math.floor(-ApfloatAccuracy.log10AbsOfLeadingDigits(difference));
    if (accuracy + ApfloatAccuracy.log10AbsOfLeadingDigits(y) <= 0.0) {
      return zeroOfSize(y);
    }
    if (y.imag().signum() == 0) {
      final long agreed = (long) Math.floor(accuracy + ApfloatAccuracy.log10AbsOfLeadingDigits(y));
      return agreed >= precision ? result : ApfloatNum.valueOf(y.real().precision(agreed));
    }
    if (ApfloatAccuracy.agreedPart(y.real(), accuracy, precision) == y.real()
        && ApfloatAccuracy.agreedPart(y.imag(), accuracy, precision) == y.imag()) {
      return result;
    }
    return ApcomplexNum.valueOf(new Apcomplex(ApfloatAccuracy.agreedPart(y.real(), accuracy, precision),
        ApfloatAccuracy.agreedPart(y.imag(), accuracy, precision)));
  }

  /** {@link #agreedDigits(INumber, INumber, long)} for the numbers of two results. */
  private static IExpr agreedDigitsOf(IExpr other, IExpr result, final long precision) {
    if (other instanceof INumber && result instanceof INumber) {
      return result.isInexactNumber() ? agreedDigits((INumber) other, (INumber) result, precision)
          : result;
    }
    if (other.isAST() && result.isAST() && other.size() == result.size()
        && other.head().equals(result.head())) {
      IAST ast = (IAST) result;
      for (int i = 1; i < ast.size(); i++) {
        final IExpr arg = agreedDigitsOf(((IAST) other).get(i), ast.get(i), precision);
        if (arg != ast.get(i)) {
          ast = ast.setAtCopy(i, arg);
        }
      }
      return ast;
    }
    return result;
  }

  /**
   * The number of right digits of <code>result</code>, the smallest one of its numbers and their
   * parts. The error of an evaluation gets smaller by as many digits as its working precision gets
   * larger, so it is known from the difference to an evaluation with fewer working digits.
   *
   * @param more the digits by which the error of <code>result</code> is smaller
   * @return <code>NaN</code> if the results aren't numbers or expressions of the same structure
   */
  private static double rightDigits(IExpr before, IExpr result, final long more) {
    if (before instanceof INumber && result instanceof INumber) {
      final Apcomplex x = ((INumber) before).apcomplexValue();
      final Apcomplex y = ((INumber) result).apcomplexValue();
      final Apcomplex difference = y.subtract(x);
      if (difference.isZero() || y.isZero()) {
        return Double.POSITIVE_INFINITY;
      }
      final double accuracy = more - ApfloatAccuracy.log10AbsOfLeadingDigits(difference);
      // each part has its own error, and a part which is below it no digits: it is given with
      // the ones of the number
      return accuracy + ApfloatAccuracy.log10AbsOfLeadingDigits(y);
    }
    if (before.isAST() && result.isAST() && before.size() == result.size()
        && before.head().equals(result.head())) {
      double digits = Double.POSITIVE_INFINITY;
      for (int i = 1; i < result.size(); i++) {
        final double d =
            rightDigits(((IAST) before).get(i), ((IAST) result).get(i), more);
        if (Double.isNaN(d)) {
          return d;
        }
        digits = Math.min(digits, d);
      }
      return digits;
    }
    return before.equals(result) ? Double.POSITIVE_INFINITY : Double.NaN;
  }

  /**
   * Whether two results are the same in the digits of the precision: numbers which differ by no
   * more than the last digit, in expressions which are equal otherwise.
   */
  private static boolean agree(IExpr a, IExpr b, final long precision) {
    if (a instanceof INumber && b instanceof INumber) {
      if (!a.isInexactNumber() || !b.isInexactNumber()) {
        return a.equals(b);
      }
      final Apcomplex x = ((INumber) a).apcomplexValue();
      final Apcomplex y = ((INumber) b).apcomplexValue();
      final Apcomplex difference = x.subtract(y);
      if (difference.isZero()) {
        return true;
      }
      // less than two units of the last digit of the larger number
      final long last = Math.max(x.scale(), y.scale()) - precision;
      if (!ApfloatAccuracy.withinUnits(ApcomplexMath.abs(difference.precision(10)), last)) {
        return false;
      }
      // a part which is not noise below that digit has the digits of the precision itself: an
      // imaginary part 0.6 next to a real part 10^10
      return ApfloatAccuracy.partAgrees(x.real(), y.real(), difference.real(), last, precision)
          && ApfloatAccuracy.partAgrees(x.imag(), y.imag(), difference.imag(), last, precision);
    }
    if (a.isAST() && b.isAST()) {
      final IAST x = (IAST) a;
      final IAST y = (IAST) b;
      if (x.size() != y.size()) {
        return false;
      }
      for (int i = 0; i < x.size(); i++) {
        if (!agree(x.get(i), y.get(i), precision)) {
          return false;
        }
      }
      return true;
    }
    return a.equals(b);
  }

}
