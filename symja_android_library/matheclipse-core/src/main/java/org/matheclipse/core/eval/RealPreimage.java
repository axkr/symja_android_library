package org.matheclipse.core.eval;

import java.util.function.UnaryOperator;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The real numbers <code>u</code> for which a function value <code>f(u)</code> is in a given set of
 * intervals. The function is described by its monotone branches, each with its domain and its
 * range: <code>Cosh(u)&gt;=2</code> holds for <code>u&lt;=-ArcCosh(2)</code> and for
 * <code>u&gt;=ArcCosh(2)</code>, <code>Sqrt(u)&lt;4</code> for <code>0&lt;=u&lt;16</code>.
 */
final class RealPreimage {

  /** A strictly monotone branch of a function. */
  private record Branch(IAST domain, IAST range, boolean increasing, UnaryOperator<IExpr> inverse) {
  }

  private static final IExpr PI_HALF = F.Times(F.C1D2, S.Pi);

  private static final IExpr MINUS_PI_HALF = F.Times(F.CN1D2, S.Pi);

  private RealPreimage() {}

  /**
   * The values <code>u</code> with <code>f(u)</code> in the given intervals.
   *
   * @param function the expression <code>f(u)</code> with one argument
   * @param values an <code>IntervalData</code> expression
   * @return {@link F#NIL} if the function isn't known to have finitely many monotone branches or
   *         the bounds can't be compared
   */
  static @AllowNIL IAST ofUnary(IAST function, IAST values, EvalEngine engine) {
    Branch[] branches = unaryBranches(function.headID());
    return branches == null ? F.NIL : preimage(branches, values, engine);
  }

  /**
   * The values <code>u</code> with <code>u^exponent</code> in the given intervals, for a real
   * exponent. A power with an exponent that isn't an integer is real for <code>u&gt;=0</code> only.
   *
   * @return {@link F#NIL} if the bounds can't be compared or the exponent isn't a real number
   */
  static @AllowNIL IAST ofPower(IExpr exponent, IAST values, EvalEngine engine) {
    if (!exponent.isRealResult() || exponent.isZero()) {
      return F.NIL;
    }
    final boolean negative = exponent.isNegativeResult();
    if (!negative && !exponent.isPositiveResult()) {
      return F.NIL;
    }
    final IExpr reciprocal = engine.evaluate(F.Power(exponent, F.CN1));
    final IAST domain = negative ? positive() : nonNegative();
    final Branch right = new Branch(domain, domain, !negative, v -> F.Power(v, reciprocal));
    if (!exponent.isInteger()) {
      return preimage(new Branch[] {right}, values, engine);
    }
    final IAST mirrored = negative ? negative() : nonPositive();
    final Branch left;
    if (exponent.isEvenResult()) {
      left = new Branch(mirrored, domain, negative, v -> F.Negate(F.Power(v, reciprocal)));
    } else {
      left = new Branch(mirrored, mirrored, !negative,
          v -> F.Negate(F.Power(F.Negate(v), reciprocal)));
    }
    return preimage(new Branch[] {left, right}, values, engine);
  }

  /**
   * The values <code>u</code> with <code>base^u</code> in the given intervals, for a positive base.
   *
   * @return {@link F#NIL} if the bounds can't be compared or the base isn't a positive number
   *         different from <code>1</code>
   */
  static @AllowNIL IAST ofExponential(IExpr base, IAST values, EvalEngine engine) {
    if (!base.isRealResult() || !base.isPositiveResult()) {
      return F.NIL;
    }
    final boolean increasing = engine.evalGreater(base, F.C1);
    if (!increasing && !engine.evalLess(base, F.C1)) {
      return F.NIL;
    }
    return preimage(
        new Branch[] {new Branch(line(), positive(), increasing,
            v -> base.isE() ? F.Log(v) : F.Divide(F.Log(v), F.Log(base)))},
        values, engine);
  }

  private static @AllowNIL IAST preimage(Branch[] branches, IAST values, EvalEngine engine) {
    if (!values.isIntervalData() || !hasRealBounds(values)) {
      return F.NIL;
    }
    IASTAppendable union = F.ast(S.IntervalData, branches.length * values.argSize());
    for (Branch branch : branches) {
      IAST common = IntervalDataSym.intersection(values, branch.range, engine, true);
      if (common.isNIL()) {
        return F.NIL;
      }
      final IAST range = (IAST) branch.range.arg1();
      final IAST domain = (IAST) branch.domain.arg1();
      // the values at the ends of the range belong to the ends of the domain
      final int atMinimum = branch.increasing ? 1 : 4;
      final int atMaximum = branch.increasing ? 4 : 1;
      for (int i = 1; i < common.size(); i++) {
        final IAST part = (IAST) common.get(i);
        IExpr atLower = part.arg1().equals(range.arg1()) ? domain.get(atMinimum)
            : engine.evaluate(branch.inverse.apply(part.arg1()));
        IExpr atUpper = part.arg4().equals(range.arg4()) ? domain.get(atMaximum)
            : engine.evaluate(branch.inverse.apply(part.arg4()));
        if (!isRealBound(atLower) || !isRealBound(atUpper)) {
          return F.NIL;
        }
        union.append(branch.increasing ? F.List(atLower, part.arg2(), part.arg3(), atUpper)
            : F.List(atUpper, part.arg3(), part.arg2(), atLower));
      }
    }
    IAST normalized = IntervalDataSym.normalize(union);
    return normalized.isPresent() ? normalized : union;
  }

  private static boolean hasRealBounds(IAST values) {
    return values.forAll(list -> list.isList4() && isRealBound(list.first())
        && isRealBound(((IAST) list).arg4()));
  }

  private static boolean isRealBound(IExpr bound) {
    return bound.isInfinity() || bound.isNegativeInfinity() || bound.isRealResult();
  }

  /** The branches of a built-in function, or <code>null</code> if it has infinitely many. */
  private static Branch[] unaryBranches(int headID) {
    switch (headID) {
      case ID.Abs:
      case ID.RealAbs:
        return even(nonNegative(), nonNegative(), true, v -> v);
      case ID.Log:
        return one(positive(), line(), true, F::Exp);
      case ID.Sinh:
        return one(line(), line(), true, F::ArcSinh);
      case ID.ArcSinh:
        return one(line(), line(), true, F::Sinh);
      case ID.Cosh:
        return even(nonNegative(), IntervalDataSym.rOpen(F.C1, F.CInfinity), true, F::ArcCosh);
      case ID.ArcCosh:
        return one(IntervalDataSym.rOpen(F.C1, F.CInfinity), nonNegative(), true, F::Cosh);
      case ID.Sech:
        return even(nonNegative(), IntervalDataSym.lOpen(F.C0, F.C1), false, F::ArcSech);
      case ID.ArcSech:
        return one(IntervalDataSym.lOpen(F.C0, F.C1), nonNegative(), false, F::Sech);
      case ID.Tanh:
        return one(line(), IntervalDataSym.open(F.CN1, F.C1), true, F::ArcTanh);
      case ID.ArcTanh:
        return one(IntervalDataSym.open(F.CN1, F.C1), line(), true, F::Tanh);
      case ID.Csch:
        return odd(positive(), positive(), negative(), negative(), F::ArcCsch);
      case ID.ArcCsch:
        return odd(positive(), positive(), negative(), negative(), F::Csch);
      case ID.Coth:
        return odd(positive(), IntervalDataSym.open(F.C1, F.CInfinity), negative(),
            IntervalDataSym.open(F.CNInfinity, F.CN1), F::ArcCoth);
      case ID.ArcCoth:
        return odd(IntervalDataSym.open(F.C1, F.CInfinity), positive(),
            IntervalDataSym.open(F.CNInfinity, F.CN1), negative(), F::Coth);
      case ID.ArcSin:
        return one(IntervalDataSym.close(F.CN1, F.C1),
            IntervalDataSym.close(MINUS_PI_HALF, PI_HALF), true, F::Sin);
      case ID.ArcCos:
        return one(IntervalDataSym.close(F.CN1, F.C1), IntervalDataSym.close(F.C0, S.Pi), false,
            F::Cos);
      case ID.ArcTan:
        return one(line(), IntervalDataSym.open(MINUS_PI_HALF, PI_HALF), true, F::Tan);
      case ID.ArcCot:
        return odd(nonNegative(), IntervalDataSym.lOpen(F.C0, PI_HALF), negative(),
            IntervalDataSym.open(MINUS_PI_HALF, F.C0), F::Cot);
      case ID.ArcCsc:
        return odd(IntervalDataSym.rOpen(F.C1, F.CInfinity),
            IntervalDataSym.lOpen(F.C0, PI_HALF), IntervalDataSym.lOpen(F.CNInfinity, F.CN1),
            IntervalDataSym.rOpen(MINUS_PI_HALF, F.C0), F::Csc);
      case ID.ArcSec:
        return new Branch[] {
            new Branch(IntervalDataSym.lOpen(F.CNInfinity, F.CN1),
                IntervalDataSym.lOpen(PI_HALF, S.Pi), true, F::Sec),
            new Branch(IntervalDataSym.rOpen(F.C1, F.CInfinity),
                IntervalDataSym.rOpen(F.C0, PI_HALF), true, F::Sec)};
      case ID.Erf:
        return one(line(), IntervalDataSym.open(F.CN1, F.C1), true, F::InverseErf);
      case ID.Erfc:
        return one(line(), IntervalDataSym.open(F.C0, F.C2), false, F::InverseErfc);
      default:
        return null;
    }
  }

  private static Branch[] one(IAST domain, IAST range, boolean increasing,
      UnaryOperator<IExpr> inverse) {
    return new Branch[] {new Branch(domain, range, increasing, inverse)};
  }

  /** The two branches of an even function, given by the branch for <code>u&gt;=0</code>. */
  private static Branch[] even(IAST domain, IAST range, boolean increasing,
      UnaryOperator<IExpr> inverse) {
    return new Branch[] {
        new Branch(nonPositive(), range, !increasing, v -> F.Negate(inverse.apply(v))),
        new Branch(domain, range, increasing, inverse)};
  }

  /** The two decreasing branches of an odd function with a pole or a jump at <code>0</code>. */
  private static Branch[] odd(IAST rightDomain, IAST rightRange, IAST leftDomain, IAST leftRange,
      UnaryOperator<IExpr> inverse) {
    return new Branch[] {new Branch(leftDomain, leftRange, false, inverse),
        new Branch(rightDomain, rightRange, false, inverse)};
  }

  private static IAST line() {
    return IntervalDataSym.open(F.CNInfinity, F.CInfinity);
  }

  private static IAST positive() {
    return IntervalDataSym.open(F.C0, F.CInfinity);
  }

  private static IAST nonNegative() {
    return IntervalDataSym.rOpen(F.C0, F.CInfinity);
  }

  private static IAST negative() {
    return IntervalDataSym.open(F.CNInfinity, F.C0);
  }

  private static IAST nonPositive() {
    return IntervalDataSym.lOpen(F.CNInfinity, F.C0);
  }
}
