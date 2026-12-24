package org.matheclipse.core.numerics.series;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.expression.AbstractFractionSym;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.apfloat.ApfloatSeriesAcceleration;

/**
 * The value of an infinite series whose terms oscillate with a fixed frequency, like
 * <code>Sin(7*k/10)/k</code> or <code>Cos(3*k)^2/k^2</code>.
 *
 * <p>
 * The summand is written as a sum of parts <code>E^(I*t*k)*g(k)</code> with a <code>g</code> which
 * doesn't oscillate. The part with <code>t == 0</code> is a series for {@link PrecisionSum}. For the
 * others the terms are added in blocks of <code>m</code>, with <code>m*t</code> far from a multiple
 * of <code>2*Pi</code>: the blocks turn by a large angle from one to the next, and the Levin
 * u-transform of their partial sums converges like the one of an alternating series. A
 * <code>g</code> which grows like a power gives the value of the Abel summation.
 */
public final class OscillatingSum {

  /** The smallest angle by which one block turns against the next. */
  private static final double SMALLEST_TURN = 1.8;

  /** The most terms of one part. */
  private static final int MAX_TERMS = 60_000;

  /** The orders of the Levin transforms which are tried. */
  private static final int[] ORDERS = {20, 30, 42, 56, 72};

  /** The blocks which are added before the transform. */
  private static final int FIRST_BLOCKS = 3;

  /** The digits beyond those of the result. */
  private static final long GUARD_DIGITS = 30L;

  /** The time limit of the decomposition of the summand. */
  private static final long EXPAND_MILLIS = 2000L;

  private static final long MAX_LEAVES = 5000L;

  /** A part <code>E^(I*angle*k)*g(k)</code> of the summand. */
  private static final class Part {
    /** in <code>(-Pi, Pi]</code> */
    final Apfloat angle;
    final IASTAppendable g = F.PlusAlloc(4);

    Part(Apfloat angle) {
      this.angle = angle;
    }
  }

  private final ISymbol k;
  private final long digits;
  private final long work;
  private final EvalEngine engine;
  private final FixedPrecisionApcomplexHelper h;
  private boolean divergent = false;

  public OscillatingSum(ISymbol k, long digits, EvalEngine engine) {
    this.k = k;
    this.digits = digits;
    this.work = digits + GUARD_DIGITS;
    this.engine = engine;
    this.h = new FixedPrecisionApcomplexHelper(work);
  }

  /** Whether {@link #sum(IExpr, long)} found that the series diverges. */
  public boolean isDivergent() {
    return divergent;
  }

  /**
   * The value of <code>Sum(function, {k, lower, Infinity})</code>.
   *
   * @return <code>null</code> if the terms aren't of the kind summed here, or if the series
   *         {@link #isDivergent()}, {@link PrecisionSum#INFINITE_TERM} if a term is infinite
   */
  public Apcomplex sum(IExpr function, long lower) {
    if (function.isFree(x -> isLinearTrig(x)
        || (x.isPower() && x.base().isFree(k) && !x.exponent().isFree(k)), true)) {
      return null;
    }
    List<Part> parts = parts(function);
    if (parts == null || parts.stream().noneMatch(p -> p.angle.signum() != 0)) {
      return null;
    }
    if (hasInfiniteTerm(function, lower)) {
      // the transform of the first terms doesn't show it
      return PrecisionSum.INFINITE_TERM;
    }
    boolean real = true;
    for (long n = lower; n < lower + 6 && real; n++) {
      Apcomplex t = value(function, n);
      if (t == null) {
        return null;
      }
      real = t.imag().signum() == 0;
    }
    Apcomplex sum = Apcomplex.ZERO;
    Part constant = null;
    for (Part part : parts) {
      if (part.angle.signum() == 0) {
        constant = part;
        continue;
      }
      if (real && part.angle.signum() < 0) {
        // the conjugate of the part with the opposite angle
        continue;
      }
      Apcomplex value = levin(part, lower);
      if (value == null) {
        return null;
      }
      if (real) {
        // the angle Pi has no conjugate part
        boolean isPi =
            ApfloatSeriesAcceleration.isRoundingError(part.angle.subtract(ApfloatMath.pi(work)));
        value = isPi ? value.real() : value.real().multiply(new Apfloat(2, work));
      }
      sum = h.add(sum, value);
    }
    if (constant != null) {
      IExpr g = constant.g.oneIdentity0();
      Apcomplex value = PrecisionSum.sum(g, k, lower, digits, engine);
      if (value == null || value == PrecisionSum.INFINITE_TERM) {
        divergent = PrecisionSum.diverges(g, k, lower, engine);
        return null;
      }
      sum = h.add(sum, value);
    }
    return sum;
  }

  /** The time in milliseconds for the zeros of a base which is no polynomial. */
  private static final long ZEROS_MILLIS = 500L;

  /**
   * Whether the term with an index of at least <code>lower</code> is infinite, because the base of a
   * negative power or the argument of a logarithm is zero there.
   */
  private boolean hasInfiniteTerm(IExpr function, long lower) {
    final IExpr exact = AbstractFractionSym.rationalize(function, false).orElse(function);
    final Set<IExpr> bases = new LinkedHashSet<IExpr>();
    exact.has(x -> {
      if (!x.isFree(k) && (x.isLog() || (x.isPower() && x.exponent().isNegative()))) {
        bases.add(x.first());
      }
      return false;
    }, false);
    final IInteger first = F.ZZ(lower);
    for (IExpr base : bases) {
      for (IExpr zero : integerZeros(base)) {
        if (((IInteger) zero).compareTo(first) >= 0 && engine
            .evalQuiet(F.subst(exact, x -> x.equals(k) ? zero : F.NIL)).isDirectedInfinity()) {
          return true;
        }
      }
    }
    return false;
  }

  /** The indices at which <code>base</code> is zero, as far as they are found. */
  private List<IExpr> integerZeros(IExpr base) {
    final List<IExpr> zeros = new ArrayList<IExpr>();
    if (base.isPolynomial(k)) {
      IExpr factors = TimeLimits.evaluateOrNil(F.FactorList(base), EXPAND_MILLIS);
      if (factors.isListOfLists()) {
        for (IExpr factor : (IAST) factors) {
          IExpr linear = factor.first();
          if (!linear.isFree(k) && linear.isPolynomialOfMaxDegree(k, 1)) {
            zeros.add(engine.evaluate(
                F.Divide(F.Negate(F.Coefficient(linear, k, F.C0)), F.Coefficient(linear, k))));
          }
        }
      }
    } else if (base.isFree(x -> x.isAST(S.Sin) || x.isAST(S.Cos), true)) {
      IExpr solutions = TimeLimits.evaluateOrNil(F.Quiet(F.Solve(F.Equal(base, F.C0), k)),
          MachineProfile.millis(ZEROS_MILLIS));
      if (solutions.isListOfLists()) {
        for (IExpr solution : (IAST) solutions) {
          if (solution.argSize() == 1 && solution.first().isRuleAST()) {
            zeros.add(solution.first().second());
          }
        }
      }
    }
    zeros.removeIf(x -> !x.isInteger());
    return zeros;
  }

  /** Is <code>expr</code> the sine or cosine of a linear polynomial of the index. */
  private boolean isLinearTrig(IExpr expr) {
    return (expr.isSin() || expr.isCos()) && !expr.first().isFree(k)
        && expr.first().isPolynomialOfMaxDegree(k, 1);
  }

  /** The parts of the summand, <code>null</code> if a part grows or decreases geometrically. */
  private List<Part> parts(IExpr function) {
    IExpr exact = AbstractFractionSym.rationalize(function, false).orElse(function);
    exact = exact.replaceAll(x -> {
      if (isLinearTrig(x)) {
        IExpr turn = F.Exp(F.Times(F.CI, x.first()));
        IExpr back = F.Exp(F.Times(F.CNI, x.first()));
        return x.isCos() ? F.Times(F.C1D2, F.Plus(turn, back))
            : F.Times(F.CC(0L, 1L, -1L, 2L), F.Subtract(turn, back));
      }
      return F.NIL;
    }).orElse(exact);
    IExpr expanded = TimeLimits.evaluateOrNil(F.Expand(exact), EXPAND_MILLIS);
    if (expanded.isNIL() || expanded.leafCount() > MAX_LEAVES) {
      return null;
    }
    List<Part> parts = new ArrayList<Part>();
    IAST terms = expanded.isPlus() ? (IAST) expanded : F.Plus(expanded);
    for (IExpr term : terms) {
      IAST factors = term.isTimes() ? (IAST) term : F.Times(term);
      IASTAppendable g = F.TimesAlloc(factors.argSize() + 1);
      IASTAppendable exponent = F.PlusAlloc(4);
      for (IExpr factor : factors) {
        if (factor.isPower() && factor.base().isFree(k) && !factor.exponent().isFree(k)
            && factor.exponent().isPolynomial(k)) {
          IExpr p = factor.exponent();
          if (!p.isPolynomialOfMaxDegree(k, 1)) {
            return null;
          }
          exponent.append(F.Times(F.Coefficient(p, k), F.Log(factor.base())));
          g.append(F.Power(factor.base(), F.Coefficient(p, k, F.C0)));
        } else {
          g.append(factor);
        }
      }
      IExpr rate = engine.evalN(exponent, work + 10L);
      if (!rate.isNumber()) {
        return null;
      }
      Apcomplex r = ((INumber) rate).apcomplexValue();
      if (!ApfloatSeriesAcceleration.isRoundingError(r.real())) {
        return null;
      }
      Apfloat angle = ApfloatSeriesAcceleration.reduceAngle(r.imag(), work + 10L);
      if (ApfloatSeriesAcceleration.isRoundingError(angle)) {
        angle = Apfloat.ZERO;
      }
      Part part = null;
      for (Part p : parts) {
        if (ApfloatSeriesAcceleration.isRoundingError(p.angle.subtract(angle))) {
          part = p;
          break;
        }
      }
      if (part == null) {
        part = new Part(angle);
        parts.add(part);
      }
      part.g.append(engine.evaluate(g));
    }
    return parts;
  }

  /** The numeric value of <code>function</code> at <code>n</code>, else <code>null</code>. */
  private Apcomplex value(IExpr function, long n) {
    IExpr value = engine.evalN(F.subst(function, x -> x.equals(k) ? F.ZZ(n) : F.NIL), work);
    return value.isNumber() ? h.valueOf(((INumber) value).apcomplexValue()) : null;
  }

  /** Test if the size of <code>g</code> grows at most like a power of the index. */
  private boolean growsLikePower(IExpr g, long lower) {
    long n = Math.max(lower, 1L) + 512L;
    double[] size = new double[3];
    for (int i = 0; i < 3; i++) {
      Apcomplex t = value(g, n << i);
      if (t == null) {
        return false;
      }
      Apfloat abs = ApcomplexMath.abs(t);
      if (abs.signum() == 0) {
        return true;
      }
      size[i] = ApfloatMath.log(abs.precision(20L)).doubleValue() / Math.log(2.0);
    }
    double first = size[1] - size[0];
    double second = size[2] - size[1];
    return second <= 0.0 || (second < 12.0 && second < first + 0.5);
  }

  /** The sum of a part with an angle which isn't 0, <code>null</code> if no transform settles. */
  private Apcomplex levin(Part part, long lower) {
    final IExpr g = part.g.oneIdentity0();
    if (!growsLikePower(g, lower)) {
      return null;
    }
    final double angle = part.angle.doubleValue();
    int m = 1;
    while (Math.abs(Math.IEEEremainder(m * angle, 2.0 * Math.PI)) < SMALLEST_TURN) {
      if (++m * (long) ORDERS[0] > MAX_TERMS) {
        return null;
      }
    }
    final Apcomplex turn = ApcomplexMath.exp(new Apcomplex(Apfloat.ZERO, part.angle));
    Apcomplex factor = ApcomplexMath
        .exp(new Apcomplex(Apfloat.ZERO, part.angle.multiply(new Apfloat(lower, work + 10L))));
    // a machine result shows all its digits, the sum of the parts loses the last ones
    final long need = digits <= 16L ? 15L : digits + 1L;
    final double start = Math.max(1.0, (double) lower / m);
    List<Apcomplex> blocks = new ArrayList<Apcomplex>();
    long n = lower;
    for (int order : ORDERS) {
      if ((long) m * (order + FIRST_BLOCKS + 3) > MAX_TERMS) {
        return null;
      }
      while (blocks.size() < order + FIRST_BLOCKS + 3) {
        Apcomplex block = Apcomplex.ZERO;
        for (int i = 0; i < m; i++, n++) {
          if ((n & 63L) == 0L) {
            engine.checkTimeLimit();
          }
          Apcomplex t = value(g, n);
          if (t == null) {
            return null;
          }
          block = h.add(block, h.multiply(factor, t));
          factor = h.multiply(factor, turn);
        }
        blocks.add(block);
      }
      Apcomplex first = transform(blocks, FIRST_BLOCKS, order, start);
      Apcomplex second = transform(blocks, FIRST_BLOCKS + 2, order - 3, start);
      if (first == null || second == null) {
        return null;
      }
      Apfloat difference = ApcomplexMath.abs(h.subtract(first, second));
      Apfloat size = ApcomplexMath.abs(first);
      if (difference.signum() == 0
          || (size.signum() != 0 && difference.scale() <= size.scale() - need)) {
        return first;
      }
    }
    return null;
  }

  /** The first <code>skip</code> blocks and the Levin transform of those behind them. */
  private Apcomplex transform(List<Apcomplex> blocks, int skip, int order, double start) {
    Apcomplex sum = Apcomplex.ZERO;
    for (int i = 0; i < skip; i++) {
      sum = h.add(sum, blocks.get(i));
    }
    Apcomplex[] terms = new Apcomplex[order + 1];
    for (int i = 0; i <= order; i++) {
      terms[i] = blocks.get(skip + i);
      if (terms[i].real().signum() == 0 && terms[i].imag().signum() == 0) {
        return null;
      }
    }
    Apcomplex rest = ApfloatSeriesAcceleration.levinU(terms, order, start + skip, h, work);
    return rest == null ? null : h.add(sum, rest);
  }
}
