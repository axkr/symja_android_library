package org.matheclipse.core.eval;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.apfloat.Apfloat;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.RealNumberComparison;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IComparatorFunction;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IExpr.COMPARE_TERNARY;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.ITernaryComparator;
import org.matheclipse.parser.client.ParserConfig;

public class CompareUtil {
  public static IComparatorFunction CONST_EQUAL;
  public static ITernaryComparator CONST_GREATER;
  public static ITernaryComparator CONST_LESS;
  public static ITernaryComparator CONST_GREATER_EQUAL;
  public static ITernaryComparator CONST_LESS_EQUAL;

  /** {@link #compareNumeric(IExpr, IExpr, EvalEngine)} has no answer for the two operands. */
  public static final int NOT_COMPARABLE = Integer.MIN_VALUE;

  /**
   * {@link #numericSign(IExpr, EvalEngine)} found a real value which it could not tell from zero
   * with the precision it uses.
   */
  public static final int UNCERTAIN = Integer.MIN_VALUE + 1;

  /** The two precisions at which a difference of two exact operands is examined. */
  private static final long LOW_DIGITS = 70;

  private static final long HIGH_DIGITS = 140;

  /**
   * The precisions for elementary functions whose values agree at {@link #HIGH_DIGITS}:
   * <code>1-Tanh(222)</code> is about <code>10^(-193)</code>.
   */
  private static final long LOW_ELEMENTARY_DIGITS = 230;

  private static final long HIGH_ELEMENTARY_DIGITS = 256;

  /**
   * Compare two real numeric operands as <code>Less</code>, <code>Greater</code> and
   * <code>Equal</code> do. Every relational built-in derives its answer from this one result, so
   * that <code>a&lt;b</code>, <code>a==b</code> and <code>a&gt;b</code> never contradict each
   * other.
   * <ul>
   * <li>next to an inexact number the other operand is taken at the precision of that number, and
   * inexact numbers which differ only in their last 7 bits are equal
   * ({@link RealNumberComparison#compareWithTolerance(IReal, IReal)})
   * <li>two exact operands are compared at machine precision first. Where the machine values cannot
   * tell - they are equal, differ by a residue only, or an intermediate value left the machine
   * range - the operands are evaluated with arbitrary precision.
   * </ul>
   * <code>General::munfl</code> is not printed for an operand, because its machine value isn't the
   * result of the comparison.
   *
   * @return <code>-1, 0, 1</code> or {@link #NOT_COMPARABLE} if the operands aren't two real
   *         numeric values
   */
  public static int compareNumeric(final IExpr a0, final IExpr a1, EvalEngine engine) {
    return compareNumeric(a0, a1, false, engine);
  }

  /**
   * The sign of a real numeric expression: <code>-1, 0, 1</code>, {@link #NOT_COMPARABLE} if it
   * isn't a real numeric value, or {@link #UNCERTAIN} if it cannot be told from zero with the
   * precision used. In contrast to a comparison, which calls such a value equal to zero, a sign is
   * only answered when it is certain.
   */
  public static int numericSign(final IExpr x, EvalEngine engine) {
    if (x.isReal()) {
      return x.isNaN() ? NOT_COMPARABLE : ((IReal) x).complexSign();
    }
    return compareNumeric(x, F.C0, true, engine);
  }

  /**
   * The sign of a real numeric expression as {@link #numericSign(IExpr, EvalEngine)} gives it; a
   * value which cannot be told from zero is decided exactly if it is an algebraic number, a
   * combination of rationals and their radicals: <code>Sqrt(5+2*Sqrt(6))-Sqrt(2)-Sqrt(3)</code> is
   * <code>0</code>, whatever the rounding errors of its numeric values are. <code>GoldenRatio</code>
   * is such a radical. A value with other constants is <code>0</code> if its expanded form is:
   * <code>(-4-4*Pi)/4+(4+4*Pi)/4</code>.
   */
  public static int numericSignOrExactZero(final IExpr x, EvalEngine engine) {
    final int sign = numericSign(x, engine);
    if (sign != UNCERTAIN) {
      return sign;
    }
    final IExpr radical = F.subst(x, S.GoldenRatio, GOLDEN_RATIO_RADICAL);
    if (isRadicalExpression(radical)) {
      final IExpr reduced = engine.evalQuiet(F.RootReduce(radical));
      if (reduced.isZero()) {
        return 0;
      }
    } else if (x.isPlus() || x.isTimes()) {
      final IExpr expanded =
          TimeLimits.callOrNil(engine, () -> engine.evalQuiet(F.ExpandAll(x)), EXPAND_MILLIS);
      if (expanded.isZero()) {
        return 0;
      }
    }
    return sign;
  }

  /** <code>GoldenRatio</code> as a radical: <code>(1+Sqrt(5))/2</code>. */
  private static final IExpr GOLDEN_RATIO_RADICAL = F.Times(F.C1D2, F.Plus(F.C1, F.CSqrt5));

  /** The time for expanding a value whose sign the numeric evaluation can't tell. */
  private static final long EXPAND_MILLIS = 1000L;

  /** Is <code>x</code> built from rationals with sums, products and rational powers? */
  private static boolean isRadicalExpression(IExpr x) {
    if (x.isRational()) {
      return true;
    }
    if (x.isPower()) {
      return x.exponent().isRational() && isRadicalExpression(x.base());
    }
    if (x.isPlus() || x.isTimes()) {
      return ((IAST) x).forAll(CompareUtil::isRadicalExpression);
    }
    return false;
  }

  /**
   * The sign of <code>a0 - a1</code> for two real numeric operands, with the certainty of
   * {@link #numericSign(IExpr, EvalEngine)}: the difference is only evaluated when the machine
   * values of the operands cannot tell them apart.
   */
  public static int numericSign(final IExpr a0, final IExpr a1, EvalEngine engine) {
    if (a1.isZero()) {
      return numericSign(a0, engine);
    }
    return compareNumeric(a0, a1, true, engine);
  }

  /**
   * The sign of an exact real numeric expression for <code>Abs</code>: by its machine value, if
   * that is clearly no rounding error, otherwise by one evaluation with {@link #SIGN_DIGITS}
   * digits, whose value has to keep {@link #SIGN_KEPT_DIGITS} of them after the digits which the
   * cancellations of the evaluation lose. So the difference of two nearly equal numbers is told
   * from zero, as long as it is not smaller than the numbers by more than 34 orders of magnitude.
   * <code>Abs</code> works with less extra precision than {@link #numericSign(IExpr, EvalEngine)},
   * which decides <code>Sign</code> and <code>Positive</code>: <code>Abs(x)</code> of
   * <code>x=Sqrt(3)+Sqrt(5)-Sqrt(8+2*Sqrt(15))+10^(-35)</code> stays unevaluated, while
   * <code>Sign(x)</code> is <code>1</code>. The difference between a function and its limit at
   * infinity, like <code>Tanh(400)-1</code>, needs no digits.
   *
   * @param x an expression without inexact numbers
   * @param value the machine value of <code>x</code>
   * @return <code>-1, 0, 1</code>, {@link #NOT_COMPARABLE} if the arbitrary precision value of
   *         <code>x</code> isn't a real number, or {@link #UNCERTAIN} if its sign can't be told
   *         with the extra precision
   */
  public static int absSign(final IExpr x, final IReal value, EvalEngine engine) {
    final int sign = value.complexSign();
    if (sign != 0 && (value instanceof ApfloatNum
        || !isResidue(x, true, value, F.C0, false, F.C0, engine))) {
      // an arbitrary precision value is the one of an underflow, calculated with enough digits
      return sign;
    }
    final int limitSign = asymptoteSign(x, engine);
    return limitSign != 0 ? limitSign : extraPrecisionSign(x, engine);
  }

  /** The digits of the evaluation which decides a sign the machine value cannot tell. */
  private static final long SIGN_DIGITS = 50;

  /**
   * The digits of that evaluation which have to remain after its cancellations: those of a machine
   * number.
   */
  private static final long SIGN_KEPT_DIGITS = ParserConfig.MACHINE_PRECISION;

  /**
   * The sign of <code>x</code> from one evaluation with {@link #SIGN_DIGITS} digits, which tracks
   * the digits its sums lose.
   */
  private static int extraPrecisionSign(final IExpr x, EvalEngine engine) {
    final boolean oldNumericMode = engine.isNumericMode();
    final long oldPrecision = engine.getNumericPrecision();
    final int oldSignificantFigures = engine.getSignificantFigures();
    final boolean quiet = engine.isQuietMode();
    final long tracked = PrecisionLoss.start(engine);
    engine.suspendSignificance();
    try {
      engine.setQuietMode(true);
      engine.setNumericMode(true, SIGN_DIGITS, (int) SIGN_DIGITS);
      final IExpr value = engine.evalWithoutNumericReset(x);
      if (value.isRational()) {
        return ((IRational) value).complexSign();
      }
      if (!(value instanceof ApfloatNum)) {
        return NOT_COMPARABLE;
      }
      if (value.isZero() || PrecisionLoss.lost(engine) > SIGN_DIGITS - SIGN_KEPT_DIGITS) {
        return UNCERTAIN;
      }
      return ((ApfloatNum) value).complexSign();
    } finally {
      engine.resumeSignificance();
      PrecisionLoss.stop(engine, tracked);
      engine.setQuietMode(quiet);
      engine.setNumericMode(oldNumericMode, oldPrecision, oldSignificantFigures);
    }
  }

  /**
   * Print <code>N::meprec</code> for an expression whose sign can't be told with the extra
   * precision.
   *
   * @return {@link F#NIL}
   */
  public static IExpr printSignUncertain(final IExpr x, EvalEngine engine) {
    // Internal precision limit `1` reached while evaluating `2`.
    return Errors.printMessage(S.N, "meprec",
        F.list(EvalEngine.maxExtraPrecisionText(), x),
        engine);
  }

  /**
   * The order of two real numeric operands for a selection like <code>Min</code> or
   * <code>Max</code>: as {@link #compareNumeric(IExpr, IExpr, EvalEngine)}, but two numbers are
   * ordered by their value without a tolerance, so that the smaller one of two nearly equal numbers
   * can be told.
   */
  public static int orderNumeric(final IExpr a0, final IExpr a1, EvalEngine engine) {
    if (a0.isReal() && a1.isReal()) {
      return a0.isNaN() || a1.isNaN() ? NOT_COMPARABLE
          : RealNumberComparison.order((IReal) a0, (IReal) a1);
    }
    return compareNumeric(a0, a1, engine);
  }

  /**
   * Whether <code>x</code> is zero for a geometric test: an inexact number of the size of a
   * rounding error counts as zero, where <code>Equal</code> takes only zero for equal to zero.
   */
  public static boolean isNumericZero(final IExpr x, EvalEngine engine) {
    if (x.isInexactNumber()) {
      return ((INumber) x).isZero(Config.DEFAULT_EQUALS_TOLERANCE);
    }
    return engine.evaluate(F.Equal(x, F.C0)).isTrue();
  }

  /**
   * Whether two numbers, at least one of them complex, are equal as <code>Equal</code> sees them:
   * the real parts and the imaginary parts are compared separately, each with the tolerance of real
   * numbers. So <code>1.+2.^-48*I</code> is not equal to <code>1.</code>, because zero is equal to
   * zero only.
   */
  public static boolean isEqualWithTolerance(final INumber a, final INumber b) {
    return RealNumberComparison.compareWithTolerance(a.re(), b.re()) == 0
        && RealNumberComparison.compareWithTolerance(a.im(), b.im()) == 0;
  }

  private static int compareNumeric(final IExpr a0, final IExpr a1, boolean certain,
      EvalEngine engine) {
    final boolean function0 = !a0.isNumber() && a0.isNumericFunction(true);
    final boolean function1 = !a1.isNumber() && a1.isNumericFunction(true);
    if (!(function0 || a0.isReal()) || !(function1 || a1.isReal())) {
      return NOT_COMPARABLE;
    }
    final boolean exact0 = function0 ? a0.isFree(x -> x.isInexactNumber(), false) : a0.isRational();
    final boolean exact1 = function1 ? a1.isFree(x -> x.isInexactNumber(), false) : a1.isRational();
    // N(expr, digits) leaves its digits as the number of figures to display
    final boolean oldNumericMode = engine.isNumericMode();
    final long oldPrecision = engine.getNumericPrecision();
    final int oldSignificantFigures = engine.getSignificantFigures();
    try (MachineUnderflow.Quiet quiet = engine.machineUnderflow().quiet()) {
      IExpr v0 = function0 ? numericValue(a0, exact0, a1, engine) : a0;
      IExpr v1 = function1 ? numericValue(a1, exact1, v0, engine) : a1;
      if (function0 && v1 instanceof ApfloatNum && !(v0 instanceof ApfloatNum) && v0.isReal()) {
        // the partner turned out to be an arbitrary precision number
        v0 = numericValue(a0, exact0, v1, engine);
      }
      if (!v0.isReal() || !v1.isReal() || v0.isNaN() || v1.isNaN()) {
        return NOT_COMPARABLE;
      }
      int c = RealNumberComparison.compareWithTolerance((IReal) v0, (IReal) v1);
      if ((function0 || function1) && exact0 && exact1
          && (c == 0 || isResidue(a0, function0, v0, a1, function1, v1, engine))) {
        if (!a1.isZero()) {
          // the difference may be simpler than its operands: Pi^1000+1 against Pi^1000
          IExpr difference = engine.evaluate(F.Subtract(a0, a1));
          if (difference.isRational()) {
            return ((IRational) difference).complexSign();
          }
          if (difference.isFree(x -> x.isInexactNumber(), false)) {
            int d = compareNumeric(difference, F.C0, certain, engine);
            if (d != NOT_COMPARABLE) {
              return d;
            }
          }
        }
        return comparePrecise(a0, function0, a1, function1, certain, engine);
      }
      return c;
    } finally {
      if (function0 || function1) {
        engine.setNumericMode(oldNumericMode, oldPrecision, oldSignificantFigures);
      }
    }
  }

  /**
   * The numeric value of an operand of a comparison: at the precision of an arbitrary precision
   * partner, else at machine precision. If an intermediate machine value of an exact operand
   * underflowed, as in <code>E^(-1000)*Pi^1000</code>, or the value is beyond the double range, the
   * machine result is not the value of the operand and it is evaluated with arbitrary precision.
   */
  private static IExpr numericValue(IExpr a, boolean exact, IExpr partner, EvalEngine engine) {
    if (partner instanceof ApfloatNum) {
      long precision = ((ApfloatNum) partner).precision();
      if (precision <= Config.MAX_PRECISION_APFLOAT) {
        return engine.evalN(a, Math.max(precision, ParserConfig.MACHINE_PRECISION));
      }
    }
    final long underflows = engine.machineUnderflow().count();
    IExpr value = engine.evalN(a);
    if (exact && (engine.machineUnderflow().count() != underflows
        || value.isReal() && !(value instanceof ApfloatNum)
            && Double.isInfinite(((IReal) value).doubleValue()))) {
      IExpr precise = engine.evalN(a, LOW_DIGITS);
      if (precise.isReal()) {
        return precise;
      }
    }
    return value;
  }

  /**
   * Whether the machine values of two exact operands differ by no more than the rounding error of a
   * cancellation can be: relative to the largest term of a sum, as in
   * <code>(E+Pi)^2-E^2-Pi^2-2*E*Pi</code> whose machine value is <code>-1.4*10^-14</code>.
   */
  private static boolean isResidue(IExpr a0, boolean function0, IExpr v0, IExpr a1,
      boolean function1, IExpr v1, EvalEngine engine) {
    final double d0 = ((IReal) v0).doubleValue();
    final double d1 = ((IReal) v1).doubleValue();
    final double difference = Math.abs(d0 - d1);
    if (!Double.isFinite(difference)) {
      // an operand beyond the double range: it can be the rounding error of a sum, if there is one
      // with terms or factors of this size
      return function0 && Double.isInfinite(largestTerm(a0, engine))
          || function1 && Double.isInfinite(largestTerm(a1, engine));
    }
    if (difference < Config.DEFAULT_EQUALS_TOLERANCE) {
      return true;
    }
    double scale = Math.max(Math.abs(d0), Math.abs(d1));
    if (function0) {
      scale = Math.max(scale, largestTerm(a0, engine));
    }
    if (function1) {
      scale = Math.max(scale, largestTerm(a1, engine));
    }
    return difference <= 1.0e-10 * scale;
  }

  /**
   * The largest absolute machine value of the terms of a sum, <code>0.0</code> for no sum. For a
   * product with a sum among its factors the product of the sizes of the factors, each the size of
   * its largest term: the cancellation in <code>10^20*(Pi-80143857/25510582)</code> is relative to
   * <code>10^20*Pi</code>.
   */
  private static double largestTerm(IExpr a, EvalEngine engine) {
    if (a.isTimes() && ((IAST) a).exists(IExpr::isPlus)) {
      IAST times = (IAST) a;
      double product = 1.0;
      for (int i = 1; i < times.size(); i++) {
        IExpr factor = times.get(i);
        double size = factor.isPlus() ? largestTerm(factor, engine) : 0.0;
        IExpr value = engine.evalNumericFunction(factor);
        if (value.isNumber()) {
          size = Math.max(size, ((INumber) value).abs().evalf());
        }
        if (size == 0.0) {
          return 0.0;
        }
        product *= size;
      }
      // beyond the double range everything can be the rest of a cancellation
      return product;
    }
    double scale = 0.0;
    if (a.isPlus()) {
      IAST plus = (IAST) a;
      for (int i = 1; i < plus.size(); i++) {
        // a term which is a product with a sum has the size of its largest terms
        double abs = plus.get(i).isTimes() ? largestTerm(plus.get(i), engine) : 0.0;
        IExpr term = engine.evalNumericFunction(plus.get(i));
        if (term.isNumber()) {
          abs = Math.max(abs, ((INumber) term).abs().evalf());
        }
        if (abs > scale) {
          scale = abs;
        }
      }
    }
    return scale;
  }

  /**
   * Compare two exact operands with arbitrary precision. A difference which shrinks with the
   * precision is the rounding error of a cancellation and the operands are equal:
   * <code>Sqrt(2)*Sqrt(3)==Sqrt(6)</code>. A difference which keeps its size is real, however
   * small: <code>Pi^(-100)&lt;E^(-100)</code>.
   *
   * @param certain answer {@link #NOT_COMPARABLE} instead of <code>0</code>, if the operands could
   *        not be told apart
   */
  private static int comparePrecise(IExpr a0, boolean function0, IExpr a1, boolean function1,
      boolean certain, EvalEngine engine) {
    final int same = certain ? UNCERTAIN : 0;
    final int c =
        comparePrecise(a0, function0, a1, function1, same, LOW_DIGITS, HIGH_DIGITS, engine);
    if (c == same && a1.isZero()) {
      final int sign = asymptoteSign(a0, engine);
      if (sign != 0) {
        return sign;
      }
    }
    if (c == same && HIGH_ELEMENTARY_DIGITS <= Config.MAX_PRECISION_APFLOAT
        && !(isRadicalExpression(a0) && isRadicalExpression(a1)) && isElementary(a0)
        && isElementary(a1)) {
      return comparePrecise(a0, function0, a1, function1, same, LOW_ELEMENTARY_DIGITS,
          HIGH_ELEMENTARY_DIGITS, engine);
    }
    return c;
  }

  /**
   * The sign of a difference like <code>Tanh(400)-1</code> between the value of a monotonic function
   * and its limit at infinity, which it doesn't reach: <code>-1&lt;Tanh(u)&lt;1</code>,
   * <code>-1&lt;Erf(u)&lt;1</code>, <code>-Pi/2&lt;ArcTan(u)&lt;Pi/2</code> and
   * <code>Coth(u)&gt;1</code> for positive <code>u</code>.
   *
   * @return <code>0</code> if <code>x</code> isn't such a difference
   */
  private static int asymptoteSign(IExpr x, EvalEngine engine) {
    if (!x.isPlus() || x.argSize() != 2) {
      return 0;
    }
    for (int i = 1; i <= 2; i++) {
      final IExpr constant = x.getAt(i);
      final IExpr term = x.getAt(3 - i);
      final boolean negated =
          term.isTimes() && term.argSize() == 2 && term.first().isMinusOne();
      final IExpr function = negated ? term.second() : term;
      if (!function.isAST1()) {
        continue;
      }
      final IExpr head = function.head();
      final IExpr limit = head == S.ArcTan ? F.CPiHalf
          : head == S.Tanh || head == S.Coth || head == S.Erf ? F.C1 : F.NIL;
      if (limit.isNIL()) {
        continue;
      }
      final int argumentSign = numericSign(function.first(), engine);
      if (argumentSign != 1 && argumentSign != -1) {
        continue;
      }
      final int side = negated ? -argumentSign : argumentSign;
      if (constant.equals(side > 0 ? engine.evaluate(F.Negate(limit)) : limit)) {
        return head == S.Coth ? side : -side;
      }
    }
    return 0;
  }

  /** Is <code>x</code> built from numbers and constants with elementary functions? */
  private static boolean isElementary(IExpr x) {
    if (x.isAST()) {
      return (x.isPlus() || x.isTimes() || x.isPower() || ELEMENTARY_HEADS.contains(x.head()))
          && ((IAST) x).forAll(CompareUtil::isElementary);
    }
    return x.isNumericFunction(true);
  }

  private static final Set<IExpr> ELEMENTARY_HEADS = Set.of(S.Log, S.Sin, S.Cos, S.Tan, S.Cot,
      S.Sec, S.Csc, S.Sinh, S.Cosh, S.Tanh, S.Coth, S.Sech, S.Csch, S.ArcSin, S.ArcCos, S.ArcTan,
      S.ArcCot, S.ArcSinh, S.ArcCosh, S.ArcTanh, S.ArcCoth);

  /**
   * Compare two exact operands with their values at two precisions.
   *
   * @param same the answer if the operands could not be told apart
   */
  private static int comparePrecise(IExpr a0, boolean function0, IExpr a1, boolean function1,
      int same, long lowDigits, long highDigits, EvalEngine engine) {
    // the digits of long exact numbers, which a difference can cancel, come in addition
    final long size =
        Math.max(PrecisionLoss.digitsOfNumbers(a0), PrecisionLoss.digitsOfNumbers(a1));
    final long longNumbers =
        size > LONG_NUMBER_DIGITS && size <= Config.MAX_EXTRA_PRECISION_LIMIT ? size : 0L;
    IExpr high0 = function0 ? preciseValue(a0, highDigits, longNumbers, engine) : a0;
    IExpr high1 = function1 ? preciseValue(a1, highDigits, longNumbers, engine) : a1;
    if (!isPrecise(high0) || !isPrecise(high1)) {
      // no arbitrary precision value: a machine residue counts as zero
      return same;
    }
    int c = RealNumberComparison.compareWithTolerance((IReal) high0, (IReal) high1);
    if (c == 0) {
      return same;
    }
    // the lower precision is only needed to see whether a difference shrinks
    IExpr low0 = function0 ? preciseValue(a0, lowDigits, longNumbers, engine) : a0;
    IExpr low1 = function1 ? preciseValue(a1, lowDigits, longNumbers, engine) : a1;
    if (!isPrecise(low0) || !isPrecise(low1)) {
      return same;
    }
    Apfloat low = RealNumberComparison.absoluteDifference((IReal) low0, (IReal) low1, highDigits);
    Apfloat high =
        RealNumberComparison.absoluteDifference((IReal) high0, (IReal) high1, 2 * highDigits);
    if (low.signum() == 0 || high.signum() == 0 || high.scale() < low.scale() - 5) {
      return same;
    }
    return c;
  }

  /** The digits of an exact number from which on a comparison takes more digits for them. */
  private static final long LONG_NUMBER_DIGITS = 20;

  private static IExpr preciseValue(IExpr a, long digits, long longNumbers, EvalEngine engine) {
    return longNumbers == 0L ? engine.evalN(a, digits)
        : engine.evalExactN(a, digits + longNumbers);
  }

  private static boolean isPrecise(IExpr value) {
    return value instanceof ApfloatNum || value.isRational();
  }

  private static final Set<ISymbol> LOGIC_EQUATION_HEADS =
      Collections.newSetFromMap(new IdentityHashMap<ISymbol, Boolean>(29));

  private static final Set<ISymbol> PLUS_LOGIC_EQUATION_HEADS =
      Collections.newSetFromMap(new IdentityHashMap<ISymbol, Boolean>(29));

  private static final Set<ISymbol> LIST_LOGIC_EQUATION_HEADS =
      Collections.newSetFromMap(new IdentityHashMap<ISymbol, Boolean>(29));

  static {
    ISymbol[] logicEquationHeads = {S.And, S.Or, S.Xor, S.Nand, S.Nor, S.Not, S.Implies,
        S.Equivalent, S.Equal, S.Unequal, S.Less, S.Greater, S.LessEqual, S.GreaterEqual};
    for (int i = 0; i < logicEquationHeads.length; i++) {
      CompareUtil.LOGIC_EQUATION_HEADS.add(logicEquationHeads[i]);
    }
    CompareUtil.PLUS_LOGIC_EQUATION_HEADS.addAll(CompareUtil.LOGIC_EQUATION_HEADS);
    CompareUtil.PLUS_LOGIC_EQUATION_HEADS.add(S.Plus);
    CompareUtil.LIST_LOGIC_EQUATION_HEADS.addAll(CompareUtil.LOGIC_EQUATION_HEADS);
    CompareUtil.LIST_LOGIC_EQUATION_HEADS.add(S.List);
  }

  /**
   * Transform the {@link S#Inequality} AST to an {@link S#And} expression.
   *
   * @param ast an {@link S#Inequality} AST with <code>size() &gt;= 4</code>.
   * @return
   */
  public static IAST inequality2And(final IAST ast) {
    IASTAppendable result = F.And();
    for (int i = 3; i < ast.size(); i += 2) {
      result.append(F.binaryAST2(ast.get(i - 1), ast.get(i - 2), ast.get(i)));
    }
    return result;
  }

  /**
   * Test if <code>Complex(re, im)</code> inserted into the arguments of the function and evaluated
   * approximates <code>0</code>.
   *
   * <ul>
   * <li><code>IExpr.COMPARE_TERNARY.TRUE</code> if the result approximates <code>0</code>
   * <li><code>IExpr.COMPARE_TERNARY.FALSE</code> if the result is a number and doesn't approximate
   * <code>0</code>
   * <li><code>IExpr.COMPARE_TERNARY.UNDECIDABLE</code> if the result isn't a number
   * </ul>
   *
   * @param function the function which should be evaluate for the <code>variables</code>
   * @param variables variables the symbols which will be replaced by <code>Complex(re, im)</code>
   *        to evaluate <code>function</code>
   * @param engine
   * @return
   */
  public static IExpr.COMPARE_TERNARY isPossibeZero(IAST function, IAST variables,
      EvalEngine engine) {
    return isPossibleZeroAtRandomPoint(function, variables, false, new IExpr[1], engine);
  }

  /**
   * Functions which the test near the origin evaluates: <code>AppellF1</code> and
   * <code>Hypergeometric2F1</code>, whose series converge there, and integer powers.
   */
  private static boolean isSeriesNearOrigin(IExpr h) {
    return h.isAST(S.AppellF1) || h.isAST(S.Hypergeometric2F1)
        || (h.isPower() && h.exponent().isInteger());
  }

  /**
   * <code>expr</code> with each <code>AppellF1(a, b1, b2, c, x, y)</code> in a canonical form: the
   * pairs <code>(b1, x)</code> and <code>(b2, y)</code> in canonical order, which the symmetry
   * <code>AppellF1(a, b1, b2, c, x, y) == AppellF1(a, b2, b1, c, y, x)</code> allows, and
   * <code>Hypergeometric2F1(a, b1, c, x)</code> for <code>b2 == 0</code> or <code>y == 0</code>.
   *
   * @return <code>expr</code> itself if nothing changes
   */
  private static IExpr canonicalAppellF1(IExpr expr) {
    return expr.replaceAll(h -> {
      if (!h.isAST(S.AppellF1, 7)) {
        return F.NIL;
      }
      IAST f = (IAST) h;
      IExpr a = f.arg1();
      IExpr b1 = f.arg2();
      IExpr b2 = f.arg3();
      IExpr c = f.arg4();
      IExpr x = f.arg5();
      IExpr y = f.get(6);
      if (b2.isZero() || y.isZero()) {
        return F.Hypergeometric2F1(a, b1, c, x);
      }
      if (b1.isZero() || x.isZero()) {
        return F.Hypergeometric2F1(a, b2, c, y);
      }
      if (F.List(b1, x).compareTo(F.List(b2, y)) > 0) {
        return F.AppellF1(a, b2, b1, c, y, x);
      }
      return F.NIL;
    }).orElse(expr);
  }

  /**
   * The arguments in which the series of the <code>AppellF1</code> and
   * <code>Hypergeometric2F1</code> calls in <code>function</code> are expanded.
   */
  private static java.util.List<IExpr> seriesArguments(IExpr function) {
    final java.util.List<IExpr> seriesArguments = new java.util.ArrayList<IExpr>();
    function.isFreeAST(h -> {
      if (h.isAST(S.AppellF1, 7)) {
        seriesArguments.add(((IAST) h).get(5));
        seriesArguments.add(((IAST) h).get(6));
      } else if (h.isAST(S.Hypergeometric2F1, 5)) {
        seriesArguments.add(((IAST) h).get(4));
      }
      return false;
    });
    return seriesArguments;
  }

  /**
   * The variables of <code>function</code> which occur only in the parameters of its
   * <code>AppellF1</code> and <code>Hypergeometric2F1</code> calls: neither in an argument in
   * which a series is expanded nor outside of these calls. Only these may be sampled away from
   * the negative real axis; a variable outside of the calls, as <code>w</code> in
   * <code>(Sqrt(w^2)-w)*AppellF1(...)</code>, needs values in every quadrant.
   */
  private static IAST parameterVariables(IExpr function, IAST variables,
      java.util.List<IExpr> seriesArguments) {
    final IAST seriesVariables =
        new VariablesSet(F.List(seriesArguments.toArray(new IExpr[0]))).getVarList();
    final IExpr outside = function
        .replaceAll(h -> h.isAST(S.AppellF1, 7) || h.isAST(S.Hypergeometric2F1, 5) ? F.C1 : F.NIL)
        .orElse(function);
    final IAST outsideVariables = new VariablesSet(outside).getVarList();
    final IASTAppendable result = F.ListAlloc(variables.argSize());
    for (IExpr v : variables) {
      if (!seriesVariables.contains(v) && !outsideVariables.contains(v)) {
        result.append(v);
      }
    }
    return result;
  }

  /**
   * The variables of <code>function</code> which occur in an argument of its
   * <code>AppellF1</code> or <code>Hypergeometric2F1</code> calls. The others don't change how
   * fast a series converges, and they are sampled like the variables of any other function.
   */
  private static IAST seriesCallVariables(IExpr function, IAST variables) {
    final IASTAppendable calls = F.ListAlloc();
    function.isFreeAST(h -> {
      if (h.isAST(S.AppellF1, 7) || h.isAST(S.Hypergeometric2F1, 5)) {
        calls.append(h);
      }
      return false;
    });
    final IAST callVariables = new VariablesSet(calls).getVarList();
    final IASTAppendable result = F.ListAlloc(variables.argSize());
    for (IExpr v : variables) {
      if (callVariables.contains(v)) {
        result.append(v);
      }
    }
    return result;
  }

  /**
   * An exact point at which every series argument is inside the circle with radius 0.6, for the
   * precise samples of a function with <code>AppellF1</code> or <code>Hypergeometric2F1</code>:
   * far outside of it a value with 40 digits takes seconds. The variables which occur only in
   * parameters get a real part from 0.3 to 1.3, away from the poles at 0, -1, -2, ...
   *
   * @param parameterVariables the variables which occur only in parameters
   * @param real whether the point is real
   * @return {@link F#NIL} if no such point is found
   */
  private static @AllowNIL IAST seriesSamplePoint(IAST variables, IAST parameterVariables,
      java.util.List<IExpr> seriesArguments, boolean real, ThreadLocalRandom random,
      IASTAppendable machineRules, EvalEngine engine) {
    for (int draw = 0; draw < 200; draw++) {
      IASTAppendable rules = F.ListAlloc(variables.argSize());
      for (IExpr v : variables) {
        IRational re;
        IRational im;
        if (!parameterVariables.contains(v)) {
          re = F.QQ(random.nextInt(-15, 16), 13);
          im = F.QQ(random.nextInt(-15, 16), 17);
        } else {
          re = F.QQ(random.nextInt(4, 18), 13);
          im = F.QQ(random.nextInt(-8, 9), 17);
        }
        rules.append(F.Rule(v, real ? re : F.CC(re, im)));
      }
      boolean inside = true;
      for (int k = 0; inside && k < seriesArguments.size(); k++) {
        double radius = engine.evalQuiet(F.N(F.Abs(F.subst(seriesArguments.get(k), rules))))
            .evalfNaN();
        inside = radius < 0.6;
      }
      if (inside) {
        if (machineRules != null) {
          for (IExpr rule : rules) {
            machineRules.append(F.Rule(rule.first(), engine.evalQuiet(F.N(rule.second()))));
          }
        }
        return rules;
      }
    }
    return F.NIL;
  }

  /** The number of sample points near the origin. */
  private static final int NEAR_ORIGIN_SAMPLES = 12;

  /** The time the numeric value at one sample point may take. */
  private static final long SAMPLE_MILLIS = 1000L;

  /**
   * The zero test for an expression with <code>AppellF1</code>, whose numeric value is computed
   * from its series: at the points which the other tests use (0, 1, -1, the imaginary unit and
   * random numbers up to 100) the series does not converge or takes very long. Here the
   * variables get random complex numbers for which every argument of a series is well inside
   * the unit circle. A sample which has no numeric value in time decides nothing.
   *
   * @return <code>FALSE</code> if one sample is not zero, <code>TRUE</code> if two thirds of the
   *         samples are zero, <code>UNDECIDABLE</code> otherwise
   */
  private static IExpr.COMPARE_TERNARY isPossibleZeroNearOrigin(IAST function, IAST variables,
      EvalEngine engine) {
    final ThreadLocalRandom tlr = ThreadLocalRandom.current();
    final long millis =
        (long) (SAMPLE_MILLIS * org.matheclipse.core.basic.MachineProfile.getScale());
    int zeros = 0;
    int undecided = 0;
    // the arguments in which the series are expanded
    final java.util.List<IExpr> seriesArguments = seriesArguments(function);
    // the variables which occur only in the parameters: values with a real part from 0.3 to 1.3
    // keep away from the poles at 0, -1, -2, ... where a series converges slowly
    final IAST parameterVariables = parameterVariables(function, variables, seriesArguments);
    for (int i = 0; i < NEAR_ORIGIN_SAMPLES; i++) {
      // a point at which every series argument is well inside the unit circle
      IASTAppendable rules = F.NIL;
      for (int draw = 0; draw < 200 && rules.isNIL(); draw++) {
        IASTAppendable candidate = F.mapList(variables,
            t -> F.Rule(t, parameterVariables.contains(t)
                ? F.complexNum(tlr.nextDouble(0.3, 1.3), tlr.nextDouble(-0.5, 0.5))
                : F.complexNum(tlr.nextDouble(-1.2, 1.2), tlr.nextDouble(-1.2, 1.2))));
        boolean inside = true;
        for (int k = 0; inside && k < seriesArguments.size(); k++) {
          double radius = engine
              .evalQuiet(F.N(F.Abs(seriesArguments.get(k).replaceAll(candidate)
                  .orElse(seriesArguments.get(k)))))
              .evalfNaN();
          inside = radius < 0.6;
        }
        if (inside) {
          rules = candidate;
        }
      }
      if (rules.isNIL()) {
        return IExpr.COMPARE_TERNARY.UNDECIDABLE;
      }
      final IExpr sample = function.replaceAll(rules);
      IExpr verdict = org.matheclipse.core.integrate.IntegrateTimeBudget.runWithin(() -> {
        switch (isPossibleZeroApproximate(sample, engine)) {
          case TRUE:
            return S.True;
          case FALSE:
            return S.False;
          default:
            return S.Undefined;
        }
      }, millis);
      if (verdict.isFalse()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
      if (verdict.isTrue()) {
        zeros++;
      } else if (++undecided > NEAR_ORIGIN_SAMPLES / 3) {
        // the numeric value is not to be had: no more time is spent on it
        break;
      }
    }
    return 3 * zeros >= 2 * NEAR_ORIGIN_SAMPLES ? IExpr.COMPARE_TERNARY.TRUE
        : IExpr.COMPARE_TERNARY.UNDECIDABLE;
  }

  public static IExpr.COMPARE_TERNARY isPossibeZeroFixedValues(INumber number, IAST function,
      IAST variables, EvalEngine engine) {
    IASTAppendable listOfRules = F.mapList(variables, t -> F.Rule(t, number));
    IExpr temp = function.replaceAll(listOfRules);
    IExpr.COMPARE_TERNARY exact = isPossibleZeroExact(temp, engine);
    if (exact == IExpr.COMPARE_TERNARY.FALSE && engine.evalQuiet(temp).isDirectedInfinity()) {
      // Every variable has the same value here, which is a pole of a term 1/(a-b): the function
      // has no value at this point, and one which is 0 everywhere else is no exception.
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }
    if (exact != IExpr.COMPARE_TERNARY.UNDECIDABLE) {
      return exact;
    }
    // an exact value which does not evaluate to a number, as Sin(1+Pi/3): its numeric value
    return isPossibleZeroApproximate(temp, engine);
  }

  public static IExpr.COMPARE_TERNARY isPossibleZeroApproximate(IExpr temp, EvalEngine engine) {
    return isPossibleZeroApproximate(temp, engine, null);
  }

  /**
   * Whether the machine value <code>residual</code> of <code>sample</code>, which is small next
   * to its largest term <code>scale</code>, is what rounding leaves of a zero: with 30 digits at
   * the same point it is eight orders smaller. A term <code>(A-B)*c</code> with large
   * <code>A</code> and <code>B</code> loses digits which the size of the term doesn't show.
   */
  private static boolean isRoundingNoise(IExpr sample, double residual, double scale,
      EvalEngine engine) {
    if (!(residual <= 1.0e-3 * scale)
        || sample.leafCount() > Config.MAX_POSSIBLE_ZERO_LEAFCOUNT) {
      return false;
    }
    IExpr exact = org.matheclipse.core.expression.AbstractFractionSym.rationalize(sample, false)
        .orElse(sample);
    IExpr precise = evalPrecise(exact, 30, engine);
    if (!precise.isNumber()) {
      return false;
    }
    double magnitude = engine.evalQuiet(F.N(F.Abs(precise))).evalfNaN();
    return magnitude <= residual * 1.0e-8 || magnitude <= 1.0e-25 * scale;
  }

  private static void setTooLarge(boolean[] tooLarge) {
    if (tooLarge != null) {
      tooLarge[0] = true;
    }
  }

  /** The bounds of the real and imaginary parts of the random complex sample points. */
  private static final double[] COMPLEX_SAMPLE_RANGES = {100.0, 10.0, 1.0};

  /**
   * The zero test of the machine value of <code>function</code> at a random complex point. A point
   * where the value or a term is too large for machine numbers is drawn again closer to the
   * origin: <code>Sin(c+d*x)</code> or <code>E^(d*x)</code> is <code>10^2000</code> where
   * <code>c+d*x</code> reaches <code>10^4</code>, and more digits would have to be thousands. A
   * point without a numeric value is not drawn again.
   *
   * @param exact <code>true</code> for a point with rational parts, <code>false</code> for
   *        machine numbers
   * @param sample <code>sample[0]</code> is set to the function at the point
   */
  private static COMPARE_TERNARY isPossibleZeroAtRandomPoint(IAST function, IAST variables,
      boolean exact, IExpr[] sample, EvalEngine engine) {
    final ThreadLocalRandom tlr = ThreadLocalRandom.current();
    COMPARE_TERNARY zero = IExpr.COMPARE_TERNARY.UNDECIDABLE;
    for (double range : COMPLEX_SAMPLE_RANGES) {
      sample[0] = function.replaceAll(F.mapList(variables, t -> {
        double re = tlr.nextDouble(-range, range);
        double im = tlr.nextDouble(-range, range);
        return F.Rule(t,
            exact ? F.CC(exactNumber(re), exactNumber(im)) : F.complexNum(re, im));
      }));
      boolean[] tooLarge = {false};
      zero = isPossibleZeroApproximate(sample[0], engine, tooLarge);
      if (zero != IExpr.COMPARE_TERNARY.UNDECIDABLE || !tooLarge[0]) {
        break;
      }
    }
    return zero;
  }

  /**
   * @param tooLarge if not <code>null</code>, <code>tooLarge[0]</code> is set if the answer is
   *        <code>UNDECIDABLE</code> because the value or its terms are too large for machine
   *        numbers, and not because it has no numeric value
   */
  private static IExpr.COMPARE_TERNARY isPossibleZeroApproximate(IExpr temp, EvalEngine engine,
      boolean[] tooLarge) {
    try {
      if (temp.isPresent()) {
        IExpr result = engine.evalQuiet(F.N(temp));
        if (result.isZero()) {
          return IExpr.COMPARE_TERNARY.TRUE;
        }
        if (result.isNumber() && !result.isZero()) {
          double realPart = ((INumber) result).reDoubleValue();
          double imaginaryPart = ((INumber) result).imDoubleValue();
          if (!(F.isZero(realPart, Config.SPECIAL_FUNCTIONS_TOLERANCE)
              && F.isZero(imaginaryPart, Config.SPECIAL_FUNCTIONS_TOLERANCE))) {
            if (Double.isNaN(realPart) || Double.isNaN(imaginaryPart) || Double.isInfinite(realPart)
                || Double.isInfinite(imaginaryPart)) {
              setTooLarge(tooLarge);
              return IExpr.COMPARE_TERNARY.UNDECIDABLE;
            }
            double termScale = 1.0;
            if (temp.isPlus()) {
              // the value of a sum is measured against its terms: at a sample point where
              // E^(I*x) is 10^40 a residual of 10^25 is rounding noise
              double scale = 0.0;
              for (IExpr term : (IAST) temp) {
                // Abs of the machine value: Abs of the exact term 2^(a+I*b) takes many sign tests
                double magnitude = engine.evalQuiet(F.Abs(F.N(term))).evalfNaN();
                if (Double.isNaN(magnitude) || Double.isInfinite(magnitude)) {
                  setTooLarge(tooLarge);
                  return IExpr.COMPARE_TERNARY.UNDECIDABLE;
                }
                scale = Math.max(scale, magnitude);
              }
              double residual = Math.hypot(realPart, imaginaryPart);
              if (scale > 1.0 && residual <= scale * 1.0e-10) {
                return IExpr.COMPARE_TERNARY.TRUE;
              }
              if (scale > 1.0e12 && residual <= scale * 1.0e-3) {
                // too large for the machine precision to say
                setTooLarge(tooLarge);
                return IExpr.COMPARE_TERNARY.UNDECIDABLE;
              }
              termScale = Math.max(1.0, scale);
            }
            if (isRoundingNoise(temp, Math.hypot(realPart, imaginaryPart), termScale, engine)) {
              return IExpr.COMPARE_TERNARY.TRUE;
            }
            return IExpr.COMPARE_TERNARY.FALSE;
          }
          return IExpr.COMPARE_TERNARY.TRUE;
        }
        if (result.isDirectedInfinity()) {
          return IExpr.COMPARE_TERNARY.FALSE;
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return IExpr.COMPARE_TERNARY.UNDECIDABLE;
  }

  /**
   * The machine value of a sum is small compared with its largest term, and that term is too
   * large for 53 bits: <code>Cosh(14)^30-(1-Tanh(14)^2)^(-15)</code> has terms of size
   * <code>10^180</code> and a machine value of <code>10^169</code>, which is rounding noise.
   */
  private static boolean isCancellationOfHugeTerms(IAST function, INumber value,
      EvalEngine engine) {
    if (!function.isPlus()) {
      return false;
    }
    double residual = Math.hypot(value.reDoubleValue(), value.imDoubleValue());
    double scale = 0.0;
    for (int i = 1; i < function.size(); i++) {
      IExpr term = engine.evalQuiet(F.Abs(F.N(function.get(i))));
      double magnitude = term.evalfNaN();
      if (Double.isNaN(magnitude)) {
        return false;
      }
      scale = Math.max(scale, magnitude);
    }
    if (Double.isNaN(residual) || Double.isInfinite(residual) || Double.isInfinite(scale)) {
      return true;
    }
    if (residual <= scale * 1.0e-13) {
      // what the machine precision leaves of 18261133+6*(-18261133/6-Pi/18)+Pi/3
      return true;
    }
    // a subtraction inside a term, 1-Tanh(14)^2, loses digits as well: any cancellation counts
    return scale > 1.0e12 && residual < scale;
  }

  /**
   * The numeric value with the given number of digits, for a test inside of an evaluation: the
   * number of digits which the engine prints is the one from before the call. <code>N</code>
   * with a precision sets it for the output of its own result and leaves it set.
   */
  public static IExpr evalPrecise(IExpr expr, int digits, EvalEngine engine) {
    final int figures = engine.getSignificantFigures();
    try {
      return engine.evalQuiet(F.N(expr, F.ZZ(digits)));
    } finally {
      engine.setSignificantFigures(figures);
    }
  }

  /** The numbers of digits of {@link #isZeroWithRisingPrecision(IAST, boolean, EvalEngine)}. */
  private static final int[] ZERO_TEST_DIGITS = {40, 60, 120, 240};

  /**
   * The value of a numeric expression with 120 and 240 digits, each with the extra precision of
   * <code>N</code>: it is 0 if every digit is lost, or if what is left shrinks by as many decimals
   * as digits were added, and not 0 if it shrinks less. A difference which loses up to 170
   * digits is seen that way, <code>Tanh(150)-1</code>. A number which has the same size with 40 and
   * with 60 digits is not 0 without the long computation.
   *
   * @param machineZero the answer if the expression has no value with more digits
   */
  private static boolean isZeroWithRisingPrecision(IAST function, boolean machineZero,
      EvalEngine engine) {
    double previous = Double.NaN;
    int previousDigits = 0;
    for (int digits : ZERO_TEST_DIGITS) {
      IExpr value = evalPrecise(function, digits, engine);
      if (!value.isNumber()) {
        // no value with more digits: what the machine numbers say
        return machineZero && previousDigits < 120;
      }
      if (F.isExactZero(value)) {
        if (digits < 120) {
          previous = Double.NaN;
          continue;
        }
        // not the zero of a tolerance: 10^(-130) with 120 digits is a number
        return true;
      }
      double magnitude = engine.evalQuiet(F.N(F.Log10(F.Abs(value)))).evalfNaN();
      if (Double.isNaN(magnitude)) {
        return false;
      }
      if (!Double.isNaN(previous) && magnitude > previous - (digits - previousDigits) + 12.0) {
        // rounding noise loses one decimal for each digit more; this does not: it is a value
        return false;
      }
      previous = magnitude;
      previousDigits = digits;
    }
    return true;
  }

  public static IExpr.COMPARE_TERNARY isPossibleZeroExact(IExpr temp, EvalEngine engine) {
    try {
      if (temp.isPresent()) {
        IExpr result = engine.evalQuiet(temp);
        if (result.isNumber()) {
          return result.isZero() ? IExpr.COMPARE_TERNARY.TRUE : IExpr.COMPARE_TERNARY.FALSE;
        }
        if (result.isDirectedInfinity()) {
          return IExpr.COMPARE_TERNARY.FALSE;
        }

        // if (isZeroTogether(result, engine)) {
        // return IExpr.COMPARE_TERNARY.TRUE;
        // }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return IExpr.COMPARE_TERNARY.UNDECIDABLE;
  }

  /**
   * Whether the only "variables" of a numeric expression are the slots of the pure functions of
   * <code>Root</code> objects in it: <code>-2+Root(#1^5-2&amp;,1)^5</code> is a number, and
   * sampling the slot <code>#1</code> as a variable says nothing about its value.
   */
  private static boolean isNumericWithSlotsOnly(IAST function, VariablesSet varSet) {
    IAST variables = varSet.getVarList();
    return variables.forAll(v -> v.isSlot()) && function.isNumericFunction(true);
  }

  /**
   * Checks if the given function is a possible zero function, i.e. it returns <code>true</code>
   * 
   * @param function
   * @param fastTest
   * @param tolerance typically {@link Config#SPECIAL_FUNCTIONS_TOLERANCE} for the numeric
   *        {@link F#isZero(double, double)} check
   * @param engine
   */
  /**
   * Whether <code>function</code> is zero when each call without a numeric value, like
   * <code>f(x)</code>, <code>C(1)</code> or <code>Derivative(2)[f][x+y]</code>, is a variable of
   * its own, and equal calls are one variable. This proves a zero which doesn't depend on what
   * the calls stand for, as <code>Sec(f(x))^2 - Tan(f(x))^2 - 1</code>, and refutes none: calls
   * written differently may be equal.
   *
   * @return <code>false</code> also if there is no such call
   */
  public static boolean isZeroOverInertCalls(IAST function, double tolerance, EvalEngine engine) {
    if (function.leafCount() > MAX_PRECISE_SAMPLE_LEAFCOUNT) {
      return false;
    }
    Map<IExpr, ISymbol> variables = new HashMap<IExpr, ISymbol>();
    IExpr abstracted = inertCallsAsVariables(function, variables);
    if (variables.isEmpty()) {
      return false;
    }
    abstracted = engine.evaluate(abstracted);
    if (abstracted.isNumber()) {
      return abstracted.isZero();
    }
    if (!abstracted.isAST()) {
      return false;
    }
    if (isPossibleZeroQ((IAST) abstracted, false, tolerance, engine)
        || isZeroTogether(abstracted, engine)) {
      return true;
    }
    IExpr expanded = F.evalExpandAll(abstracted);
    return expanded.isZero()
        || (!expanded.equals(abstracted) && isZeroTogether(expanded, engine))
        || isZeroAtPreciseSamples((IAST) abstracted, engine);
  }

  /**
   * The points at which a function of one variable with the derivative 0 is evaluated: real ones
   * of both signs from 1/97 to 1009, some on the imaginary axis, and one in each quadrant. A jump
   * beyond them isn't seen.
   */
  private static final INumber[] PIECEWISE_CONSTANT_POINTS =
      {F.C0, F.C1, F.CN1, F.C2, F.CN2, F.C5, F.CN5, F.QQ(1, 3), F.QQ(-1, 3), F.CI, F.CNI,
          F.CC(2, 3), F.CC(-3, 2), F.CC(-2, -3), F.CC(3, -2), F.ZZ(17), F.ZZ(-17), F.ZZ(131),
          F.ZZ(-131), F.ZZ(1009), F.ZZ(-1009), F.QQ(1, 97), F.QQ(-1, 97), F.CC(0, 29),
          F.CC(0, -29)};

  /** The number of points at which {@link #isZeroAtPreciseSamples} needs a zero. */
  private static final int PRECISE_SAMPLES = 16;

  /** The largest expression which {@link #isZeroAtPreciseSamples} evaluates. */
  private static final int MAX_PRECISE_SAMPLE_LEAFCOUNT = 4 * Config.MAX_POSSIBLE_ZERO_LEAFCOUNT;

  /**
   * Whether <code>function</code> is zero to 25 digits, measured against its terms, at sixteen
   * points with complex rational values of its variables, evaluated with 40 digits. The first
   * four points lie next to the negative real axis, above it, below it and on both sides: there
   * an equation which only holds on a part of the plane fails, as
   * <code>Sqrt(x*y) == Sqrt(x)*Sqrt(y)</code>. The others are random in every quadrant. The first
   * point where the function isn't zero ends the test, so it costs an expression which isn't
   * zero one evaluation. Functions which the machine samples leave out - <code>Erf</code>,
   * <code>Gamma</code>, roots of variables - and exponentials which overflow have their values
   * here.
   */
  private static boolean isZeroAtPreciseSamples(IAST function, EvalEngine engine) {
    if (function.leafCount() > MAX_PRECISE_SAMPLE_LEAFCOUNT) {
      return false;
    }
    VariablesSet varSet = new VariablesSet(function);
    if (varSet.isEmpty() || !function.isNumericFunction(varSet)) {
      return false;
    }
    final IAST variables = varSet.getVarList();
    final IAST terms = function.isPlus() ? function : F.List(function);
    final ThreadLocalRandom random = ThreadLocalRandom.current();
    // a logarithm or a root takes its principal value, which changes far from the real axis
    final boolean hasPrincipalValue =
        function.has(x -> x.isLog() || (x.isPower() && x.exponent().isFraction()), true);
    // AppellF1 and Hypergeometric2F1 have values with 40 digits in time near the origin only
    final java.util.List<IExpr> seriesArguments = seriesArguments(function);
    final IAST parameterVariables = parameterVariables(function, variables, seriesArguments);
    // the variables in the calls get points near the origin; the others, as t in
    // AppellF1(a,b1,b2,c,x,y)*(Sqrt((2-t)/(2+t))*(2+t)-Sqrt(4-t^2)), keep the points next to the
    // negative real axis and the large real ones, where such a factor isn't zero
    final IAST seriesVariables = seriesArguments.isEmpty() ? F.CEmptyList
        : seriesCallVariables(function, variables);
    final IASTAppendable freeVariables = F.ListAlloc(variables.argSize());
    for (IExpr v : variables) {
      if (!seriesVariables.contains(v)) {
        freeVariables.append(v);
      }
    }
    int zeros = 0;
    int undecided = 0;
    for (int trial = 0; trial < PRECISE_SAMPLES + 6 && zeros < PRECISE_SAMPLES; trial++) {
      IASTAppendable rules = F.ListAlloc(variables.argSize());
      if (!seriesArguments.isEmpty()) {
        // also without variables in the calls: a numeric series argument outside of the circle
        // has no value with 40 digits in time
        IAST point = seriesSamplePoint(seriesVariables, parameterVariables, seriesArguments,
            false, random, null, engine);
        if (point.isNIL()) {
          return false;
        }
        rules.appendArgs(point);
      }
      for (int i = 1; i <= freeVariables.argSize(); i++) {
        int re = random.nextInt(1, 30);
        int im = random.nextInt(1, 30);
        if (trial < 4) {
          // next to the negative real axis: above, below, and alternately
          boolean above = trial == 0 || (trial >= 2 && (i + trial) % 2 == 0);
          rules.append(F.Rule(freeVariables.get(i),
              F.CC(F.QQ(-(5 + re), 13), F.QQ(above ? 1 : -1, 60 + im))));
        } else if (trial < 6 && hasPrincipalValue) {
          // farther from the real axis than Pi, above and below: Log(E^x) == x ends there
          rules.append(F.Rule(freeVariables.get(i),
              F.CC(F.QQ(re - 15, 13), F.QQ(trial == 4 ? 60 + im : -60 - im, 13))));
        } else {
          rules.append(F.Rule(freeVariables.get(i),
              F.CC(F.QQ(random.nextBoolean() ? re : -re, 13),
                  F.QQ(random.nextBoolean() ? im : -im, 17))));
        }
      }
      COMPARE_TERNARY zero = isZeroAtPrecisePoint(terms, rules, engine);
      if (zero == IExpr.COMPARE_TERNARY.FALSE) {
        return false;
      }
      if (zero == IExpr.COMPARE_TERNARY.TRUE) {
        zeros++;
      } else if (++undecided > MAX_UNDECIDED_PRECISE_POINTS) {
        // the values with 40 digits are not to be had, like AppellF1 far outside of the unit
        // circle: no more time is spent on a second opinion
        return false;
      }
    }
    if (zeros < PRECISE_SAMPLES) {
      return false;
    }
    // Real points of both signs and of small and large size, as in isZeroAtEverySample: an
    // equation may fail on the branch cut of a root only, t < -2 for
    // Sqrt((2-t)/(2+t))*(2+t) == Sqrt(4-t^2), which no complex point hits. The machine value
    // screens the points, and one which isn't 0 is looked at with 40 digits.
    final int realSamples = realSampleCount(variables.argSize());
    int ladders = 0;
    for (int i = 0; i < realSamples; i++) {
      engine.checkTimeLimit();
      IASTAppendable machineRules = F.ListAlloc(variables.argSize());
      IASTAppendable rules = F.ListAlloc(variables.argSize());
      if (!seriesArguments.isEmpty()) {
        IAST point = seriesSamplePoint(seriesVariables, parameterVariables, seriesArguments, true,
            random, machineRules, engine);
        if (point.isNIL() && freeVariables.argSize() > 0) {
          // no real point inside the circles of convergence: the free variables are still real
          point = seriesSamplePoint(seriesVariables, parameterVariables, seriesArguments, false,
              random, machineRules, engine);
        }
        if (point.isNIL()) {
          break;
        }
        rules.appendArgs(point);
      }
      if (freeVariables.argSize() > 0) {
        rules.appendArgs(realSamplePoint(freeVariables, i, realSamples, random, machineRules));
      }
      if (isPossibleZeroApproximate(function.replaceAll(machineRules),
          engine) != IExpr.COMPARE_TERNARY.TRUE) {
        // not 0 as a machine number, or no machine number: 40 digits say what it is
        if (++ladders > MAX_PRECISE_REAL_POINTS) {
          // too many points which the machine numbers leave open to call the function zero
          return false;
        }
        if (isZeroAtPrecisePoint(terms, rules, engine) == IExpr.COMPARE_TERNARY.FALSE) {
          return false;
        }
      }
    }
    return true;
  }

  /** The points without a value in time after which {@link #isZeroAtPreciseSamples} gives up. */
  private static final int MAX_UNDECIDED_PRECISE_POINTS = 3;

  /** The time the value of one term with 40 digits at one point may take. */
  private static final long PRECISE_POINT_MILLIS = 2_000L;

  /** The real points which {@link #isZeroAtPreciseSamples} evaluates with 40 digits at most. */
  private static final int MAX_PRECISE_REAL_POINTS = 24;

  /**
   * Whether the sum of <code>terms</code> at the exact point <code>rules</code> is zero to 25
   * digits, measured against its largest term, with 40 digits.
   *
   * @return <code>UNDECIDABLE</code> if a term has no finite value there
   */
  private static COMPARE_TERNARY isZeroAtPrecisePoint(IAST terms, IAST rules, EvalEngine engine) {
    double scale = 0.0;
    IASTAppendable values = F.PlusAlloc(terms.argSize());
    for (int i = 1; i <= terms.argSize(); i++) {
      final IExpr term = F.subst(terms.get(i), rules);
      // a value which takes long is no value here: 40 digits of AppellF1 at u^2 == 5 run for
      // minutes
      IExpr value = TimeLimits.callOrNil(engine, () -> evalPrecise(term, 40, engine),
          org.matheclipse.core.basic.MachineProfile.millis(PRECISE_POINT_MILLIS));
      double magnitude =
          value.isNumber() ? engine.evalQuiet(F.N(F.Abs(value))).evalfNaN() : Double.NaN;
      if (Double.isNaN(magnitude) || Double.isInfinite(magnitude)) {
        // a pole or no value at this point
        return IExpr.COMPARE_TERNARY.UNDECIDABLE;
      }
      values.append(value);
      scale = Math.max(scale, magnitude);
    }
    double residual = engine.evalQuiet(F.N(F.Abs(values))).evalfNaN();
    if (Double.isNaN(residual)) {
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }
    return residual > 1.0e-25 * Math.max(scale, 1.0e-300) ? IExpr.COMPARE_TERNARY.FALSE
        : IExpr.COMPARE_TERNARY.TRUE;
  }

  /**
   * A second opinion for an expression which {@link #isPossibleZeroQ} took for not zero, for the
   * predicate itself and not for the many tests inside of other functions: the expression as it
   * is written over one denominator - multiplied out, the powers <code>E^(2*a*x)</code> and
   * <code>E^(4*a*x)</code> of its denominators don't combine any more - and with its calls
   * without a numeric value as variables, see {@link #isZeroOverInertCalls}.
   */
  public static boolean isZeroAsWritten(IAST function, double tolerance, EvalEngine engine) {
    if (isZeroTogether(function, engine)) {
      return true;
    }
    if (function.leafCount() <= Config.MAX_POSSIBLE_ZERO_LEAFCOUNT) {
      // an expression which the test took as too large to multiply out, with a function like Log
      // which it doesn't sample
      IExpr expanded = F.evalExpandAll(function);
      if (expanded.isZero()
          || (!expanded.equals(function) && isZeroTogether(expanded, engine))) {
        return true;
      }
    }
    return isZeroAtPreciseSamples(function, engine)
        || isZeroOverInertCalls(function, tolerance, engine);
  }

  private static @AllowNIL IExpr inertCallsAsVariables(IExpr expr, Map<IExpr, ISymbol> variables) {
    if (!expr.isAST()) {
      return expr;
    }
    IAST ast = (IAST) expr;
    IExpr head = ast.head();
    if (head.isBuiltInSymbol() && ((ISymbol) head).hasNumericFunctionAttribute()) {
      IASTMutable result = F.NIL;
      for (int i = 1; i < ast.size(); i++) {
        IExpr arg = inertCallsAsVariables(ast.get(i), variables);
        if (arg != ast.get(i)) {
          if (result.isNIL()) {
            result = ast.copy();
          }
          result.set(i, arg);
        }
      }
      return result.orElse(ast);
    }
    ISymbol variable = variables.get(ast);
    if (variable == null) {
      variable = F.Dummy("pzq" + variables.size());
      variables.put(ast, variable);
    }
    return variable;
  }

  /**
   * Whether the expression has a value at a generic rational point which is clearly not 0: the
   * values at machine precision and at 30 digits agree. A rounding residue of an expression which
   * is 0 changes with the precision. Only for single-valued functions: a value which isn't 0 then
   * proves that the function isn't 0, while a root of a variable expression or a Log can sit on
   * another branch at the point. A value of 0, a pole or an expression with other functions
   * decides nothing.
   */
  private static boolean isNonzeroAtGenericPoint(IAST function, IAST variables,
      EvalEngine engine) {
    if (variables.argSize() == 0 || function.leafCount() > Config.MAX_POSSIBLE_ZERO_LEAFCOUNT
        || !isSingleValued(function, variables)) {
      return false;
    }
    try {
      IASTAppendable rules = F.ListAlloc(variables.argSize());
      for (int i = 1; i < variables.size(); i++) {
        // distinct values: x-y is not 0
        rules.append(F.Rule(variables.get(i), F.QQ(6180 + 1173 * i, 10000)));
      }
      IExpr atPoint = function.replaceAll(rules).orElse(function);
      IExpr machine = engine.evalQuiet(F.N(atPoint));
      if (!machine.isNumber() || !machine.isInexactNumber()) {
        return false;
      }
      double size = ((INumber) machine).complexNumValue().dabs();
      if (!Double.isFinite(size) || size == 0.0 || isRoundingRemainder(machine, function, engine)) {
        // a value of the size of the rounding error of the machine numbers in the expression
        return false;
      }
      // N(expr, 30) leaves its significant figures for the output of its own value
      final int oldSignificantFigures = engine.getSignificantFigures();
      IExpr precise;
      try {
        precise = engine.evalQuiet(F.N(atPoint, F.ZZ(30)));
      } finally {
        engine.setSignificantFigures(oldSignificantFigures);
      }
      if (!precise.isNumber() || !precise.isInexactNumber()) {
        return false;
      }
      double difference =
          ((INumber) precise).subtract((INumber) machine).complexNumValue().dabs();
      return Double.isFinite(difference) && difference < 1.0e-8 * size;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    }
  }

  /**
   * Whether every function in the expression is single-valued: sums, products, integer powers,
   * powers of constants, exponentials and the trigonometric and hyperbolic functions.
   */
  private static boolean isSingleValued(IExpr expr, IAST variables) {
    return expr.isFree(x -> {
      if (!x.isAST()) {
        return false;
      }
      if (x.isPower()) {
        // E^u and u^n are single-valued, a root of a variable expression isn't
        return !(x.exponent().isInteger() || x.base() == S.E
            || x.base().isFree(v -> variables.contains(v), true));
      }
      switch (x.headID()) {
        case ID.Plus:
        case ID.Times:
        case ID.Sin:
        case ID.Cos:
        case ID.Tan:
        case ID.Cot:
        case ID.Sec:
        case ID.Csc:
        case ID.Sinh:
        case ID.Cosh:
        case ID.Tanh:
        case ID.Coth:
        case ID.Sech:
        case ID.Csch:
        case ID.Exp:
          return false;
        default:
          // a constant like Sqrt(3) or Log(2) is no function of the variables
          return !x.isFree(v -> variables.contains(v), true);
      }
    }, true);
  }

  /** The time budget of the common denominator of a combined integrand. */
  private static final long MERGE_TOGETHER_MILLIS = 2000;

  /** The most terms of a sum whose inert integrals {@link #mergeInertIntegrals} combines. */
  private static final int MAX_INERT_MERGE_TERMS = 64;

  /**
   * The sum <code>expr</code> with its inert integrals over the same interval combined into one,
   * by linearity: <code>c1*Inactive(Integrate)[f1, {K, a, b}] + c2*Inactive(Integrate)[f2, {L, a,
   * b}]</code> is <code>Inactive(Integrate)[c1*f1 + c2*f2, {K, a, b}]</code> for factors
   * <code>c1, c2</code> free of the variables of integration. A combined integrand which is zero
   * removes the integrals: the derivative of an integral with a parameter in its integrand has two
   * of them, which cancel only together.
   *
   * @return <code>expr</code> itself if no two integrals combine
   */
  public static IExpr mergeInertIntegrals(IExpr expr, double tolerance, EvalEngine engine) {
    if (!expr.has(x -> x.isInactiveFunction(S.Integrate), true)) {
      return expr;
    }
    IExpr expanded = engine.evaluate(F.Expand(expr));
    if (!expanded.isPlus() || expanded.argSize() > MAX_INERT_MERGE_TERMS) {
      return expr;
    }
    // the interval {a, b} of each group, its variable, and the sum of its integrands
    java.util.List<IExpr[]> groups = new java.util.ArrayList<IExpr[]>();
    java.util.List<IASTAppendable> integrands = new java.util.ArrayList<IASTAppendable>();
    IASTAppendable others = F.PlusAlloc(expanded.argSize());
    for (IExpr term : (IAST) expanded) {
      IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      // the term's one inert integral, as a factor of its own
      int position = -1;
      int count = 0;
      for (int i = 1; i <= factors.argSize(); i++) {
        if (factors.get(i).isInactiveFunction(S.Integrate)) {
          position = i;
          count++;
        }
      }
      IExpr integral = count == 1 ? factors.get(position) : F.NIL;
      if (integral.isNIL() || !integral.isAST2() || !integral.second().isList3()) {
        others.append(term);
        continue;
      }
      IAST range = (IAST) integral.second();
      IExpr variable = range.arg1();
      IExpr coefficient = factors.splice(position).oneIdentity1();
      if (!isFreeOutsideIntegrals(coefficient, variable)) {
        others.append(term);
        continue;
      }
      int group = -1;
      for (int g = 0; g < groups.size(); g++) {
        IExpr[] key = groups.get(g);
        if (key[1].equals(range.arg2()) && key[2].equals(range.arg3())
            && isFreeOutsideIntegrals(coefficient, key[0])
            && (key[0].equals(variable) || integral.first().isFree(key[0]))) {
          group = g;
          break;
        }
      }
      if (group < 0) {
        groups.add(new IExpr[] {variable, range.arg2(), range.arg3(), term});
        integrands.add(F.PlusAlloc(4));
        group = groups.size() - 1;
      }
      IExpr integrand = F.subst(integral.first(), variable, groups.get(group)[0]);
      integrands.get(group).append(F.Times(coefficient, integrand));
    }
    boolean merged = false;
    for (int g = 0; g < groups.size(); g++) {
      IASTAppendable sum = integrands.get(g);
      IExpr[] key = groups.get(g);
      if (sum.argSize() < 2) {
        // a single integral is kept as it was written
        others.append(key[3]);
        continue;
      }
      merged = true;
      // over one denominator, if that is quick: the integrand of a derivative of an integral can
      // be large, and the values at sample points decide as well
      IExpr together = TimeLimits.callOrNil(engine, () -> engine.evalQuiet(F.Together(sum)),
          org.matheclipse.core.basic.MachineProfile.millis(MERGE_TOGETHER_MILLIS));
      if (together.isNIL()) {
        together = sum;
      } else if (together.isZero() || (together.isAST()
          && isPossibleZeroQ((IAST) together, false, tolerance, engine))) {
        continue;
      }
      others.append(
          F.binaryAST2(F.Inactive(S.Integrate), together, F.list(key[0], key[1], key[2])));
    }
    return merged ? engine.evaluate(others.oneIdentity0()) : expr;
  }

  /** The number of real sample points of {@link #isZeroWithInertIntegralsAtSamples}. */
  private static final int INERT_SAMPLES = 3;

  /** The number of non-real sample points for an expression with <code>RootSum</code>s. */
  private static final int ROOTSUM_COMPLEX_SAMPLES = 2;

  /** The time limit of the sampling of an expression with <code>RootSum</code>s. */
  private static final long ROOTSUM_SAMPLE_MILLIS = 2_000L;

  /** A sample of an expression with integrals computed by quadrature is zero below this. */
  private static final double INTEGRAL_ZERO_TOLERANCE = 1.0e-7;

  /**
   * A sample of an expression with <code>RootSum</code>s, sums over machine roots, is zero below
   * this.
   */
  private static final double ROOTSUM_ZERO_TOLERANCE = 1.0e-12;

  /** The digits of the value which confirms that a sample with <code>RootSum</code>s is zero. */
  private static final int ROOTSUM_CONFIRM_PRECISION = 30;

  /** A sample with <code>RootSum</code>s is zero below this with 30 digits. */
  private static final double ROOTSUM_CONFIRM_TOLERANCE = 1.0e-25;

  /**
   * Whether <code>expr</code> with inert integrals is zero at a few sample points, with each
   * integral computed numerically: <code>1</code> if it is zero at all of them relative to the
   * size of its terms, <code>-1</code> if it clearly isn't at any of them, and <code>0</code> if a
   * value is not a number - as with an unknown function in an integrand - or the values don't
   * decide.
   *
   * <p>
   * The symbols get values above 1, where logarithms and the powers of the variables are real, and
   * a point which isn't zero is not enough to say no: the quadrature of an integrand with a
   * singularity near the interval can be off at one point.
   */
  private static int isZeroWithInertIntegralsAtSamples(IExpr expr, EvalEngine engine) {
    return isZeroWithInertIntegralsAtSamples(expr, INTEGRAL_ZERO_TOLERANCE, false, engine);
  }

  /**
   * Whether <code>x</code> is <code>Root(f, k, ...)</code> of a polynomial <code>f</code> with a
   * parameter: <code>Root(#^3-a*#-1&amp;, 1)</code> has a value at each value of <code>a</code>.
   */
  private static boolean isParametricRoot(IExpr x) {
    if (!x.isAST(S.Root) || x.argSize() < 2 || !x.first().isFunction() || x.first().argSize() != 1
        || !x.second().isInteger()) {
      return false;
    }
    final IExpr body = x.first().first();
    return !new VariablesSet(body).isEmpty();
  }

  /**
   * Whether <code>expr</code> with <code>RootSum</code>s is zero at a few sample points, under a
   * time limit. The values are sums over machine roots, as exact as machine numbers are: the
   * symbols also get non-real values, where the branch cuts of a summand show, and one point which
   * clearly isn't zero says no.
   *
   * @return <code>1</code>, <code>-1</code> or <code>0</code> as
   *         {@link #isZeroWithInertIntegralsAtSamples(IExpr, EvalEngine)}
   */
  private static int isZeroWithRootSumsAtSamples(IExpr expr, EvalEngine engine) {
    final int sampled = isZeroWithRootSumsAtSamples(expr, ROOTSUM_SAMPLE_MILLIS, engine);
    return sampled == SAMPLES_TIMED_OUT ? 0 : sampled;
  }

  /** {@link #SAMPLES_TIMED_OUT} if the limit of <code>millis</code> milliseconds ran out. */
  private static int isZeroWithRootSumsAtSamples(IExpr expr, long millis, EvalEngine engine) {
    return TimeLimits.call(engine,
        () -> isZeroWithInertIntegralsAtSamples(expr, ROOTSUM_ZERO_TOLERANCE, true, engine),
        org.matheclipse.core.basic.MachineProfile.millis(millis), () -> SAMPLES_TIMED_OUT);
  }

  /** The time limit ran out before the values at the sample points were known. */
  private static final int SAMPLES_TIMED_OUT = 2;

  /** Whether <code>function</code> has a <code>RootSum</code> or a root with a parameter. */
  private static boolean hasSampledRoots(IAST function) {
    return function.has(x -> x.isAST(S.RootSum, 3) || isParametricRoot(x), true);
  }

  /**
   * Whether <code>function</code> is shown not to be zero. {@link #isPossibleZeroQ} is
   * <code>false</code> as well if the values of the roots with parameters in
   * <code>function</code> were not computed in time; a test which rejects something must not take
   * that for an answer.
   *
   * @return <code>false</code> if <code>function</code> is zero, or if the time ran out
   */
  public static boolean isNonzero(IAST function, EvalEngine engine) {
    return isNonzero(function, ROOTSUM_SAMPLE_MILLIS, engine);
  }

  /**
   * @param millis the time limit in milliseconds for the values of roots with parameters
   * @see #isNonzero(IAST, EvalEngine)
   */
  static boolean isNonzero(IAST function, long millis, EvalEngine engine) {
    if (hasSampledRoots(function)) {
      if (isZeroAtParametricRoot(function, engine)) {
        return false;
      }
      final int sampled = isZeroWithRootSumsAtSamples(function, millis, engine);
      if (sampled != 0) {
        return sampled < 0;
      }
    }
    return !S.PossibleZeroQ.ofQ(engine, function);
  }

  /**
   * Whether <code>function</code> is zero, because it is a polynomial in a root
   * <code>Root(f, k)</code> with parameters which <code>f</code> divides:
   * <code>r^3-a*r-1</code> for <code>r=Root(#^3-a*#-1&amp;, 1)</code>. This is exact and needs no
   * values of the root. A product is zero if one of its factors is and all are polynomials in the
   * root, a power with a positive integer exponent if its base is.
   *
   * @return <code>false</code> if this doesn't show that <code>function</code> is zero
   */
  static boolean isZeroAtParametricRoot(IAST function, EvalEngine engine) {
    if (function.leafCount() >= Config.MAX_POSSIBLE_ZERO_LEAFCOUNT) {
      return false;
    }
    final Set<IExpr> roots = new LinkedHashSet<>();
    function.has(x -> {
      if (isParametricRoot(x)) {
        roots.add(x);
      }
      return false;
    }, true);
    for (IExpr root : roots) {
      final ISymbol variable = F.Dummy();
      final IExpr polynomial = F.subst(root.first().first(), F.Slot1, variable);
      if (!polynomial.isPolynomial(variable) || polynomial.isFree(variable)) {
        continue;
      }
      final IExpr atVariable = F.subst(function, root, variable);
      final IAST factors = atVariable.isTimes() ? (IAST) atVariable : F.Times(atVariable);
      if (!factors.forAll(factor -> factor.isPolynomial(variable))) {
        continue;
      }
      for (IExpr factor : factors) {
        final IExpr base =
            factor.isPower() && factor.exponent().isInteger() ? factor.base() : factor;
        if (!base.isFree(variable) && isDivisible(base, polynomial, variable, engine)) {
          return true;
        }
      }
    }
    return false;
  }

  /** Whether <code>divisor</code> divides the polynomial <code>dividend</code>. */
  private static boolean isDivisible(IExpr dividend, IExpr divisor, ISymbol variable,
      EvalEngine engine) {
    final IExpr remainder = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Together(F.PolynomialRemainder(dividend, divisor, variable))),
        org.matheclipse.core.basic.MachineProfile.millis(MERGE_TOGETHER_MILLIS));
    return remainder.isPresent() && remainder.isZero();
  }

  /**
   * Like {@link #isZeroWithInertIntegralsAtSamples(IExpr, EvalEngine)}, with a value at most
   * <code>zeroTolerance</code> times the size of the terms counted as zero.
   *
   * @param accurate whether the values are as accurate as machine numbers: then non-real points
   *        are sampled too, and one point which clearly isn't zero is enough to say no
   */
  private static int isZeroWithInertIntegralsAtSamples(IExpr expr, double zeroTolerance,
      boolean accurate, EvalEngine engine) {
    IExpr pinned = pinUnknownFunctions(expr, engine);
    // the variables before the integrals get variables of their own, which are bound
    VariablesSet varSet = new VariablesSet(pinned);
    IAST vars = varSet.getVarList();
    int zeros = 0;
    int nonzeros = 0;
    IExpr firstPoint = F.NIL;
    double firstScale = 1.0;
    final int samples = accurate ? INERT_SAMPLES + ROOTSUM_COMPLEX_SAMPLES : INERT_SAMPLES;
    for (int point = 0; point < samples; point++) {
      IASTAppendable rules = F.ListAlloc(vars.argSize());
      for (int i = 1; i <= vars.argSize(); i++) {
        IRational re = F.QQ(31 + 7 * i + 13 * point, 23 + 5 * i);
        if (point < INERT_SAMPLES) {
          rules.append(F.Rule(vars.get(i), re));
        } else {
          // left of the origin, above and below the real axis
          IRational im = F.QQ(point == INERT_SAMPLES ? 17 + 3 * i : -(19 + 2 * i), 11 + i);
          rules.append(F.Rule(vars.get(i), F.CC(re.negate(), im)));
        }
      }
      double value;
      double scale = 1.0;
      try {
        // each integral is computed once at the point, and its value put in its place
        IExpr atPoint = engine.evalQuiet(F.ReplaceAll(pinned, rules));
        Map<IExpr, IExpr> integrals = new HashMap<IExpr, IExpr>();
        boolean[] failed = new boolean[1];
        IExpr withValues = atPoint.replaceAll(e -> {
          if (!e.isInactiveFunction(S.Integrate) || failed[0]) {
            return F.NIL;
          }
          IExpr known = integrals.get(e);
          if (known == null) {
            known = engine.evalQuiet(F.N(activateNumerically(e)));
            if (!known.isNumber()) {
              failed[0] = true;
              return F.NIL;
            }
            integrals.put(e, known);
          }
          return known;
        });
        if (failed[0]) {
          return 0;
        }
        IExpr numeric = withValues.isPresent() ? withValues : atPoint;
        value = magnitude(engine.evalQuiet(F.N(numeric)));
        if (numeric.isPlus()) {
          for (IExpr term : (IAST) numeric) {
            scale += magnitude(engine.evalQuiet(F.N(term)));
          }
        }
        if (point == 0) {
          firstPoint = numeric;
          firstScale = scale;
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return 0;
      }
      if (Double.isNaN(value) || Double.isNaN(scale)) {
        return 0;
      }
      if (value > 1.0e-3 * scale) {
        nonzeros++;
      } else if (value <= zeroTolerance * scale) {
        zeros++;
      }
    }
    if (zeros == samples) {
      if (accurate && !isZeroWithMoreDigits(firstPoint, firstScale, engine)) {
        // a difference below the machine precision, like z/10^20
        return -1;
      }
      return 1;
    }
    return nonzeros == samples || (accurate && nonzeros > 0) ? -1 : 0;
  }

  /**
   * Whether the exact value <code>atPoint</code>, which is zero relative to <code>scale</code> in
   * machine numbers, is zero with {@link #ROOTSUM_CONFIRM_PRECISION} digits too. A value which has
   * no number with that many digits counts as zero: the machine numbers decided. So does a value
   * with an inexact number, like <code>Sqrt(2.0)</code> or the value of an integral: it has no more
   * digits than a machine number.
   */
  private static boolean isZeroWithMoreDigits(IExpr atPoint, double scale, EvalEngine engine) {
    if (atPoint.isNIL() || atPoint.has(x -> x.isInexactNumber(), true)) {
      return true;
    }
    try {
      IExpr digits = evalPrecise(atPoint, ROOTSUM_CONFIRM_PRECISION, engine);
      if (!digits.isNumber() || digits.isMachineNumber()) {
        return true;
      }
      double value = magnitude(digits);
      return Double.isNaN(value) || value <= ROOTSUM_CONFIRM_TOLERANCE * scale;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return true;
    }
  }

  /**
   * <code>expr</code> with each function which isn't known - <code>f(x)</code>, an arbitrary
   * function <code>C(1)(x, y)</code> - replaced by a function with numeric values, so that an
   * identity in them can be sampled. Their derivatives are those of the replacements.
   */
  private static IExpr pinUnknownFunctions(IExpr expr, EvalEngine engine) {
    // the variables K(1) of the inert integrals are bound, not unknown functions
    Set<IExpr> bound = new java.util.HashSet<IExpr>();
    expr.isFree(e -> {
      if (e.isInactiveFunction(S.Integrate) && e.isAST2() && e.second().isList3()) {
        bound.add(e.second().first());
      }
      return false;
    }, true);
    Map<IExpr, Integer> arities = new java.util.LinkedHashMap<IExpr, Integer>();
    expr.isFree(e -> {
      if (e.isAST() && e.argSize() >= 1 && !bound.contains(e)) {
        IExpr head = e.head();
        boolean unknown = (head.isSymbol() && !head.isBuiltInSymbol())
            || (head.isAST(S.C, 2) && head.first().isInteger());
        if (unknown && !arities.containsKey(head)) {
          arities.put(head, e.argSize());
        }
      }
      return false;
    }, true);
    if (arities.isEmpty()) {
      return expr;
    }
    return engine.evalQuiet(F.ReplaceAll(expr, pinningRules(arities)));
  }

  /**
   * The rules which replace each function of <code>arities</code>, with its number of arguments,
   * by a function with numeric values: <code>Cos(k/3 + sum((i+1)/2*xi)) + (2*k+3)/2</code> for the
   * <code>k</code>-th one. Their values are generic, and differ from one function to the next.
   */
  public static IAST pinningRules(Map<IExpr, Integer> arities) {
    IASTAppendable rules = F.ListAlloc(arities.size());
    int k = 0;
    for (Map.Entry<IExpr, Integer> entry : arities.entrySet()) {
      k++;
      int arity = entry.getValue();
      IASTAppendable parameters = F.ListAlloc(arity);
      IASTAppendable argument = F.PlusAlloc(arity + 1);
      argument.append(F.QQ(k, 3));
      for (int i = 1; i <= arity; i++) {
        ISymbol parameter = F.Dummy("pin" + i);
        parameters.append(parameter);
        argument.append(F.Times(F.QQ(i + 1, 2), parameter));
      }
      rules.append(F.Rule(entry.getKey(),
          F.Function(parameters, F.Plus(F.Cos(argument), F.QQ(2 * k + 3, 2)))));
    }
    return rules;
  }

  /** The absolute value of a number, or <code>NaN</code> if <code>value</code> isn't one. */
  private static double magnitude(IExpr value) {
    if (!value.isNumber()) {
      return Double.NaN;
    }
    double re = ((INumber) value).reDoubleValue();
    double im = ((INumber) value).imDoubleValue();
    return Math.hypot(re, im);
  }

  /** <code>expr</code> with every inert integral, inner ones included, as an <code>NIntegrate</code>. */
  private static IExpr activateNumerically(IExpr expr) {
    if (!expr.isAST()) {
      return expr;
    }
    IAST ast = (IAST) expr;
    IASTMutable copy = ast.copy();
    for (int i = 1; i < ast.size(); i++) {
      copy.set(i, activateNumerically(ast.get(i)));
    }
    if (ast.isInactiveFunction(S.Integrate) && ast.isAST2() && copy.arg2().isList3()) {
      // NIntegrate takes a symbol as its variable, not K(1)
      IAST range = (IAST) copy.arg2();
      IExpr variable = range.arg1();
      IExpr integrand = copy.arg1();
      if (!variable.isSymbol()) {
        ISymbol dummy = F.Dummy("t");
        integrand = F.subst(integrand, variable, dummy);
        variable = dummy;
      }
      return F.binaryAST2(S.NIntegrate, integrand, F.list(variable, range.arg2(), range.arg3()));
    }
    return copy;
  }

  /**
   * Whether <code>expr</code> is free of <code>variable</code> except inside the inert integrals
   * which have it as their own variable of integration: there it is bound.
   */
  private static boolean isFreeOutsideIntegrals(IExpr expr, IExpr variable) {
    IExpr outside = expr.replaceAll(e -> e.isInactiveFunction(S.Integrate) && e.isAST2()
        && e.second().isList3() && e.second().first().equals(variable) ? S.Null : F.NIL);
    return (outside.isPresent() ? outside : expr).isFree(variable);
  }

  /**
   * Whether <code>remainder</code>, the machine number which is left of <code>function</code> after
   * the rewrites, is the rounding error of the machine numbers of <code>function</code>: the largest
   * of them and the sum of it and the remainder are equal with the tolerance of <code>Equal</code>.
   * <code>Sin(x)^2+Cos(x)^2-1.000000000000001</code> leaves <code>-1.1*10^-15</code>.
   */
  private static boolean isRoundingRemainder(IExpr remainder, IAST function, EvalEngine engine) {
    if (!remainder.isInexactNumber() || remainder instanceof ApfloatNum
        || remainder instanceof org.matheclipse.core.expression.ApcomplexNum) {
      return false;
    }
    double scale = 0.0;
    final java.util.List<IExpr> numbers = new java.util.ArrayList<>();
    function.has(x -> {
      if (x.isInexactNumber()) {
        numbers.add(x);
      }
      return false;
    }, true);
    IExpr largest = F.NIL;
    for (IExpr number : numbers) {
      if (number instanceof ApfloatNum
          || number instanceof org.matheclipse.core.expression.ApcomplexNum) {
        // the digits of an arbitrary precision number decide
        return false;
      }
      double size = ((INumber) number).abs().evalf();
      if (size > scale) {
        scale = size;
        largest = number;
      }
    }
    if (largest.isNIL()) {
      return false;
    }
    final IExpr magnitude = F.num(scale);
    return engine.evalQuiet(F.Equal(F.Plus(magnitude, remainder), magnitude)).isTrue();
  }

  public static boolean isPossibleZeroQ(IAST function, boolean fastTest, double tolerance,
      EvalEngine engine) {
    if (function.has(x -> x.isInactiveFunction(S.Integrate), true)) {
      IExpr merged = mergeInertIntegrals(function, tolerance, engine);
      if (merged.isZero()) {
        return true;
      }
      if (!merged.isAST()) {
        return merged.isPossibleZero(fastTest, tolerance);
      }
      if (merged != function) {
        // what is left of the derivative of an integral with a parameter is a rational function
        // of the parameters, which is zero over one denominator
        IExpr together = TimeLimits.callOrNil(engine, () -> engine.evalQuiet(F.Together(merged)),
            org.matheclipse.core.basic.MachineProfile.millis(MERGE_TOGETHER_MILLIS));
        if (together.isPresent() && together.isZero()) {
          return true;
        }
      }
      // the values of the integrals at sample points decide; the test below would take an inert
      // integral for a symbol
      int sampled = isZeroWithInertIntegralsAtSamples(merged, engine);
      if (sampled != 0) {
        return sampled > 0;
      }
      if (merged != function) {
        return isPossibleZeroQ((IAST) merged, fastTest, tolerance, engine);
      }
    }
    if (function.isConditionalExpression()) {
      IExpr arg1 = function.arg1();
      if (arg1.isZero()) {
        return true;
      }
      if (arg1.isPossibleZero(fastTest, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
        return true;
      }
      return false;
    }
    if (function.isTimes() && function.exists(a -> a.isNumber() && !a.isInexactNumber())) {
      // a nonzero exact factor doesn't change whether the product is 0, but it scales a machine
      // rounding error of the other factors beyond the tolerance
      if (function.exists(IExpr::isZero)) {
        return true;
      }
      IASTAppendable factors = F.TimesAlloc(function.argSize());
      function.filter(factors, a -> !(a.isNumber() && !a.isInexactNumber()));
      IExpr rest = factors.oneIdentity1();
      if (rest.isAST()) {
        return isPossibleZeroQ((IAST) rest, fastTest, tolerance, engine);
      }
      return rest.isPossibleZero(fastTest, tolerance);
    }
    if (function.has(x -> x.isAST(S.RootSum, 3), true) || (engine.getSimplifyDepth() == 0
        && function.has(CompareUtil::isParametricRoot, true))) {
      // a RootSum is no numeric function for the tests below, but it has numeric values: the sum
      // of its summand over the roots, the parameters of the summand bound. So has a Root of a
      // polynomial with a parameter, at a value of the parameter; Simplify, which asks for every
      // quotient it visits, doesn't sample the roots of a solution with parameters.
      if (isZeroAtParametricRoot(function, engine)) {
        return true;
      }
      int sampled = isZeroWithRootSumsAtSamples(function, engine);
      if (sampled != 0) {
        return sampled > 0;
      }
    }
    try {
      VariablesSet varSet = new VariablesSet(function);
      if (varSet.isEmpty() || isNumericWithSlotsOnly(function, varSet)) {
        INumber num = function.isNumericFunction(true) ? function.evalNumber() : null;
        if (num instanceof ApfloatNum && num.reDoubleValue() == 0.0
            && ((ApfloatNum) num).apfloatValue().signum() != 0) {
          // an exact value below the machine range, like Pi^(-1000)
          return false;
        }
        if (num == null || !(F.isZero(num.reDoubleValue(), tolerance)
            && F.isZero(num.imDoubleValue(), tolerance))) {
          if (num != null && isCancellationOfHugeTerms(function, num, engine)) {
            // terms too large for the machine precision to cancel: more digits decide
            return isZeroWithRisingPrecision(function, false, engine);
          }
          return false;
        }
        // A machine value next to 0 is what a difference of equal numbers leaves, or a small
        // number: E^(-30), Sin(10^(-12)), Tanh(100)-1. More digits decide - of exact numbers:
        // an inexact one has the digits it has, and the tolerance is the test.
        return function.has(x -> x.isInexactNumber(), true)
            || isZeroWithRisingPrecision(function, true, engine);
      }

      if (isNonzeroAtGenericPoint(function, varSet.getVarList(), engine)) {
        // the symbolic rewrites below cost far more than one numerical value: 3+Tan((2+k)*Pi/5)
        return false;
      }

      boolean expandedAll = false;
      if (function.leafCount() < Config.MAX_POSSIBLE_ZERO_LEAFCOUNT / 5) {
        IExpr expr;
        if (function.hasTrigonometricFunction()) {
          expr = S.TrigToExp.of(engine, function);
          // Simplify() asks whether numerator-denominator is zero for every Times it visits, so
          // while it is running this must stay a test and not become a second simplifier: each
          // nested simplifyStep() runs the whole pipeline again, and those nestings stack — up to
          // four deep on FullSimplify(Cosh(x)/(b*Cosh(x)+c*Sinh(x))). The exponential form that
          // TrigToExp() just produced is what decides the test; evaluating it is enough.
          if (engine.getSimplifyDepth() == 0
              && expr.leafCount() < Config.MAX_SIMPLIFY_APART_LEAFCOUNT) {
            expr = SimplifyUtil.simplifyStep(expr, expr, !fastTest, true, engine);
          } else {
            expr = engine.evaluate(expr);
          }
        } else {
          expr = F.evalExpandAll(function);
          if (expr.isZero()) {
            return true;
          }
          expandedAll = true;
        }

        if (!expr.isAST()) {
          return expr.isZero() || isRoundingRemainder(expr, function, engine);
        }
        function = (IAST) expr;
      }

      if (function.isNumericFunction(varSet)) {
        IAST variables = varSet.getVarList();
        if (variables.argSize() == 1) {
          IExpr derived = engine.evaluate(F.D(function, variables.get(1)));
          if (derived.isNumericFunction()) {
            // The derivative is a constant. A number is a coefficient of the function, and
            // 1.0*^-20 is not 0; an expression may be 0, E^(I*Pi/4)-(-1)^(1/4).
            Boolean zeroDerivative = null;
            if (derived.isNumber()) {
              zeroDerivative = derived.isZero();
            } else if (engine.evalN(derived).isNumber()) {
              zeroDerivative = derived.isPossibleZero(fastTest, tolerance);
            }
            if (zeroDerivative != null) {
              if (zeroDerivative) {
                // A function with the derivative 0 is constant between its jumps, and 0 only if
                // it is 0 on each side of them: ArcCot(x)+ArcTan(x)-Pi/2 is 0 at x == 0 and for
                // x > 0, and -Pi for x < 0; ArcTan(Tan(x))-x is 0 up to Pi/2 only.
                int zeros = 0;
                for (INumber point : PIECEWISE_CONSTANT_POINTS) {
                  COMPARE_TERNARY possibeZero =
                      isPossibeZeroFixedValues(point, function, variables, engine);
                  if (possibeZero == IExpr.COMPARE_TERNARY.FALSE) {
                    return false;
                  }
                  if (possibeZero == IExpr.COMPARE_TERNARY.TRUE) {
                    zeros++;
                  }
                }
                if (zeros > 0) {
                  return true;
                }
              } else {
                return false;
              }
            }
          }
        }

        if (!function.isFree(S.AppellF1, true)) {
          // the symmetry of AppellF1 and its reductions to Hypergeometric2F1 decide some
          // identities exactly; the numeric samples below depend on how fast the series converge
          IExpr canonical = canonicalAppellF1(function);
          if (canonical != function && engine.evalQuiet(canonical).isZero()) {
            return true;
          }
        }
        if (!function.isFree(S.AppellF1, true)
            && function.isFreeAST(h -> !isSeriesNearOrigin(h) && isSpecialNumericFunction(h))) {
          COMPARE_TERNARY sampled = isPossibleZeroNearOrigin(function, variables, engine);
          if (sampled != IExpr.COMPARE_TERNARY.UNDECIDABLE) {
            return sampled == IExpr.COMPARE_TERNARY.TRUE;
          }
        }

        if (function.isFreeAST(h -> isSpecialNumericFunction(h))) {
          int trueCounter = 0;

          // 1. step test some special complex numeric values
          COMPARE_TERNARY possibeZero = isPossibeZeroFixedValues(F.C0, function, variables, engine);
          if (possibeZero == IExpr.COMPARE_TERNARY.FALSE) {
            return false;
          }
          if (possibeZero == IExpr.COMPARE_TERNARY.TRUE) {
            trueCounter++;
          }
          possibeZero = isPossibeZeroFixedValues(F.C1, function, variables, engine);
          if (possibeZero == IExpr.COMPARE_TERNARY.FALSE) {
            return false;
          }
          if (possibeZero == IExpr.COMPARE_TERNARY.TRUE) {
            trueCounter++;
          }
          possibeZero = isPossibeZeroFixedValues(F.CN1, function, variables, engine);
          if (possibeZero == IExpr.COMPARE_TERNARY.FALSE) {
            return false;
          }
          if (possibeZero == IExpr.COMPARE_TERNARY.TRUE) {
            trueCounter++;
          }
          possibeZero = isPossibeZeroFixedValues(F.CI, function, variables, engine);
          if (possibeZero == IExpr.COMPARE_TERNARY.FALSE) {
            return false;
          }
          if (possibeZero == IExpr.COMPARE_TERNARY.TRUE) {
            trueCounter++;
          }
          possibeZero = isPossibeZeroFixedValues(F.CNI, function, variables, engine);
          if (possibeZero == IExpr.COMPARE_TERNARY.FALSE) {
            return false;
          }
          if (possibeZero == IExpr.COMPARE_TERNARY.TRUE) {
            trueCounter++;
          }

          // None of the fixed values refuted the zero. One where the function is undefined decides
          // nothing: (x^2-1)/(x-1) - (x+1) is 0/0 at x == 1.
          boolean sampleAtRandom = trueCounter >= 3;
          if (!sampleAtRandom) {
            // the fixed values may all be poles: one random point says whether there are values
            possibeZero = isPossibeZero(function, variables, engine);
            if (possibeZero == IExpr.COMPARE_TERNARY.FALSE) {
              return false;
            }
            sampleAtRandom = possibeZero == IExpr.COMPARE_TERNARY.TRUE;
          }
          if (sampleAtRandom) {
            // 2. step test some random complex numeric values
            for (int i = 0; i < 36; i++) {
              possibeZero = isPossibeZero(function, variables, engine);
              if (possibeZero == IExpr.COMPARE_TERNARY.FALSE) {
                return false;
              }
              if (possibeZero == IExpr.COMPARE_TERNARY.TRUE) {
                trueCounter++;
              }
            }
            if (trueCounter > 28) {
              return true;
            }
          }
          if (fastTest) {
            return false;
          }
        } else if (function.isFreeAST(h -> isSpecialNumericFunction(h) && !h.isPower())) {
          // Powers of variable expressions: a sample can sit on another branch of a root, so a
          // sample which is not zero decides nothing, but zero at every sample is a zero.
          // a*(b/a)^(4/3) - b*(b/a)^(1/3) is one, and the symbolic tests below do not see it: Rubi's
          // NeQ was true for it and chose a rule which gave an antiderivative with a wrong factor.
          if (isZeroAtEverySample(function, variables, engine)) {
            return true;
          }
        }
      }


      IExpr temp = numericSubstitution(function);
      if (temp.isPresent()) {
        temp = engine.evaluate(temp);
        if (temp.isZero()) {
          return true;
        }
      }
      // EllipticPi(1+b/a, p, q) - EllipticPi((a+b)/a, p, q): equal arguments in different forms
      temp = togetherInArguments(function, engine);
      if (temp.isPresent() && engine.evaluate(temp).isZero()) {
        return true;
      }
      if (!expandedAll) {
        // AppellF1(.., 2*c/(2*c*d-(b+s)*e)) - AppellF1(.., 2*c/(2*c*d-b*e-s*e)): an expression too
        // large for the ExpandAll above, whose function arguments are equal once expanded
        temp = expandInArguments(function, engine);
        if (temp.isPresent() && engine.evaluate(temp).isZero()) {
          return true;
        }
      }
      return isZeroTogether(function, engine);
    } catch (ValidateException ve) {
      Errors.printMessage(S.PossibleZeroQ, ve, engine);
    }
    return false;
  }

  /**
   * <code>expr</code> with the sums, products and powers among the arguments of its functions put
   * over one denominator by <code>Together</code>, from the inside out, so that arguments which are
   * equal but written differently, <code>1+b/a</code> and <code>(a+b)/a</code>, become one
   * expression.
   *
   * @return {@link F#NIL} if no argument changed
   */
  private static @AllowNIL IExpr togetherInArguments(IExpr expr, EvalEngine engine) {
    if (!expr.isAST()) {
      return F.NIL;
    }
    IAST ast = (IAST) expr;
    IASTMutable result = F.NIL;
    boolean function = ast.head().isBuiltInSymbol() && !ast.isPlus() && !ast.isTimes()
        && !ast.isPower() && !ast.isList();
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      IExpr inner = togetherInArguments(arg, engine);
      IExpr newArg = inner.orElse(arg);
      if (function && (newArg.isPlus() || newArg.isTimes() || newArg.isPower())) {
        IExpr together = engine.evaluate(F.Together(newArg));
        if (!together.equals(newArg)) {
          newArg = together;
        }
      }
      if (newArg != arg) {
        if (result.isNIL()) {
          result = ast.copy();
        }
        result.set(i, newArg);
      }
    }
    return result;
  }

  /**
   * <code>expr</code> with the arguments of its functions and the bases of its powers with a
   * non-integer exponent expanded by <code>ExpandAll</code>, so that arguments which are equal but
   * written differently, <code>2*c*d-(b+s)*e</code> and <code>2*c*d-b*e-s*e</code>, become one
   * expression. Sums and products themselves are not multiplied out: their factors are what the
   * expansion of a whole expression would let grow.
   *
   * @return {@link F#NIL} if no argument changed
   */
  private static @AllowNIL IExpr expandInArguments(IExpr expr, EvalEngine engine) {
    if (!expr.isAST()) {
      return F.NIL;
    }
    IAST ast = (IAST) expr;
    if (ast.isPower() && !ast.exponent().isInteger()) {
      // Sqrt(AppellF1(..)): a base which isn't expanded can have functions in it
      IExpr base = expandArgument(ast.base(), engine);
      if (base.isNIL()) {
        base = expandInArguments(ast.base(), engine);
      }
      IExpr exponent = expandArgument(ast.exponent(), engine);
      if (base.isPresent() || exponent.isPresent()) {
        return F.Power(base.orElse(ast.base()), exponent.orElse(ast.exponent()));
      }
      return F.NIL;
    }
    boolean function = ast.head().isBuiltInSymbol() && !ast.isPlus() && !ast.isTimes()
        && !ast.isPower() && !ast.isList();
    IASTMutable result = F.NIL;
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      IExpr newArg = function ? expandArgument(arg, engine) : expandInArguments(arg, engine);
      if (newArg.isPresent()) {
        if (result.isNIL()) {
          result = ast.copy();
        }
        result.set(i, newArg);
      }
    }
    return result;
  }

  /**
   * <code>ExpandAll(arg)</code> for a sum, product or power of moderate size.
   *
   * @return {@link F#NIL} if <code>arg</code> is not expanded or doesn't change
   */
  private static @AllowNIL IExpr expandArgument(IExpr arg, EvalEngine engine) {
    if ((arg.isPlus() || arg.isTimes() || arg.isPower())
        && arg.leafCount() < Config.MAX_POSSIBLE_ZERO_LEAFCOUNT / 5) {
      IExpr expanded = F.evalExpandAll(arg, engine);
      if (!expanded.equals(arg)) {
        return expanded;
      }
    }
    return F.NIL;
  }

  /**
   * Substitute every numeric (sub-)expression of <code>expr</code> by its {@link INumber} value.
   *
   * <p>
   * Arguments which the {@link ISymbol#NHOLDFIRST} / {@link ISymbol#NHOLDREST} attributes of their
   * head protect are left alone. For those heads a number is a structural index and not a value, so
   * numericalizing it doesn't produce a numeric approximation but an invalid expression:
   * <code>Derivative(1)[y][x]</code> would become <code>Derivative(1.0)[y][x]</code> and
   * <code>Surd(x,3)</code> would become <code>Surd(x,3.0)</code>, both of which their evaluator
   * rejects with an error message.
   *
   * @return {@link F#NIL} if nothing was substituted
   */
  private static @AllowNIL IExpr numericSubstitution(IExpr expr) {
    if (expr.isNumericFunction(true)) {
      IExpr number = IExpr.ofNullable(expr.evalNumber());
      if (number.isPresent()) {
        return number;
      }
    }
    if (!expr.isAST()) {
      return F.NIL;
    }
    IAST ast = (IAST) expr;
    final int attributes =
        ast.head().isSymbol() ? ((ISymbol) ast.head()).getAttributes() : ISymbol.NOATTRIBUTE;
    if (Attribute.NHOLDALL.isSetIn(attributes)) {
      return F.NIL;
    }
    if (ast.head().isSymbol() && !Attribute.NUMERICFUNCTION.isSetIn(attributes)) {
      // the arguments of a function like f(5) are not numbers to approximate: f(5.0) may be an
      // error for f, and a polynomial asks about each of its coefficients
      return F.NIL;
    }
    IASTMutable result = F.NIL;
    // start at the head, because it can be a `Derivative(1)[y]` like expression itself
    for (int i = 0; i < ast.size(); i++) {
      if (isNHold(attributes, i)) {
        continue;
      }
      IExpr temp = numericSubstitution(ast.get(i));
      if (temp.isPresent()) {
        if (result.isNIL()) {
          result = ast.copy();
        }
        if (i == 0) {
          // The loop starts at the head on purpose, see above, but the fixed size AST classes -
          // B1, B2 and the rest - refuse a write to index 0: another head means another expression
          // class, so there is nowhere to put it. setAtCopy() rebuilds them instead, where set()
          // only answers an IndexOutOfBoundsException.
          result = result.setAtCopy(0, temp);
        } else {
          result.set(i, temp);
        }
      }
    }
    return result;
  }

  /**
   * Test if the argument at <code>position</code> is protected from numericalization by the
   * {@link ISymbol#NHOLDFIRST} / {@link ISymbol#NHOLDREST} attributes of its head.
   *
   * @param attributes the attributes bitmask of the heads symbol
   * @param position <code>0</code> is the head itself, which is never held
   */
  private static boolean isNHold(int attributes, int position) {
    if (position == 1) {
      return Attribute.NHOLDFIRST.isAnySetIn(attributes);
    }
    if (position > 1) {
      return Attribute.NHOLDREST.isAnySetIn(attributes);
    }
    return false;
  }

  /**
   * Whether <code>function</code> is zero at the fixed sample points and at random complex points,
   * and at no point clearly not zero. Points where it has no value are left out, but at most a few.
   */
  private static boolean isZeroAtEverySample(IAST function, IAST variables, EvalEngine engine) {
    int zeros = 0;
    int samples = 0;
    for (INumber number : new INumber[] {F.C0, F.C1, F.CN1, F.CI, F.CNI}) {
      IExpr sample = function.replaceAll(F.mapList(variables, t -> F.Rule(t, number)));
      COMPARE_TERNARY zero = isPossibleZeroExact(sample, engine);
      if (zero == IExpr.COMPARE_TERNARY.UNDECIDABLE) {
        zero = isZeroAtSample(sample, engine);
      }
      if (zero == IExpr.COMPARE_TERNARY.FALSE) {
        return false;
      }
      samples++;
      if (zero == IExpr.COMPARE_TERNARY.TRUE) {
        zeros++;
      }
    }
    final ThreadLocalRandom tlr = ThreadLocalRandom.current();
    final IExpr[] sample = new IExpr[1];
    for (int i = 0; i < 36; i++) {
      COMPARE_TERNARY zero = isPossibleZeroAtRandomPoint(function, variables, true, sample, engine);
      zero = isZeroAtSample(sample[0], zero, engine);
      if (zero == IExpr.COMPARE_TERNARY.FALSE) {
        return false;
      }
      samples++;
      if (zero == IExpr.COMPARE_TERNARY.TRUE) {
        zeros++;
      }
    }
    // real points of both signs and of small and large size: an identity may fail on the branch
    // cut of a root only, which the complex points never hit. A point where the function has no
    // value says nothing here.
    final int realSamples = realSampleCount(variables.argSize());
    int ladders = 0;
    // The machine value of a sample is taken from machine numbers if a power has variables in its
    // base and its exponent: the exact value, which N computes first, has powers like
    // (1+a*x)^(n^2/2) of rationals with thousands of digits; E^x stays symbolic. Otherwise from the exact sample, whose evaluation cancels
    // equal terms exactly: 1+b/a and (a+b)/a are one number, while their machine values may lie on
    // either side of the branch cut of EllipticPi(n, ...) and its evaluation can take seconds.
    final boolean machineScreen =
        function.has(x -> x.isPower() && !x.exponent().isNumericFunction(true)
            && !x.base().isNumericFunction(true), true);
    for (int i = 0; i < realSamples; i++) {
      engine.checkTimeLimit();
      IASTAppendable machineRules = F.ListAlloc(variables.argSize());
      IAST rules = realSamplePoint(variables, i, realSamples, tlr, machineRules);
      // only a machine value which isn't 0 asks for more digits, and a few of them have the answer
      if (isPossibleZeroApproximate(
          function.replaceAll(machineScreen ? machineRules : rules),
          engine) == IExpr.COMPARE_TERNARY.FALSE && ladders++ < MAX_REAL_LADDERS
          && isZeroAtSample(function.replaceAll(rules), engine) == IExpr.COMPARE_TERNARY.FALSE) {
        return false;
      }
    }
    return zeros >= samples - 3;
  }

  /** The number of real sample points for <code>n</code> variables. */
  private static int realSampleCount(int n) {
    return Math.min(REAL_SAMPLES << Math.min(n, MAX_SIGN_BITS), MAX_REAL_SAMPLES);
  }

  /**
   * The real sample point <code>i</code> of <code>realSamples</code>, each variable with a value
   * and a sign of its own: a cut may lie in one sign combination only, Sqrt(x/a) sees none of
   * them while x and a are equal. Each sign combination runs through the sizes in [1/8, 64], so
   * that no part is left out, in another order for each variable: x small and a large is a part
   * as well.
   *
   * @param machineRules the same point as machine numbers is appended
   * @return the rules of the exact point
   */
  private static IAST realSamplePoint(IAST variables, int i, int realSamples,
      ThreadLocalRandom random, IASTAppendable machineRules) {
    final int n = variables.argSize();
    final int signBits = Math.min(n, MAX_SIGN_BITS);
    final int sizes = Math.max(realSamples >> signBits, 1);
    final int visit = i >> signBits;
    IASTAppendable rules = F.ListAlloc(n);
    for (int j = 0; j < n; j++) {
      final int size = (visit * (2 * j + 1) + j) % sizes;
      final double magnitude = 0.125 * Math.pow(512.0, (size + random.nextDouble()) / sizes);
      final boolean negative = j < signBits ? (i >> j & 1) != 0 : random.nextBoolean();
      IRational value = exactNumber(negative ? -magnitude : magnitude);
      rules.append(F.Rule(variables.get(j + 1), value));
      machineRules.append(F.Rule(variables.get(j + 1), F.num(value.doubleValue())));
    }
    return rules;
  }

  /**
   * The number of real points {@link #isZeroAtEverySample(IAST, IAST, EvalEngine)} tests for each
   * sign combination of the variables, up to {@link #MAX_REAL_SAMPLES} in all.
   */
  private static final int REAL_SAMPLES = 8;

  /** The upper limit of the real points. Only a true zero pays for all of them. */
  private static final int MAX_REAL_SAMPLES = 128;

  /** The sign of a variable beyond this number isn't stratified. */
  private static final int MAX_SIGN_BITS = 7;

  /** The real points whose machine value is checked with more digits. */
  private static final int MAX_REAL_LADDERS = 8;

  /** Below this leaf count a machine value of a sample isn't checked with more digits. */
  private static final int DEEP_CANCELLATION_LEAFCOUNT = 30;

  /** The rational number next to <code>value</code> with the denominator 1024. */
  private static IRational exactNumber(double value) {
    return F.QQ(Math.round(value * 1024.0), 1024L);
  }

  /**
   * The zero test of a function at an exact sample point. A machine value which is not 0 proves
   * nothing, because terms may cancel far below the size of the sum: the residual of an
   * antiderivative lands above any tolerance when a subterm of a logarithm loses its digits, and a
   * denominator which cancels to 0.0 looks like a pole. More digits decide.
   */
  private static COMPARE_TERNARY isZeroAtSample(IExpr sample, EvalEngine engine) {
    return isZeroAtSample(sample, isPossibleZeroApproximate(sample, engine), engine);
  }

  /**
   * The zero test of a function at an exact sample point whose machine value gave
   * <code>zero</code>.
   */
  private static COMPARE_TERNARY isZeroAtSample(IExpr sample, COMPARE_TERNARY zero,
      EvalEngine engine) {
    if (zero != IExpr.COMPARE_TERNARY.TRUE && sample.isAST()
        && sample.leafCount() >= DEEP_CANCELLATION_LEAFCOUNT
        && isZeroWithRisingPrecision((IAST) sample, false, engine)) {
      return IExpr.COMPARE_TERNARY.TRUE;
    }
    return zero;
  }

  public static boolean isSpecialNumericFunction(IExpr head) {
    if (head.isPower()) {
      if (!head.exponent().isNumber()) {
        return false;
      }
      // a power of a number, Sqrt(3), is a constant: only a root of a variable expression has
      // branches which the sample points may sit on
      return !head.base().isNumericFunction(true);
    }
    int h = head.headID();

    return h == ID.AppellF1 || h == ID.Clip
    // || h == ID.Cosh
        || h == ID.Csch || h == ID.Cot || h == ID.Csc || h == ID.Gamma || h == ID.HankelH1
        || h == ID.HankelH2 || h == ID.Hypergeometric0F1 || h == ID.Hypergeometric1F1
        || h == ID.Hypergeometric2F1 || h == ID.Hypergeometric1F1Regularized
        || h == ID.HypergeometricPFQ || h == ID.HypergeometricPFQRegularized
        || h == ID.HypergeometricU || h == ID.JacobiAmplitude || h == ID.JacobiCD
        || h == ID.JacobiCN || h == ID.JacobiCS || h == ID.JacobiDC || h == ID.JacobiDN
        || h == ID.JacobiDS || h == ID.JacobiNC || h == ID.JacobiND || h == ID.JacobiNS
        || h == ID.JacobiSC || h == ID.JacobiSD || h == ID.JacobiSN
        || h == ID.JacobiZeta || h == ID.KleinInvariantJ || h == ID.Log || h == ID.Piecewise
        // || h == ID.Power
        || h == ID.ProductLog
        // || h == ID.Sinh
        || h == ID.StruveH || h == ID.StruveL || h == ID.Tan || h == ID.WeierstrassHalfPeriods
        || h == ID.WeierstrassInvariants || h == ID.WeierstrassP || h == ID.WeierstrassPPrime
        || h == ID.InverseWeierstrassP;
  }

  public static boolean isZeroTogether(IExpr expr, EvalEngine engine) {
    // expr = F.expandAll(expr, true, true);
    // expr = engine.evaluate(expr);
    // if (expr.isZero()) {
    // return true;
    // }
    long leafCount = expr.leafCount();
    if (leafCount > Config.MAX_POSSIBLE_ZERO_LEAFCOUNT) {
      return false;
    }
    if (expr.isPlusTimesPower()) {
      if (leafCount > (Config.MAX_POSSIBLE_ZERO_LEAFCOUNT / 4)) {
        return false;
      }
      expr = engine.evaluate(F.Together(expr));
      if (expr.isNumber()) {
        return expr.isZero();
      }
      if (expr.isTimes()) {
        IExpr denominator = engine.evalN(F.Denominator(expr));
        if (!denominator.isZero() //
            && !denominator.isOne()) {
          IExpr numerator = engine.evaluate(F.Numerator(expr));
          if (numerator.isAST()) {
            return CompareUtil.isPossibleZeroQ((IAST) numerator, false,
                Config.SPECIAL_FUNCTIONS_TOLERANCE, engine);
          }
        }
      }
    }
    return false;
  }

  /**
   * Maps the elements of the <code>expr</code> with the cloned <code>replacement</code>. <code>
   * replacement</code> is an IAST where the argument at the given position will be replaced by the
   * currently mapped element. Thread over the following headers: <code>
   * S.List S.And, S.Or, S.Xor, S.Nand, S.Nor, S.Not, S.Implies, S.Equivalent, S.Equal,S.Unequal, S.Less, S.Greater, S.LessEqual, S.GreaterEqual
   * </code>
   *
   * @param expr typically the first element of <code>replacement</code> ast.
   * @param replacement an IAST there the argument at the given position is replaced by the
   *        currently mapped argument of this IAST.
   * @param position
   * @return
   */
  /**
   * Like {@link #threadListLogicEquationOperators(IExpr, IAST, int)}, and into both sides of a
   * <code>Rule</code> or <code>RuleDelayed</code>: <code>Factor(x-&gt;b^2-4)</code> is
   * <code>x-&gt;(b-2)*(b+2)</code>.
   */
  public static IAST threadListLogicEquationRuleOperators(IExpr expr, IAST replacement,
      int position) {
    if (expr.isRuleAST()) {
      return ((IAST) expr).mapThread(replacement, position);
    }
    return threadListLogicEquationOperators(expr, replacement, position);
  }

  public static @AllowNIL IAST threadListLogicEquationOperators(IExpr expr, IAST replacement, int position) {
    if (expr.size() > 1 && expr.isAST()) {
      IAST ast = (IAST) expr;
      if (CompareUtil.LIST_LOGIC_EQUATION_HEADS.contains(ast.head())) {
        // IASTMutable copy = replacement.setAtCopy(position, null);
        return ast.mapThread(replacement, position);
      }
    }
    return F.NIL;
  }

  /**
   * Maps the elements of the <code>expr</code> with the cloned <code>replacement</code>. <code>
   * replacement</code> is an IAST where the argument at the given position will be replaced by the
   * currently mapped element. Thread over the following headers: <code>
   * S.And, S.Or, S.Xor, S.Nand, S.Nor, S.Not, S.Implies, S.Equivalent, S.Equal,S.Unequal, S.Less, S.Greater, S.LessEqual, S.GreaterEqual
   * </code>
   *
   * @param expr typically the first element of <code>replacement</code> ast.
   * @param replacement an IAST there the argument at the given position is replaced by the
   *        currently mapped argument of this IAST.
   * @param position
   * @return
   */
  public static @AllowNIL IAST threadLogicEquationOperators(IExpr expr, IAST replacement, int position) {
    if (expr.size() > 1 && expr.isAST()) {
      IAST ast = (IAST) expr;
      if (CompareUtil.LOGIC_EQUATION_HEADS.contains(ast.head())) {
        // IASTMutable copy = replacement.setAtCopy(position, null);
        return ast.mapThread(replacement, position);
      }
    }
    return F.NIL;
  }

  /**
   * Maps the elements of the <code>expr</code> with the cloned <code>replacement</code>. <code>
   * replacement</code> is an IAST where the argument at the given position will be replaced by the
   * currently mapped element. Thread over the following headers: <code>
   * S.Plus, S.And, S.Or, S.Xor, S.Nand, S.Nor, S.Not, S.Implies, S.Equivalent, S.Equal,S.Unequal, S.Less, S.Greater, S.LessEqual, S.GreaterEqual
   * </code>
   *
   * @param expr typically the first element of <code>replacement</code> ast.
   * @param replacement an IAST there the argument at the given position is replaced by the
   *        currently mapped argument of this IAST.
   * @param position
   * @return
   */
  public static @AllowNIL IAST threadPlusLogicEquationOperators(IExpr expr, IAST replacement, int position) {
    if (expr.size() > 1 && expr.isAST()) {
      IAST ast = (IAST) expr;
      if (CompareUtil.PLUS_LOGIC_EQUATION_HEADS.contains(ast.head())) {
        // IASTMutable copy = replacement.setAtCopy(position, null);
        return ast.mapThread(replacement, position);
      }
    }
    return F.NIL;
  }

  private CompareUtil() {
    // private constructor to avoid instantiation
  }
}
